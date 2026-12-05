package com.chad.laptopreplacement.screen;

import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;

final class TypeButtonHoldControl implements View.OnTouchListener {
    private final Button button;
    private final Runnable toggle;
    private final Runnable held = this::completeHold;
    private boolean tracking;
    private boolean consumed;





    TypeButtonHoldControl(Button button,Runnable toggle) {
        this.button = button;
        this.toggle = toggle;
        button.setOnTouchListener(this);
        button.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View view) {}

            @Override public void onViewDetachedFromWindow(View view) {
                cancel();
            }
        });
    }





    @Override public boolean onTouch(View view,MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                cancel();
                tracking = true;
                consumed = false;
                button.setPressed(true);
                button.postDelayed(held,AutomaticTypingState.HOLD_MILLISECONDS);
                break;
            case MotionEvent.ACTION_MOVE:
                if (event.getX() < 0 || event.getY() < 0
                        || event.getX() >= button.getWidth() || event.getY() >= button.getHeight()) cancel();
                break;
            case MotionEvent.ACTION_UP:
                boolean click = tracking && !consumed;
                cancel();
                if (click) button.performClick();
                break;
            case MotionEvent.ACTION_CANCEL:
            case MotionEvent.ACTION_POINTER_DOWN:
                cancel();
                break;
            default:
                break;
        }

        return true;
    }





    private void completeHold() {
        if (!tracking || !button.isAttachedToWindow()) return;

        consumed = true;
        toggle.run();
        button.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
    }





    void cancel() {
        tracking = false;
        button.removeCallbacks(held);
        button.setPressed(false);
    }
}
