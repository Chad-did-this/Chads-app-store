package com.chad.gamepad.screen.editor;
import android.app.*;
import android.content.*;
import android.graphics.Color;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import com.chad.gamepad.controls.Bindings;
import com.chad.gamepad.layout.HudLayout;
import com.chad.gamepad.layout.model.Bubble;
import com.chad.gamepad.connection.BluetoothGamePad;
import com.chad.gamepad.screen.shared.UiControls;

import com.chad.gamepad.screen.play.GameHud;

public final class LayoutEditor implements GameHud.Editor {
    private final Activity activity;
    private final HudLayout layout;
    private final UiControls ui;
    private final Runnable redraw;
    public LayoutEditor(Activity activity,HudLayout layout,UiControls ui,Runnable redraw) {
        this.activity=activity;this.layout=layout;this.ui=ui;this.redraw=redraw;
    }

    @Override public void bubble(Bubble existing) {
        if(existing==null&&layout.bubbles.size()>=40) {Toast.makeText(activity,"Maximum 40 bubbles",Toast.LENGTH_SHORT).show();return;}
        Bubble b=existing==null?new Bubble("Button",44,.5f,.5f,.08f,false):existing;
        LinearLayout box=ui.column();EditText title=new EditText(activity);title.setSingleLine(true);title.setText(b.label);box.addView(title);
        Spinner bind=ui.spinner(box,"Key or mouse action",new ArrayList<>(Bindings.OPTIONS.keySet()),ui.name(b.key));
        SeekBar size=ui.slider(box,"Bubble size",145,Math.round(b.radius*1000)-45);
        CheckBox toggle=new CheckBox(activity);toggle.setText("Toggle (tap again to release)");toggle.setChecked(b.toggle);box.addView(toggle);
        AlertDialog.Builder dialog=new AlertDialog.Builder(activity).setTitle(existing==null?"Add bubble":"Edit bubble").setView(box)
            .setPositiveButton("Save",(d,w)->{
                b.label=title.getText().toString().trim();if(b.label.isEmpty())b.label="Button";
                b.key=Bindings.OPTIONS.get(bind.getSelectedItem().toString());b.radius=(45+size.getProgress())/1000f;
                b.toggle=toggle.isChecked()&&b.key!=Bindings.UP_SCROLL&&b.key!=Bindings.DOWN_SCROLL;
                if(existing==null)layout.bubbles.add(b);layout.save();redraw.run();
            }).setNegativeButton("Cancel",null);
        if(existing!=null)dialog.setNeutralButton("Delete",(d,w)->{layout.bubbles.remove(b);layout.save();redraw.run();});
        dialog.show();
    }

    @Override public void stick() {
        LinearLayout box=ui.column();List<String> names=new ArrayList<>();
        for(Map.Entry<String,Integer> e:Bindings.OPTIONS.entrySet())if(e.getValue()<1000)names.add(e.getKey());
        Spinner[] keys=new Spinner[4];String[] directions={"Up","Left","Down","Right"};
        for(int i=0;i<4;i++)keys[i]=ui.spinner(box,directions[i],names,ui.name(layout.movement[i]));
        SeekBar size=ui.slider(box,"Stick size",250,Math.round(layout.stickRadius*1000)-100);
        ScrollView scroll=new ScrollView(activity);scroll.addView(box);
        new AlertDialog.Builder(activity).setTitle("Movement stick").setView(scroll).setPositiveButton("Save",(d,w)->{
            for(int i=0;i<4;i++)layout.movement[i]=Bindings.OPTIONS.get(keys[i].getSelectedItem().toString());
            layout.stickRadius=(100+size.getProgress())/1000f;layout.save();redraw.run();
        }).setNegativeButton("Cancel",null).show();
    }

    @Override public void look() {
        LinearLayout box=ui.column();SeekBar size=ui.slider(box,"Look pad size",350,Math.round(layout.lookRadius*1000)-100);
        new AlertDialog.Builder(activity).setTitle("Look pad").setView(box).setPositiveButton("Save",(d,w)->{
            layout.lookRadius=(100+size.getProgress())/1000f;layout.save();redraw.run();
        }).setNegativeButton("Cancel",null).show();
    }

}
