package com.chad.phoneserver.network;

import androidx.documentfile.provider.DocumentFile;
import com.chad.phoneserver.files.SiteFolder;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;

public final class HttpServer implements AutoCloseable {
    private final SiteFolder site;
    private final String mode;
    private final ApiRoutes routes;
    private final long startedAt=System.currentTimeMillis();
    private final ServerSocket listener;
    private final ThreadPoolExecutor workers = new ThreadPoolExecutor(4,4,0,TimeUnit.SECONDS,new ArrayBlockingQueue<>(16));
    private final Set<Socket> sockets=ConcurrentHashMap.newKeySet();
    private final String auth;
    private final String expectedHost;
    private final boolean loopback;
    private final int port;
    private volatile boolean closed;
    private Thread acceptor;
    public final AtomicLong requests=new AtomicLong();
    public final AtomicLong bytes=new AtomicLong();

    public HttpServer(SiteFolder site, String host, int port, String password, String mode, ApiRoutes routes) throws IOException {
        this.site=site;
        this.mode=mode;
        this.routes=routes;
        InetAddress address=InetAddress.getByName(host);
        if (!address.isLoopbackAddress() && (!Addresses.privateAddress(address) || !Addresses.choices().contains(host) || password.length()<12)) throw new IOException("Invalid local address or password");
        this.loopback=address.isLoopbackAddress();
        this.port=port;
        this.expectedHost=address.getHostAddress()+":"+port;
        auth=routes!=null?"Bearer "+password:loopback?null:"Basic "+Base64.getEncoder().encodeToString(("phone:"+password).getBytes(StandardCharsets.UTF_8));
        listener=new ServerSocket();
        try {
            listener.setReuseAddress(true);
            listener.bind(new InetSocketAddress(address,port),16);
        } catch(IOException e) {
            listener.close();
            throw e;
        }
    }

    public void start() {
        acceptor=new Thread(this::accept,"PhoneServer-accept");
        acceptor.start();
    }

    private void accept() {
        while (!closed) {
            try {
                Socket socket=listener.accept();
                socket.setSoTimeout(5000);
                sockets.add(socket);
                if(closed) { remove(socket); break; }
                try { workers.execute(() -> serve(socket)); }
                catch(RejectedExecutionException e) { remove(socket); }
            } catch(IOException e) {
                if (!closed) close();
                break;
            }
        }
    }

    public boolean isOpen() { return !closed; }

    private void remove(Socket socket) {
        sockets.remove(socket);
        try { socket.close(); } catch(IOException ignored) {}
    }

    private static String line(InputStream input,int max) throws IOException {
        ByteArrayOutputStream data=new ByteArrayOutputStream();
        for(int i=0;i<=max;i++) {
            int c=input.read();
            if(c<0) throw new EOFException();
            if(c==10) {
                byte[] value=data.toByteArray();
                if(value.length==0 || value[value.length-1]!=13) throw new IOException("Invalid line");
                return new String(value,0,value.length-1,StandardCharsets.ISO_8859_1);
            }
            data.write(c);
        }
        throw new IOException("Line too long");
    }

    private void serve(Socket socket) {
        try {
            InputStream in=new BufferedInputStream(socket.getInputStream());
            OutputStream out=new BufferedOutputStream(socket.getOutputStream());
            String[] first=line(in,4096).split(" ",-1);
            if(first.length!=3 || !(first[2].equals("HTTP/1.0") || first[2].equals("HTTP/1.1"))) { simple(out,400,"Bad Request",false,"",null); return; }
            boolean head=first[0].equals("HEAD");
            Map<String,String> headers=new HashMap<>();
            int total=0;
            for(int i=0;i<64;i++) {
                String h=line(in,4096);
                total+=h.length();
                if(total>16384) throw new IOException("Headers too long");
                if(h.isEmpty()) break;
                if(i==63) throw new IOException("Too many headers");
                int colon=h.indexOf(':');
                if(colon<=0) throw new IOException("Invalid header");
                String key=h.substring(0,colon).toLowerCase(Locale.ROOT);
                if(headers.put(key,h.substring(colon+1).trim())!=null && (key.equals("authorization")||key.equals("host")||key.equals("content-length")||key.equals("transfer-encoding"))) throw new IOException("Duplicate header");
            }
            String host=headers.getOrDefault("host", "");
            if (!(host.equalsIgnoreCase(expectedHost) || (loopback && host.equalsIgnoreCase("localhost:"+port)))) {
                simple(out,400,"Bad Request",head,"Unexpected Host header",null); return;
            }
            requests.incrementAndGet();
            if(auth!=null && !MessageDigest.isEqual(auth.getBytes(StandardCharsets.UTF_8),headers.getOrDefault("authorization","").getBytes(StandardCharsets.UTF_8))) {
                simple(out,401,"Unauthorized",head,"Authentication required",routes!=null?"WWW-Authenticate: Bearer\r\n":"WWW-Authenticate: Basic realm=\"Phone Server\", charset=\"UTF-8\"\r\n"); return;
            }
            if(routes!=null) {
                ApiRoutes.Reply reply=routes.handle(first[0],first[1],headers,in,requests.get(),System.currentTimeMillis()-startedAt);
                byte[] value=reply.body.getBytes(StandardCharsets.UTF_8);
                header(out,reply.code,reply.reason,"application/json; charset=utf-8",value.length,null);
                if(!head) { out.write(value); bytes.addAndGet(value.length); }
                out.flush(); return;
            }
            if(!head && !first[0].equals("GET")) { simple(out,405,"Method Not Allowed",false,"Read-only server","Allow: GET, HEAD\r\n"); return; }
            String target=first[1];
            int q=target.indexOf('?');
            if(q>=0) target=target.substring(0,q);
            List<String> parts;
            try { parts=SiteFolder.segments(target); }
            catch(Exception e) { simple(out,400,"Bad Request",head,"Invalid path",null); return; }
            if(!site.hasFolder()) {
                if(parts.isEmpty()) html(out,head,"<!doctype html><meta name=\"viewport\" content=\"width=device-width\"><h1>Phone Server is running</h1><p>Choose a folder in the Android app to host a website or files.</p>");
                else simple(out,404,"Not Found",head,"Not found",null);
                return;
            }
            DocumentFile item=site.find(parts);
            if(item==null || !item.exists() || !item.canRead()) { simple(out,404,"Not Found",head,"Not found",null); return; }
            if(item.isDirectory()) {
                if(!target.endsWith("/")) {
                    StringBuilder canonical=new StringBuilder("/");
                    for(String part:parts) canonical.append(SiteFolder.encode(part)).append('/');
                    simple(out,301,"Moved Permanently",head,"Redirect","Location: "+canonical+"\r\n"); return;
                }
                DocumentFile index=item.findFile("index.html");
                if(mode.equals("web") && index!=null && index.isFile() && index.canRead()) item=index;
                else { html(out,head,site.listing(item,parts)); return; }
            }
            if(!item.isFile()) { simple(out,404,"Not Found",head,"Not found",null); return; }
            try(InputStream file=site.open(item)) {
                header(out,200,"OK",mode.equals("files")?"application/octet-stream":SiteFolder.mime(item.getName()),-1,mode.equals("files")?"Content-Disposition: attachment\r\n":null);
                if(!head) {
                    byte[] buffer=new byte[16384];
                    int n;
                    while(!closed && (n=file.read(buffer))!=-1) { out.write(buffer,0,n); bytes.addAndGet(n); }
                }
                out.flush();
            }
        } catch(Exception ignored) {
        } finally { remove(socket); }
    }

    private void header(OutputStream out,int code,String reason,String mime,long length,String extra) throws IOException {
        String h="HTTP/1.1 "+code+" "+reason+"\r\nConnection: close\r\nContent-Type: "+mime+"\r\nCache-Control: no-store\r\nX-Content-Type-Options: nosniff\r\nReferrer-Policy: no-referrer\r\n"+(length<0?"":"Content-Length: "+length+"\r\n")+(extra==null?"":extra)+"\r\n";
        out.write(h.getBytes(StandardCharsets.US_ASCII));
    }

    private void html(OutputStream out,boolean head,String body) throws IOException {
        byte[] value=body.getBytes(StandardCharsets.UTF_8);
        header(out,200,"OK","text/html; charset=utf-8",value.length,null);
        if(!head) { out.write(value); bytes.addAndGet(value.length); }
        out.flush();
    }

    private void simple(OutputStream out,int code,String reason,boolean head,String body,String extra) throws IOException {
        byte[] value=body.getBytes(StandardCharsets.UTF_8);
        header(out,code,reason,"text/plain; charset=utf-8",value.length,extra);
        if(!head) { out.write(value); bytes.addAndGet(value.length); }
        out.flush();
    }

    @Override public void close() {
        closed=true;
        try { listener.close(); } catch(IOException ignored) {}
        for(Socket socket:sockets) remove(socket);
        workers.shutdownNow();
    }
}
