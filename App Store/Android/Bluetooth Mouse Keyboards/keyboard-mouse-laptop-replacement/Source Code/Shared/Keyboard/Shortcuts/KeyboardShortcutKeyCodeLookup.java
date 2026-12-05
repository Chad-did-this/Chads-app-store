package com.chad.laptopreplacement.screen;

final class KeyboardShortcutKeyCodeLookup {
    static int usage(String keyName) {
        if(keyName.length()==1 && keyName.charAt(0)>='A' && keyName.charAt(0)<='Z') return keyName.charAt(0)-'A'+4;
        if(keyName.length()==1 && keyName.charAt(0)>='1' && keyName.charAt(0)<='9') return keyName.charAt(0)-'1'+30;
        if(keyName.equals("0")) return 39;
        if(keyName.equals("ENTER")) return 40;
        if(keyName.equals("ESC")) return 41;
        if(keyName.equals("TAB")) return 43;
        if(keyName.matches("F([1-9]|1[0-2])")) return 57+Integer.parseInt(keyName.substring(1));
        return 0;
    }
}
