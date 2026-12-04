package com.chad.gamepad.layout;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.*;
import java.util.*;
import com.chad.gamepad.controls.Bindings;

public final class HudLayout {
    public static final class Bubble {
        public String label;
        public int key;
        public float x,y,radius;
        public boolean toggle;
        public Bubble(String label,int key,float x,float y,float radius,boolean toggle) {
            this.label=label;this.key=key;this.x=x;this.y=y;this.radius=radius;this.toggle=toggle;
        }
    }
    public final List<Bubble> bubbles=new ArrayList<>();
    public final int[] movement={26,4,22,7};
    public float stickX=.19f,stickY=.69f,stickRadius=.22f,sensitivity=1.5f,deadZone=.22f;
    public float lookX=.77f,lookY=.65f,lookRadius=.30f;
    public int rate=120;
    private final SharedPreferences prefs;

    public HudLayout(Context context) {
        prefs=context.getSharedPreferences("hud",Context.MODE_PRIVATE);
        reset();
        try {
            JSONObject data=new JSONObject(prefs.getString("layout","{}"));
            if(!data.has("bubbles")) return;
            List<Bubble> loaded=new ArrayList<>();
            JSONArray array=data.getJSONArray("bubbles");
            for(int i=0;i<Math.min(40,array.length());i++) {
                JSONObject b=array.getJSONObject(i);
                int key=b.getInt("key");
                if(!Bindings.OPTIONS.containsValue(key)) continue;
                loaded.add(new Bubble(b.getString("label"),key,limit(b.getDouble("x"),.04f,.96f),
                    limit(b.getDouble("y"),.07f,.93f),limit(b.getDouble("radius"),.045f,.19f),b.optBoolean("toggle")));
            }
            bubbles.clear();bubbles.addAll(loaded);
            stickX=limit(data.optDouble("stickX",stickX),.1f,.9f);stickY=limit(data.optDouble("stickY",stickY),.1f,.9f);
            stickRadius=limit(data.optDouble("stickRadius",stickRadius),.10f,.35f);
            lookX=limit(data.optDouble("lookX",lookX),.1f,.9f);lookY=limit(data.optDouble("lookY",lookY),.1f,.9f);
            lookRadius=limit(data.optDouble("lookRadius",lookRadius),.10f,.45f);
            sensitivity=limit(data.optDouble("sensitivity",sensitivity),.2f,5f);
            deadZone=limit(data.optDouble("deadZone",deadZone),.10f,.5f);
            rate=Math.max(60,Math.min(240,data.optInt("rate",120)));
            JSONArray keys=data.optJSONArray("movement");
            if(keys!=null&&keys.length()==4) for(int i=0;i<4;i++) {
                int k=keys.optInt(i,movement[i]);if(k>=4&&k<=101||k>=224&&k<=231) movement[i]=k;
            }
        } catch(JSONException ignored) {}
    }

    private static float limit(double value,float min,float max) {
        return (float)Math.max(min,Math.min(max,value));
    }

    public void reset() {
        bubbles.clear();
        bubbles.add(new Bubble("Aim",Bindings.RIGHT,.09f,.16f,.09f,false));
        bubbles.add(new Bubble("Shoot",Bindings.LEFT,.91f,.16f,.09f,false));
        bubbles.add(new Bubble("Jump",44,.91f,.83f,.08f,false));
        bubbles.add(new Bubble("Reload",21,.74f,.17f,.075f,false));
        bubbles.add(new Bubble("Crouch",6,.62f,.83f,.075f,false));
        bubbles.add(new Bubble("Sprint",225,.36f,.72f,.075f,false));
    }

    public void save() {
        try {
            JSONObject data=new JSONObject();
            JSONArray array=new JSONArray();
            for(Bubble b:bubbles) array.put(new JSONObject().put("label",b.label).put("key",b.key)
                .put("x",b.x).put("y",b.y).put("radius",b.radius).put("toggle",b.toggle));
            JSONArray keys=new JSONArray();for(int k:movement) keys.put(k);
            data.put("bubbles",array).put("stickX",stickX).put("stickY",stickY).put("stickRadius",stickRadius)
                .put("lookX",lookX).put("lookY",lookY).put("lookRadius",lookRadius)
                .put("movement",keys).put("sensitivity",sensitivity).put("deadZone",deadZone).put("rate",rate);
            prefs.edit().putString("layout",data.toString()).apply();
        } catch(JSONException ignored) {}
    }
}
