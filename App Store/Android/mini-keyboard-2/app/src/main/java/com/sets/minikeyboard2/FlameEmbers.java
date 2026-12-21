package com.sets.minikeyboard2;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;

final class FlameEmbers {

    private static final float[][] ORIGINS = {
        {.27f,.35f}, {.35f,.23f}, {.17f,.59f}, {.85f,.60f},
        {.59f,.81f}, {.46f,.85f}, {.77f,.68f}, {.67f,.71f}
    };

    private static final int EMBER_COUNT = 18;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    void draw(Canvas canvas, RectF picture, float seconds) {
        float side = picture.width();

        for (int index = 0; index < EMBER_COUNT; index++) {
            float[] origin = ORIGINS[index % ORIGINS.length];
            float lifespan = 1.7f + (index % 6) * .48f;
            float age = (seconds + index * .739f) % lifespan;
            float fraction = age / lifespan;
            float opacity = (float) Math.pow(Math.sin(Math.PI * fraction), 1.5);
            float drift = ((index % 5) - 2) * .012f;
            float x = origin[0] + drift * age
                    + .017f * (float) Math.sin(age * 2.3f + index);
            float y = origin[1] - age * (.023f + (index % 4) * .011f);
            float screenX = picture.left + x * side;
            float screenY = picture.top + y * side;
            float radius = Math.max(.45f, side * (.0032f + (index % 3) * .0009f));

            paint.setColor(Color.argb((int) (35 * opacity), 255, 30, 0));
            canvas.drawCircle(screenX, screenY, radius * 3.8f, paint);
            paint.setColor(Color.argb((int) (92 * opacity), 255, 65, 10));
            canvas.drawCircle(screenX, screenY, radius * 1.9f, paint);
            paint.setColor(Color.argb((int) (230 * opacity), 255, 200, 95));
            canvas.drawCircle(screenX, screenY, radius, paint);
        }
    }
}
