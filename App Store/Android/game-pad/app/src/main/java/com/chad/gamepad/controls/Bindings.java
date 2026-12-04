package com.chad.gamepad.controls;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.HashSet;

public final class Bindings {
    public static final int LEFT=1001, RIGHT=1002, MIDDLE=1004;
    public static final int UP_SCROLL=1010, DOWN_SCROLL=1011;
    public static final Map<String,Integer> OPTIONS=new LinkedHashMap<>();
    static {
        for(int i=0;i<26;i++) OPTIONS.put(String.valueOf((char)('A'+i)),4+i);
        for(int i=1;i<=9;i++) OPTIONS.put(""+i,29+i);
        OPTIONS.put("0",39);
        OPTIONS.put("Space",44); OPTIONS.put("Enter",40); OPTIONS.put("Esc",41);
        OPTIONS.put("Backspace",42); OPTIONS.put("Tab",43);
        OPTIONS.put("Shift",225); OPTIONS.put("Ctrl",224); OPTIONS.put("Alt",226);
        OPTIONS.put("Right Shift",229); OPTIONS.put("Right Ctrl",228); OPTIONS.put("Right Alt",230);
        OPTIONS.put("Up arrow",82); OPTIONS.put("Down arrow",81);
        OPTIONS.put("Left arrow",80); OPTIONS.put("Right arrow",79);
        for(int i=1;i<=12;i++) OPTIONS.put("F"+i,57+i);
        OPTIONS.put("Left click",LEFT); OPTIONS.put("Right click",RIGHT);
        OPTIONS.put("Middle click",MIDDLE); OPTIONS.put("Scroll up",UP_SCROLL); OPTIONS.put("Scroll down",DOWN_SCROLL);
    }

    public static Set<Integer> direction(float x,float y,float deadZone,int[] keys) {
        Set<Integer> result=new HashSet<>();
        if(Math.hypot(x,y)<deadZone) return result;
        int sector=((int)Math.round(Math.atan2(y,x)/(Math.PI/4))+8)%8;
        if(sector==5||sector==6||sector==7) result.add(keys[0]);
        if(sector==1||sector==2||sector==3) result.add(keys[2]);
        if(sector==3||sector==4||sector==5) result.add(keys[1]);
        if(sector==7||sector==0||sector==1) result.add(keys[3]);
        return result;
    }
}
