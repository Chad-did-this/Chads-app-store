package com.chad.pianotranscriber.audio;

import android.media.*;
import android.media.audiofx.AutomaticGainControl;
import java.io.*;

public final class AudioCapture {
    public interface Finished { void done(File file, Exception error); }
    private volatile boolean running;
    private volatile Thread worker;
    private volatile double levelDb=-90;
    private volatile String sourceName="Opening microphone";

    public boolean running(){return running;}
    public boolean finishing(){return worker!=null;}
    public double levelDb(){return levelDb;}
    public String sourceName(){return sourceName;}

    public void start(File file,int mode,Finished finished){
        if(worker!=null)throw new IllegalStateException("Recording still finishing");
        levelDb=-90;sourceName="Opening microphone";running=true;
        worker=new Thread(()->{
            AudioRecord mic=null;AutomaticGainControl agc=null;Exception failure=null;long bytes=0;
            try(RandomAccessFile out=new RandomAccessFile(file,"rw")){
                out.setLength(0);out.write(new byte[44]);int rate=48000,chosen=-1;
                int[] sources=mode==1?new int[]{MediaRecorder.AudioSource.UNPROCESSED,MediaRecorder.AudioSource.MIC}:mode==2?new int[]{MediaRecorder.AudioSource.CAMCORDER,MediaRecorder.AudioSource.MIC}:new int[]{MediaRecorder.AudioSource.MIC,MediaRecorder.AudioSource.DEFAULT,MediaRecorder.AudioSource.CAMCORDER};
                for(int source:sources){
                    for(int r:new int[]{48000,44100,22050}){
                        int min=AudioRecord.getMinBufferSize(r,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);
                        if(min<=0)continue;
                        try{
                            mic=new AudioRecord(source,r,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,Math.max(min*2,16384));
                            if(mic.getState()==AudioRecord.STATE_INITIALIZED){
                                if(mode==0&&AutomaticGainControl.isAvailable()){
                                    try{agc=AutomaticGainControl.create(mic.getAudioSessionId());if(agc!=null)agc.setEnabled(true);}catch(RuntimeException ignored){}
                                }
                                mic.startRecording();
                                if(mic.getRecordingState()==AudioRecord.RECORDSTATE_RECORDING){rate=mic.getSampleRate();chosen=source;break;}
                            }
                        }catch(RuntimeException ignored){}
                        if(agc!=null){agc.release();agc=null;}
                        if(mic!=null){mic.release();mic=null;}
                    }
                    if(mic!=null)break;
                }
                if(mic==null)throw new IOException("Microphone unavailable");
                sourceName=(chosen==MediaRecorder.AudioSource.UNPROCESSED?"Raw":chosen==MediaRecorder.AudioSource.CAMCORDER?"Camcorder":chosen==MediaRecorder.AudioSource.MIC?"Standard mic":"Default mic")+" • "+rate+" Hz"+(agc!=null&&agc.getEnabled()?" • AGC":"");
                short[] buffer=new short[4096];byte[] pcm=new byte[8192];
                while(running&&bytes<rate*2L*600){
                    int n=mic.read(buffer,0,buffer.length);
                    if(n<0)throw new IOException("Microphone read failed: "+n);
                    double sum=0;
                    for(int i=0;i<n;i++){int v=buffer[i];sum+=(double)v*v;pcm[i*2]=(byte)v;pcm[i*2+1]=(byte)(v>>8);}
                    if(n>0)levelDb=20*Math.log10(Math.max(1e-6,Math.sqrt(sum/n)/32768));
                    out.write(pcm,0,n*2);bytes+=n*2;
                }
                if(bytes<rate/5)throw new IOException("Recording is too short");
                WavProcessing.header(out,rate,bytes);
            }catch(Exception e){failure=e;file.delete();}
            finally{
                if(mic!=null){try{mic.stop();}catch(Exception ignored){}}
                if(agc!=null)agc.release();
                if(mic!=null)mic.release();
                running=false;worker=null;finished.done(file,failure);
            }
        },"Microphone capture");
        worker.start();
    }

    public void stop(){running=false;}
}
