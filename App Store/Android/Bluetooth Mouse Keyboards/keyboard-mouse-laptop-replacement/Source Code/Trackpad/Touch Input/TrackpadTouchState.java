package com.chad.laptopreplacement.gestures;

import android.content.Context;
import android.view.View;
import android.view.ViewConfiguration;
import com.chad.laptopreplacement.connection.BluetoothMouseAndKeyboardController;
import com.chad.laptopreplacement.movement.TrackpadCursorMovementCalculator;

final class TrackpadTouchState {
    final View view;
    final BluetoothMouseAndKeyboardController mouse;
    final TrackpadCursorMovementCalculator cursor;
    final float density, movementThreshold, multiThreshold, doubleTapDistance;
    final long doubleTapTimeout;
    static final long TAP_TIMEOUT = 300;
    static final long HOLD_TIMEOUT = 350;

    float lastX, lastY, downX, downY, scrollCarry;
    float lastTapX, lastTapY, multiX, multiY, previousMultiY, swipeX, swipeY;
    final int[] multiIds = new int[4];
    final float[] multiStartX = new float[4], multiStartY = new float[4];
    float previousMultiX, spanStart, previousSpan, horizontalCarry, zoomCarry;
    int twoFingerMode;
    boolean touching, moved, dragging, multi, multiMoved, multiReleased;
    int maxFingers, trackedFingers;
    long started, lastTap = -1;
    final Runnable hold = () -> TrackpadTapAndDragGesture.holdStill(this);





    TrackpadTouchState(Context context, View view, BluetoothMouseAndKeyboardController mouse) {
        this.view = view;
        this.mouse = mouse;
        density = context.getResources().getDisplayMetrics().density;
        movementThreshold = Math.max(1f, 2f * density);
        multiThreshold = Math.max(movementThreshold, ViewConfiguration.get(context).getScaledTouchSlop());
        doubleTapDistance = Math.min(24f*density,ViewConfiguration.get(context).getScaledDoubleTapSlop());
        doubleTapTimeout = ViewConfiguration.getDoubleTapTimeout();
        cursor = new TrackpadCursorMovementCalculator(mouse, density);
    }
}
