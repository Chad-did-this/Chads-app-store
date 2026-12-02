package com.chad.bluetoothmouse.mouse;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import com.chad.bluetoothmouse.bluetooth.BluetoothMouse;

public final class Trackpad extends View {
    private final BluetoothMouse mouse;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int slop;
    private float lastX, lastY, downX, downY, carryX, carryY, scrollCarry;
    private float sensitivity = 1.5f;
    private boolean moved, multi, dragging;
    private long started;

    public Trackpad(Context context, BluetoothMouse mouse) {
        super(context);
        this.mouse = mouse;
        slop = ViewConfiguration.get(context).getScaledTouchSlop();
        setContentDescription("Mouse touchpad. Slide to move, tap to click, two fingers to scroll.");
        setBackgroundColor(Color.rgb(29,40,55));
        setClickable(true);
    }

    public void sensitivity(float value) { sensitivity = value; }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        paint.setColor(Color.rgb(66,85,108));
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2);
        canvas.drawRoundRect(9,9,getWidth()-9,getHeight()-9,25,25,paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.rgb(181,199,220));
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(19 * getResources().getDisplayMetrics().scaledDensity);
        canvas.drawText("TOUCHPAD", getWidth()/2f, getHeight()/2f, paint);
        paint.setTextSize(12 * getResources().getDisplayMetrics().scaledDensity);
        canvas.drawText("Slide • Tap • Two-finger scroll", getWidth()/2f, getHeight()/2f+34, paint);
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (!mouse.connected()) return true;
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                lastX = downX = e.getX(); lastY = downY = e.getY();
                moved = multi = dragging = false;
                carryX = carryY = scrollCarry = 0;
                started = e.getEventTime();
                return true;
            case MotionEvent.ACTION_POINTER_DOWN:
                multi = true;
                moved = true;
                if (dragging) { mouse.setButton(1,false); dragging = false; }
                if (e.getPointerCount() >= 2) lastY = (e.getY(0)+e.getY(1))/2f;
                return true;
            case MotionEvent.ACTION_MOVE:
                if (e.getPointerCount() >= 2) {
                    float y = (e.getY(0)+e.getY(1))/2f;
                    scrollCarry += (lastY-y)/(30*getResources().getDisplayMetrics().density);
                    int ticks = (int)scrollCarry;
                    if (ticks != 0) { mouse.scroll(ticks); scrollCarry -= ticks; }
                    lastY = y;
                    return true;
                }
                if (multi) return true;
                float x=e.getX(), y=e.getY();
                if (!moved && Math.hypot(x-downX,y-downY) > slop) {
                    moved = true;
                    if (e.getEventTime()-started > 400) {
                        dragging = true;
                        mouse.setButton(1,true);
                    }
                }
                if (moved) {
                    float density=getResources().getDisplayMetrics().density;
                    carryX += (x-lastX)*sensitivity/density;
                    carryY += (y-lastY)*sensitivity/density;
                    int dx=(int)carryX, dy=(int)carryY;
                    carryX-=dx; carryY-=dy;
                    if (dx != 0 || dy != 0) mouse.move(dx,dy);
                }
                lastX=x; lastY=y;
                return true;
            case MotionEvent.ACTION_POINTER_UP:
                multi = true;
                return true;
            case MotionEvent.ACTION_UP:
                if (dragging) mouse.setButton(1,false);
                else if (!moved && !multi && e.getEventTime()-started < 400) {
                    mouse.setButton(1,true); mouse.setButton(1,false); performClick();
                }
                dragging=false;
                return true;
            case MotionEvent.ACTION_CANCEL:
                if (dragging) mouse.setButton(1,false);
                dragging=false;
                return true;
        }
        return true;
    }

    @Override public boolean performClick() { super.performClick(); return true; }
}
