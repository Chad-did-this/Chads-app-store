package com.sett.homeorganizer;
import android.content.*;
public final class StopOperationReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context,Intent intent){
        if("com.sett.homeorganizer.STOP".equals(intent.getAction())&&OrganizerService.instance!=null)
            OrganizerService.instance.stop("Stopped by you.");
    }
}
