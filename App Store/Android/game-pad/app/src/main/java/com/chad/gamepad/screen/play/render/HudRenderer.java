package com.chad.gamepad.screen.play.render;

import android.graphics.*;

public final class HudRenderer {
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float density;
    public HudRenderer(float density) {this.density=density;}
    public void circle(Canvas c,float x,float y,float r,String label,boolean pressed) {
        paint.setStyle(Paint.Style.FILL);paint.setColor(pressed?0x557ee5a7:0x194e5968);
        c.drawCircle(x,y,r,paint);
        paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(1.5f*density);
        paint.setColor(pressed?0xffa0edbd:0x99aab6c4);c.drawCircle(x,y,r,paint);
        paint.setStyle(Paint.Style.FILL);paint.setColor(0xffe5e9ee);
        paint.setTextAlign(Paint.Align.CENTER);paint.setTextSize(Math.min(15*density,r*.45f));
        if(!label.isEmpty()) c.drawText(label,x,y-(paint.ascent()+paint.descent())/2,paint);
    }

}
