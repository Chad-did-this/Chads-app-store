package com.sett.homeorganizer;

import android.content.*;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.*;

final class RunHistory {
    interface Listener {void ready(String path);void failed(String error);}
    private final Context context;
    private final ExecutorService io=Executors.newSingleThreadExecutor();
    private final Handler main=new Handler(Looper.getMainLooper());
    private volatile boolean active;
    private volatile long generation;
    private long writerGeneration;
    private BufferedWriter writer;
    private Listener listener;
    RunHistory(Context c){context=c.getApplicationContext();}
    void begin(String header,Listener cb){
        final long run=++generation;active=true;
        final String filename="Home Screen Organizer Run "+new SimpleDateFormat("yyyyMMdd-HHmmss-SSS",Locale.US).format(new Date())+".txt";
        io.execute(()->{
            close();
            writerGeneration=run;listener=cb;
            try{
                OutputStream out;
                if(Build.VERSION.SDK_INT>=29){
                    ContentValues values=new ContentValues();
                    values.put(MediaStore.Downloads.DISPLAY_NAME,filename);
                    values.put(MediaStore.Downloads.MIME_TYPE,"text/plain");
                    values.put(MediaStore.Downloads.RELATIVE_PATH,Environment.DIRECTORY_DOWNLOADS+"/Home Screen Organizer Logs");
                    Uri uri=context.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,values);
                    if(uri==null)throw new IOException("Downloads file could not be created");
                    out=context.getContentResolver().openOutputStream(uri,"w");
                    if(out==null)throw new IOException("Downloads file could not be opened");
                }else{
                    File directory=new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),"Home Screen Organizer Logs");
                    if(!directory.isDirectory()&&!directory.mkdirs())throw new IOException("Grant Storage permission to save run logs");
                    out=new FileOutputStream(new File(directory,filename),false);
                }
                writer=new BufferedWriter(new OutputStreamWriter(out,StandardCharsets.UTF_8));
                String path="Downloads/Home Screen Organizer Logs/"+filename;
                write(RunTraceFormat.line(System.currentTimeMillis(),"RUN START",header+" | "+path));
                context.getSharedPreferences(MainActivity.PREF,0).edit().putString("lastRunLog",path).remove("lastLogError").apply();
                main.post(()->{if(generation==run&&active)cb.ready(path);});
            }catch(Exception e){report(run,e);}
        });
    }
    void record(String category,String details){
        if(!active)return;
        final long run=generation;final String line=RunTraceFormat.line(System.currentTimeMillis(),category,details);
        io.execute(()->{if(writer==null||writerGeneration!=run)return;try{write(line);}catch(IOException e){report(run,e);}});
    }
    void end(String reason){
        if(!active)return;
        final long run=generation;active=false;
        final String line=RunTraceFormat.line(System.currentTimeMillis(),"RUN END",reason);
        io.execute(()->{if(writerGeneration!=run)return;try{if(writer!=null)write(line);}catch(IOException e){report(run,e);}finally{close();}});
    }
    void shutdown(){end("Accessibility service destroyed");io.shutdown();}
    private void write(String line)throws IOException{
        writer.write(line);writer.newLine();writer.flush();
    }
    private void report(long run,Exception e){
        close();
        final String error=e.getMessage()==null?e.getClass().getSimpleName():e.getMessage();
        final Listener cb=listener;android.util.Log.e("OrganizerRunHistory","Public log write failed",e);
        if(generation==run){active=false;context.getSharedPreferences(MainActivity.PREF,0).edit().putString("lastLogError",error).apply();}
        if(cb!=null)main.post(()->{if(generation==run)cb.failed(error);});
    }
    private void close(){
        if(writer!=null){try{writer.close();}catch(IOException ignored){}writer=null;}
    }
}
