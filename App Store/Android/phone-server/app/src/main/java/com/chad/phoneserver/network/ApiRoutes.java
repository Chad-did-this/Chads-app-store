package com.chad.phoneserver.network;

import com.chad.phoneserver.data.LocalDataStore;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Map;

public final class ApiRoutes {
    private final String mode;
    private final LocalDataStore data;

    public ApiRoutes(String mode,LocalDataStore data) { this.mode=mode; this.data=data; }

    public static final class Reply {
        public final int code;
        public final String reason,body;
        Reply(int code,String reason,String body) { this.code=code; this.reason=reason; this.body=body; }
    }

    private Reply error(int code,String reason) {
        return new Reply(code,reason,"{\"error\":"+JSONObject.quote(reason)+"}");
    }

    private Reply json(JSONObject value) { return new Reply(200,"OK",value.toString()); }

    private JSONObject body(Map<String,String> headers,InputStream input) throws Exception {
        if(headers.containsKey("transfer-encoding")) throw new IllegalArgumentException();
        if(!headers.getOrDefault("content-type","").toLowerCase(java.util.Locale.ROOT).split(";")[0].trim().equals("application/json")) throw new IllegalArgumentException();
        int size=Integer.parseInt(headers.getOrDefault("content-length","-1"));
        if(size<1 || size>16384) throw new IllegalArgumentException();
        byte[] bytes=new byte[size];
        new DataInputStream(input).readFully(bytes);
        return new JSONObject(new String(bytes,StandardCharsets.UTF_8));
    }

    public Reply handle(String method,String target,Map<String,String> headers,InputStream input,long requests,long uptime) {
        try {
            if(headers.containsKey("origin")) return error(403,"Origin not supported");
            boolean read=method.equals("GET")||method.equals("HEAD");
            if(read && (target.equals("/")||target.equals("/status"))) {
                JSONObject result=new JSONObject();
                result.put("service",mode); result.put("running",true); result.put("requests",requests); result.put("uptimeSeconds",uptime/1000);
                result.put("routes",mode.equals("api")?"GET /status; POST /echo (JSON object)":"GET, PUT, DELETE /data/{key}; PUT JSON object; 256 entries");
                return json(result);
            }
            if(mode.equals("api")) {
                if(target.equals("/echo") && method.equals("POST")) return json(new JSONObject().put("received",body(headers,input)));
                return error(404,"Not Found");
            }
            if(!target.matches("/data/[A-Za-z0-9_-]{1,64}")) return error(404,"Not Found");
            String key=target.substring(6);
            if(read) {
                String stored=data.get(key);
                return stored==null?error(404,"Not Found"):json(new JSONObject().put("key",key).put("value",new JSONObject(stored)));
            }
            if(method.equals("PUT")) {
                JSONObject value=body(headers,input);
                if(!data.put(key,value.toString())) return error(507,"Storage Limit");
                return json(new JSONObject().put("saved",true).put("key",key));
            }
            if(method.equals("DELETE")) return json(new JSONObject().put("deleted",data.delete(key)));
            return error(405,"Method Not Allowed");
        } catch(IllegalArgumentException|JSONException e) { return error(400,"Invalid JSON or body size"); }
        catch(IOException e) { return error(400,"Incomplete request"); }
        catch(Exception e) { return error(500,"Server Error"); }
    }
}
