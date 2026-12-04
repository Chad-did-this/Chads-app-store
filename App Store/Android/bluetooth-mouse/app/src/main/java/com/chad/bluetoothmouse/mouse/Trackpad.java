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
    private final float density, movementThreshold, multiThreshold, doubleTapDistance;
    private final long doubleTapTimeout;
    private static final long TAP_TIMEOUT = 300;
    private static final long HOLD_TIMEOUT = 350;

    private float lastX, lastY, downX, downY, carryX, carryY, scrollCarry;
    private float lastTapX, lastTapY, multiX, multiY, previousMultiY;
    private final int[] multiIds = new int[3];
    private final float[] multiStartX = new float[3], multiStartY = new float[3];
    private float sensitivity = 1.5f;
    private boolean touching, moved, dragging, multi, multiMoved, multiReleased;
    private int maxFingers, trackedFingers;
    private long started, lastTap = -1;

    private final Runnable hold = this::holdStill;

    private void holdStill() {
        if (touching && !multi && !moved && !dragging && mouse.connected()) beginDrag();
    }

    public Trackpad(Context context, BluetoothMouse mouse) {
        super(context);
        this.mouse = mouse;
        density = getResources().getDisplayMetrics().density;
        movementThreshold = Math.max(1f, 2f * density);
        multiThreshold = Math.max(movementThreshold, ViewConfiguration.get(context).getScaledTouchSlop());
        doubleTapDistance = ViewConfiguration.get(context).getScaledDoubleTapSlop();
        doubleTapTimeout = ViewConfiguration.getDoubleTapTimeout();
        setContentDescription("Trackpad. Slide to move, tap to click, double tap and hold to drag, two-finger tap to right-click, two-finger slide to scroll.");
        setBackgroundColor(Color.rgb(29,40,55));
        setClickable(true);
    }

    public void sensitivity(float value) {
        sensitivity = value;
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        paint.setColor(Color.rgb(66,85,108));
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2);
        canvas.drawRoundRect(9,9,getWidth()-9,getHeight()-9,25,25,paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.rgb(181,199,220));
        paint.setTextAlign(Paint.Align.CENTER);
        float scale = getResources().getDisplayMetrics().scaledDensity;
        paint.setTextSize(19 * scale);
        canvas.drawText("TRACKPAD", getWidth()/2f, getHeight()/2f - 18 * density, paint);
        paint.setTextSize(12 * scale);
        canvas.drawText("Tap to click • Hold to drag", getWidth()/2f, getHeight()/2f + 7 * density, paint);
        canvas.drawText("Two fingers: right-click / scroll", getWidth()/2f, getHeight()/2f + 25 * density, paint);
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        if (!mouse.connected()) {
            cancelGesture();
            return true;
        }
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                requestUnbufferedDispatch(event);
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
        removeCallbacks(hold);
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
        else postDelayed(hold, HOLD_TIMEOUT);
    }

    private void beginDrag() {
        dragging = true;
        mouse.setGestureButton(1, true);
    }

    private void moveOne(float x, float y) {
        if (!moved && Math.hypot(x-downX,y-downY) >= movementThreshold) {
            moved = true;
            removeCallbacks(hold);
        }
        carryX += (x-lastX)*sensitivity/density;
        carryY += (y-lastY)*sensitivity/density;
        lastX = x;
        lastY = y;
        int dx = (int)carryX, dy = (int)carryY;
        carryX -= dx;
        carryY -= dy;
        if (dx != 0 || dy != 0) mouse.move(dx,dy);
    }

    private void addFinger(MotionEvent event) {
        removeCallbacks(hold);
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
        removeCallbacks(hold);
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
        performClick();
    }

    public void cancelGesture() {
        removeCallbacks(hold);
        if (dragging) mouse.setGestureButton(1,false);
        touching = dragging = false;
        carryX = carryY = scrollCarry = 0;
        lastTap = -1;
    }

    @Override protected void onDetachedFromWindow() {
        cancelGesture();
        super.onDetachedFromWindow();
    }

    @Override public boolean performClick() {
        super.performClick();
        return true;
    }
}
