package com.chaddidthis.checkout.storage;

import com.google.zxing.BarcodeFormat;

public final class SavedBarcode {
    public final String id;
    public final String name;
    public final String value;
    public final BarcodeFormat format;

    public SavedBarcode(String id, String name, String value, BarcodeFormat format) {
        this.id = id;
        this.name = name;
        this.value = value;
        this.format = format;
    }
}
