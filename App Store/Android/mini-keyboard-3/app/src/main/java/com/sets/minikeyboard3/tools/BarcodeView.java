package com.sets.minikeyboard3.tools;
import android.content.Context;
import android.graphics.*;
import android.view.View;
import java.util.Locale;
public class BarcodeView extends View {
    private static final String ALPHABET="0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ-. $/+%*";
    private static final int[] PATTERNS={0x034,0x121,0x061,0x160,0x031,0x130,0x070,0x025,0x124,0x064,0x109,0x049,0x148,0x019,0x118,0x058,0x00d,0x10c,0x04c,0x01c,0x103,0x043,0x142,0x013,0x112,0x052,0x007,0x106,0x046,0x016,0x181,0x0c1,0x1c0,0x091,0x190,0x0d0,0x085,0x184,0x0c4,0x0a8,0x0a2,0x08a,0x02a,0x094};
    String code="";Paint p=new Paint();
    public BarcodeView(Context c){super(c);setBackgroundColor(-1);}
    public boolean setCode(String s){s=s.toUpperCase(Locale.ROOT);if(s.length()<1||s.length()>20||s.contains("*"))return false;for(char ch:s.toCharArray())if(ALPHABET.indexOf(ch)<0)return false;code=s;invalidate();return true;}
    @Override protected void onDraw(Canvas c){super.onDraw(c);if(code.isEmpty())return;String v="*"+code+"*";float unit=(float)getWidth()/(20+v.length()*16),x=unit*10;p.setColor(0xff000000);for(char ch:v.toCharArray()){int bits=PATTERNS[ALPHABET.indexOf(ch)];for(int i=0;i<9;i++){float w=unit*((bits&(1<<(8-i)))!=0?3:1);if(i%2==0)c.drawRect(x,5,x+w,getHeight()-25,p);x+=w;}x+=unit;}p.setTextSize(18);p.setTextAlign(Paint.Align.CENTER);c.drawText(code,getWidth()/2f,getHeight()-5,p);}
}
