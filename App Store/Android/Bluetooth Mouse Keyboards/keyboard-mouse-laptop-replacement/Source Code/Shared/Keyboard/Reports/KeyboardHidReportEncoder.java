package com.chad.laptopreplacement.connection;

final class KeyboardHidReportEncoder {
    static byte[] encode(int modifiers,int... keys) {
        byte[] reportBytes=new byte[8];
        reportBytes[0]=(byte)modifiers;
        for(int i=0;i<Math.min(keys.length,6);i++) reportBytes[2+i]=(byte)keys[i];
        return reportBytes;
    }




    static int[] key(char c) {
        if(c>='a'&&c<='z') return new int[]{0,4+c-'a'};
        if(c>='A'&&c<='Z') return new int[]{2,4+c-'A'};
        if(c>='1'&&c<='9') return new int[]{0,30+c-'1'};
        if(c=='0') return new int[]{0,39};
        if(c==' ') return new int[]{0,44};
        if(c=='\n') return new int[]{0,40};
        if(c=='\t') return new int[]{0,43};
        String plain="-=[]\\;'`,./";
        String shifted="_+{}|:\"~<>?";
        int[] usages={45,46,47,48,49,51,52,53,54,55,56};
        int i=plain.indexOf(c);
        if(i>=0) return new int[]{0,usages[i]};
        i=shifted.indexOf(c);
        if(i>=0) return new int[]{2,usages[i]};
        i="!@#$%^&*()".indexOf(c);
        if(i>=0) return new int[]{2,30+i};
        return null;
    }
}
