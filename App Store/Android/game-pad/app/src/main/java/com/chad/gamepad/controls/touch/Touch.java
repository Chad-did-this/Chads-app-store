package com.chad.gamepad.controls.touch;
import com.chad.gamepad.layout.model.Bubble;

public final class Touch {
        public int role;
        public Bubble bubble;
        public float x,y,startX,startY,offsetX,offsetY;
        public Touch(int role,float x,float y) {this.role=role;this.x=startX=x;this.y=startY=y;}
    }
