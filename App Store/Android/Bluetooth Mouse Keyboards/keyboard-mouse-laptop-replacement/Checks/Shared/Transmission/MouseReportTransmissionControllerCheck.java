import com.chad.laptopreplacement.transmission.MouseReportTransmissionController;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

public final class MouseReportTransmissionControllerCheck {
    private static void require(boolean result, String reason) {
        if (!result) throw new AssertionError(reason);
    }

    public static void main(String[] args) throws Exception {
        checkOrdering();
        checkOverload();
        checkMovementBeyondOldLimit();
        checkRate(30);
        checkRate(60);
        checkRate(90);
        for (int rate = 120; rate <= 240; rate += 20) {
            checkRate(rate);
        }
        checkRejectedRelease();
        checkRepeatedReleaseFailureWithFreshMovement();
        checkSlowSubmission();
        checkDiscardInFlightRemainder();
        checkButtonStateOrdering();
        checkNavigationReset();
        checkFailureLimit();
        checkPanQueue();
    }

    private static void checkOrdering() throws Exception {
        MouseReportTransmissionController output = new MouseReportTransmissionController();
        List<String> reports = Collections.synchronizedList(new ArrayList<>());
        CountDownLatch delivered = new CountDownLatch(7);
        try {
            output.setTarget((buttons,x,y,wheel) -> {
                reports.add(buttons + ":" + x + ":" + y + ":" + wheel);
                delivered.countDown();
                return true;
            });
            output.enqueue(1,0,0,0,true);
            output.enqueue(1,200,-130,0,false);
            output.enqueue(0,0,0,0,true);
            output.enqueue(2,0,0,0,true);
            output.enqueue(0,0,0,0,true);
            output.enqueue(0,0,0,-1,false);
            require(delivered.await(5,TimeUnit.SECONDS),"Reports did not arrive");
            require(reports.equals(Arrays.asList("1:0:0:0","1:127:-127:0","1:73:-3:0",
                    "0:0:0:0","2:0:0:0","0:0:0:0","0:0:0:-1")),"Drag, click or scroll report ordering");
            output.releaseAndClear();
            require(reports.get(reports.size()-1).equals("0:0:0:0"),"Release before disconnect");
            int count = reports.size();
            output.enqueue(1,0,0,0,true);
            require(reports.size()==count,"Disconnected output");
            System.out.println("PASS: ordered drag, split movement, click, scroll and release");
        } finally {
            output.close();
        }
    }

    private static void checkOverload() throws Exception {
        MouseReportTransmissionController output = new MouseReportTransmissionController();
        output.setReportRate(240);
        List<String> reports = Collections.synchronizedList(new ArrayList<>());
        CountDownLatch firstSend = new CountDownLatch(1);
        CountDownLatch resume = new CountDownLatch(1);
        CountDownLatch delivered = new CountDownLatch(1);

        try {
            output.setTarget((buttons,x,y,wheel) -> {
                if (firstSend.getCount() != 0) {
                    firstSend.countDown();
                    try {
                        if (!resume.await(5,TimeUnit.SECONDS)) return false;
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                        return false;
                    }
                }

                reports.add(buttons + ":" + x + ":" + y + ":" + wheel);
                if (buttons == 0 && x == 7 && y == 0) delivered.countDown();
                return true;
            });

            output.enqueue(0,1,0,0,false);
            require(firstSend.await(5,TimeUnit.SECONDS),"Worker did not start");

            for (int i = 0; i < 1000; i++) output.enqueue(0,10,-10,0,false);
            output.enqueue(1,0,0,0,true);
            output.enqueue(0,0,0,0,true);
            output.enqueue(0,7,0,0,false);
            resume.countDown();

            require(delivered.await(5,TimeUnit.SECONDS),"Newest movement lost behind overload");
            int press = reports.indexOf("1:0:0:0");
            int release = reports.indexOf("0:0:0:0");
            int fresh = reports.indexOf("0:7:0:0");
            require(press > 0 && release > press && fresh > release,"Button order or fresh movement changed");
            require(reports.size() <= 24,"Old movement backlog was not bounded");
            require(output.statistics().contains("Discarded displacement (absolute counts): X "),
                    "Missing movement loss statistics");

            System.out.println("PASS: bounded newest movement, ordered clicks and measured displacement loss");
        } finally {
            resume.countDown();
            output.close();
        }
    }





    private static void checkMovementBeyondOldLimit() throws Exception {
        MouseReportTransmissionController output = new MouseReportTransmissionController();
        output.setReportRate(60);
        java.util.concurrent.atomic.AtomicInteger horizontal = new java.util.concurrent.atomic.AtomicInteger();
        java.util.concurrent.atomic.AtomicInteger vertical = new java.util.concurrent.atomic.AtomicInteger();
        CountDownLatch delivered = new CountDownLatch(4);

        try {
            output.setTarget((buttons,x,y,wheel) -> {
                require(Math.abs(x) <= 127 && Math.abs(y) <= 127,"Oversized HID report");
                horizontal.addAndGet(x);
                vertical.addAndGet(y);
                delivered.countDown();
                return true;
            });

            output.enqueue(0,400,-300,0,false);

            require(delivered.await(3,TimeUnit.SECONDS),"Movement above old cap did not arrive");
            require(horizontal.get() == 400 && vertical.get() == -300,
                    "Sendable movement was clipped: " + horizontal.get() + ":" + vertical.get());

            System.out.println("PASS: 400 horizontal and -300 vertical counts preserved at 60 Hz");
        } finally {
            output.close();
        }
    }





    private static void checkRate(int rate) throws Exception {
        MouseReportTransmissionController output = new MouseReportTransmissionController();
        List<Long> timestamps = Collections.synchronizedList(new ArrayList<>());
        CountDownLatch delivered = new CountDownLatch(6);

        try {
            output.setReportRate(rate);
            output.setTarget((buttons,x,y,wheel) -> {
                timestamps.add(System.nanoTime());
                delivered.countDown();
                return true;
            });

            for (int i = 0; i < 6; i++) output.enqueue(i % 2,0,0,0,true);

            require(delivered.await(5,TimeUnit.SECONDS),"Paced reports did not arrive");

            for (int i = 1; i < timestamps.size(); i++) {
                long spacing = timestamps.get(i) - timestamps.get(i - 1);
                require(spacing >= 1_000_000_000L / rate - 1_000_000L, "Transmission burst at " + rate + " Hz");
            }

            System.out.println("PASS: transmission pacing at " + rate + " Hz, no catch-up bursts");
        } finally {
            output.close();
        }
    }


    private static void checkRejectedRelease() throws Exception {
        MouseReportTransmissionController output = new MouseReportTransmissionController();
        output.setReportRate(60);
        List<Integer> attempts = Collections.synchronizedList(new ArrayList<>());
        List<Long> timestamps = Collections.synchronizedList(new ArrayList<>());
        CountDownLatch delivered = new CountDownLatch(3);

        try {
            output.setTarget((buttons,x,y,wheel) -> {
                attempts.add(buttons);
                timestamps.add(System.nanoTime());
                delivered.countDown();
                return attempts.size() != 2;
            });

            output.enqueue(1,0,0,0,true);
            output.enqueue(0,0,0,0,true);

            require(delivered.await(5,TimeUnit.SECONDS),"Release was not retried");
            require(attempts.equals(Arrays.asList(1,0,0)), "Release retry ordering");
            require(timestamps.get(2)-timestamps.get(1) >= TimeUnit.MILLISECONDS.toNanos(15),
                    "Rejected report bypassed normal report pacing");

            System.out.println("PASS: rejected release retried in order at normal report cadence");
        } finally {
            output.close();
        }
    }

    private static void checkRepeatedReleaseFailureWithFreshMovement() throws Exception {
        MouseReportTransmissionController output = new MouseReportTransmissionController();
        output.setReportRate(60);
        List<String> accepted = Collections.synchronizedList(new ArrayList<>());
        CountDownLatch releaseStarted = new CountDownLatch(1);
        CountDownLatch movementQueued = new CountDownLatch(1);
        CountDownLatch delivered = new CountDownLatch(5);
        java.util.concurrent.atomic.AtomicInteger releaseAttempts = new java.util.concurrent.atomic.AtomicInteger();

        try {
            output.setTarget((buttons,x,y,wheel) -> {
                if (buttons == 0 && x == 0 && releaseAttempts.get() < 4) {
                    int attempt = releaseAttempts.incrementAndGet();

                    if (attempt == 1) {
                        releaseStarted.countDown();
                        try {
                            if (!movementQueued.await(3,TimeUnit.SECONDS)) return false;
                        } catch (InterruptedException interrupted) {
                            Thread.currentThread().interrupt();
                            return false;
                        }
                    }

                    if (attempt <= 3) return false;
                }

                accepted.add(buttons + ":" + x);
                delivered.countDown();
                return true;
            });

            output.enqueue(1,0,0,0,true);
            output.enqueue(0,0,0,0,true);
            require(releaseStarted.await(3,TimeUnit.SECONDS), "Release did not start");

            output.enqueue(0,17,0,0,false);
            output.enqueue(2,0,0,0,true);
            output.enqueue(0,0,0,0,true);
            movementQueued.countDown();

            require(delivered.await(3,TimeUnit.SECONDS), "Fresh motion expired behind rejected release");
            require(accepted.equals(Arrays.asList("1:0","0:0","0:17","2:0","0:0")),
                    "Click, release or movement order changed: " + accepted);
            require(releaseAttempts.get() == 4, "Unexpected release retry count");
            System.out.println("PASS: three rejected releases at 60 Hz preserve fresh movement and click order");
        } finally {
            movementQueued.countDown();
            output.close();
        }
    }





    private static void checkSlowSubmission() throws Exception {
        MouseReportTransmissionController output=new MouseReportTransmissionController();
        output.setReportRate(60);
        List<Long> starts=Collections.synchronizedList(new ArrayList<>());
        CountDownLatch done=new CountDownLatch(16);
        try {
            output.setTarget((buttons,x,y,wheel)->{
                starts.add(System.nanoTime());
                try { Thread.sleep(6); } catch(InterruptedException e) { Thread.currentThread().interrupt(); return false; }
                done.countDown();
                return true;
            });
            for(int i=0;i<16;i++) output.enqueue(i%2,0,0,0,true);
            require(done.await(5,TimeUnit.SECONDS),"Slow submission test timed out");
            long elapsed=starts.get(15)-starts.get(0);
            double rate=15e9/elapsed;
            require(rate>=48 && rate<=61,"Submission time added to report interval: "+rate);
            System.out.println("PASS: fixed deadlines with 6ms send time, simulated host "+rate+" Hz");
        } finally { output.close(); }
    }

    private static void checkDiscardInFlightRemainder() throws Exception {
        MouseReportTransmissionController output=new MouseReportTransmissionController();
        List<String> reports=Collections.synchronizedList(new ArrayList<>());
        CountDownLatch entered=new CountDownLatch(1), resume=new CountDownLatch(1), delivered=new CountDownLatch(2);
        try {
            output.setTarget((buttons,x,y,wheel)->{
                if(entered.getCount()!=0) {
                    entered.countDown();
                    try { if(!resume.await(3,TimeUnit.SECONDS)) return false; }
                    catch(InterruptedException e) { Thread.currentThread().interrupt(); return false; }
                }
                reports.add(buttons+":"+x);
                delivered.countDown();
                return true;
            });
            output.enqueue(0,254,0,0,false);
            require(entered.await(3,TimeUnit.SECONDS),"Sender did not begin");
            output.discardMotion();
            output.enqueue(0,0,0,0,true);
            resume.countDown();
            require(delivered.await(3,TimeUnit.SECONDS),"Release not delivered");
            require(reports.equals(Arrays.asList("0:127","0:0")),"Discarded motion returned to queue: "+reports);
            System.out.println("PASS: paused movement cannot requeue an in-flight remainder");
        } finally { resume.countDown(); output.close(); }
    }

    private static void checkButtonStateOrdering() throws Exception {
        MouseReportTransmissionController output=new MouseReportTransmissionController();
        com.chad.laptopreplacement.buttons.MouseButtonStateController buttons=new com.chad.laptopreplacement.buttons.MouseButtonStateController(output);
        List<String> reports=Collections.synchronizedList(new ArrayList<>());
        CountDownLatch delivered=new CountDownLatch(4);
        try {
            output.setTarget((mask,x,y,wheel)->{
                reports.add(mask+":"+x);
                delivered.countDown();
                return true;
            });
            buttons.setPressed(1,true);
            buttons.move(5,0);
            buttons.setPressed(1,false);
            buttons.move(7,0);
            require(delivered.await(3,TimeUnit.SECONDS),"Button movement missing");
            require(reports.equals(Arrays.asList("1:0","1:5","0:0","0:7")),"Button mask order: "+reports);
            System.out.println("PASS: shared buttons preserve movement and release order");
        } finally { output.close(); }
    }

    private static void checkNavigationReset() throws Exception {
        MouseReportTransmissionController output=new MouseReportTransmissionController();
        com.chad.laptopreplacement.buttons.MouseButtonStateController buttons=new com.chad.laptopreplacement.buttons.MouseButtonStateController(output);
        List<String> attempts=Collections.synchronizedList(new ArrayList<>());
        CountDownLatch entered=new CountDownLatch(1), unblock=new CountDownLatch(1), delivered=new CountDownLatch(3);
        try {
            output.setTarget((mask,x,y,wheel)->{
                attempts.add(mask+":"+x);
                if(entered.getCount()!=0) {
                    entered.countDown();
                    try { if(!unblock.await(3,TimeUnit.SECONDS)) return false; }
                    catch(InterruptedException e) { Thread.currentThread().interrupt(); return false; }
                    delivered.countDown();
                    return false;
                }
                delivered.countDown();
                return true;
            });
            buttons.setPressed(1,true);
            require(entered.await(3,TimeUnit.SECONDS),"Press did not start");
            buttons.move(50,0);
            buttons.setPressed(1,false);
            buttons.release();
            buttons.move(7,0);
            unblock.countDown();
            require(delivered.await(3,TimeUnit.SECONDS),"Navigation reset did not deliver fresh movement");
            require(attempts.equals(Arrays.asList("1:0","0:0","0:7")),"Old input survived page reset: "+attempts);
            System.out.println("PASS: page transition clears stale clicks, failed press retries and movement");
        } finally { unblock.countDown(); output.close(); }
    }

    private static void checkFailureLimit() throws Exception {
        MouseReportTransmissionController output=new MouseReportTransmissionController();
        java.util.concurrent.atomic.AtomicInteger attempts=new java.util.concurrent.atomic.AtomicInteger();
        CountDownLatch failure=new CountDownLatch(1), fresh=new CountDownLatch(1);
        java.util.concurrent.atomic.AtomicBoolean recovered=new java.util.concurrent.atomic.AtomicBoolean();
        try {
            output.setReportRate(240);
            output.onRepeatedFailure(failure::countDown);
            output.setTarget((mask,x,y,wheel)->{
                if(recovered.get()) { if(mask==0 && x==7) fresh.countDown(); return true; }
                attempts.incrementAndGet();
                return false;
            });
            output.enqueue(1,0,0,0,true);
            output.enqueue(0,0,0,0,true);
            require(failure.await(3,TimeUnit.SECONDS),"Recovery was not notified");
            require(attempts.get()==5,"Failed edge was not bounded");
            recovered.set(true);
            output.enqueue(0,7,0,0,false);
            require(fresh.await(3,TimeUnit.SECONDS),"Fresh input blocked by failed edge");
            System.out.println("PASS: five-attempt failure limit, fresh movement after failure");
        } finally { output.close(); }
    }

    private static void checkPanQueue() throws Exception {
        MouseReportTransmissionController output=new MouseReportTransmissionController();
        List<String> reports=Collections.synchronizedList(new ArrayList<>());
        CountDownLatch delivered=new CountDownLatch(3);
        try {
            output.setTarget(new MouseReportTransmissionController.Target() {
                public boolean send(int buttons,int x,int y,int wheel) {
                    reports.add("mouse:"+x+":"+wheel);
                    delivered.countDown();
                    return true;
                }
                public boolean sendPan(int ticks) {
                    reports.add("pan:"+ticks);
                    delivered.countDown();
                    return true;
                }
            });
            output.enqueue(0,3,0,0,false);
            output.enqueuePan(0,2);
            output.enqueue(0,0,0,1,false);
            require(delivered.await(3,TimeUnit.SECONDS),"Pan queue failed");
            require(reports.equals(Arrays.asList("mouse:3:0","pan:2","mouse:0:1")),"Pan merged with vertical movement");
            System.out.println("PASS: horizontal pan shares paced output without mixing report types");
        } finally { output.close(); }
    }
}
