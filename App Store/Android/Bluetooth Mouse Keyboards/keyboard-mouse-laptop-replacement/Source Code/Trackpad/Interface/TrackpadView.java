package com.chad.laptopreplacement.touch;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.view.MotionEvent;
import android.view.View;
import com.chad.laptopreplacement.connection.BluetoothMouseAndKeyboardController;
import com.chad.laptopreplacement.gestures.TrackpadTouchEventHandler;

public final class TrackpadView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TrackpadTouchEventHandler gestures;
    private final float density;
    private boolean active = true;

    public TrackpadView(Context context, BluetoothMouseAndKeyboardController bluetoothController) {
        super(context);
        density = getResources().getDisplayMetrics().density;
        gestures = new TrackpadTouchEventHandler(context, this, bluetoothController);
        setContentDescription("Trackpad. Slide to move, tap to click, double tap and hold to drag, two-finger tap to right-click, two-finger slide to scroll.");
        setBackgroundColor(Color.rgb(29,40,55));
        setClickable(true);
    }


    public void sensitivity(float value) {
        gestures.sensitivity(value);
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
        return !active || gestures.onTouchEvent(event);
    }


    public void deactivate() {
        active = false;
        cancelGesture();
    }



    public void cancelGesture() {
        gestures.cancelGesture();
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
