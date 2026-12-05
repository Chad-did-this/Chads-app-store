package com.chad.laptopreplacement.connection;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

public final class KeyboardReportTransmissionQueueCheck {
    public static void main(String[] args) throws Exception {
        checkBackgroundSubmissionAndCancel();
        checkTargetSwitch();
        checkRetryAndRelease();
        checkTypingOrder();
        System.out.println("PASS: background keyboard transmission, nonblocking cancellation, target isolation, ordered typing and failure recovery");
    }





    private static void require(boolean condition,String message) {
        if (!condition) throw new AssertionError(message);
    }





    private static void checkBackgroundSubmissionAndCancel() throws Exception {
        KeyboardReportTransmissionQueue queue = new KeyboardReportTransmissionQueue();
        ExecutorService caller = Executors.newSingleThreadExecutor();
        CountDownLatch initialNeutral = new CountDownLatch(1);
        CountDownLatch pressStarted = new CountDownLatch(1);
        CountDownLatch unblock = new CountDownLatch(1);
        CountDownLatch released = new CountDownLatch(1);
        List<Integer> accepted = Collections.synchronizedList(new ArrayList<>());
        Thread originalCaller = Thread.currentThread();

        try {
            queue.setTarget(report -> {
                require(Thread.currentThread() != originalCaller,"Bluetooth ran on caller");
                int key = report[2] & 255;

                if (key == 4) {
                    pressStarted.countDown();
                    try {
                        if (!unblock.await(3,TimeUnit.SECONDS)) return false;
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                        return false;
                    }
                }

                accepted.add(key);
                if (key == 0) {
                    initialNeutral.countDown();
                    if (pressStarted.getCount() == 0) released.countDown();
                }
                return true;
            });

            require(initialNeutral.await(3,TimeUnit.SECONDS),"Initial neutral missing");
            require(queue.type("ab"),"Text rejected");
            require(pressStarted.await(3,TimeUnit.SECONDS),"Press did not start");

            caller.submit(() -> {
                require(queue.shortcut(1,46),"Shortcut not queued during blocked send");
                queue.current();
                queue.cancel();
            }).get(500,TimeUnit.MILLISECONDS);

            unblock.countDown();
            require(released.await(3,TimeUnit.SECONDS),"Cancel did not release in-flight key");
            require(accepted.equals(Arrays.asList(0,4,0)),"Cancelled keys escaped: "+accepted);
        } finally {
            unblock.countDown();
            caller.shutdownNow();
            queue.close();
        }
    }





    private static void checkTargetSwitch() throws Exception {
        KeyboardReportTransmissionQueue queue = new KeyboardReportTransmissionQueue();
        CountDownLatch oldStarted = new CountDownLatch(1);
        CountDownLatch unblock = new CountDownLatch(1);
        CountDownLatch completed = new CountDownLatch(1);
        List<Integer> oldKeys = Collections.synchronizedList(new ArrayList<>());
        List<Integer> newKeys = Collections.synchronizedList(new ArrayList<>());

        try {
            queue.setTarget(report -> {
                int key = report[2]&255;
                if (key == 4) {
                    oldStarted.countDown();
                    try {
                        if (!unblock.await(3,TimeUnit.SECONDS)) return false;
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                        return false;
                    }
                }
                oldKeys.add(key);
                return true;
            });

            require(queue.type("ab"),"Old text rejected");
            require(oldStarted.await(3,TimeUnit.SECONDS),"Old target did not start");

            queue.setTarget(report -> {
                int key = report[2]&255;
                newKeys.add(key);
                if (newKeys.size()==3) completed.countDown();
                return true;
            });

            require(queue.type("c"),"New text rejected");
            unblock.countDown();
            require(completed.await(3,TimeUnit.SECONDS),"New target did not drain");
            require(oldKeys.equals(Arrays.asList(0,4,0)),"Old target retained pending input: "+oldKeys);
            require(newKeys.equals(Arrays.asList(0,6,0)),"Old input leaked onto new target: "+newKeys);
        } finally {
            unblock.countDown();
            queue.close();
        }
    }





    private static void checkRetryAndRelease() throws Exception {
        KeyboardReportTransmissionQueue queue = new KeyboardReportTransmissionQueue();
        AtomicInteger rejectedPresses = new AtomicInteger();
        CountDownLatch recovered = new CountDownLatch(1);
        CountDownLatch fresh = new CountDownLatch(1);

        try {
            queue.setTarget(report -> {
                int key = report[2]&255;

                if (key == 4) {
                    rejectedPresses.incrementAndGet();
                    return false;
                }

                if (key == 0 && rejectedPresses.get() == 5) recovered.countDown();
                if (key == 6) fresh.countDown();
                return true;
            });

            require(queue.type("ab"),"Failing batch rejected early");
            require(recovered.await(3,TimeUnit.SECONDS),"Failure did not trigger neutral release");
            require(queue.failedBatches()==1,"Failed batch count");
            require(queue.type("c"),"Fresh input rejected");
            require(fresh.await(3,TimeUnit.SECONDS),"Fresh input did not resume after failure");
            require(rejectedPresses.get()==5,"Unbounded retry");
        } finally {
            queue.close();
        }
    }





    private static void checkTypingOrder() throws Exception {
        KeyboardReportTransmissionQueue queue = new KeyboardReportTransmissionQueue();
        List<String> reports = Collections.synchronizedList(new ArrayList<>());
        CountDownLatch delivered = new CountDownLatch(7);

        try {
            queue.setTarget(report -> {
                reports.add((report[0]&255)+":"+(report[2]&255));
                delivered.countDown();
                return true;
            });

            require(queue.type("aB"),"Text rejected");
            require(queue.shortcut(1,46),"Shortcut rejected");
            require(delivered.await(3,TimeUnit.SECONDS),"Reports missing");
            require(reports.equals(Arrays.asList("0:0","0:4","0:0","2:5","0:0","1:46","0:0")),
                    "Keyboard ordering changed: "+reports);
        } finally {
            queue.close();
        }
    }
}
