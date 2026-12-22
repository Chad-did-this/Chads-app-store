package com.sets.minikeyboard3.keyboard;
import android.inputmethodservice.InputMethodService;
import android.content.Intent;
import android.provider.Settings;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import com.sets.minikeyboard3.overlay.FloatingService;
public class MiniKeyboardService extends InputMethodService {
    @Override public boolean onEvaluateFullscreenMode(){return false;}
    @Override public View onCreateInputView(){
        Button globe=new Button(this); globe.setText("🌐  Switch keyboard");globe.setAllCaps(false);
        globe.setOnClickListener(v->((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).showInputMethodPicker());
        return globe;
    }
    @Override public void onStartInput(EditorInfo e,boolean restart){super.onStartInput(e,restart);
        if(Settings.canDrawOverlays(this)&&getSharedPreferences("settings",0).getBoolean("running",true)){
            try{startForegroundService(new Intent(this,FloatingService.class));}catch(RuntimeException ignored){}
        }
    }
}
