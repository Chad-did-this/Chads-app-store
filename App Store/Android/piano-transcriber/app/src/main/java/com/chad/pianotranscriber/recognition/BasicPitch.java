package com.chad.pianotranscriber.recognition;

import android.content.Context;
import ai.onnxruntime.*;
import com.chad.pianotranscriber.songs.Note;
import java.io.*;
import java.nio.FloatBuffer;
import java.util.*;
import java.util.function.IntConsumer;

public final class BasicPitch {
    private static final int RATE=22050,WINDOW=43844,HOP=36164,PAD=3840,FRAME_HOP=256;

    public static List<Note> transcribe(Context context,File wav,boolean focused,IntConsumer progress)throws Exception{
        File model=new File(context.getFilesDir(),"nmp.onnx");
        if(!model.exists()){
            File tmp=new File(model.getParentFile(),"model.part");
            try(InputStream in=context.getAssets().open("nmp.onnx");OutputStream out=new FileOutputStream(tmp)){
                byte[] b=new byte[32768];int n;while((n=in.read(b))!=-1)out.write(b,0,n);
            }
            if(!tmp.renameTo(model))throw new IOException("Cannot prepare model");
        }
        OrtEnvironment env=OrtEnvironment.getEnvironment();
        NoteDecoder decoder=new NoteDecoder(focused);
        try(RandomAccessFile audio=new RandomAccessFile(wav,"r");OrtSession.SessionOptions options=new OrtSession.SessionOptions()){
            options.setIntraOpNumThreads(2);
            try(OrtSession session=env.createSession(model.getAbsolutePath(),options)){
                int count=(int)((audio.length()-44)/2);
                if(count<=0)throw new IOException("Empty recording");
                String input=session.getInputNames().iterator().next();
                Set<String> outputs=session.getOutputNames();
                String note=outputs.contains("note")?"note":"StatefulPartitionedCall:1";
                String onset=outputs.contains("onset")?"onset":"StatefulPartitionedCall:2";
                if(!outputs.contains(note)||!outputs.contains(onset))throw new IOException("Unexpected model outputs");
                double previous=-1;
                for(int offset=-PAD;offset<count;offset+=HOP){
                    float[] data=new float[WINDOW];
                    int from=Math.max(0,offset),to=Math.min(count,offset+WINDOW);
                    if(to>from){
                        byte[] pcm=new byte[(to-from)*2];audio.seek(44L+from*2L);audio.readFully(pcm);
                        for(int i=0;i<to-from;i++){short v=(short)((pcm[i*2]&255)|(pcm[i*2+1]<<8));data[from-offset+i]=v/32768f;}
                    }
                    try(OnnxTensor tensor=OnnxTensor.createTensor(env,FloatBuffer.wrap(data),new long[]{1,WINDOW,1});OrtSession.Result result=session.run(Collections.singletonMap(input,tensor))){
                        float[][] frames=((float[][][])result.get(note).get().getValue())[0];
                        float[][] attacks=((float[][][])result.get(onset).get().getValue())[0];
                        if(frames.length!=172||attacks.length!=172||frames[0].length!=88||attacks[0].length!=88)throw new IOException("Unexpected model dimensions");
                        for(int i=15;i<157;i++){
                            double t=(offset+i*FRAME_HOP)/(double)RATE;
                            if(t<0||t>=count/(double)RATE||t<=previous)continue;
                            decoder.frame(t,frames[i],attacks[i]);previous=t;
                        }
                    }
                    progress.accept(Math.min(99,(int)(100L*Math.max(0,offset+HOP)/count)));
                }
                return decoder.complete(count/(double)RATE);
            }
        }
    }
}
