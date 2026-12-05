package com.chad.laptopreplacement.connection;

import java.util.Arrays;

public final class KeyboardHidReportEncodingCheck {
    private static void check(boolean v) { if(!v) throw new AssertionError("Keyboard encoding"); }

    public static void main(String[] args) {
        check(Arrays.equals(KeyboardHidReportEncoder.key('a'),new int[]{0,4}));
        check(Arrays.equals(KeyboardHidReportEncoder.key('A'),new int[]{2,4}));
        check(Arrays.equals(KeyboardHidReportEncoder.key('!'),new int[]{2,30}));
        check(Arrays.equals(KeyboardHidReportEncoder.encode(9,80),new byte[]{9,0,80,0,0,0,0,0}));
        check(KeyboardHidReportEncoder.key('é')==null);
        check(KeyboardHidReportEncoder.encode(0,1,2,3,4,5,6,7).length==8);
        System.out.println("PASS: keyboard characters, modifiers, shortcuts and report length");
    }
}
