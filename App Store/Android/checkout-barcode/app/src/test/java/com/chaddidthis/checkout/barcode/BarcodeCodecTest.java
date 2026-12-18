package com.chaddidthis.checkout.barcode;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.BinaryBitmap;
import com.google.zxing.MultiFormatReader;
import com.google.zxing.RGBLuminanceSource;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.common.HybridBinarizer;
import org.junit.Test;
import static org.junit.Assert.*;

public class BarcodeCodecTest {

    @Test
    public void staticTextBarcodeRoundTrips() throws Exception {
        check("TEST-123456789", BarcodeFormat.CODE_128);
        check("12345670", BarcodeFormat.EAN_8);
        check("012345678905", BarcodeFormat.UPC_A);
        check("4006381333931", BarcodeFormat.EAN_13);
        check("STATIC-LOYALTY-1234", BarcodeFormat.QR_CODE);
        check("STATIC-LOYALTY-5678", BarcodeFormat.DATA_MATRIX);
    }

    @Test
    public void formatsAreClassified() {
        assertTrue(BarcodeCodec.isLinear(BarcodeFormat.CODE_128));
        assertTrue(BarcodeCodec.isLinear(BarcodeFormat.UPC_A));
        assertFalse(BarcodeCodec.isLinear(BarcodeFormat.QR_CODE));
        assertFalse(BarcodeCodec.isLinear(BarcodeFormat.DATA_MATRIX));
    }

    @Test(expected = IllegalArgumentException.class)
    public void emptyCodeIsRejected() throws Exception {
        BarcodeCodec.encode("", BarcodeFormat.CODE_128);
    }

    private void check(String input, BarcodeFormat format) throws Exception {
        BitMatrix matrix = BarcodeCodec.encode(input, format);
        int scale = 4;
        int padding = 20;
        int contentHeight = BarcodeCodec.isLinear(format) ? 100 : matrix.getHeight() * scale;
        int width = matrix.getWidth() * scale + 2 * padding;
        int height = contentHeight + 2 * padding;
        int[] pixels = new int[width * height];
        java.util.Arrays.fill(pixels, 0xffffffff);
        for (int y = padding; y < height - padding; y++) {
            for (int x = padding; x < width - padding; x++) {
                int row = BarcodeCodec.isLinear(format) ? 0 : (y - padding) / scale;
                if (matrix.get((x - padding) / scale, row)) pixels[y * width + x] = 0xff000000;
            }
        }
        String decoded = new MultiFormatReader().decode(new BinaryBitmap(
            new HybridBinarizer(new RGBLuminanceSource(width, height, pixels)))).getText();
        if (format == BarcodeFormat.UPC_A && decoded.length() == 13 && decoded.startsWith("0")) {
            decoded = decoded.substring(1);
        }
        assertEquals(input, decoded);
    }
}
