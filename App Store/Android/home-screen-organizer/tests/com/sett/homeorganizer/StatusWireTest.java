package com.sett.homeorganizer;
import java.io.*;
import java.net.*;
import java.util.concurrent.atomic.AtomicReference;
public class StatusWireTest {
    public static void main(String[] args)throws Exception{
        String code="ABCD2345EFGH",status="{\"message\":\"Moving Docs\"}";
        if(StatusWire.normalize("ABCD-2345-EFGH").length()!=12)throw new AssertionError("Code normalization");
        try(ServerSocket server=new ServerSocket(0)){
            AtomicReference<Throwable> error=new AtomicReference<>();
            Thread t=new Thread(()->{try{
                for(int i=0;i<2;i++)try(Socket client=server.accept()){
                    boolean ok=StatusWire.serve(client.getInputStream(),client.getOutputStream(),code,status);
                    if(ok!=(i==0))throw new AssertionError("Authentication result");
                }
            }catch(Throwable e){error.set(e);}});t.start();
            try(Socket c=new Socket("127.0.0.1",server.getLocalPort())){
                if(!status.equals(StatusWire.read(c.getInputStream(),c.getOutputStream(),code)))throw new AssertionError("Status changed");
            }
            try(Socket c=new Socket("127.0.0.1",server.getLocalPort())){
                try{StatusWire.read(c.getInputStream(),c.getOutputStream(),"ABCD2345EFGJ");throw new AssertionError("Wrong code accepted");}
                catch(java.security.GeneralSecurityException expected){}
            }
            t.join(5000);if(t.isAlive()||error.get()!=null)throw new AssertionError(error.get());
        }
        System.out.println("Passed authenticated encrypted read-only status, rejected wrong code.");
    }
}
