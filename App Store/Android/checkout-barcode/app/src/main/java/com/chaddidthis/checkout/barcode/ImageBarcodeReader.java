package com.chaddidthis.checkout.barcode;

import android.content.ContentResolver;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.net.Uri;
import com.google.zxing.BinaryBitmap;
import com.google.zxing.DecodeHintType;
import com.google.zxing.MultiFormatReader;
import com.google.zxing.NotFoundException;
import com.google.zxing.RGBLuminanceSource;
import com.google.zxing.Result;
import com.google.zxing.common.HybridBinarizer;
import java.io.IOException;
import java.io.InputStream;
import java.util.EnumMap;

public final class ImageBarcodeReader {

    private ImageBarcodeReader() {}

    public static Result read(ContentResolver resolver, Uri uri) throws IOException, NotFoundException {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        try (InputStream in = resolver.openInputStream(uri)) {
            BitmapFactory.decodeStream(in, null, options);
        }
        options.inSampleSize = 1;
        while (Math.max(options.outHeight, options.outWidth) / options.inSampleSize > 2400) {
            options.inSampleSize *= 2;
        }
        options.inJustDecodeBounds = false;
        Bitmap image;
        try (InputStream in = resolver.openInputStream(uri)) {
            image = BitmapFactory.decodeStream(in, null, options);
        }
        if (image == null) throw new IOException("Image could not be opened");

        try {
            for (int angle = 0; angle < 360; angle += 90) {
                Matrix rotation = new Matrix();
                rotation.postRotate(angle);
                Bitmap rotated = angle == 0 ? image : Bitmap.createBitmap(image, 0, 0, image.getWidth(), image.getHeight(), rotation, false);
                try {
                    return decode(rotated);
                } catch (NotFoundException ignored) {
                } finally {
                    if (rotated != image) rotated.recycle();
                }
            }
        } finally {
            image.recycle();
        }
        throw NotFoundException.getNotFoundInstance();
    }

    private static Result decode(Bitmap image) throws NotFoundException {
        int width = image.getWidth();
        int height = image.getHeight();
        int[] pixels = new int[width * height];
        image.getPixels(pixels, 0, width, 0, 0, width, height);
        RGBLuminanceSource source = new RGBLuminanceSource(width, height, pixels);
        MultiFormatReader reader = new MultiFormatReader();
        EnumMap<DecodeHintType, Object> hints = new EnumMap<>(DecodeHintType.class);
        hints.put(DecodeHintType.TRY_HARDER, Boolean.TRUE);
        return reader.decode(new BinaryBitmap(new HybridBinarizer(source)), hints);
    }
}
