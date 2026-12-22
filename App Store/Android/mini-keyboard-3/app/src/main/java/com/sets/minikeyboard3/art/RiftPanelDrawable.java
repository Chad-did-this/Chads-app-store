package com.sets.minikeyboard3.art;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.util.Base64;
import android.util.Base64InputStream;
import java.io.InputStream;
import java.io.IOException;

/** The frame uses the approved option A artwork, with a scalable eight-slice border. */
public final class RiftPanelDrawable extends Drawable {
    private static Bitmap cachedFrame;
    private final Bitmap frame;
    private final float density;
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final Path silhouette=new Path();
    private final Rect source=new Rect();
    private final Rect dest=new Rect();
    private int alpha=255;
    private ColorFilter filter;

    public RiftPanelDrawable(Context c){
        density=c.getResources().getDisplayMetrics().density;
        frame=loadFrame(c);
    }
    private static synchronized Bitmap loadFrame(Context c){
        if(cachedFrame==null){
            try(InputStream file=c.getAssets().open("art/obsidian-frame.webp.b64");
                Base64InputStream decoded=new Base64InputStream(file,Base64.DEFAULT)){
                cachedFrame=BitmapFactory.decodeStream(decoded);
                if(cachedFrame==null)throw new IOException("Invalid obsidian artwork");
            }catch(IOException e){throw new IllegalStateException("Missing obsidian frame",e);}
        }
        return cachedFrame;
    }
    @Override public void draw(Canvas c){
        Rect bounds=getBounds();
        int margin=Math.round(4*density);
        int l=bounds.left+margin,t=bounds.top+margin,r=bounds.right-margin,b=bounds.bottom-margin;
        int w=r-l,h=b-t;
        if(w<8||h<8)return;
        // Corners retain the proportions from the approved artwork; only the straight rails stretch.
        int d=Math.max(1,Math.min(Math.round(48*density),Math.min(w/3,h/3)));
        int cut=Math.round(d*49f/124f);
        silhouette.reset();silhouette.moveTo(l+cut,t);silhouette.lineTo(r-cut,t);
        silhouette.lineTo(r,t+cut);silhouette.lineTo(r,b-cut);
        silhouette.lineTo(r-cut,b);silhouette.lineTo(l+cut,b);
        silhouette.lineTo(l,b-cut);silhouette.lineTo(l,t+cut);silhouette.close();
        p.setStyle(Paint.Style.FILL);p.setColor(Color.WHITE);p.setAlpha(alpha);p.setColorFilter(filter);
        p.setShader(new LinearGradient(l,t,r,b,0xff100719,0xff1b0c24,Shader.TileMode.CLAMP));
        c.drawPath(silhouette,p);p.setShader(null);
        int slice=124;
        int[] xs={0,slice,frame.getWidth()-slice,frame.getWidth()};
        int[] ys={0,slice,frame.getHeight()-slice,frame.getHeight()};
        int[] xd={l,l+d,r-d,r};int[] yd={t,t+d,b-d,b};
        for(int y=0;y<3;y++)for(int x=0;x<3;x++){
            if(x==1&&y==1)continue;
            source.set(xs[x],ys[y],xs[x+1],ys[y+1]);
            dest.set(xd[x],yd[y],xd[x+1],yd[y+1]);
            c.drawBitmap(frame,source,dest,p);
        }
        p.setColorFilter(null);
    }
    @Override public void setAlpha(int a){alpha=a;invalidateSelf();}
    @Override public void setColorFilter(ColorFilter f){filter=f;invalidateSelf();}
    @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
}
