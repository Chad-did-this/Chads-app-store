package com.chad.pianotranscriber.recognition;

import com.chad.pianotranscriber.songs.Note;
import java.util.*;

public final class NoteDecoder {
    private static final int KEYS=88;
    private static final double STEP=256.0/22050;
    private final boolean focused;
    private final double[] start=new double[KEYS],last=new double[KEYS],lastStrike=new double[KEYS];
    private final float[] peak=new float[KEYS],trough=new float[KEYS];
    private final int[] quiet=new int[KEYS],support=new int[KEYS];
    private final boolean[] strongAttack=new boolean[KEYS];
    private final List<Note> notes=new ArrayList<>();
    private float[] previousActive=new float[KEYS],previousOnset=new float[KEYS];
    private float[] pendingActive,pendingOnset;
    private double pendingTime;

    public NoteDecoder(){this(true);}

    public NoteDecoder(boolean focused){
        this.focused=focused;
        Arrays.fill(start,-1);Arrays.fill(lastStrike,-100);Arrays.fill(trough,1);
    }

    public void frame(double t,float[] active,float[] onset){
        if(active.length!=KEYS||onset.length!=KEYS)throw new IllegalArgumentException("Expected 88 pitches");
        if(pendingActive!=null)process(pendingTime,pendingActive,pendingOnset,active,onset);
        pendingTime=t;pendingActive=active.clone();pendingOnset=onset.clone();
    }

    private void process(double t,float[] active,float[] onset,float[] nextActive,float[] nextOnset){
        for(int k=0;k<KEYS;k++){
            float a=active[k],o=onset[k],before=previousActive[k];
            float attackThreshold=focused?.48f:.38f;
            float riseThreshold=focused?.25f:.18f;
            boolean peakAttack=o>=attackThreshold&&o>previousOnset[k]&&o>=nextOnset[k];
            boolean inferred=a>=.49f&&a-before>=riseThreshold&&nextActive[k]>=.30f;
            boolean supportedAttack=Math.max(a,nextActive[k])>=(focused?.40f:.30f);
            boolean strike=(peakAttack&&supportedAttack)||inferred;
            boolean retrigger=strike&&t-lastStrike[k]>=.040&&
                (peakAttack&&(o-previousOnset[k]>=.10f||peak[k]-trough[k]>=.12f||o>=.72f)
                 ||inferred&&peak[k]-trough[k]>=.14f);
            if(start[k]>=0&&retrigger){
                finish(k,Math.min(t,last[k]+STEP));
            }
            if(start[k]<0){
                boolean fresh=strike&&t-lastStrike[k]>=.040;
                boolean sustained=!focused&&a>=.52f&&nextActive[k]>=.45f;
                if(fresh||sustained){
                    start[k]=t;last[k]=t;lastStrike[k]=t;quiet[k]=0;support[k]=0;
                    peak[k]=a;trough[k]=a;
                    strongAttack[k]=fresh;
                }
            }
            if(start[k]>=0){
                peak[k]=Math.max(peak[k],a);
                trough[k]=Math.min(trough[k],a);
                if(a>=(focused?.30f:.25f)){
                    last[k]=t;quiet[k]=0;support[k]++;
                }else if(++quiet[k]>=2){
                    finish(k,last[k]+STEP);
                }
            }
        }
        previousActive=active;previousOnset=onset;
    }

    private void finish(int k,double end){
        double duration=end-start[k];
        boolean enoughSupport=support[k]>=3;
        boolean convincing=peak[k]>=(focused?.46f:.40f);
        if(start[k]>=0&&duration>=.030&&enoughSupport&&convincing&&(!focused||strongAttack[k])){
            int midi=k+21;notes.add(new Note(midi,start[k],end,midi<60));
        }
        start[k]=-1;quiet[k]=0;support[k]=0;peak[k]=0;trough[k]=1;
    }

    public List<Note> complete(double duration){
        if(pendingActive!=null){
            process(pendingTime,pendingActive,pendingOnset,new float[KEYS],new float[KEYS]);
            pendingActive=null;pendingOnset=null;
        }
        for(int k=0;k<KEYS;k++)if(start[k]>=0)finish(k,Math.min(duration,last[k]+STEP));
        notes.sort(Comparator.comparingDouble((Note n)->n.start).thenComparingInt(n->n.midi));
        return new ArrayList<>(notes);
    }
}
