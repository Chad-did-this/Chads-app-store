package com.sets.minikeyboard2;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Insets;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.os.Build;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;

final class WisprSkinOverlay {

    private final Context context;
    private final WindowManager windows;
    private final Bitmap artwork;
    private FlameImageView image;
    private WindowManager.LayoutParams params;

    WisprSkinOverlay(Context context) {
        this.context = context;
        windows = (WindowManager) context.getSystemService(Context.WINDOW_SERVICE);

        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inScaled = false;
        options.inPreferredConfig = Bitmap.Config.ARGB_8888;
        artwork = BitmapFactory.decodeResource(context.getResources(), R.drawable.cube_overlay, options);
    }

    WisprSkinPlacement.Box availableArea(Rect keyboard) {
        if (windows == null) {
            return null;
        }

        Rect screen;
        int left = dp(8);
        int right = dp(8);
        int top = dp(24);
        int bottom = dp(24);

        if (Build.VERSION.SDK_INT >= 30) {
            android.view.WindowMetrics metrics = windows.getMaximumWindowMetrics();
            screen = metrics.getBounds();
            Insets bars = metrics.getWindowInsets().getInsetsIgnoringVisibility(
                    WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            left = Math.max(left, bars.left);
            right = Math.max(right, bars.right);
            top = Math.max(top, bars.top);
            bottom = Math.max(bottom, bars.bottom);
        } else {
            DisplayMetrics metrics = new DisplayMetrics();
            windows.getDefaultDisplay().getRealMetrics(metrics);
            screen = new Rect(0, 0, metrics.widthPixels, metrics.heightPixels);
        }

        int bottomEdge = screen.bottom - bottom;
        if (keyboard != null && !keyboard.isEmpty()) {
            bottomEdge = Math.min(bottomEdge, keyboard.top - dp(6));
        }

        return new WisprSkinPlacement.Box(screen.left + left, screen.top + top,
                screen.right - right, bottomEdge);
    }

    boolean show(WisprSkinPlacement.Box box, KeyboardPreferences preferences) {
        if (box == null || !box.valid() || windows == null || artwork == null) {
            hide();
            return false;
        }

        if (image == null) {
            image = new FlameImageView(context, artwork);
            image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            image.setClickable(false);
            image.setFocusable(false);
            image.setAlpha(preferences.getOpacity() / 100f);
            params = new WindowManager.LayoutParams(box.width(), box.height(),
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                            | WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                            | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
                    PixelFormat.TRANSLUCENT);
            params.gravity = Gravity.TOP | Gravity.LEFT;
            params.x = box.left;
            params.y = box.top;
            params.setTitle("Mini Keyboard Wispr sword decoration");
            if (Build.VERSION.SDK_INT >= 30) {
                params.layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
            }

            try {
                windows.addView(image, params);
            } catch (RuntimeException exception) {
                hide();
                return false;
            }
        } else if (params.x != box.left || params.y != box.top
                || params.width != box.width() || params.height != box.height()) {
            params.x = box.left;
            params.y = box.top;
            params.width = box.width();
            params.height = box.height();

            try {
                windows.updateViewLayout(image, params);
            } catch (RuntimeException exception) {
                hide();
                return false;
            }
        }

        image.setAlpha(preferences.getOpacity() / 100f);
        image.setAnimated(preferences.isAnimated());
        return true;
    }

    void hide() {
        FlameImageView old = image;
        image = null;
        params = null;

        if (old == null) {
            return;
        }

        old.setAnimated(false);
        try {
            windows.removeViewImmediate(old);
        } catch (RuntimeException ignored) {
        }
    }

    int dp(int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
