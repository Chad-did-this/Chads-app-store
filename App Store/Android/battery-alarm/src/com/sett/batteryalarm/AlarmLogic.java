package com.sett.batteryalarm;
final class AlarmLogic {
    boolean cooling;
    enum Event { NONE, HOT, COOL }
    Event update(int temp, boolean plugged, boolean chargingOnly, int hot, int cool) {
        if (temp == Integer.MIN_VALUE) return Event.NONE;
        if (cooling && temp <= cool * 10) {
            cooling = false;
            return Event.COOL;
        }
        if (!cooling && temp >= hot * 10 && (plugged || !chargingOnly)) {
            cooling = true;
            return Event.HOT;
        }
        return Event.NONE;
    }
}
