package com.chad.gyromouse.gestures;

import android.content.Context;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import com.chad.gyromouse.connection.BluetoothMouse;
import com.chad.gyromouse.movement.CursorMovement;

public final class GestureController {
    final View view;
    final BluetoothMouse mouse;
    private final CursorMovement cursor;
    final float density, movementThreshold, multiThreshold, doubleTapDistance;
    private final long doubleTapTimeout;
    private static final long TAP_TIMEOUT = 300;
    private static final long HOLD_TIMEOUT = 350;

    float lastX, lastY, downX, downY, scrollCarry;
    float lastTapX, lastTapY, multiX, multiY, previousMultiY, swipeX, swipeY;
    final int[] multiIds = new int[4];
    final float[] multiStartX = new float[4], multiStartY = new float[4];
    float previousMultiX, spanStart, previousSpan, horizontalCarry, zoomCarry;
    int twoFingerMode;
    boolean touching, moved, dragging, multi, multiMoved, multiReleased;
    int maxFingers, trackedFingers;
    long started, lastTap = -1;

    final Runnable hold = this::holdStill;

    private void holdStill() {
        if (touching && !multi && !moved && !dragging && mouse.connected()) beginDrag();
    }


    public GestureController(Context context, View view, BluetoothMouse mouse) {
        this.view = view;
        this.mouse = mouse;
        density = context.getResources().getDisplayMetrics().density;
        movementThreshold = Math.max(1f, 2f * density);
        multiThreshold = Math.max(movementThreshold, ViewConfiguration.get(context).getScaledTouchSlop());
        doubleTapDistance = Math.min(24f*density,ViewConfiguration.get(context).getScaledDoubleTapSlop());
        doubleTapTimeout = ViewConfiguration.getDoubleTapTimeout();
        cursor = new CursorMovement(mouse, density);
    }


    public void sensitivity(float value) {
        cursor.sensitivity(value);
    }


    public boolean onTouchEvent(MotionEvent event) {
        if (!mouse.connected()) {
            cancelGesture();
            return true;
        }
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                view.requestUnbufferedDispatch(event);
                startTouch(event);
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
                if (touching) MultiFingerGesture.add(this, event);
                break;
            case MotionEvent.ACTION_MOVE:
                if (touching) {
                    if (multi) MultiFingerGesture.move(this, event);
                    else {
                        // One net displacement per delivered event. Historical positions
                        // describe already elapsed time; do not replay them as new reports.
                        sample(event.getX(),event.getY(),event.getEventTime(),event.getHistorySize()+1);
                    }
                }
                break;
            case MotionEvent.ACTION_POINTER_UP:
                if (touching && multi) {
                    MultiFingerGesture.move(this, event);
                    if (maxFingers == 2 && multiMoved && event.getPointerCount()==2) {
                        int remaining=event.getActionIndex()==0?1:0;
                        multi=false;
                        multiReleased=false;
                        moved=true;
                        lastX=event.getX(remaining);
                        lastY=event.getY(remaining);
                        cursor.reset();
                    } else multiReleased = true;
                }
                break;
            case MotionEvent.ACTION_UP:
                if (touching) finishTouch(event);
                break;
            case MotionEvent.ACTION_CANCEL:
                cancelGesture();
                break;
        }
        return true;
    }

    private void startTouch(MotionEvent event) {
        view.removeCallbacks(hold);
        if (dragging) mouse.setGestureButton(1,false);
        touching = true;
        moved = dragging = multi = multiMoved = multiReleased = false;
        maxFingers = 1;
        trackedFingers = 0;
        scrollCarry = swipeX = swipeY = 0;
        cursor.reset();
        downX = lastX = event.getX();
        downY = lastY = event.getY();
        started = event.getEventTime();
        boolean secondTap = lastTap >= 0 && started - lastTap <= doubleTapTimeout
                && Math.hypot(downX-lastTapX, downY-lastTapY) <= doubleTapDistance;
        lastTap = -1;
        if (secondTap) beginDrag();
        else view.postDelayed(hold, HOLD_TIMEOUT);
    }

    private void beginDrag() {
        dragging = true;
        mouse.setGestureButton(1, true);
    }

    private void sample(float x,float y,long timeMs,int samples) {
        long started=System.nanoTime();
        moveOne(x,y);
        mouse.noteTouchDispatch(timeMs*1_000_000L,System.nanoTime()-started,samples,Math.max(0,android.os.SystemClock.uptimeMillis()-timeMs));
    }



    private void moveOne(float x, float y) {
        if (!moved && !dragging) {
            if (Math.hypot(x-downX,y-downY) < movementThreshold) return;
            moved = true;
            view.removeCallbacks(hold);
        }
        cursor.move(x - lastX, y - lastY);
        lastX = x;
        lastY = y;
    }




    private void finishTouch(MotionEvent event) {
        view.removeCallbacks(hold);
        long duration = event.getEventTime()-started;
        if (multi) {
            if (!multiMoved && duration <= TAP_TIMEOUT && (maxFingers == 2 || maxFingers == 3)) {
                click(maxFingers == 2 ? 2 : 4);
            } else if ((maxFingers == 3 || maxFingers == 4) && multiMoved) {
                int direction=GestureMath.direction(swipeX,swipeY,45*density);
                if (maxFingers==3) {
                    if(direction==1 || direction==2) mouse.shortcut(4 | (direction==1 ? 2 : 0),43);
                    else if(direction==3) mouse.shortcut(8,43);
                    else if(direction==4) mouse.shortcut(8,7);
                } else {
                    if(direction==1) mouse.shortcut(9,80);
                    else if(direction==2) mouse.shortcut(9,79);
                    else if(direction==3) mouse.shortcut(8,43);
                    else if(direction==4) mouse.shortcut(8,7);
                }
            }
        } else {
            sample(event.getX(),event.getY(),event.getEventTime(),1);
            if (dragging) {
                mouse.setGestureButton(1,false);
            } else if (!moved && duration <= TAP_TIMEOUT) {
                click(1);
                lastTap = event.getEventTime();
                lastTapX = event.getX();
                lastTapY = event.getY();
            }
        }
        touching = dragging = false;
    }

    private void click(int mask) {
        mouse.setGestureButton(mask,true);
        mouse.setGestureButton(mask,false);
        view.performClick();
    }

    public void cancelGesture() {
        view.removeCallbacks(hold);
        if (dragging) mouse.setGestureButton(1,false);
        touching = dragging = multi = multiMoved = multiReleased = false;
        cursor.reset();
        scrollCarry = 0;
        lastTap = -1;
    }

}
