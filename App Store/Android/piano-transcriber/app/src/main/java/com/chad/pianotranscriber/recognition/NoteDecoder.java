package com.chad.pianotranscriber.recognition;

import com.chad.pianotranscriber.songs.Note;
import java.util.*;

public final class NoteDecoder {
    private static final int KEYS=88;
    private final double[] start=new double[KEYS],last=new double[KEYS];
    private final float[] previousOnset=new float[KEYS];
    private final int[] quiet=new int[KEYS];
    private final List<Note> notes=new ArrayList<>();

    public NoteDecoder(){Arrays.fill(start,-1);}

    public void frame(double t,float[] active,float[] onset){
        for(int k=0;k<KEYS;k++){
            boolean attack=onset[k]>=.5f && previousOnset[k]<.5f;
            previousOnset[k]=onset[k];
            if(start[k]>=0&&attack&&t-start[k]>=.10)finish(k,t);
            if(start[k]<0&&(attack||active[k]>=.45f)){start[k]=t;last[k]=t;quiet[k]=0;}
            if(start[k]>=0){
                if(active[k]>=.30f||onset[k]>=.5f){last[k]=t;quiet[k]=0;}
                else if(++quiet[k]>=4)finish(k,last[k]+.012);
            }
        }
    }

    private void finish(int k,double end){
        if(start[k]>=0&&end-start[k]>=.085){int midi=k+21;notes.add(new Note(midi,start[k],end,midi<60));}
        start[k]=-1;quiet[k]=0;
    }

    public List<Note> complete(double duration){
        for(int k=0;k<KEYS;k++)if(start[k]>=0)finish(k,Math.min(duration,last[k]+.012));
        notes.sort(Comparator.comparingDouble((Note n)->n.start).thenComparingInt(n->n.midi));
        return new ArrayList<>(notes);
    }
}
