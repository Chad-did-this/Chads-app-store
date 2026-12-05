package com.chad.laptopreplacement.gestures;

import android.content.Context;
import android.view.View;
import android.view.ViewConfiguration;
import com.chad.laptopreplacement.connection.BluetoothMouseAndKeyboardController;
import com.chad.laptopreplacement.movement.TrackpadCursorMovementCalculator;

final class TrackpadTouchState {
    final View touchView;
    final BluetoothMouseAndKeyboardController bluetoothController;
    final TrackpadCursorMovementCalculator cursorMovementCalculator;
    final float density, singleFingerMovementThreshold, multiFingerMovementThreshold, maximumDoubleTapDistance;
    final long doubleTapTimeoutMilliseconds;
    static final long MAXIMUM_TAP_DURATION_MILLISECONDS = 300;
    static final long HOLD_TO_DRAG_DELAY_MILLISECONDS = 350;

    float previousTouchX, previousTouchY, initialTouchX, initialTouchY, remainingVerticalScroll;
    float previousTapX, previousTapY, initialMultiFingerCenterX, initialMultiFingerCenterY, previousMultiFingerCenterY, horizontalSwipeDistance, verticalSwipeDistance;
    final int[] trackedFingerIds = new int[4];
    final float[] initialFingerX = new float[4], initialFingerY = new float[4];
    float previousMultiFingerCenterX, initialFingerSeparation, previousFingerSeparation, remainingHorizontalScroll, remainingZoomMovement;
    int twoFingerGestureType;
    boolean isTouchActive, hasSingleFingerMoved, isDragging, isMultiFingerGesture, hasMultiFingerMoved, hasMultiFingerReleased;
    int maximumFingerCount, trackedFingerCount;
    long touchStartedMilliseconds, previousTapMilliseconds = -1;
    final Runnable holdToDragCallback = () -> TrackpadPressAndHoldDragGesture.holdStill(this);





    TrackpadTouchState(Context context, View touchView, BluetoothMouseAndKeyboardController bluetoothController) {
        this.touchView = touchView;
        this.bluetoothController = bluetoothController;
        density = context.getResources().getDisplayMetrics().density;
        singleFingerMovementThreshold = Math.max(1f, 2f * density);
        multiFingerMovementThreshold = Math.max(singleFingerMovementThreshold, ViewConfiguration.get(context).getScaledTouchSlop());
        maximumDoubleTapDistance = Math.min(24f*density,ViewConfiguration.get(context).getScaledDoubleTapSlop());
        doubleTapTimeoutMilliseconds = ViewConfiguration.getDoubleTapTimeout();
        cursorMovementCalculator = new TrackpadCursorMovementCalculator(bluetoothController, density);
    }
}
