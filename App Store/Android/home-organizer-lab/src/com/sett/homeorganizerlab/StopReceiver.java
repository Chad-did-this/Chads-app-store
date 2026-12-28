package com.sett.homeorganizerlab;
import android.content.*;
public final class StopReceiver extends BroadcastReceiver { public void onReceive(Context c,Intent i){if(GestureLabService.instance!=null)GestureLabService.instance.stop("Stopped by you");} }
