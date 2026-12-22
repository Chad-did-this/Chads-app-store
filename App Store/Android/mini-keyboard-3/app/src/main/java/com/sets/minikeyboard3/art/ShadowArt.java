package com.sets.minikeyboard3.art;
import android.graphics.*;
public final class ShadowArt {
    private final Paint p=new Paint(3);
    public int violet=0xffbd31ff;
    public void path(Canvas c,Path q,int fill,int edge,float width){
        p.reset();p.setAntiAlias(true);p.setColor(fill);c.drawPath(q,p);
        if(width>0){p.setStyle(Paint.Style.STROKE);p.setColor(edge);p.setStrokeWidth(width);p.setStrokeJoin(Paint.Join.ROUND);c.drawPath(q,p);p.setStyle(Paint.Style.FILL);}
    }
    public void sword(Canvas c,float x,float y,float w,float h,float t,boolean anim){
        c.save();c.translate(x,y);c.scale(w/64,h/140);
        if(anim){
            for(int i=0;i<8;i++){float f=(t*0.6f+i*.17f)%1, yy=134-f*97, xx=31+(float)Math.sin(f*8+i)*10;
                Path flame=new Path();flame.moveTo(xx,yy+12);flame.cubicTo(xx-15,yy-2,xx+18,yy-8,xx+9,yy-24);flame.cubicTo(xx+28,yy-6,xx-3,yy+5,xx,yy+12);
                path(c,flame,0x80150028,0xa69c25ed,1.2f);}
        }
        Path blade=new Path();blade.moveTo(29,36);blade.lineTo(39,38);blade.cubicTo(43,80,37,116,19,138);blade.cubicTo(29,110,28,76,29,36);blade.close();
        path(c,blade,0xff20122c,violet,1.7f);
        p.setColor(0xfff0c0ff);p.setStrokeWidth(1.5f);Path edge=new Path();edge.moveTo(39,38);edge.cubicTo(43,80,37,116,19,138);p.setStyle(Paint.Style.STROKE);c.drawPath(edge,p);p.setStyle(Paint.Style.FILL);
        Path grip=new Path();grip.addRoundRect(new RectF(29,8,36,33),2,2,Path.Direction.CW);path(c,grip,0xff17101d,0xff8d78a5,1);
        for(int i=0;i<5;i++){p.setColor(0xff63506d);c.drawLine(29,11+i*4,36,14+i*4,p);}
        Path guard=new Path();guard.moveTo(12,38);guard.quadTo(32,19,52,38);guard.lineTo(48,41);guard.quadTo(38,32,35,43);guard.lineTo(26,39);guard.quadTo(22,32,16,41);guard.close();path(c,guard,0xff38283e,0xffbe93df,1);
        Path pommel=new Path();pommel.moveTo(32,1);pommel.lineTo(39,7);pommel.lineTo(34,13);pommel.lineTo(25,8);pommel.close();path(c,pommel,0xff442454,violet,1.2f);
        c.restore();
    }
    public void rift(Canvas c,RectF r,float t){
        p.reset();p.setAntiAlias(true);
        p.setShader(new LinearGradient(r.left,r.top,r.right,r.bottom,0xf5220c34,0xf50e0618,Shader.TileMode.CLAMP));c.drawRoundRect(r,13,13,p);p.setShader(null);
        for(int side=0;side<2;side++){
            float y=side==0?r.top:r.bottom, sign=side==0?-1:1;
            for(int i=0;i<15;i++){float x=r.left+(r.width())*i/15, a=(float)Math.sin(i*5.6+t*5), n=5+4*a;
                Path f=new Path();f.moveTo(x,y);f.cubicTo(x+8,y+sign*3,x-9,y+sign*n*2,x+15,y+sign*n*1.8f);f.cubicTo(x+3,y+sign*n,x+20,y+sign*2,x+22,y);f.close();path(c,f,0xb42a073f,0x885c0b92,.9f);}
            Path zig=new Path();zig.moveTo(r.left,y);
            for(int i=1;i<=32;i++){float x=r.left+r.width()*i/32;zig.lineTo(x,y+(float)Math.sin(12.4*i+t*3)*2.4f);}
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(5);p.setColor(0x773c0069);c.drawPath(zig,p);p.setStrokeWidth(2);p.setColor(violet);c.drawPath(zig,p);p.setStrokeWidth(.7f);p.setColor(0xfff7cdff);c.drawPath(zig,p);p.setStyle(Paint.Style.FILL);
        }
        p.setStyle(Paint.Style.STROKE);p.setColor(violet);p.setStrokeWidth(1);c.drawRoundRect(r,13,13,p);p.setStyle(Paint.Style.FILL);
    }
    public void hand(Canvas c,float x,float y,float w,float h,float closure,boolean mirror,float t){
        c.save();c.translate(x,y);c.scale(w/110,h/100);if(mirror){c.translate(110,0);c.scale(-1,1);}
        for(int i=0;i<5;i++){Path f=new Path();float yy=7+i*20;f.moveTo(54,yy+15);f.quadTo(82,yy-12,108,yy-9);f.quadTo(88,yy+4,96,yy+12);f.lineTo(64,yy+23);f.close();path(c,f,0xff1a082b,0xff430766,0.8f);}
        Path palm=new Path();palm.moveTo(27,26);palm.quadTo(46,22,61,14);palm.quadTo(87,28,87,48);palm.quadTo(91,74,59,89);palm.quadTo(40,81,24,72);palm.close();
        p.setShader(new RadialGradient(52,52,45,new int[]{0xff8b19bc,0xff35084b,0xff190c28},null,Shader.TileMode.CLAMP));c.drawPath(palm,p);p.setShader(null);
        // Broad, continuous shadow talons; tips converge toward the face of the rift.
        for(int i=0;i<4;i++){
            float yy=18+i*21, tipY=yy+(i<2?19:-13)*closure;
            float tipX=7+18*closure;
            Path finger=new Path();finger.moveTo(65,yy+6);finger.quadTo(49,yy-17,24,yy-9);finger.quadTo(32,yy-4,tipX,tipY);finger.quadTo(35,yy+10,53,yy+16);finger.close();path(c,finger,0xff180e25,violet,2.2f);
        }
        Path thumb=new Path();thumb.moveTo(47,29);thumb.quadTo(18,7,14,35);thumb.quadTo(8,49,17+closure*12,69);thumb.quadTo(23,50,40,47);thumb.close();path(c,thumb,0xff100b18,violet,2.1f);
        c.restore();
    }
}
