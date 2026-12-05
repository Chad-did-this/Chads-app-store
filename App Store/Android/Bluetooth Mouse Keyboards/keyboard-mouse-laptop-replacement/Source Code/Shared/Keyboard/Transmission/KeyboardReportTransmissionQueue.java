package com.chad.laptopreplacement.connection;

import android.os.Handler;
import android.os.Looper;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;

public final class KeyboardReportTransmissionQueue {
    public interface Target { boolean send(byte[] data); }
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ArrayDeque<byte[]> queue = new ArrayDeque<>();
    private Target target;
    private byte[] held = new byte[8];
    private int failures;
    private long failedBatches;
    public long failedBatches() { return failedBatches; }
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
            failedBatches++;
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


    public boolean shortcut(int modifiers,int... keys) {
        ArrayList<byte[]> batch=new ArrayList<>();
        batch.add(KeyboardHidReportEncoder.encode(modifiers,keys));
        batch.add(new byte[8]);
        return add(batch);
    }

    public boolean type(String value) {
        ArrayList<byte[]> batch=new ArrayList<>();
        if(value.isEmpty() || value.length()>5000) return false;
        for(char c:value.toCharArray()) {
            int[] code=KeyboardHidReportEncoder.key(c);
            if(code==null) return false;
            batch.add(KeyboardHidReportEncoder.encode(code[0],code[1]));
            batch.add(new byte[8]);
        }
        return add(batch);
    }

}
