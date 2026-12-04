package com.chad.gamepad.screen;

import android.content.Context;
import android.graphics.*;
import android.view.*;
import android.util.SparseArray;
import java.util.*;
import com.chad.gamepad.controls.Bindings;
import com.chad.gamepad.layout.HudLayout;
import com.chad.gamepad.layout.HudLayout.Bubble;
import com.chad.gamepad.connection.BluetoothGamePad;

public final class GameHud extends View {
    public interface Editor {void bubble(Bubble bubble);void stick();void look();}
    private static final int STICK=1, LOOK=2, BUTTON=3, NONE=0;
    private final HudLayout layout;
    private final BluetoothGamePad pad;
    private final Editor editor;
    private final boolean editing;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final SparseArray<Touch> touches=new SparseArray<>();
    private final Set<Bubble> toggled=Collections.newSetFromMap(new IdentityHashMap<>());
    private final float density;
    private float carryX,carryY;

    private static final class Touch {
        int role;
        Bubble bubble;
        float x,y,startX,startY,offsetX,offsetY;
        Touch(int role,float x,float y) {this.role=role;this.x=startX=x;this.y=startY=y;}
    }

    public GameHud(Context context,HudLayout layout,BluetoothGamePad pad,boolean editing,Editor editor) {
        super(context);
        this.layout=layout;this.pad=pad;this.editing=editing;this.editor=editor;
        density=getResources().getDisplayMetrics().density;
        setBackgroundColor(0xff101318);
    }

    private float scale() {return Math.min(getWidth(),getHeight());}
    private float px(float x) {return x*getWidth();}
    private float py(float y) {return y*getHeight();}
    private float radius(float r) {return r*scale();}
    private boolean inside(float x,float y,float cx,float cy,float r) {
        return Math.hypot(x-px(cx),y-py(cy))<=radius(r);
    }

    private Touch role(int role) {
        for(int i=0;i<touches.size();i++) if(touches.valueAt(i).role==role) return touches.valueAt(i);
        return null;
    }

    private boolean active(Bubble b) {
        if(b.toggle) return toggled.contains(b);
        for(int i=0;i<touches.size();i++) if(touches.valueAt(i).bubble==b) return true;
        return false;
    }

    private void circle(Canvas c,float x,float y,float r,String label,boolean pressed) {
        paint.setStyle(Paint.Style.FILL);paint.setColor(pressed?0x557ee5a7:0x194e5968);
        c.drawCircle(x,y,r,paint);
        paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(1.5f*density);
        paint.setColor(pressed?0xffa0edbd:0x99aab6c4);c.drawCircle(x,y,r,paint);
        paint.setStyle(Paint.Style.FILL);paint.setColor(0xffe5e9ee);
        paint.setTextAlign(Paint.Align.CENTER);paint.setTextSize(Math.min(15*density,r*.45f));
        if(!label.isEmpty()) c.drawText(label,x,y-(paint.ascent()+paint.descent())/2,paint);
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float sx=px(layout.stickX),sy=py(layout.stickY),sr=radius(layout.stickRadius);
        circle(canvas,sx,sy,sr,"",role(STICK)!=null);
        Touch stick=role(STICK);
        float dx=stick==null?0:stick.x-stick.startX,dy=stick==null?0:stick.y-stick.startY;
        float distance=(float)Math.hypot(dx,dy),max=sr*.62f;
        if(distance>max&&distance>0) {dx*=max/distance;dy*=max/distance;}
        circle(canvas,sx+dx,sy+dy,sr*.34f,"",stick!=null);
        circle(canvas,px(layout.lookX),py(layout.lookY),radius(layout.lookRadius),"LOOK",role(LOOK)!=null);
        for(Bubble b:layout.bubbles) circle(canvas,px(b.x),py(b.y),radius(b.radius),b.label,active(b));
    }

    private Touch begin(float x,float y) {
        for(int i=layout.bubbles.size()-1;i>=0;i--) {
            Bubble b=layout.bubbles.get(i);
            if(inside(x,y,b.x,b.y,b.radius)) {
                Touch t=new Touch(BUTTON,x,y);t.bubble=b;t.offsetX=x-px(b.x);t.offsetY=y-py(b.y);
                if(!editing) {
                    if(b.key==Bindings.UP_SCROLL||b.key==Bindings.DOWN_SCROLL) pad.move(0,0,b.key==Bindings.UP_SCROLL?1:-1);
                    else if(b.toggle) {if(!toggled.remove(b)) toggled.add(b);}
                }
                return t;
            }
        }
        int role=NONE;
        if(inside(x,y,layout.stickX,layout.stickY,layout.stickRadius)&&(editing||role(STICK)==null)) role=STICK;
        else if((inside(x,y,layout.lookX,layout.lookY,layout.lookRadius)||(!editing&&x>getWidth()/2f))&&(editing||role(LOOK)==null)) role=LOOK;
        Touch t=new Touch(role,x,y);
        if(role==STICK) {t.offsetX=x-px(layout.stickX);t.offsetY=y-py(layout.stickY);}
        if(role==LOOK) {t.offsetX=x-px(layout.lookX);t.offsetY=y-py(layout.lookY);}
        return t;
    }

    private void move(Touch t,float x,float y) {
        if(editing) {
            if(t.role==BUTTON) {t.bubble.x=position(x-t.offsetX,getWidth(),radius(t.bubble.radius));t.bubble.y=position(y-t.offsetY,getHeight(),radius(t.bubble.radius));}
            else if(t.role==STICK) {layout.stickX=position(x-t.offsetX,getWidth(),radius(layout.stickRadius));layout.stickY=position(y-t.offsetY,getHeight(),radius(layout.stickRadius));}
            else if(t.role==LOOK) {layout.lookX=position(x-t.offsetX,getWidth(),radius(layout.lookRadius));layout.lookY=position(y-t.offsetY,getHeight(),radius(layout.lookRadius));}
        } else if(t.role==LOOK) {
            carryX+=(x-t.x)*layout.sensitivity/density;
            carryY+=(y-t.y)*layout.sensitivity/density;
            int dx=(int)carryX,dy=(int)carryY;
            carryX-=dx;carryY-=dy;
            if(dx!=0||dy!=0) pad.move(dx,dy,0);
        }
        t.x=x;t.y=y;
    }

    private float position(float pixels,int extent,float r) {
        if(extent<=0) return .5f;
        float inset=Math.min(.49f,r/extent);
        return Math.max(inset,Math.min(1-inset,pixels/extent));
    }

    private void sendState() {
        if(editing) return;
        Set<Integer> keys=new HashSet<>();
        int buttons=0;
        Touch stick=role(STICK);
        if(stick!=null) {
            float r=Math.max(1,radius(layout.stickRadius));
            keys.addAll(Bindings.direction((stick.x-stick.startX)/r,(stick.y-stick.startY)/r,layout.deadZone,layout.movement));
        }
        Set<Bubble> held=Collections.newSetFromMap(new IdentityHashMap<>());
        held.addAll(toggled);
        for(int i=0;i<touches.size();i++) {
            Bubble b=touches.valueAt(i).bubble;
            if(b!=null&&!b.toggle) held.add(b);
        }
        for(Bubble b:held) {
            if(b.key==Bindings.LEFT) buttons|=1;
            else if(b.key==Bindings.RIGHT) buttons|=2;
            else if(b.key==Bindings.MIDDLE) buttons|=4;
            else if(b.key<1000) keys.add(b.key);
        }
        pad.state(keys,buttons);
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        int action=event.getActionMasked();
        if(action==MotionEvent.ACTION_CANCEL) {cancel();return true;}
        int index=event.getActionIndex(),id=event.getPointerId(index);
        if(action==MotionEvent.ACTION_DOWN||action==MotionEvent.ACTION_POINTER_DOWN) {
            if(action==MotionEvent.ACTION_DOWN) {touches.clear();requestUnbufferedDispatch(event);}
            touches.put(id,begin(event.getX(index),event.getY(index)));
        } else if(action==MotionEvent.ACTION_MOVE) {
            for(int i=0;i<event.getPointerCount();i++) {
                Touch t=touches.get(event.getPointerId(i));
                if(t!=null) move(t,event.getX(i),event.getY(i));
            }
        } else if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_POINTER_UP) {
            Touch t=touches.get(id);
            if(t!=null&&!editing&&t.role==LOOK) move(t,event.getX(index),event.getY(index));
            touches.remove(id);
            if(editing&&t!=null) {
                layout.save();
                if(Math.hypot(event.getX(index)-t.startX,event.getY(index)-t.startY)<8*density) {
                    if(t.role==BUTTON) editor.bubble(t.bubble);
                    else if(t.role==STICK) editor.stick();
                    else if(t.role==LOOK) editor.look();
                }
            }
        }
        sendState();invalidate();return true;
    }

    public void cancel() {
        touches.clear();toggled.clear();carryX=carryY=0;pad.release();invalidate();
    }
}
