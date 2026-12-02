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
    private int low=48,high=71;

    public FallingNotes(Context c){super(c);}

    public void setNotes(List<Note> list){
        notes=new ArrayList<>(list);
        if(!list.isEmpty()){
            int min=108,max=21;
            for(Note n:list){min=Math.min(min,n.midi);max=Math.max(max,n.midi);}
            low=Math.max(21,min/12*12);high=Math.min(108,(max/12+1)*12-1);
            if(high-low<11)high=Math.min(108,low+11);
        }
        invalidate();
    }

    public void time(double t){time=t;invalidate();}

    private boolean black(int midi){int pc=midi%12;return pc==1||pc==3||pc==6||pc==8||pc==10;}

    @Override protected void onDraw(Canvas c){
        super.onDraw(c);
        float w=getWidth(),h=getHeight(),hit=h*.8f,kh=h-hit,scale=Math.max(1,hit/3f);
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
            if(n.end<time-.1)continue;
            if(n.start>time+3.2)break;
            float bottom=hit-(float)(n.start-time)*scale,top=hit-(float)(n.end-time)*scale;
            if(top>hit||bottom<0)continue;
            p.setColor(n.left?0xff48b9f0:0xffffcc64);
            c.drawRoundRect(x[n.midi]+1,Math.max(0,top),x[n.midi]+width[n.midi]-1,Math.min(hit,Math.max(top+4,bottom)),3,3,p);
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
