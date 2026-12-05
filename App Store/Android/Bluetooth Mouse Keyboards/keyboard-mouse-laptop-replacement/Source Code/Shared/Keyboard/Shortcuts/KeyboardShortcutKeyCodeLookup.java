package com.chad.laptopreplacement.screen;

final class KeyboardShortcutKeyCodeLookup {
    static int usage(String v) {
        if(v.length()==1 && v.charAt(0)>='A' && v.charAt(0)<='Z') return v.charAt(0)-'A'+4;
        if(v.length()==1 && v.charAt(0)>='1' && v.charAt(0)<='9') return v.charAt(0)-'1'+30;
        if(v.equals("0")) return 39;
        if(v.equals("ENTER")) return 40;
        if(v.equals("ESC")) return 41;
        if(v.equals("TAB")) return 43;
        if(v.matches("F([1-9]|1[0-2])")) return 57+Integer.parseInt(v.substring(1));
        return 0;
    }
}
