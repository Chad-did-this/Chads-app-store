package com.chad.bluetoothmouse.buttons;

import com.chad.bluetoothmouse.transmission.MouseOutput;

public final class MouseButtons {
    private final MouseOutput output;
    private int physical, gesture;

    public MouseButtons(MouseOutput output) {
        this.output = output;
    }


    public int current() {
        return physical | gesture;
    }


    public void setPhysical(int mask, boolean pressed) {
        int previous = current();
        if (pressed) physical |= mask;
        else physical &= ~mask;
        sendChange(previous);
    }


    public void setGesture(int mask, boolean pressed) {
        int previous = current();
        if (pressed) gesture |= mask;
        else gesture &= ~mask;
        sendChange(previous);
    }


    private void sendChange(int previous) {
        int next = current();
        if (next != previous) output.enqueue(next, 0, 0, 0, true);
    }


    public void clear() {
        physical = gesture = 0;
    }


    public void release() {
        clear();
        output.enqueue(0, 0, 0, 0, true);
    }
}
