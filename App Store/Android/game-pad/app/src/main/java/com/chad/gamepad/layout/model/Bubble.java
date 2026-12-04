package com.chad.gamepad.layout.model;

public final class Bubble {
        public String label;
        public int key;
        public float x,y,radius;
        public boolean toggle;
        public Bubble(String label,int key,float x,float y,float radius,boolean toggle) {
            this.label=label;this.key=key;this.x=x;this.y=y;this.radius=radius;this.toggle=toggle;
        }
    }
