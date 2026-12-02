package com.chad.pianotranscriber.songs;

import java.util.*;

public final class SongConverter {
    public static List<Note> convert(List<Note> original, int mode) {
        if(mode==0)return new ArrayList<>(original);
        List<Note> notes=new ArrayList<>();
        int[] white={0,0,2,2,4,5,5,7,7,9,9,11};
        for(Note n:original){
            int pitch=n.midi%12;
            if(mode==2)pitch=white[pitch];
            notes.add(new Note((n.left?48:60)+pitch,n.start,n.end,n.left));
        }
        notes.sort(Comparator.comparingDouble((Note n)->n.start).thenComparingInt(n->n.midi));
        List<Note> merged=new ArrayList<>();
        Map<Integer,Integer> last=new HashMap<>();
        for(Note n:notes){
            Integer i=last.get(n.midi);
            if(i!=null && Math.round(merged.get(i).start*1000)==Math.round(n.start*1000)){
                Note old=merged.get(i);
                merged.set(i,new Note(old.midi,old.start,Math.max(old.end,n.end),old.left));
            }else{last.put(n.midi,merged.size());merged.add(n);}
        }
        return merged;
    }

    public static String txt(List<Note> notes,String title,int bpm){
        if(notes.isEmpty())throw new IllegalArgumentException("No notes to export");
        if(notes.size()>10000)throw new IllegalArgumentException("More than 10,000 notes: record a shorter segment.");
        boolean flat=notes.size()>5000;
        StringBuilder b=new StringBuilder(flat?"PIANO_SONG 1\ntitle=":"PIANO_SONG 2\ntitle=").append(title.replaceAll("[\\r\\n]"," ")).append("\nbpm=").append(bpm).append("\nmiddleC=C3\n");
        String[] labels={"Right Hand","Left Hand","Both Hands"};
        for(int section=flat?2:0;section<3;section++){
            List<Note> selected=new ArrayList<>();
            for(Note n:notes)if(section==2||n.left==(section==1))selected.add(n);
            if(selected.isEmpty())continue;
            if(!flat)b.append("\n[").append(labels[section]).append("]\n");
            b.append("# start_seconds,note,duration_seconds,hand\n");
            for(Note n:selected)b.append(String.format(Locale.US,"%.3f,%s,%.3f,%s%n",n.start,n.name(),Math.max(.001,Math.min(60,n.end-n.start)),n.left?"left":"right"));
        }
        return b.toString();
    }
}
