package com.chad.laptopreplacement.connection;

import java.util.ArrayList;
import java.util.List;

final class KeyboardReportBatchEncoder {
    private static final int MAXIMUM_TEXT_LENGTH = 5000;





    static List<byte[]> shortcut(int modifiers,int... keys) {
        List<byte[]> reports = new ArrayList<>(2);
        reports.add(KeyboardHidReportEncoder.encode(modifiers,keys));
        reports.add(new byte[8]);
        return reports;
    }





    static List<byte[]> text(String value) {
        if (value == null || value.isEmpty() || value.length() > MAXIMUM_TEXT_LENGTH) return null;

        List<byte[]> reports = new ArrayList<>(value.length()*2);

        for (int index = 0; index < value.length(); index++) {
            int[] key = KeyboardHidReportEncoder.key(value.charAt(index));
            if (key == null) return null;

            reports.add(KeyboardHidReportEncoder.encode(key[0],key[1]));
            reports.add(new byte[8]);
        }

        return reports;
    }
}
