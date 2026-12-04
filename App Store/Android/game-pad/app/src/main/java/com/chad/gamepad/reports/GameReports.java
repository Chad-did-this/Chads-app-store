package com.chad.gamepad.reports;

import java.util.Arrays;
import java.util.Set;
import java.util.TreeSet;

public final class GameReports {
    public static final int KEYBOARD = 1;
    public static final int MOUSE = 2;
    public static final byte[] KEYBOARD_DESCRIPTOR = bytes(
        0x05,0x01,0x09,0x06,0xA1,0x01,0x85,KEYBOARD,
        0x05,0x07,0x19,0xE0,0x29,0xE7,0x15,0x00,0x25,0x01,
        0x75,0x01,0x95,0x08,0x81,0x02,0x75,0x08,0x95,0x01,0x81,0x03,
        0x75,0x08,0x95,0x06,0x15,0x00,0x25,0x65,0x05,0x07,0x19,0x00,0x29,0x65,0x81,0x00,
        0x05,0x08,0x19,0x01,0x29,0x05,0x75,0x01,0x95,0x05,0x91,0x02,
        0x75,0x03,0x95,0x01,0x91,0x03,0xC0);
    public static final byte[] MOUSE_DESCRIPTOR = bytes(
        0x05,0x01,0x09,0x02,0xA1,0x01,0x85,MOUSE,0x09,0x01,0xA1,0x00,
        0x05,0x09,0x19,0x01,0x29,0x03,0x15,0x00,0x25,0x01,
        0x95,0x03,0x75,0x01,0x81,0x02,0x95,0x01,0x75,0x05,0x81,0x03,
        0x05,0x01,0x09,0x30,0x09,0x31,0x09,0x38,0x15,0x81,0x25,0x7F,
        0x75,0x08,0x95,0x03,0x81,0x06,0xC0,0xC0);

    public static final byte[] DESCRIPTOR = combine();

    // A standalone keyboard uses an unnumbered report in report protocol.
    // Bluetooth HID boot protocol uses the standard keyboard report ID 1.
    public static final byte[] STANDALONE_KEYBOARD_DESCRIPTOR = standaloneKeyboardDescriptor();

    private static byte[] standaloneKeyboardDescriptor() {
        byte[] descriptor=new byte[KEYBOARD_DESCRIPTOR.length-2];
        System.arraycopy(KEYBOARD_DESCRIPTOR,0,descriptor,0,6);
        System.arraycopy(KEYBOARD_DESCRIPTOR,8,descriptor,6,KEYBOARD_DESCRIPTOR.length-8);
        return descriptor;
    }

    public static int wireId(int reportId,boolean keyboardOnly,boolean boot) {
        if(keyboardOnly && reportId==MOUSE) return -1;
        return keyboardOnly && !boot ? 0 : reportId;
    }

    public static int logicalId(int wireId,boolean keyboardOnly,boolean boot) {
        if(keyboardOnly) return wireId==wireId(KEYBOARD,true,boot)?KEYBOARD:-1;
        return wireId==KEYBOARD||wireId==MOUSE?wireId:-1;
    }

    private static byte[] combine() {
        byte[] result=Arrays.copyOf(KEYBOARD_DESCRIPTOR,KEYBOARD_DESCRIPTOR.length+MOUSE_DESCRIPTOR.length);
        System.arraycopy(MOUSE_DESCRIPTOR,0,result,KEYBOARD_DESCRIPTOR.length,MOUSE_DESCRIPTOR.length);
        return result;
    }

    private static byte[] bytes(int... values) {
        byte[] result=new byte[values.length];
        for(int i=0;i<values.length;i++) result[i]=(byte)values[i];
        return result;
    }

    public static byte[] keyboard(Set<Integer> keys) {
        byte[] report=new byte[8];
        int index=2;
        for(int key:new TreeSet<>(keys)) {
            if(key>=224 && key<=231) report[0]|=(byte)(1<<(key-224));
            else if(key>=4 && key<=101) {
                if(index<8) report[index++]=(byte)key;
                else { Arrays.fill(report,2,8,(byte)1); break; }
            }
        }
        // Modifier bits are independent of the six ordinary key slots.
        for(int key:keys) if(key>=224 && key<=231) report[0]|=(byte)(1<<(key-224));
        return report;
    }

    public static int clamp(int value) { return Math.max(-127,Math.min(127,value)); }

    public static byte[] mouse(int buttons,int dx,int dy,int wheel) {
        return bytes(buttons&7,clamp(dx),clamp(dy),clamp(wheel));
    }
}
