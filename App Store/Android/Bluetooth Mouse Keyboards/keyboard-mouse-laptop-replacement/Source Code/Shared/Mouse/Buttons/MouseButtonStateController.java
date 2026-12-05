package com.chad.laptopreplacement.buttons;

import com.chad.laptopreplacement.transmission.MouseReportTransmissionController;

public final class MouseButtonStateController {
    private final MouseReportTransmissionController output;
    private int pressedButtons;
    private int gestureButtons;





    public MouseButtonStateController(MouseReportTransmissionController output) {
        this.output = output;
    }





    public synchronized int current() {
        return pressedButtons | gestureButtons;
    }





    public synchronized void setPressed(int mask, boolean pressed) {
        int previous = current();
        if (pressed) pressedButtons |= mask;
        else pressedButtons &= ~mask;
        sendChange(previous);
    }





    public synchronized void setGesture(int mask, boolean pressed) {
        int previous = current();
        if (pressed) gestureButtons |= mask;
        else gestureButtons &= ~mask;
        sendChange(previous);
    }




    public synchronized void move(int x,int y) {
        if (x != 0 || y != 0) output.enqueue(current(),x,y,0,false);
    }



    public synchronized void pan(int ticks) {
        if(ticks!=0) output.enqueuePan(current(),ticks);
    }



    public synchronized void scroll(int ticks) {
        if (ticks != 0) output.enqueue(current(),0,0,ticks,false);
    }



    private void sendChange(int previous) {
        int next = current();
        if (next != previous) output.enqueue(next, 0, 0, 0, true);
    }





    public synchronized void clear() {
        pressedButtons = 0;
        gestureButtons = 0;
    }





    public synchronized void release() {
        clear();
        output.resetToNeutral();
    }
}
