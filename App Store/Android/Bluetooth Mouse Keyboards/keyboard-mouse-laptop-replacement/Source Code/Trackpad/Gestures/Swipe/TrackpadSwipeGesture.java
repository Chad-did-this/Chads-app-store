package com.chad.laptopreplacement.gestures;

final class TrackpadSwipeGesture {
    static void send(TrackpadTouchState state) {
        int direction=TrackpadGestureClassifier.direction(state.swipeX,state.swipeY,45*state.density);
        if (state.maxFingers==3) {
            if(direction==1 || direction==2) state.mouse.shortcut(4 | (direction==1 ? 2 : 0),43);
            else if(direction==3) state.mouse.shortcut(8,43);
            else if(direction==4) state.mouse.shortcut(8,7);
        } else {
            if(direction==1) state.mouse.shortcut(9,80);
            else if(direction==2) state.mouse.shortcut(9,79);
            else if(direction==3) state.mouse.shortcut(8,43);
            else if(direction==4) state.mouse.shortcut(8,7);
        }
    }
}
