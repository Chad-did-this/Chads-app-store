package com.chad.gyromouse.connection;

import java.util.Arrays;

public final class KeyboardReportCheck {
    private static void check(boolean v) { if(!v) throw new AssertionError("Keyboard encoding"); }

    public static void main(String[] args) {
        check(Arrays.equals(KeyboardReport.key('a'),new int[]{0,4}));
        check(Arrays.equals(KeyboardReport.key('A'),new int[]{2,4}));
        check(Arrays.equals(KeyboardReport.key('!'),new int[]{2,30}));
        check(Arrays.equals(KeyboardReport.encode(9,80),new byte[]{9,0,80,0,0,0,0,0}));
        check(KeyboardReport.key('é')==null);
        check(KeyboardReport.encode(0,1,2,3,4,5,6,7).length==8);
        System.out.println("PASS: keyboard characters, modifiers, shortcuts and report length");
    }
}
