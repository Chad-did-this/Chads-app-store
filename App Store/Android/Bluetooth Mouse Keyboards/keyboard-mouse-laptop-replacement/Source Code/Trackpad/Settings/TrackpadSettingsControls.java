package com.chad.laptopreplacement.screen;

import android.widget.LinearLayout;

final class TrackpadSettingsControls {
    static void addSensitivity(SettingsPage owner,LinearLayout root) {
        owner.controls.slider(root, "Trackpad sensitivity", 47, Math.round(owner.settings.trackpadSensitivity*10)-3, value -> {
            owner.settings.trackpadSensitivity=(value+3)/10f;
            owner.save();
        });
    }





    static void addTrackpadRate(SettingsPage owner,LinearLayout root) {
        root.addView(owner.widgets.label("Trackpad Bluetooth report rate (start at 60 Hz)",18));
        int[] rates={30,60,90,120,140,160,180,200,220,240};
        String[] labels=new String[rates.length];
        for(int i=0;i<rates.length;i++) labels[i]=rates[i]+" Hz";
        owner.controls.choose(root,labels,rates,owner.settings.trackpadRate,value->{
            if(owner.settings.trackpadRate==value) return;
            owner.settings.trackpadRate=value;
            owner.save();
        });
    }
}
