package com.chad.laptopreplacement.screen;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.WindowManager;

public final class MainActivity extends Activity {
    private BluetoothApplicationSessionController session;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().setStatusBarColor(Color.rgb(16,20,27));
        getWindow().setNavigationBarColor(Color.rgb(16,20,27));
        session=new BluetoothApplicationSessionController(this);
    }



    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] result) {
        super.onRequestPermissionsResult(request,permissions,result);
        if(session!=null) session.onRequestPermissionsResult(request,permissions,result);
    }



    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if(session!=null) session.onActivityResult(request,result,data);
    }



    @Override protected void onResume() {
        super.onResume();
        if(session!=null) session.onResume();
    }



    @Override protected void onStop() {
        super.onStop();
        if(session!=null) session.onStop();
    }



    @Override public void onBackPressed() {
        if(session==null || !session.back()) super.onBackPressed();
    }



    @Override protected void onDestroy() {
        if(session!=null) session.onDestroy();
        super.onDestroy();
    }
}
