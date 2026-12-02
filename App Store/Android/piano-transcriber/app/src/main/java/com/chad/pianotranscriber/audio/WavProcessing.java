package com.chad.pianotranscriber.audio;

import java.io.*;

public final class WavProcessing {
    public static final int MODEL_RATE=22050;
    public static final class Result {
        public final double inputDb,gainDb;
        Result(double inputDb,double gainDb){this.inputDb=inputDb;this.gainDb=gainDb;}
    }

    public static Result prepare(File original,File playback,File model)throws IOException{
        int rate;long samples;double sum=0;int peak=0;
        try(RandomAccessFile in=new RandomAccessFile(original,"r")){
            in.seek(24);rate=Integer.reverseBytes(in.readInt());
            samples=(in.length()-44)/2;
            if(rate<22050||rate>96000||samples<=0)throw new IOException("Invalid WAV capture");
        }
        try(DataInputStream in=pcm(original)){
            for(long i=0;i<samples;i++){
                int v=Short.reverseBytes(in.readShort());
                sum+=(double)v*v;peak=Math.max(peak,Math.abs(v));
            }
        }
        double rms=Math.sqrt(sum/samples);
        double gain=peak==0?1:Math.min(32,Math.min(29490.0/peak,Math.max(1,5500.0/Math.max(1,rms))));
        try(DataInputStream in=pcm(original);
            DataOutputStream play=new DataOutputStream(new BufferedOutputStream(new FileOutputStream(playback)));
            DataOutputStream analysis=new DataOutputStream(new BufferedOutputStream(new FileOutputStream(model)))){
            play.write(new byte[44]);analysis.write(new byte[44]);
            long phase=0;double group=0;int groupCount=0;
            for(long i=0;i<samples;i++){
                int v=Short.reverseBytes(in.readShort());
                int amplified=(int)Math.round(v*gain);
                amplified=Math.max(-32768,Math.min(32767,amplified));
                play.writeShort(Short.reverseBytes((short)amplified));
                group+=amplified;groupCount++;phase+=MODEL_RATE;
                if(phase>=rate){
                    analysis.writeShort(Short.reverseBytes((short)Math.round(group/groupCount)));
                    phase-=rate;group=0;groupCount=0;
                }
            }
        }
        try(RandomAccessFile out=new RandomAccessFile(playback,"rw")){header(out,rate,out.length()-44);}
        try(RandomAccessFile out=new RandomAccessFile(model,"rw")){header(out,MODEL_RATE,out.length()-44);}
        return new Result(20*Math.log10(Math.max(1e-6,rms/32768)),20*Math.log10(gain));
    }

    private static DataInputStream pcm(File file)throws IOException{
        DataInputStream in=new DataInputStream(new BufferedInputStream(new FileInputStream(file)));
        try{in.readFully(new byte[44]);return in;}catch(IOException e){in.close();throw e;}
    }

    public static void header(RandomAccessFile out,int rate,long bytes)throws IOException{
        out.seek(0);out.writeBytes("RIFF");le(out,36+bytes,4);out.writeBytes("WAVEfmt ");le(out,16,4);le(out,1,2);le(out,1,2);le(out,rate,4);le(out,rate*2L,4);le(out,2,2);le(out,16,2);out.writeBytes("data");le(out,bytes,4);
    }

    private static void le(RandomAccessFile out,long v,int n)throws IOException{
        for(int i=0;i<n;i++)out.write((int)(v>>(8*i))&255);
    }
}
