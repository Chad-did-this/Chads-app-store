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
    private final SwordMesh mesh = new SwordMesh();
    private final Bitmap artwork;
    private final PixelFxSprites sprites;
    private FlameShader shader;
    private boolean animated;
    private long animationStart;
    private long actionStart = -1;
    private Runnable pendingAction;

    private final Runnable finishAction = () -> {
        Runnable action = pendingAction;
        pendingAction = null;
        actionStart = -1;

        if (action != null && isAttachedToWindow()) {
            action.run();
        }
    };

    FlameImageView(Context context, Bitmap artwork) {
        super(context);
        this.artwork = artwork;
        sprites = new PixelFxSprites(context);
        setImageBitmap(artwork);
        setScaleType(ScaleType.FIT_CENTER);

        if (Build.VERSION.SDK_INT >= 33) {
            try {
                shader = new FlameShader(artwork);
            } catch (RuntimeException error) {
                Log.w("MiniKeyboard2", "Shader unavailable; using animated sword mesh", error);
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

    void playSlash(Runnable action) {
        if (pendingAction != null) {
            return;
        }

        if (!animated || !isAttachedToWindow()) {
            action.run();
            return;
        }

        actionStart = SystemClock.uptimeMillis();
        pendingAction = action;
        invalidate();
        postDelayed(finishAction, SwordMotion.SWING_MS);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (!animated || artwork == null) {
            super.onDraw(canvas);
            return;
        }

        float width = getWidth() - getPaddingLeft() - getPaddingRight();
        float height = getHeight() - getPaddingTop() - getPaddingBottom();
        float side = Math.min(width, height);
        float left = getPaddingLeft() + (width - side) / 2f;
        float top = getPaddingTop() + (height - side) / 2f;

        if (side <= 0) {
            return;
        }

        picture.set(left, top, left + side, top + side);
        long now = SystemClock.uptimeMillis();
        long elapsed = (now - animationStart) % 600000L;
        float seconds = elapsed / 1000f;
        float progress = actionStart < 0 ? 0f : SwordMotion.phase(now - actionStart);
        SwordMotion.Pose pose = SwordMotion.pose(elapsed, progress);
        boolean rendered = false;

        if (Build.VERSION.SDK_INT >= 33 && shader != null && canvas.isHardwareAccelerated()) {
            try {
                shader.draw(canvas, picture, seconds, pose);
                rendered = true;
            } catch (RuntimeException error) {
                Log.w("MiniKeyboard2", "Shader failed; using animated sword mesh", error);
                shader = null;
            }
        }

        if (!rendered) {
            mesh.draw(canvas, artwork, picture, pose);
        }

        sprites.drawFlames(canvas, picture, elapsed);
        embers.draw(canvas, picture, seconds);

        if (actionStart >= 0) {
            sprites.drawSlash(canvas, picture, progress);
        }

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

    @Override
    protected void onDetachedFromWindow() {
        removeCallbacks(finishAction);
        pendingAction = null;
        actionStart = -1;
        super.onDetachedFromWindow();
    }
}
