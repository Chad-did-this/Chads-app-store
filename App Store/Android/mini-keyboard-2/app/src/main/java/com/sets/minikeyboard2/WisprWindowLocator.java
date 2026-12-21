package com.sets.minikeyboard2;

import android.graphics.Rect;
import android.graphics.Region;
import android.os.Build;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;

import java.util.List;

final class WisprWindowLocator {

    static final class Result {

        final Rect wispr = new Rect();
        final Rect keyboard = new Rect();
        boolean keyboardVisible;
        int wisprWindows;

        boolean hasBounds() {
            return wisprWindows > 0 && !wispr.isEmpty();
        }

        WisprSkinPlacement.Box wisprBox() {
            return hasBounds() ? new WisprSkinPlacement.Box(
                    wispr.left, wispr.top, wispr.right, wispr.bottom) : null;
        }
    }

    static Result locate(List<AccessibilityWindowInfo> windows) {
        Result result = new Result();

        if (windows == null) {
            return result;
        }

        for (AccessibilityWindowInfo window : windows) {
            if (window.getType() == AccessibilityWindowInfo.TYPE_INPUT_METHOD) {
                result.keyboardVisible = true;
                result.keyboard.union(bounds(window));
                continue;
            }

            int type = window.getType();
            if (type != AccessibilityWindowInfo.TYPE_SYSTEM
                    && type != AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY) {
                continue;
            }

            AccessibilityNodeInfo root;
            try {
                root = window.getRoot();
            } catch (RuntimeException exception) {
                continue;
            }

            if (root == null || !WisprSkinPlacement.isWispr(root.getPackageName())) {
                continue;
            }

            result.wisprWindows++;
            result.wispr.union(bounds(window));
        }

        return result;
    }

    private static Rect bounds(AccessibilityWindowInfo window) {
        Rect bounds = new Rect();
        window.getBoundsInScreen(bounds);

        if (Build.VERSION.SDK_INT >= 33) {
            Region region = new Region();
            window.getRegionInScreen(region);
            if (!region.isEmpty()) {
                bounds.union(region.getBounds());
            }
        }

        return bounds;
    }
}
