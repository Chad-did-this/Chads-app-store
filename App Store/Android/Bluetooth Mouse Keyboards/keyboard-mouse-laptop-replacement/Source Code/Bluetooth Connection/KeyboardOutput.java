package com.chad.gyromouse.connection;

import android.os.Handler;
import android.os.Looper;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;

public final class KeyboardOutput {
    public interface Target { boolean send(byte[] data); }
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ArrayDeque<byte[]> queue = new ArrayDeque<>();
    private Target target;
    private byte[] held = new byte[8];
    private int failures;
    private final Runnable drain = this::sendNext;

    public void setTarget(Target next) {
        cancel();
        target = next;
    }

    public byte[] current() { return Arrays.copyOf(held,8); }

    public void cancel() {
        handler.removeCallbacks(drain);
        queue.clear();
        failures=0;
        held=new byte[8];
        send(held);
    }

    private boolean send(byte[] data) {
        try { return target!=null && target.send(data); }
        catch(RuntimeException e) { return false; }
    }

    private void sendNext() {
        byte[] next=queue.peek();
        if(next==null || target==null) return;
        if(send(next)) {
            held=next;
            queue.remove();
            failures=0;
        } else if(++failures>=5) {
            cancel();
            return;
        }
        if(!queue.isEmpty()) handler.postDelayed(drain,14);
    }

    private boolean add(ArrayList<byte[]> reports) {
        if(target==null || queue.size()+reports.size()>12000) return false;
        boolean idle=queue.isEmpty();
        queue.addAll(reports);
        if(idle) handler.post(drain);
        return true;
    }

    private static byte[] report(int modifiers,int... keys) {
        byte[] b=new byte[8];
        b[0]=(byte)modifiers;
        for(int i=0;i<Math.min(keys.length,6);i++) b[2+i]=(byte)keys[i];
        return b;
    }

    public boolean shortcut(int modifiers,int... keys) {
        ArrayList<byte[]> batch=new ArrayList<>();
        batch.add(report(modifiers,keys));
        batch.add(new byte[8]);
        return add(batch);
    }

    public boolean type(String value) {
        ArrayList<byte[]> batch=new ArrayList<>();
        if(value.isEmpty() || value.length()>5000) return false;
        for(char c:value.toCharArray()) {
            int[] code=key(c);
            if(code==null) return false;
            batch.add(report(code[0],code[1]));
            batch.add(new byte[8]);
        }
        return add(batch);
    }

    private static int[] key(char c) {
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
