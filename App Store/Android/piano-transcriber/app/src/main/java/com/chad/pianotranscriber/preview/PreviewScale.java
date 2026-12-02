package com.chad.pianotranscriber.preview;

import com.chad.pianotranscriber.songs.Note;
import java.util.*;

public final class PreviewScale {
    private PreviewScale(){}

    public static double autoSeconds(List<Note> notes){
        if(notes.isEmpty())return 1.5;
        List<Double> durations=new ArrayList<>();
        for(Note n:notes)if(n.end>n.start)durations.add(n.end-n.start);
        if(durations.isEmpty())return 1.5;
        Collections.sort(durations);
        double shortNote=durations.get((int)((durations.size()-1)*.20));
        return Math.max(.35,Math.min(2.0,shortNote*9));
    }

    public static double pixelsPerSecond(double height,double seconds){
        return Math.max(1,height/Math.max(.20,seconds));
    }
}
