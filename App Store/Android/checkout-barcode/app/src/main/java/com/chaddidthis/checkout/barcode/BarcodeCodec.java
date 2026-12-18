package com.chaddidthis.checkout.barcode;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.MultiFormatWriter;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import java.util.EnumMap;

public final class BarcodeCodec {

    private BarcodeCodec() {}

    public static boolean isLinear(BarcodeFormat format) {
        return switch (format) {
            case CODABAR, CODE_39, CODE_93, CODE_128, EAN_8, EAN_13, ITF, UPC_A, UPC_E -> true;
            default -> false;
        };
    }

    public static BitMatrix encode(String value, BarcodeFormat format) throws WriterException {
        if (value == null || value.isEmpty()) throw new IllegalArgumentException("Empty barcode");
        EnumMap<EncodeHintType, Object> hints = new EnumMap<>(EncodeHintType.class);
        if (format == BarcodeFormat.QR_CODE || format == BarcodeFormat.AZTEC ||
                format == BarcodeFormat.PDF_417 || format == BarcodeFormat.DATA_MATRIX) {
            hints.put(EncodeHintType.CHARACTER_SET, "UTF-8");
        }
        return new MultiFormatWriter().encode(value, format, 1, 1, hints);
    }
}
