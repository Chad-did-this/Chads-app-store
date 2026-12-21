package com.sets.minikeyboard;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

final class CubeOverlay {

    private static final String TAG = "MiniKeyboard";
    private final Context context;
    private final WindowManager windows;
    private final KeyboardPreferences preferences;
    private final Runnable onTap;
    private final Runnable onDismiss;
    private final Runnable onFailure;
    private final CubeGesture gesture;
    private final Bitmap artwork;
    private CubeView bubble;
    private ImageView image;
    private TextView closeTarget;
    private WindowManager.LayoutParams params;
    private ObjectAnimator floatAnimation;
    private ObjectAnimator rotateAnimation;
    private boolean windowAdded;
    private boolean pendingClick;
    private boolean closeTargetAdded;
    private int size;
    private int dragStartX;
    private int dragStartY;

    CubeOverlay(Context context, KeyboardPreferences preferences, Runnable onTap,
                Runnable onDismiss, Runnable onFailure) {
        this.context = context;
        this.preferences = preferences;
        this.onTap = onTap;
        this.onDismiss = onDismiss;
        this.onFailure = onFailure;
        windows = (WindowManager) context.getSystemService(Context.WINDOW_SERVICE);
        gesture = new CubeGesture(ViewConfiguration.get(context).getScaledTouchSlop(),
                ViewConfiguration.getLongPressTimeout());

        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inPreferredConfig = Bitmap.Config.ARGB_8888;
        options.inScaled = false;
        artwork = BitmapFactory.decodeResource(context.getResources(), R.drawable.cube_overlay, options);
    }

    @SuppressLint("RtlHardcoded")
    boolean show() {
        if (bubble != null && windowAdded) {
            return true;
        }

        if (windows == null || artwork == null) {
            Log.w(TAG, "Cube window or artwork unavailable");
            return false;
        }

        hide();
        size = dp(preferences.getSize());
        bubble = new CubeView(context);
        bubble.setClipChildren(false);
        bubble.setClipToPadding(false);
        bubble.setContentDescription(context.getString(R.string.cube_description));
        bubble.setClickable(true);
        bubble.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View view) {
            }

            @Override
            public void onViewDetachedFromWindow(View view) {
                if (bubble == view && windowAdded) {
                    windowAdded = false;
                    Log.w(TAG, "Cube window detached unexpectedly");
                    onFailure.run();
                }
            }
        });
        bubble.setOnClickListener(view -> onTap.run());

        image = new ImageView(context);
        image.setImageBitmap(artwork);
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);

        FrameLayout.LayoutParams imageParams = new FrameLayout.LayoutParams(-1, -1);
        imageParams.setMargins(dp(4), dp(4), dp(4), dp(4));
        bubble.addView(image, imageParams);
        bubble.setAlpha(preferences.getOpacity() / 100f);

        params = overlayParams(size, size, false);
        params.gravity = Gravity.TOP | Gravity.LEFT;
        placeAtSavedPosition();

        try {
            windows.addView(bubble, params);
            windowAdded = true;
        } catch (RuntimeException exception) {
            Log.w(TAG, "Unable to show cube", exception);
            hide();
            return false;
        }

        updateAnimation();
        return true;
    }

    void updateAppearance() {
        if (bubble == null || params == null) {
            return;
        }

        int newSize = dp(preferences.getSize());
        bubble.setAlpha(preferences.getOpacity() / 100f);

        if (newSize != size) {
            size = newSize;
            params.width = size;
            params.height = size;
            clampPosition();
            applyLayout();
        }

        updateAnimation();
    }

    void resetPosition() {
        if (params != null) {
            placeAtSavedPosition();
            applyLayout();
        }
    }

    void onConfigurationChanged() {
        if (params == null) {
            return;
        }

        cancelGesture();
        if (params == null) {
            return;
        }
        size = dp(preferences.getSize());
        params.width = size;
        params.height = size;
        clampPosition();
        applyLayout();
    }

    void hide() {
        gesture.cancel();
        stopAnimation();
        hideCloseTarget();

        if (bubble != null && windows != null && windowAdded) {
            windowAdded = false;
            try {
                windows.removeViewImmediate(bubble);
            } catch (RuntimeException exception) {
                Log.w(TAG, "Unable to remove cube window", exception);
            }
        }

        windowAdded = false;
        bubble = null;
        image = null;
        params = null;
    }

    private boolean handleTouch(MotionEvent event) {
        if (bubble == null || params == null) {
            return false;
        }

        float rawX = event.getRawX();
        float rawY = event.getRawY();

        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                dragStartX = params.x;
                dragStartY = params.y;
                return gesture.start(rawX, rawY, event.getEventTime(),
                        isArtworkHit(event.getX(), event.getY()));

            case MotionEvent.ACTION_POINTER_DOWN:
            case MotionEvent.ACTION_CANCEL:
                cancelGesture();
                return true;

            case MotionEvent.ACTION_MOVE:
                if (gesture.move(rawX, rawY) == CubeGesture.Result.DRAG) {
                    showCloseTarget();
                    params.x = dragStartX + Math.round(gesture.deltaX(rawX));
                    params.y = dragStartY + Math.round(gesture.deltaY(rawY));
                    clampPosition();

                    if (applyLayout()) {
                        updateCloseTarget(rawX, rawY);
                    }
                }
                return true;

            case MotionEvent.ACTION_UP:
                CubeGesture.Result result = gesture.finish(rawX, rawY, event.getEventTime(),
                        overCloseTarget(rawX, rawY));
                hideCloseTarget();

                if (result == CubeGesture.Result.DISMISS) {
                    onDismiss.run();
                } else if (result == CubeGesture.Result.DROP) {
                    preferences.savePosition(params.x, params.y);
                } else if (result == CubeGesture.Result.TAP) {
                    pendingClick = true;
                }
                return true;

            default:
                return true;
        }
    }

    private boolean isArtworkHit(float x, float y) {
        if (image == null || artwork == null) {
            return false;
        }

        float[] point = {x - image.getLeft(), y - image.getTop()};
        Matrix inverse = new Matrix();

        if (!image.getMatrix().invert(inverse)) {
            return false;
        }

        inverse.mapPoints(point);
        point[0] -= image.getPaddingLeft();
        point[1] -= image.getPaddingTop();

        if (!image.getImageMatrix().invert(inverse)) {
            return false;
        }

        inverse.mapPoints(point);

        Rect bounds = image.getDrawable().getBounds();
        if (bounds.isEmpty() || point[0] < bounds.left || point[1] < bounds.top
                || point[0] >= bounds.right || point[1] >= bounds.bottom) {
            return false;
        }

        int pixelX = (int) ((point[0] - bounds.left) * artwork.getWidth() / bounds.width());
        int pixelY = (int) ((point[1] - bounds.top) * artwork.getHeight() / bounds.height());

        pixelX = clamp(pixelX, 0, artwork.getWidth() - 1);
        pixelY = clamp(pixelY, 0, artwork.getHeight() - 1);
        return Color.alpha(artwork.getPixel(pixelX, pixelY)) >= 32;
    }

    private void cancelGesture() {
        boolean moved = gesture.isDragging();
        gesture.cancel();
        hideCloseTarget();

        if (moved && params != null) {
            params.x = dragStartX;
            params.y = dragStartY;
            clampPosition();
            applyLayout();
        }
    }

    private boolean applyLayout() {
        if (bubble == null || params == null) {
            return false;
        }

        try {
            windows.updateViewLayout(bubble, params);
            return true;
        } catch (RuntimeException exception) {
            Log.w(TAG, "Unable to update cube window", exception);
            hide();
            onFailure.run();
            return false;
        }
    }

    private void placeAtSavedPosition() {
        Rect bounds = screenBounds();
        params.x = preferences.getX(bounds.width() - size - dp(8));
        params.y = preferences.getY((int) (bounds.height() * 0.62f));
        clampPosition();
    }

    private void clampPosition() {
        Rect bounds = screenBounds();
        params.x = clamp(params.x, 0, bounds.width() - size);
        params.y = clamp(params.y, dp(10), bounds.height() - size - dp(25));
    }

    private void showCloseTarget() {
        if (closeTarget != null) {
            return;
        }

        closeTarget = new TextView(context);
        closeTarget.setText(R.string.close_symbol);
        closeTarget.setTextSize(38);
        closeTarget.setTextColor(Color.WHITE);
        closeTarget.setGravity(Gravity.CENTER);
        closeTarget.setBackground(targetBackground(false));
        closeTarget.setContentDescription(context.getString(R.string.dismiss_cube));

        WindowManager.LayoutParams targetParams = overlayParams(dp(72), dp(72), true);
        targetParams.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        targetParams.y = dp(36);

        try {
            windows.addView(closeTarget, targetParams);
            closeTargetAdded = true;
        } catch (RuntimeException exception) {
            Log.w(TAG, "Unable to show dismissal target", exception);
            closeTarget = null;
        }
    }

    private void updateCloseTarget(float x, float y) {
        if (closeTarget != null) {
            closeTarget.setBackground(targetBackground(overCloseTarget(x, y)));
        }
    }

    private boolean overCloseTarget(float x, float y) {
        if (closeTarget == null || !closeTarget.isAttachedToWindow()) {
            return false;
        }

        int[] location = new int[2];
        closeTarget.getLocationOnScreen(location);
        float centerX = location[0] + closeTarget.getWidth() / 2f;
        float centerY = location[1] + closeTarget.getHeight() / 2f;
        return CubeGesture.insideCircle(x, y, centerX, centerY, closeTarget.getWidth() / 2f);
    }

    private GradientDrawable targetBackground(boolean highlighted) {
        GradientDrawable background = new GradientDrawable();
        background.setShape(GradientDrawable.OVAL);
        background.setColor(highlighted ? Color.rgb(145, 25, 25) : Color.rgb(38, 28, 28));
        background.setStroke(dp(2), Color.rgb(224, 58, 58));
        return background;
    }

    private void hideCloseTarget() {
        if (closeTarget != null && windows != null && closeTargetAdded) {
            closeTargetAdded = false;
            try {
                windows.removeViewImmediate(closeTarget);
            } catch (RuntimeException exception) {
                Log.w(TAG, "Unable to remove dismissal target", exception);
            }
        }
        closeTargetAdded = false;
        closeTarget = null;
    }

    private WindowManager.LayoutParams overlayParams(int width, int height, boolean nonTouchable) {
        int flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN;

        if (nonTouchable) {
            flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        }

        return new WindowManager.LayoutParams(width, height,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                flags, PixelFormat.TRANSLUCENT);
    }

    private void updateAnimation() {
        if (image == null) {
            return;
        }

        if (!preferences.isAnimated()) {
            stopAnimation();
            return;
        }

        if (floatAnimation != null) {
            return;
        }

        floatAnimation = ObjectAnimator.ofFloat(image, View.TRANSLATION_Y, -dp(3), dp(3));
        floatAnimation.setDuration(1450);
        floatAnimation.setRepeatMode(ValueAnimator.REVERSE);
        floatAnimation.setRepeatCount(ValueAnimator.INFINITE);
        floatAnimation.setInterpolator(new AccelerateDecelerateInterpolator());

        rotateAnimation = ObjectAnimator.ofFloat(image, View.ROTATION, -3f, 3f);
        rotateAnimation.setDuration(2100);
        rotateAnimation.setRepeatMode(ValueAnimator.REVERSE);
        rotateAnimation.setRepeatCount(ValueAnimator.INFINITE);
        rotateAnimation.setInterpolator(new AccelerateDecelerateInterpolator());

        floatAnimation.start();
        rotateAnimation.start();
    }

    private void stopAnimation() {
        if (floatAnimation != null) {
            floatAnimation.cancel();
            floatAnimation = null;
        }

        if (rotateAnimation != null) {
            rotateAnimation.cancel();
            rotateAnimation = null;
        }

        if (image != null) {
            image.setTranslationY(0);
            image.setRotation(0);
        }
    }

    private Rect screenBounds() {
        if (Build.VERSION.SDK_INT >= 30) {
            return windows.getMaximumWindowMetrics().getBounds();
        }

        DisplayMetrics metrics = new DisplayMetrics();
        windows.getDefaultDisplay().getRealMetrics(metrics);
        return new Rect(0, 0, metrics.widthPixels, metrics.heightPixels);
    }

    private int clamp(int value, int minimum, int maximum) {
        return Math.max(minimum, Math.min(value, Math.max(minimum, maximum)));
    }

    private int dp(int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    private final class CubeView extends FrameLayout {

        CubeView(Context context) {
            super(context);
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            boolean handled = handleTouch(event);
            if (pendingClick) {
                pendingClick = false;
                performClick();
            }
            return handled;
        }

        @Override
        public boolean performClick() {
            return super.performClick();
        }
    }
}
