package com.chad.pianotranscriber.audio;

import android.media.*;
import java.io.*;

public final class AudioCapture {
    public interface Finished{void done(File file,Exception error);}
    private volatile boolean running;
    private volatile Thread worker;
    public boolean running(){return running;}
    public boolean finishing(){return worker!=null;}

    public void start(File file,Finished finished){
        if(worker!=null)throw new IllegalStateException("Recording still finishing");
        running=true;
        worker=new Thread(()->{
            AudioRecord mic=null;Exception failure=null;long bytes=0;
            try(RandomAccessFile out=new RandomAccessFile(file,"rw")){
                out.setLength(0);out.write(new byte[44]);int rate=22050;
                for(int r:new int[]{22050,44100,48000}){
                    int min=AudioRecord.getMinBufferSize(r,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);
                    if(min<=0)continue;
                    for(int source:new int[]{MediaRecorder.AudioSource.UNPROCESSED,MediaRecorder.AudioSource.MIC}){
                        try{
                            mic=new AudioRecord(source,r,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,Math.max(min*2,16384));
                            if(mic.getState()==AudioRecord.STATE_INITIALIZED){
                                mic.startRecording();
                                if(mic.getRecordingState()==AudioRecord.RECORDSTATE_RECORDING){rate=r;break;}
                            }
                        }catch(Exception ignored){}
                        if(mic!=null){mic.release();mic=null;}
                    }
                    if(mic!=null)break;
                }
                if(mic==null)throw new IOException("Microphone unavailable");
                short[] buffer=new short[4096];byte[] converted=new byte[8192];double sum=0;int nsum=0;long phase=0;
                while(running&&bytes<22050L*2*600){
                    int n=mic.read(buffer,0,buffer.length);
                    if(n<0)throw new IOException("Microphone read failed: "+n);
                    int size=0;
                    for(int i=0;i<n;i++){
                        sum+=buffer[i];nsum++;phase+=22050;
                        if(phase>=rate){int v=(int)(sum/nsum);converted[size++]=(byte)v;converted[size++]=(byte)(v>>8);phase-=rate;sum=0;nsum=0;}
                    }
                    out.write(converted,0,size);bytes+=size;
                }
                if(bytes<4410)throw new IOException("Recording is too short");
                out.seek(0);out.writeBytes("RIFF");le(out,36+bytes,4);out.writeBytes("WAVEfmt ");le(out,16,4);le(out,1,2);le(out,1,2);le(out,22050,4);le(out,44100,4);le(out,2,2);le(out,16,2);out.writeBytes("data");le(out,bytes,4);
            }catch(Exception e){failure=e;file.delete();}
            finally{
                if(mic!=null){try{mic.stop();}catch(Exception ignored){}mic.release();}
                running=false;worker=null;finished.done(file,failure);
            }
        },"Microphone capture");
        worker.start();
    }

    public void stop(){running=false;}

    private static void le(RandomAccessFile out,long v,int n)throws IOException{
        for(int i=0;i<n;i++)out.write((int)(v>>(8*i))&255);
    }
}
