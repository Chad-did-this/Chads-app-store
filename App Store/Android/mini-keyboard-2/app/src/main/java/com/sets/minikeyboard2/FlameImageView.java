package com.sets.minikeyboard2;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.RectF;
import android.os.Build;
import android.os.SystemClock;
import android.util.Log;
import android.view.View;
import android.widget.ImageView;

final class FlameImageView extends ImageView {

    private static final long FRAME_INTERVAL_MS = 33;
    private final RectF picture = new RectF();
    private final FlameEmbers embers = new FlameEmbers();
    private FlameShader shader;
    private boolean animated;
    private long animationStart;

    FlameImageView(Context context, Bitmap artwork) {
        super(context);
        setImageBitmap(artwork);
        setScaleType(ScaleType.FIT_CENTER);

        if (Build.VERSION.SDK_INT >= 33) {
            try {
                shader = new FlameShader(artwork);
            } catch (RuntimeException error) {
                Log.w("MiniKeyboard", "Flame shader unavailable; using ember animation", error);
            }
        }
    }

    void setAnimated(boolean enabled) {
        if (animated == enabled) {
            return;
        }

        animated = enabled;
        animationStart = SystemClock.uptimeMillis();
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (!animated || getDrawable() == null) {
            super.onDraw(canvas);
            return;
        }

        float width = getWidth() - getPaddingLeft() - getPaddingRight();
        float height = getHeight() - getPaddingTop() - getPaddingBottom();
        float side = Math.min(width, height);
        float left = getPaddingLeft() + (width - side) / 2f;
        float top = getPaddingTop() + (height - side) / 2f;

        if (side <= 0) {
            super.onDraw(canvas);
            return;
        }

        picture.set(left, top, left + side, top + side);
        float seconds = ((SystemClock.uptimeMillis() - animationStart) % 600000L) / 1000f;

        boolean rendered = false;

        if (Build.VERSION.SDK_INT >= 33 && shader != null && canvas.isHardwareAccelerated()) {
            try {
                shader.draw(canvas, picture, seconds);
                rendered = true;
            } catch (RuntimeException error) {
                Log.w("MiniKeyboard", "Flame rendering failed; using ember animation", error);
                shader = null;
            }
        }

        if (!rendered) {
            super.onDraw(canvas);
        }

        embers.draw(canvas, picture, seconds);

        if (isAttachedToWindow() && isShown() && getWindowVisibility() == View.VISIBLE) {
            postInvalidateDelayed(FRAME_INTERVAL_MS);
        }
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);

        if (animated && visibility == View.VISIBLE) {
            invalidate();
        }
    }
}
