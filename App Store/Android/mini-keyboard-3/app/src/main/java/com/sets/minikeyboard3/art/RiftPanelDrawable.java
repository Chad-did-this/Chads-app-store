package com.sets.minikeyboard3.art;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;

/** Amethyst frame: cut facets, crisp edges and a dark inset, not a moving energy loop. */
public final class RiftPanelDrawable extends Drawable {
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path=new Path();
    private final float density;
    private int alpha=255;
    private ColorFilter filter;

    public RiftPanelDrawable(Context c,boolean motion){
        density=c.getResources().getDisplayMetrics().density;
    }

    private int tint(int color){
        return (color&0xffffff)|(((color>>>24)*alpha/255)<<24);
    }
    private void polygon(float... xy){
        path.reset();path.moveTo(xy[0],xy[1]);
        for(int i=2;i<xy.length;i+=2)path.lineTo(xy[i],xy[i+1]);
        path.close();
    }
    private void fill(Canvas c,int color,float... xy){
        polygon(xy);p.setShader(null);p.setStyle(Paint.Style.FILL);
        p.setColor(tint(color));c.drawPath(path,p);
    }
    private void line(Canvas c,int color,float width,float... xy){
        path.reset();path.moveTo(xy[0],xy[1]);
        for(int i=2;i<xy.length;i+=2)path.lineTo(xy[i],xy[i+1]);
        p.setShader(null);p.setStyle(Paint.Style.STROKE);p.setStrokeJoin(Paint.Join.ROUND);
        p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeWidth(width);p.setColor(tint(color));c.drawPath(path,p);
    }
    private void outline(Canvas c,int color,float width,float... xy){
        polygon(xy);p.setShader(null);p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(width);p.setStrokeJoin(Paint.Join.ROUND);p.setColor(tint(color));c.drawPath(path,p);
    }
    private void gradient(Canvas c,float x1,float y1,float x2,float y2,int a,int b,float... xy){
        polygon(xy);p.setStyle(Paint.Style.FILL);p.setColor(0xffffffff);
        p.setShader(new LinearGradient(x1,y1,x2,y2,tint(a),tint(b),Shader.TileMode.CLAMP));
        c.drawPath(path,p);p.setShader(null);
    }
    private void shard(Canvas c,float w,float h){
        float x=w*.5f, shoulder=h*.37f, mid=h*.62f;
        gradient(c,-x,0,x,h,0xfff9b8ff,0xff7407ca,0,0,-x,shoulder,-x*.67f,mid,0,h,x*.67f,mid,x,shoulder);
        fill(c,0xffb22bf7,0,0,-x,shoulder,0,mid);
        fill(c,0xff5805a6,0,0,0,mid,x,shoulder);
        gradient(c,-x,shoulder,0,h,0xffe2a1ff,0xff8a19d9,-x,shoulder,-x*.67f,mid,0,h,0,mid);
        gradient(c,x,shoulder,0,h,0xffd14cff,0xff3f006e,x,shoulder,0,mid,0,h,x*.67f,mid);
        outline(c,0xffdf9aff,.7f,0,0,-x,shoulder,-x*.67f,mid,0,h,x*.67f,mid,x,shoulder);
        line(c,0xfffce4ff,.9f,0,0,0,mid,0,h);
        line(c,0xfff5bfff,.65f,-x,shoulder,0,mid,x,shoulder);
    }
    private void crest(Canvas c,float x,float y,boolean bottom,float scale){
        c.save();c.translate(x,y);c.scale(scale,bottom?-scale:scale);
        // Slanted side crystals nest into the central amethyst point.
        for(int side:new int[]{-1,1}){
            c.save();c.scale(side,1);c.translate(15,-4);c.rotate(47);shard(c,14,27);c.restore();
            fill(c,0xff8e15d5,side*4,15,side*28,8,side*42,6,side*23,16);
            line(c,0xffefbbff,.6f,side*4,15,side*28,8,side*42,6);
        }
        c.save();c.translate(0,-18);shard(c,26,41);c.restore();
        c.restore();
    }
    private void corner(Canvas c,float x,float y,float sx,float sy,float scale){
        c.save();c.translate(x,y);c.scale(sx*scale,sy*scale);
        gradient(c,2,2,24,24,0xfff0bcff,0xff760bb6,0,18,18,0,42,6,27,13,14,26,6,42);
        fill(c,0xffb943f3,0,18,18,0,15,16);
        fill(c,0xfff0a8ff,18,0,42,6,15,16);
        fill(c,0xff7710b7,15,16,42,6,27,13,14,26);
        fill(c,0xff540b8d,0,18,15,16,14,26,6,42);
        fill(c,0xffd182ff,15,16,14,26,6,42);
        outline(c,0xffe8abff,.9f,0,18,18,0,42,6,27,13,14,26,6,42);
        line(c,0xfffbddff,.8f,0,18,15,16,18,0);
        line(c,0xffd9a1ff,.6f,15,16,42,6);
        c.restore();
    }
    @Override public void draw(Canvas c){
        Rect b=getBounds();float w=b.width()/density,h=b.height()/density;
        if(w<40||h<35)return;
        c.save();c.translate(b.left,b.top);c.scale(density,density);
        p.setColorFilter(filter);
        float l=9,r=w-9,t=18,bt=h-18;
        float bevel=Math.min(15,Math.min((r-l)*.18f,(bt-t)*.28f));
        if(bevel<=0){c.restore();return;}
        float[] edge={l+bevel,t,r-bevel,t,r,t+bevel,r,bt-bevel,r-bevel,bt,l+bevel,bt,l,bt-bevel,l,t+bevel};
        gradient(c,0,t,w,bt,0xf511031c,0xf52b103e,edge);
        outline(c,0x224f0b95,14,edge);
        outline(c,0x448000d4,9,edge);
        outline(c,0xff500c7c,6,edge);
        outline(c,0xff9914ec,3.8f,edge);
        outline(c,0xffd786ff,1.8f,edge);
        outline(c,0xfff5c7ff,.55f,edge);
        // The narrow rails have dark internal faces and a bright cut edge.
        line(c,0xffeec4ff,.7f,l+bevel,t-1,r-bevel,t-1);
        line(c,0xffb93aff,1.15f,l+2,t+bevel,l+2,bt-bevel);
        line(c,0xffb93aff,1.15f,r-2,t+bevel,r-2,bt-bevel);
        line(c,0xffeec4ff,.7f,l+bevel,bt+1,r-bevel,bt+1);
        float scale=Math.min(1,(bt-t)/85);
        corner(c,l-3,t-3,1,1,scale);corner(c,r+3,t-3,-1,1,scale);
        corner(c,l-3,bt+3,1,-1,scale);corner(c,r+3,bt+3,-1,-1,scale);
        if(bt-t>75){
            float[] ys=bt-t>180?new float[]{t+(bt-t)*.32f,t+(bt-t)*.68f}:new float[]{(bt+t)*.5f};
            for(float y:ys){
                for(float x:new float[]{l,r}){
                    c.save();c.translate(x,y-18);shard(c,13,36);c.restore();
                }
            }
        }
        float crestScale=Math.min(1,Math.min(w/150f,(h-12)/96f));
        crest(c,w*.5f,t,false,crestScale);crest(c,w*.5f,bt,true,crestScale);
        p.setColorFilter(null);c.restore();
    }
    @Override public void setAlpha(int a){alpha=a;invalidateSelf();}
    @Override public void setColorFilter(ColorFilter f){filter=f;invalidateSelf();}
    @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
}
