package com.sets.minikeyboard2;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;

final class SwordMesh {

    private static final int GRID = 32;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final float[] vertices = new float[(GRID + 1) * (GRID + 1) * 2];

    void draw(Canvas canvas, Bitmap artwork, RectF picture, SwordMotion.Pose pose) {
        float side = picture.width();
        float sin = (float) Math.sin(pose.angle);
        float cos = (float) Math.cos(pose.angle);
        int next = 0;

        for (int row = 0; row <= GRID; row++) {
            float y = row / (float) GRID;

            for (int column = 0; column <= GRID; column++) {
                float x = column / (float) GRID;
                float weight = SwordMotion.swordWeight(x, y);
                float localX = x - SwordMotion.PIVOT_X;
                float localY = y - SwordMotion.PIVOT_Y;
                float movedX = SwordMotion.PIVOT_X + localX * cos - localY * sin + pose.dx;
                float movedY = SwordMotion.PIVOT_Y + localX * sin + localY * cos + pose.dy;

                vertices[next++] = picture.left + side * (x + (movedX - x) * weight);
                vertices[next++] = picture.top + side * (y + (movedY - y) * weight);
            }
        }

        canvas.drawBitmapMesh(artwork, GRID, GRID, vertices, 0, null, 0, paint);
    }
}
