package com.sets.minikeyboard3.art;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;

/** Continuous, animated shadow-fire perimeter. No rectangular strips or crossed corners. */
public final class RiftPanelDrawable extends Drawable {
    private final FlameField flames;
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final Path perimeter=new Path(),energy=new Path();
    private final PathMeasure measure=new PathMeasure();
    private final RectF body=new RectF();
    private final float[] pos=new float[2],tan=new float[2];
    private final boolean motion;
    private final float density;
    private final Runnable tick=this::invalidateSelf;
    private float length;
    private int alpha=255;

    public RiftPanelDrawable(Context c,boolean motion){
        flames=new FlameField(c);this.motion=motion;
        density=c.getResources().getDisplayMetrics().density;
    }
    @Override protected void onBoundsChange(Rect b){
        super.onBoundsChange(b);
        float inset=12*density;
        body.set(inset,inset,b.width()-inset,b.height()-inset);
        perimeter.reset();
        if(body.width()>0&&body.height()>0){
            perimeter.addRoundRect(body,19*density,19*density,Path.Direction.CW);
            measure.setPath(perimeter,true);length=measure.getLength();
        }else length=0;
    }
    private int color(int argb){
        return (argb&0x00ffffff)|(((argb>>>24)*alpha/255)<<24);
    }
    private void stroke(Canvas c,Path path,int shade,float dp){
        p.setStyle(Paint.Style.STROKE);p.setStrokeJoin(Paint.Join.ROUND);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeWidth(dp*density);p.setColor(color(shade));c.drawPath(path,p);
    }
    @Override public void draw(Canvas c){
        if(length<=0)return;
        Rect bounds=getBounds();
        float t=motion?(SystemClock.uptimeMillis()%300000L)/1000f:0;
        c.save();c.translate(bounds.left,bounds.top);

        // Deep plum interior, with a soft irregular aura rather than a rigid border.
        p.setStyle(Paint.Style.FILL);p.setColor(color(0xf8220b35));c.drawRoundRect(body,19*density,19*density,p);
        energy.reset();
        int count=Math.max(80,(int)(length/(4*density)));
        for(int k=0;k<count;k++){
            float s=k/(float)count;
            measure.getPosTan(s*length,pos,tan);
            float q=s*(float)(Math.PI*2);
            float ripple=density*(1.7f*FlameField.wave(q*17-t*3.5f)+1.25f*FlameField.wave(q*41+t*5.2f)+.75f*FlameField.wave(q*67-t*2.4f));
            float x=pos[0]+tan[1]*ripple,y=pos[1]-tan[0]*ripple;
            if(k==0)energy.moveTo(x,y);else energy.lineTo(x,y);
        }
        energy.close();
        stroke(c,energy,0x383b075b,14);
        stroke(c,energy,0x775b087c,8);
        stroke(c,energy,0xa8a21be4,4.2f);

        // Individually moving, alpha-tapered pieces of smoke follow the rounded path.
        // The corners are part of that same path, so the flames turn with the contour.
        int tongues=Math.max(16,(int)(length/(33*density)));
        for(int layer=0;layer<2;layer++){
            for(int i=0;i<tongues;i++){
                float q=FlameField.fract(i/(float)tongues+(layer==0?t*.045f:-t*.032f));
                measure.getPosTan(q*length,pos,tan);
                float pulse=.5f+.5f*FlameField.wave(t*3+i*3.7f+layer*2);
                float out=(2.3f+layer*2+3*pulse)*density;
                float x=pos[0]+tan[1]*out,y=pos[1]-tan[0]*out;
                float angle=(float)Math.toDegrees(Math.atan2(tan[1],tan[0]))+11*FlameField.wave(t*2+i);
                float w=(45+20*pulse)*density,h=(13+9*pulse)*density;
                flames.sprite(c,layer==1&&i%3==0,x,y,w,h,angle,(int)((142+100*pulse)*alpha/255));
            }
        }
        // The bright, narrow filament is continuously deformed, not a wooden beam.
        stroke(c,energy,0xccbb38ff,2.1f);
        stroke(c,energy,0xeaf5b9ff,.75f);
        c.restore();
        if(motion&&isVisible()){
            unscheduleSelf(tick);scheduleSelf(tick,SystemClock.uptimeMillis()+33);
        }
    }
    @Override public boolean setVisible(boolean visible,boolean restart){
        if(!visible)unscheduleSelf(tick);
        return super.setVisible(visible,restart);
    }
    @Override public void setAlpha(int a){alpha=a;invalidateSelf();}
    @Override public void setColorFilter(ColorFilter f){p.setColorFilter(f);invalidateSelf();}
    @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
}
