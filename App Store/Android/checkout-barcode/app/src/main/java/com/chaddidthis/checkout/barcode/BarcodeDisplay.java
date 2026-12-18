package com.chaddidthis.checkout.barcode;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.view.View;
import com.google.zxing.common.BitMatrix;

public final class BarcodeDisplay extends View {
    private final BitMatrix matrix;
    private final boolean linear;
    private final Paint ink = new Paint();

    public BarcodeDisplay(Context context, BitMatrix matrix, boolean linear) {
        super(context);
        this.matrix = matrix;
        this.linear = linear;
        ink.setColor(Color.BLACK);
        ink.setAntiAlias(false);
        setContentDescription("Saved barcode for scanning");
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        canvas.drawColor(Color.WHITE);
        int margin = Math.round(16 * getResources().getDisplayMetrics().density);
        int width = Math.max(1, getWidth() - 2 * margin);
        int height = Math.max(1, getHeight() - 2 * margin);
        int scale = Math.min(width / matrix.getWidth(), linear ? Integer.MAX_VALUE : height / matrix.getHeight());
        if (scale < 1) {
            ink.setTextSize(14 * getResources().getDisplayMetrics().scaledDensity);
            ink.setTextAlign(Paint.Align.CENTER);
            canvas.drawText("Rotate phone to fit barcode", getWidth() / 2f, getHeight() / 2f, ink);
            return;
        }
        int barcodeWidth = matrix.getWidth() * scale;
        int barcodeHeight = linear ? Math.min(height, Math.round(136 * getResources().getDisplayMetrics().density))
            : matrix.getHeight() * scale;
        int left = (getWidth() - barcodeWidth) / 2;
        int top = (getHeight() - barcodeHeight) / 2;
        for (int y = 0; y < matrix.getHeight(); y++) {
            for (int x = 0; x < matrix.getWidth(); x++) {
                if (!matrix.get(x, y)) continue;
                int barTop = linear ? top : top + y * scale;
                int barBottom = linear ? top + barcodeHeight : barTop + scale;
                canvas.drawRect(left + x * scale, barTop, left + (x + 1) * scale, barBottom, ink);
            }
        }
    }
}
