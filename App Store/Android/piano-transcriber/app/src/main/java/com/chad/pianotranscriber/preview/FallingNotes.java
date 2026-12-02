package com.chad.pianotranscriber.preview;

import android.content.Context;
import android.graphics.*;
import android.view.View;
import com.chad.pianotranscriber.songs.Note;
import java.util.*;

public final class FallingNotes extends View {
    private final Paint p=new Paint(3);
    private List<Note> notes=Collections.emptyList();
    private double time;
    private double autoSeconds=1.5,manualSeconds=0;
    private int low=48,high=71;

    public FallingNotes(Context c){super(c);}

    public void setNotes(List<Note> list){
        notes=new ArrayList<>(list);
        notes.sort(Comparator.comparingDouble(n->n.start));
        autoSeconds=PreviewScale.autoSeconds(notes);
        if(!list.isEmpty()){
            int min=108,max=21;
            for(Note n:list){min=Math.min(min,n.midi);max=Math.max(max,n.midi);}
            low=Math.max(21,min-2);high=Math.min(108,max+2);
            while(high-low<6){if(low>21)low--;if(high<108)high++;}
            if(black(low)&&low>21)low--;
            if(black(high)&&high<108)high++;
        }
        invalidate();
    }

    public void time(double t){time=t;invalidate();}

    public void zoom(double seconds){manualSeconds=seconds;invalidate();}

    public double visibleSeconds(){return manualSeconds>0?manualSeconds:autoSeconds;}

    private boolean black(int midi){int pc=midi%12;return pc==1||pc==3||pc==6||pc==8||pc==10;}

    @Override protected void onDraw(Canvas c){
        super.onDraw(c);
        float w=getWidth(),h=getHeight();
        if(w<=0||h<=0)return;
        float density=getResources().getDisplayMetrics().density;
        float kh=Math.min(h*.33f,Math.max(35*density,h*.20f)),hit=h-kh;
        float scale=(float)PreviewScale.pixelsPerSecond(hit,visibleSeconds());
        c.drawColor(0xff111722);
        int whites=0;for(int m=low;m<=high;m++)if(!black(m))whites++;
        float kw=w/Math.max(1,whites);float[] x=new float[109],width=new float[109];int index=0;
        for(int m=low;m<=high;m++){
            if(!black(m)){x[m]=index*kw;width[m]=kw;index++;}
            else{x[m]=index*kw-kw*.30f;width[m]=kw*.60f;}
        }
        for(int m=low;m<=high;m++)if(!black(m)){p.setColor(0x22ffffff);c.drawLine(x[m],0,x[m],hit,p);}
        int[] colors=new int[109];
        for(Note n:notes){
            if(n.start<=time&&n.end>time)colors[n.midi]=n.left?0xff48b9f0:0xffffcc64;
            if(n.end<=time)continue;
            if(n.start>time+visibleSeconds()+.02)break;
            float bottom=hit-(float)(n.start-time)*scale,top=hit-(float)(n.end-time)*scale;
            if(top>hit||bottom<0)continue;
            p.setColor(n.left?0xff48b9f0:0xffffcc64);
            float left=x[n.midi]+Math.min(1.5f,width[n.midi]*.08f),right=x[n.midi]+width[n.midi]-Math.min(1.5f,width[n.midi]*.08f);
            float bottomClipped=Math.min(hit,bottom),topClipped=Math.max(0,top);
            if(bottomClipped<=topClipped)continue;
            float gap=Math.min(2*density,(bottomClipped-topClipped)*.22f);
            c.drawRoundRect(left,topClipped+gap/2,right,bottomClipped-gap/2,3,3,p);
            if(right-left>=24*density&&bottomClipped-topClipped>=14*density){
                p.setColor(0xff142033);p.setTextSize(11*density);p.setTextAlign(Paint.Align.CENTER);
                c.drawText(n.name(),(left+right)/2,Math.min(bottomClipped-2*density,(topClipped+bottomClipped)/2+4*density),p);
            }
        }
        for(int pass=0;pass<2;pass++)for(int m=low;m<=high;m++)if(black(m)==(pass==1)){
            p.setColor(colors[m]!=0?colors[m]:black(m)?0xff232b38:0xffeeeeee);
            float height=black(m)?kh*.62f:kh;
            c.drawRect(x[m]+.5f,hit,x[m]+width[m]-.5f,hit+height,p);
            if(!black(m)&&kw>=16){
                p.setColor(0xff253044);p.setTextAlign(Paint.Align.CENTER);p.setTextSize(Math.min(13*getResources().getDisplayMetrics().scaledDensity,kw*.48f));
                c.drawText(new Note(m,0,1,false).name(),x[m]+kw/2,h-7,p);
            }
        }
        p.setColor(0xffff6868);p.setStrokeWidth(3);c.drawLine(0,hit,w,hit,p);
    }
}
