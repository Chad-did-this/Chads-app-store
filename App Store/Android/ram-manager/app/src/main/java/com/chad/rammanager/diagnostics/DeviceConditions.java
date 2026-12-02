package com.chad.rammanager.diagnostics;

import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.os.PowerManager;
import java.util.Locale;

public final class DeviceConditions {
    private final Context context;
    private final PowerManager power;

    public DeviceConditions(Context context) {
        this.context = context;
        this.power = context.getSystemService(PowerManager.class);
    }


    public Snapshot read() {
        Intent battery = context.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        int temperature = battery == null ? Integer.MIN_VALUE : battery.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Integer.MIN_VALUE);
        int level = battery == null ? -1 : battery.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = battery == null ? -1 : battery.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
        int percent = level >= 0 && scale > 0 ? Math.round(100f * level / scale) : -1;
        return new Snapshot(power.isPowerSaveMode(), power.getCurrentThermalStatus(), temperature, percent,
                context.getSystemService(ActivityManager.class).isBackgroundRestricted());
    }


    public boolean batteryExempt(String packageName) {
        return power.isIgnoringBatteryOptimizations(packageName);
    }


    public static String thermalName(int status) {
        switch (status) {
            case 0: return "None";
            case 1: return "Light";
            case 2: return "Moderate";
            case 3: return "Severe";
            case 4: return "Critical";
            case 5: return "Emergency";
            case 6: return "Shutdown";
            default: return "Unknown";
        }
    }


    public static final class Snapshot {
        public final boolean saver, ownRestricted;
        public final int thermal, temperature, battery;

        public Snapshot(boolean saver, int thermal, int temperature, int battery, boolean ownRestricted) {
            this.saver = saver;
            this.thermal = thermal;
            this.temperature = temperature;
            this.battery = battery;
            this.ownRestricted = ownRestricted;
        }

        public String temperatureText() {
            return temperature == Integer.MIN_VALUE ? "Unavailable" : String.format(Locale.US, "%.1f °C", temperature / 10.0);
        }
    }
}
