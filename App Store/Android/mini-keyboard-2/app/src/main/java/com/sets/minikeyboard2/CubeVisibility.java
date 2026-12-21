package com.sets.minikeyboard2;

final class CubeVisibility {

    private CubeVisibility() {
    }

    static boolean shouldShow(boolean selected, boolean permission, boolean enabled,
                              boolean persistent, boolean inputViewActive) {
        return selected && permission && enabled && (persistent || inputViewActive);
    }
}
