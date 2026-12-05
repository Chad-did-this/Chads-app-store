package com.chad.gyromouse.screen;

import com.chad.gyromouse.connection.BluetoothMouse;
import com.chad.gyromouse.motion.GyroAim;

final class AimSession {
    private final ScreenState state;
    private final GyroAim gyro;
    private final BluetoothMouse mouse;

    AimSession(ScreenState state, GyroAim gyro, BluetoothMouse mouse) {
        this.state = state;
        this.gyro = gyro;
        this.mouse = mouse;
    }

    void update() {
        gyro.enable(state.foreground && state.page == ScreenState.Page.MOUSE
                && !state.clutch && mouse.connected());
    }

    void pause() {
        state.clutch = false;
        gyro.enable(false);
        mouse.release();
    }

    void resume() {
        state.foreground = true;
        if (state.page == ScreenState.Page.MOUSE || state.page == ScreenState.Page.SETTINGS) gyro.start();
        update();
    }

    void suspend() {
        state.foreground = false;
        pause();
        gyro.stop();
    }
}
