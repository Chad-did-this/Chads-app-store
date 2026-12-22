package com.sets.minikeyboard3.art;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;

/** Animated translucent wisps extracted from the same approved shadow-fire artwork.
 * The sprites bend and travel independently of the solid hand and sword. */
final class FlameField {
    private final Bitmap wisp,tendril;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final RectF dst=new RectF();

    FlameField(Context c){
        wisp=ShadowArt.load(c,"flame_wisp");
        tendril=ShadowArt.load(c,"flame_tendril");
    }
    static float fract(float v){return v-(float)Math.floor(v);}
    static float wave(float v){return (float)Math.sin(v);}
    static float life(float q){return (float)Math.sin(Math.PI*q);}
    void sprite(Canvas c,boolean curled,float x,float y,float width,float height,float degrees,int alpha){
        if(alpha<=0||width<=0||height<=0)return;
        c.save();c.translate(x,y);c.rotate(degrees);
        dst.set(-width*.5f,-height*.5f,width*.5f,height*.5f);
        paint.setAlpha(Math.min(255,alpha));
        c.drawBitmap(curled?tendril:wisp,null,dst,paint);
        c.restore();
    }

    // Exterior wisps extend out around the approved claw, without moving its outline.
    void handHalo(Canvas c,float w,float h,float t,float opacity){
        for(int i=0;i<13;i++){
            float q=fract(t*(.33f+(i%4)*.06f)+i*.17f);
            float side=i%2==0?-1:1;
            float x=w*(.33f-q*.25f + .025f*wave(i*3+q*8));
            float y=h*(.52f+side*(.09f+.34f*q)+.06f*wave(i+q*5));
            float angle=side*18+24*wave(q*8+i);
            sprite(c,i%3!=0,x,y,w*(.13f+.09f*q),h*(.13f+.15f*q),angle,(int)(opacity*225*life(q)));
        }
    }

    // Purple vapor flows over the palm, clipped away from the native action labels.
    void handSurface(Canvas c,float w,float h,float t,float opacity){
        c.save();c.clipRect(w*.07f,h*.20f,w*.35f,h*.86f);
        for(int i=0;i<10;i++){
            float q=fract(t*.52f+i*.173f);
            float x=w*(.30f-.18f*q),y=h*(.46f+.17f*wave(i*2.1f+q*5));
            sprite(c,i%2==0,x,y,w*.135f,h*.17f,18*wave(i+q*7),(int)(opacity*155*life(q)));
        }
        c.restore();
    }

    // Keep the original hand and blade in place. Flames detach from the
    // bar at fixed horizontal origins, curl upward and fade as they rise.
    void bar(Canvas c,float w,float h,float t,float opacity){
        c.save();c.clipRect(w*.35f,0,w*.86f,h);
        for(int edge=0;edge<2;edge++){
            for(int i=0;i<13;i++){
                float q=fract(t*(.30f+(i%4)*.045f)+i*.173f+edge*.21f);
                float x=w*(.36f+.48f*(i+.5f)/13+.013f*wave(i*2+q*7));
                float y=h*((edge==0?.36f:.71f)-q*(edge==0?.24f:.17f));
                float angle=(i%3==0?180:0)+13*wave(i+q*6);
                sprite(c,i%3==0,x,y,w*(.10f+.07f*q),h*(.12f+.16f*q),angle,(int)(opacity*200*life(q)));
            }
        }
        c.restore();
    }
}
