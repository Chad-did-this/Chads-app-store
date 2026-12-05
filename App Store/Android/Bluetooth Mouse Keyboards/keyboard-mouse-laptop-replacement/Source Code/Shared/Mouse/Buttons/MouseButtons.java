package com.chad.gyromouse.buttons;

import com.chad.gyromouse.transmission.MouseOutput;

public final class MouseButtons {
    private final MouseOutput output;
    private volatile int pressedButtons;
    private volatile int gestureButtons;





    public MouseButtons(MouseOutput output) {
        this.output = output;
    }





    public int current() {
        return pressedButtons | gestureButtons;
    }





    public void setPressed(int mask, boolean pressed) {
        int previous = current();
        if (pressed) pressedButtons |= mask;
        else pressedButtons &= ~mask;
        sendChange(previous);
    }





    public void setGesture(int mask, boolean pressed) {
        int previous = current();
        if (pressed) gestureButtons |= mask;
        else gestureButtons &= ~mask;
        sendChange(previous);
    }




    private void sendChange(int previous) {
        int next = current();
        if (next != previous) output.enqueue(next, 0, 0, 0, true);
    }





    public void clear() {
        pressedButtons = 0;
        gestureButtons = 0;
    }





    public void release() {
        clear();
        output.enqueue(0, 0, 0, 0, true);
    }
}
