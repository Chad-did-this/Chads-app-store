package com.sets.minikeyboard2;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;

final class PixelFxSprites {

    private final Bitmap flame;
    private final Bitmap slash;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Rect source = new Rect();
    private final RectF destination = new RectF();

    PixelFxSprites(Context context) {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inScaled = false;
        options.inPreferredConfig = Bitmap.Config.ARGB_8888;
        flame = BitmapFactory.decodeResource(context.getResources(), R.drawable.px_spirit_flame, options);
        slash = BitmapFactory.decodeResource(context.getResources(), R.drawable.px_sword_slash, options);
    }

    void drawFlames(Canvas canvas, RectF picture, long elapsed) {
        if (flame == null) {
            return;
        }

        int step = SwordMotion.loopFrame(elapsed, 45, 3000);
        drawFlame(canvas, picture, step, .01f, .15f, .36f, .67f, -17f, 212);
        drawFlame(canvas, picture, (step + 19) % 45, .65f, .27f, .99f, .77f, 19f, 200);
        drawFlame(canvas, picture, (step + 31) % 45, .28f, .47f, .66f, .97f, -12f, 188);
    }

    private void drawFlame(Canvas canvas, RectF picture, int frame, float x0, float y0,
                           float x1, float y1, float rotation, int alpha) {
        source.set((frame % 9) * 80, (frame / 9) * 124,
                (frame % 9 + 1) * 80, (frame / 9 + 1) * 124);
        position(picture, x0, y0, x1, y1);
        paint.setAlpha(alpha);
        int save = canvas.save();
        canvas.rotate(rotation, destination.centerX(), destination.centerY());
        canvas.drawBitmap(flame, source, destination, paint);
        canvas.restoreToCount(save);
        paint.setAlpha(255);
    }

    void drawSlash(Canvas canvas, RectF picture, float progress) {
        if (slash == null || progress >= 1f) {
            return;
        }

        int frame = SwordMotion.actionFrame(progress, 15);
        int col = frame % 5;
        int row = frame / 5;
        source.set(col * 136, row * 104, (col + 1) * 136, (row + 1) * 104);
        position(picture, .14f, .14f, .99f, .85f);
        paint.setAlpha(235);
        canvas.drawBitmap(slash, source, destination, paint);
        paint.setAlpha(255);
    }

    private void position(RectF picture, float x0, float y0, float x1, float y1) {
        float side = picture.width();
        destination.set(picture.left + side * x0, picture.top + side * y0,
                picture.left + side * x1, picture.top + side * y1);
    }
}
