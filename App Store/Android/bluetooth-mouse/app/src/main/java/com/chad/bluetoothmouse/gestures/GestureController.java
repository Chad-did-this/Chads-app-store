package com.chad.bluetoothmouse.gestures;

import android.content.Context;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import com.chad.bluetoothmouse.connection.BluetoothMouse;
import com.chad.bluetoothmouse.movement.CursorMovement;

public final class GestureController {
    private final View view;
    private final BluetoothMouse mouse;
    private final CursorMovement cursor;
    private final float density, movementThreshold, multiThreshold, doubleTapDistance;
    private final long doubleTapTimeout;
    private static final long TAP_TIMEOUT = 300;
    private static final long HOLD_TIMEOUT = 350;

    private float lastX, lastY, downX, downY, scrollCarry;
    private float lastTapX, lastTapY, multiX, multiY, previousMultiY;
    private final int[] multiIds = new int[3];
    private final float[] multiStartX = new float[3], multiStartY = new float[3];
    private boolean touching, moved, dragging, multi, multiMoved, multiReleased;
    private int maxFingers, trackedFingers;
    private long started, lastTap = -1;

    private final Runnable hold = this::holdStill;

    private void holdStill() {
        if (touching && !multi && !moved && !dragging && mouse.connected()) beginDrag();
    }


    public GestureController(Context context, View view, BluetoothMouse mouse) {
        this.view = view;
        this.mouse = mouse;
        density = context.getResources().getDisplayMetrics().density;
        movementThreshold = Math.max(1f, 2f * density);
        multiThreshold = Math.max(movementThreshold, ViewConfiguration.get(context).getScaledTouchSlop());
        doubleTapDistance = ViewConfiguration.get(context).getScaledDoubleTapSlop();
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
                if (touching) addFinger(event);
                break;
            case MotionEvent.ACTION_MOVE:
                if (touching) {
                    if (multi) moveMulti(event);
                    else moveOne(event.getX(), event.getY());
                }
                break;
            case MotionEvent.ACTION_POINTER_UP:
                if (touching && multi) {
                    moveMulti(event);
                    multiReleased = true;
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
        touching = true;
        moved = dragging = multi = multiMoved = multiReleased = false;
        maxFingers = 1;
        trackedFingers = 0;
        scrollCarry = 0;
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

    private void moveOne(float x, float y) {
        if (!moved && Math.hypot(x-downX,y-downY) >= movementThreshold) {
            moved = true;
            view.removeCallbacks(hold);
        }
        cursor.move(x - lastX, y - lastY);
        lastX = x;
        lastY = y;
    }


    private void addFinger(MotionEvent event) {
        view.removeCallbacks(hold);
        if (!multi) {
            multiMoved = moved || dragging;
            multi = true;
        }
        if (dragging) {
            mouse.setGestureButton(1,false);
            dragging = false;
        }
        lastTap = -1;
        int count = event.getPointerCount();
        maxFingers = Math.max(maxFingers, count);
        if (count > 3 || multiReleased) multiMoved = true;
        trackedFingers = Math.min(count, 3);
        for (int i = 0; i < trackedFingers; i++) {
            multiIds[i] = event.getPointerId(i);
            multiStartX[i] = event.getX(i);
            multiStartY[i] = event.getY(i);
        }
        multiX = (event.getX(0)+event.getX(1))/2f;
        multiY = previousMultiY = (event.getY(0)+event.getY(1))/2f;
        scrollCarry = 0;
    }

    private void moveMulti(MotionEvent event) {
        if (multiReleased || event.getPointerCount() < 2) return;
        int first = event.findPointerIndex(multiIds[0]);
        int second = event.findPointerIndex(multiIds[1]);
        if (first < 0 || second < 0) return;
        float x = (event.getX(first)+event.getX(second))/2f;
        float y = (event.getY(first)+event.getY(second))/2f;
        for (int i = 0; i < trackedFingers; i++) {
            int index = event.findPointerIndex(multiIds[i]);
            if (index >= 0 && Math.hypot(event.getX(index)-multiStartX[i],
                    event.getY(index)-multiStartY[i]) >= multiThreshold) multiMoved = true;
        }
        if (Math.hypot(x-multiX,y-multiY) >= multiThreshold) multiMoved = true;
        if (maxFingers != 2 || !multiMoved) return;
        scrollCarry += (previousMultiY-y)/(16f*density);
        previousMultiY = y;
        int ticks = (int)scrollCarry;
        scrollCarry -= ticks;
        if (ticks != 0) mouse.scroll(ticks);
    }

    private void finishTouch(MotionEvent event) {
        view.removeCallbacks(hold);
        long duration = event.getEventTime()-started;
        if (multi) {
            if (!multiMoved && duration <= TAP_TIMEOUT && (maxFingers == 2 || maxFingers == 3)) {
                click(maxFingers == 2 ? 2 : 4);
            }
        } else {
            moveOne(event.getX(), event.getY());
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
        touching = dragging = false;
        cursor.reset();
        scrollCarry = 0;
        lastTap = -1;
    }

}
