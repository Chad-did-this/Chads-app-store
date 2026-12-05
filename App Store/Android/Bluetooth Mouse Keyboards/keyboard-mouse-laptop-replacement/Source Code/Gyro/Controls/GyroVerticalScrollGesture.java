package com.chad.laptopreplacement.screen;

import android.view.MotionEvent;
import android.view.View;
import com.chad.laptopreplacement.connection.BluetoothMouseAndKeyboardController;

public final class GyroVerticalScrollGesture implements View.OnTouchListener {
    private final BluetoothMouseAndKeyboardController mouse;
    private final float pixelsPerTick;
    private float previous, carry;

    public GyroVerticalScrollGesture(BluetoothMouseAndKeyboardController mouse,float pixelsPerTick) {
        this.mouse=mouse;
        this.pixelsPerTick=pixelsPerTick;
    }

    public boolean onTouch(View view,MotionEvent event) {
        if(event.getActionMasked()==MotionEvent.ACTION_DOWN) {
            previous=event.getY();
            carry=0;
        } else if(event.getActionMasked()==MotionEvent.ACTION_MOVE) {
            carry+=(event.getY()-previous)/pixelsPerTick;
            previous=event.getY();
            int ticks=(int)carry;
            carry-=ticks;
            if(ticks!=0) mouse.scroll(ticks);
        }
        return true;
    }
}
