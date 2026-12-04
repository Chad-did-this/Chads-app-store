package com.chad.gamepad.screen.shared;
import android.content.Context;
import android.graphics.Color;
import android.widget.*;
import java.util.*;
import com.chad.gamepad.controls.Bindings;

public final class UiControls {
    public static final int BG=0xff101318;
    private final Context context;
    public UiControls(Context context) {this.context=context;}

    public int dp(float value) {return Math.round(value*context.getResources().getDisplayMetrics().density);}
    public TextView label(String value,int size) {TextView t=new TextView(context);t.setText(value);t.setTextSize(size);t.setTextColor(Color.WHITE);t.setPadding(dp(8),dp(5),dp(8),dp(5));return t;}
    public Button button(String value,Runnable action) {Button b=new Button(context);b.setText(value);b.setAllCaps(false);b.setOnClickListener(v->action.run());return b;}
    public LinearLayout column() {LinearLayout l=new LinearLayout(context);l.setOrientation(LinearLayout.VERTICAL);l.setBackgroundColor(BG);l.setPadding(dp(10),dp(10),dp(10),dp(10));return l;}
    public Spinner spinner(LinearLayout box,String title,List<String> names,String selected) {
        box.addView(label(title,13));Spinner s=new Spinner(context);
        ArrayAdapter<String> a=new ArrayAdapter<>(context,android.R.layout.simple_spinner_item,names);
        a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);s.setAdapter(a);
        s.setSelection(Math.max(0,names.indexOf(selected)));box.addView(s);return s;
    }
    public String name(int code) {
        for(Map.Entry<String,Integer> entry:Bindings.OPTIONS.entrySet()) if(entry.getValue()==code) return entry.getKey();
        return "A";
    }
    public SeekBar slider(LinearLayout box,String title,int maximum,int value) {
        box.addView(label(title,13));SeekBar bar=new SeekBar(context);bar.setMax(maximum);bar.setProgress(value);box.addView(bar);return bar;
    }

}
