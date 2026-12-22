package com.sets.minikeyboard3.art;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;

/** Native editable search background. Wisps detach and rise instead of circulating as electricity. */
public final class SearchFlameDrawable extends Drawable {
    private final FlameField flames;
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path rim=new Path();
    private final boolean motion;
    private final float density;
    private final Runnable tick=this::invalidateSelf;
    private int alpha=255;

    public SearchFlameDrawable(Context c,boolean motion){
        flames=new FlameField(c);this.motion=motion;
        density=c.getResources().getDisplayMetrics().density;
    }
    private int tint(int color){return (color&0xffffff)|(((color>>>24)*alpha/255)<<24);}
    private void stroke(Canvas c,int color,float width){
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(width);p.setStrokeJoin(Paint.Join.ROUND);
        p.setStrokeCap(Paint.Cap.ROUND);p.setColor(tint(color));c.drawPath(rim,p);
    }
    private float top(float x,float s,float t){
        return 15*s+2.6f*s*FlameField.wave(x*19+FlameField.wave(t*.9f))
                +1.2f*s*FlameField.wave(x*41-t*1.1f);
    }
    private float bottom(float x,float h,float s,float t){
        return h-10*s+1.7f*s*FlameField.wave(x*21+t*.8f);
    }
    @Override public void draw(Canvas c){
        Rect b=getBounds();float w=b.width(),h=b.height();
        if(w<10||h<10)return;
        float s=density,t=motion?(SystemClock.uptimeMillis()%300000L)/1000f:0;
        float left=7*s,right=w-left,usable=right-left;
        if(usable<=0)return;
        c.save();c.translate(b.left,b.top);
        // Smoke grows as it lifts vertically and fades away; no rotating or traveling border.
        for(int edge=0;edge<2;edge++){
            for(int i=0;i<13;i++){
                float x=(i+.5f)/13;
                float q=FlameField.fract(t*(.29f+(i%4)*.045f)+i*.173f+edge*.23f);
                float base=edge==0?top(x,s,t):bottom(x,h,s,t)+4*s;
                float px=left+usable*x+4*s*FlameField.wave(i*3+q*7);
                float py=base-q*(16+4*(i%3))*s;
                float angle=i%3==0?180+14*FlameField.wave(q*5+i):12*FlameField.wave(q*6+i);
                flames.sprite(c,i%3==0,px,py,(24+13*q)*s,(10+10*q)*s,angle,(int)(alpha*.78f*FlameField.life(q)));
            }
        }
        // A flame-shaped capsule with a readable dark interior.
        rim.reset();rim.moveTo(left,h*.55f);
        for(int i=0;i<=52;i++){
            float x=i/52f,edge=(float)Math.pow(Math.abs(2*x-1),8);
            rim.lineTo(left+usable*x,top(x,s,t)*(1-edge)+h*.55f*edge);
        }
        for(int i=52;i>=0;i--){
            float x=i/52f,edge=(float)Math.pow(Math.abs(2*x-1),8);
            rim.lineTo(left+usable*x,bottom(x,h,s,t)*(1-edge)+h*.55f*edge);
        }
        rim.close();
        p.setStyle(Paint.Style.FILL);p.setColor(tint(0xf411051a));c.drawPath(rim,p);
        stroke(c,0x36550099,12*s);stroke(c,0x8b980ce3,6*s);
        stroke(c,0xdcc43dff,2.5f*s);stroke(c,0xfff5c2ff,.85f*s);
        c.restore();
        if(motion&&isVisible()){unscheduleSelf(tick);scheduleSelf(tick,SystemClock.uptimeMillis()+33);}
    }
    @Override public boolean setVisible(boolean visible,boolean restart){
        if(!visible)unscheduleSelf(tick);
        return super.setVisible(visible,restart);
    }
    @Override public void setAlpha(int a){alpha=a;invalidateSelf();}
    @Override public void setColorFilter(ColorFilter f){p.setColorFilter(f);invalidateSelf();}
    @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
}
