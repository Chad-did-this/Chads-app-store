package com.sets.minikeyboard3.art;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;

public final class RiftPanelDrawable extends Drawable {
    private final Bitmap top,bottom;
    private final Paint p=new Paint(3);
    private final boolean motion;
    private final float density;
    public RiftPanelDrawable(Context c,boolean motion){
        top=ShadowArt.load(c,"rift_top");bottom=ShadowArt.load(c,"rift_bottom");this.motion=motion;
        density=c.getResources().getDisplayMetrics().density;
    }
    @Override public void draw(Canvas c){
        Rect bounds=getBounds();
        float w=bounds.width(),h=bounds.height(),e=20*density;
        c.save();c.translate(bounds.left,bounds.top);
        p.setColor(0xf5220b35);c.drawRoundRect(new RectF(e*.40f,e*.40f,w-e*.40f,h-e*.40f),13*density,13*density,p);
        float t=SystemClock.uptimeMillis()/1000f;
        float flicker=motion?(float)Math.sin(t*4)*density:0;
        p.setAlpha(255);
        c.drawBitmap(top,null,new RectF(0,flicker,w,e*1.25f+flicker),p);
        c.drawBitmap(bottom,null,new RectF(0,h-e*1.25f-flicker,w,h-flicker),p);
        c.save();c.translate(0,h);c.rotate(-90);c.drawBitmap(top,null,new RectF(0,0,h,e),p);c.restore();
        c.save();c.translate(w,0);c.rotate(90);c.drawBitmap(top,null,new RectF(0,0,h,e),p);c.restore();
        c.restore();
        if(motion)scheduleSelf(this::invalidateSelf,SystemClock.uptimeMillis()+48);
    }
    @Override public void setAlpha(int alpha){p.setAlpha(alpha);}
    @Override public void setColorFilter(ColorFilter f){p.setColorFilter(f);}
    @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
}
