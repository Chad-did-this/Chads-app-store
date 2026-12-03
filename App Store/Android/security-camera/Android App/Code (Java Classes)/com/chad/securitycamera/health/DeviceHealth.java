package com.chad.securitycamera.health;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.os.PowerManager;
import java.util.Locale;

public final class DeviceHealth {
    public final int temperature;
    public final int thermalStatus;
    public final boolean healthy;
    public final int percent;

    private DeviceHealth(int temperature, int thermalStatus, boolean healthy, int percent) {
        this.temperature = temperature;
        this.thermalStatus = thermalStatus;
        this.healthy = healthy;
        this.percent = percent;
    }

    public static DeviceHealth read(Context context) {
        Intent battery = context.registerReceiver(null,
                new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        int temp = battery == null ? -1000 :
                battery.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1000);
        int health = battery == null ? -1 :
                battery.getIntExtra(BatteryManager.EXTRA_HEALTH, -1);
        boolean present = battery != null &&
                battery.getBooleanExtra(BatteryManager.EXTRA_PRESENT, false);
        int level = battery == null ? -1 :
                battery.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = battery == null ? -1 :
                battery.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
        int percent = level < 0 || scale <= 0 ? -1 : (int)(100L * level / scale);
        PowerManager power = context.getSystemService(PowerManager.class);
        int thermal = power == null ? -1 : power.getCurrentThermalStatus();
        return new DeviceHealth(temp, thermal,
                present && health == BatteryManager.BATTERY_HEALTH_GOOD, percent);
    }

    public String description() {
        String temp = temperature == -1000 ? "Unavailable" :
                String.format(Locale.US, "%.1f °C", temperature / 10.0);
        String[] names = {"None", "Light", "Moderate", "Severe", "Critical", "Emergency", "Shutdown"};
        String thermal = thermalStatus >= 0 && thermalStatus < names.length ?
                names[thermalStatus] : "Unavailable";
        return "Battery temperature: " + temp + "\nAndroid thermal status: " + thermal +
                "\nBattery health: " + (healthy ? "Good" : "Warning / unavailable") +
                "\nBattery charge: " + (percent < 0 ? "Unavailable" : percent + "%");
    }
}
