package com.chaddidthis.checkout.barcode;

import org.junit.Test;
import static org.junit.Assert.assertArrayEquals;

public class CameraBarcodeReaderTest {

    @Test
    public void rotateRectangularFrame() {
        byte[] source = {1, 2, 3, 4, 5, 6};
        assertArrayEquals(new byte[]{4, 1, 5, 2, 6, 3}, CameraBarcodeReader.rotate(source, 3, 2, 90));
        assertArrayEquals(new byte[]{6, 5, 4, 3, 2, 1}, CameraBarcodeReader.rotate(source, 3, 2, 180));
        assertArrayEquals(new byte[]{3, 6, 2, 5, 1, 4}, CameraBarcodeReader.rotate(source, 3, 2, 270));
    }
}
