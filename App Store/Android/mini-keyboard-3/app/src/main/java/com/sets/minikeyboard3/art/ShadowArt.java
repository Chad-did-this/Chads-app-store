package com.sets.minikeyboard3.art;

import android.content.Context;
import android.graphics.*;
import java.io.IOException;

/** The art is extracted from the approved, unlabelled storyboard stages.
 * All stages face the same direction. Left-side placement mirrors the art only,
 * never the actual UI labels. Mesh motion leaves the blade and grip intact. */
public final class ShadowArt {
    private final Bitmap sword, summon, reach, grip, idle;
    private final FlameField flames;
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final float[] mesh=new float[(25+1)*(16+1)*2];
    public ShadowArt(Context c) {
        flames=new FlameField(c); sword=load(c,"sword"); summon=load(c,"summon"); reach=load(c,"reach"); grip=load(c,"grip"); idle=load(c,"idle");
    }
    public static Bitmap load(Context c,String name){
        try(java.io.InputStream in=c.getAssets().open("art/"+name+".webp")){
            Bitmap b=BitmapFactory.decodeStream(in);
            if(b==null)throw new IOException("Unable to decode "+name);
            return b;
        }catch(IOException e){throw new IllegalStateException("Missing artwork: "+name,e);}
    }
    public void sword(Canvas c,float width,float height,float time,boolean motion){
        // Preserve the blade and hilt. Warp only the smoke on its outer edges.
        if(motion)flames.sword(c,width,height,time);
        raster(c,sword,width,height,time,motion,255,false,1);
        if(motion)flames.sword(c,width,height,time+.27f);
    }
    public void toolbar(Canvas c,float width,float height,float progress,boolean right,float time,boolean motion){
        c.save();
        if(!right){c.translate(width,0);c.scale(-1,1);}
        float energy=Math.max(0,Math.min(1,(progress-.4f)/.43f));
        if(motion&&progress>.4f){flames.handHalo(c,width,height,time,energy);flames.bar(c,width,height,time,energy);}
        if(progress<.20f){
            float v=progress/.20f;
            raster(c,idle,width,height,time,motion,255,true,1);
            raster(c,summon,width,height,time,motion,Math.round(v*255),true,.12f+.24f*v);
        }else if(progress<.62f){
            float v=(progress-.20f)/.42f;
            // The same open hand travels outward; the tether lengthens behind it.
            raster(c,reach,width,height,time,motion,255,true,.36f+.64f*ease(v));
        }else if(progress<.83f){
            float v=(progress-.62f)/.21f;
            // Blend the open hand into the exact approved curled grip.
            raster(c,reach,width,height,time,motion,Math.round((1-v)*255),true,1);
            raster(c,grip,width,height,time,motion,Math.round(v*255),true,1);
        }else {
            raster(c,grip,width,height,time,motion,255,true,1);
        }
        if(motion&&progress>.4f){flames.handSurface(c,width,height,time,energy);flames.bar(c,width,height,time+.23f,energy*.6f);}
        c.restore();
    }
    static float ease(float t){return t*t*(3-2*t);}
    private void raster(Canvas c,Bitmap bitmap,float width,float height,float time,boolean motion,int alpha,boolean bar,float extend){
        final int cols=25,rows=16;
        int k=0;
        for(int j=0;j<=rows;j++){
            float y=j/(float)rows;
            for(int i=0;i<=cols;i++){
                float x=i/(float)cols, mapped=x;
                if(bar){
                    // Keep the huge grip recognizable while leaving room for legible native controls.
                    if(x<.49f)mapped=x/.49f*.35f;
                    else if(x<.86f)mapped=.35f+(x-.49f)/.37f*.53f;
                    else mapped=.88f+(x-.86f)/.14f*.12f;
                    if(mapped<.88f)mapped=.88f-(.88f-mapped)*extend;
                }
                float dx=0,dy=0;
                if(motion){
                    // The solid blade stays stationary; animate only the outer smoke and rift fringes.
                    float smoke=bar?(x>.49f&&x<.86f?(float)Math.pow(Math.abs(y-.56f)*2,2):0):Math.min(1,Math.abs(x-.72f)*5);
                    if(!bar) smoke *= Math.min(1, Math.max(0,(y-.28f)*5));
                    dx=(float)Math.sin(time*4.2+y*16+x*10)*smoke*width*(bar?.008f:.035f);
                    dy=(float)Math.sin(time*3.7+x*25+y*10)*smoke*height*(bar?.028f:.018f);
                }
                mesh[k++]=mapped*width+dx;mesh[k++]=y*height+dy;
            }
        }
        p.setAlpha(alpha);c.drawBitmapMesh(bitmap,cols,rows,mesh,0,null,0,p);p.setAlpha(255);
    }
}
