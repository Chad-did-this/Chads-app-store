package com.chaddidthis.checkout.barcode;

import androidx.camera.core.ImageProxy;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.DecodeHintType;
import com.google.zxing.MultiFormatReader;
import com.google.zxing.NotFoundException;
import com.google.zxing.PlanarYUVLuminanceSource;
import com.google.zxing.Result;
import com.google.zxing.common.HybridBinarizer;

import java.nio.ByteBuffer;
import java.util.EnumMap;

public final class CameraBarcodeReader {
    private final MultiFormatReader reader = new MultiFormatReader();

    public CameraBarcodeReader() {
        EnumMap<DecodeHintType, Object> hints = new EnumMap<>(DecodeHintType.class);
        hints.put(DecodeHintType.TRY_HARDER, Boolean.TRUE);
        reader.setHints(hints);
    }

    public Result read(ImageProxy image) {
        if (image.getPlanes().length == 0) return null;

        int width = image.getWidth();
        int height = image.getHeight();
        ImageProxy.PlaneProxy plane = image.getPlanes()[0];
        byte[] data = copyLuminance(plane, width, height);
        int rotation = image.getImageInfo().getRotationDegrees();

        if (rotation == 90 || rotation == 270) {
            data = rotate(data, width, height, rotation);
            int oldWidth = width;
            width = height;
            height = oldWidth;
        } else if (rotation == 180) {
            data = rotate(data, width, height, rotation);
        }

        Result result = decode(data, width, height);
        if (result != null) return result;

        return decode(rotate(data, width, height, 90), height, width);
    }

    private Result decode(byte[] data, int width, int height) {
        PlanarYUVLuminanceSource source = new PlanarYUVLuminanceSource(data, width, height, 0, 0, width, height, false);
        try {
            return reader.decodeWithState(new BinaryBitmap(new HybridBinarizer(source)));
        } catch (NotFoundException exception) {
            return null;
        } finally {
            reader.reset();
        }
    }

    private byte[] copyLuminance(ImageProxy.PlaneProxy plane, int width, int height) {
        ByteBuffer buffer = plane.getBuffer().duplicate();
        int start = buffer.position();
        int rowStride = plane.getRowStride();
        int pixelStride = plane.getPixelStride();
        byte[] data = new byte[width * height];

        for (int y = 0; y < height; y++) {
            int row = start + y * rowStride;
            if (pixelStride == 1) {
                buffer.position(row);
                buffer.get(data, y * width, width);
            } else {
                for (int x = 0; x < width; x++) {
                    data[y * width + x] = buffer.get(row + x * pixelStride);
                }
            }
        }
        return data;
    }

    static byte[] rotate(byte[] source, int width, int height, int rotation) {
        byte[] output = new byte[source.length];

        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int target;
                if (rotation == 90) {
                    target = x * height + (height - 1 - y);
                } else if (rotation == 180) {
                    target = (height - 1 - y) * width + (width - 1 - x);
                } else if (rotation == 270) {
                    target = (width - 1 - x) * height + y;
                } else {
                    target = y * width + x;
                }
                output[target] = source[y * width + x];
            }
        }
        return output;
    }
}
