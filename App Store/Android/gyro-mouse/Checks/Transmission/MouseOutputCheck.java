import com.chad.gyromouse.transmission.MouseOutput;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

public final class MouseOutputCheck {
    private static void require(boolean result, String reason) {
        if (!result) throw new AssertionError(reason);
    }

    public static void main(String[] args) throws Exception {
        checkOrdering();
        checkOverload();
        checkRate(30);
        checkRate(60);
        checkRate(90);
        for (int rate = 120; rate <= 240; rate += 20) {
            checkRate(rate);
        }
        checkRejectedRelease();
        checkRejectedMotion();
        checkSendTimeDoesNotAddToInterval();
        checkDiscardDuringSend();
    }

    private static void checkOrdering() throws Exception {
        MouseOutput output = new MouseOutput();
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
        MouseOutput output = new MouseOutput();
        List<String> reports = Collections.synchronizedList(new ArrayList<>());
        CountDownLatch firstSend = new CountDownLatch(1);
        CountDownLatch resume = new CountDownLatch(1);
        CountDownLatch delivered = new CountDownLatch(6);
        try {
            output.setTarget((buttons,x,y,wheel) -> {
                if (firstSend.getCount() != 0) {
                    firstSend.countDown();
                    try {
                        if (!resume.await(5,TimeUnit.SECONDS)) return false;
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        return false;
                    }
                }
                reports.add(buttons + ":" + x + ":" + y + ":" + wheel);
                delivered.countDown();
                return true;
            });
            output.enqueue(0,1,0,0,false);
            require(firstSend.await(5,TimeUnit.SECONDS),"Worker did not start");
            for (int i = 0; i < 1000; i++) output.enqueue(0,10,-10,0,false);
            output.enqueue(1,0,0,0,true);
            output.enqueue(0,0,0,0,true);
            output.enqueue(0,7,0,0,false);
            resume.countDown();
            require(delivered.await(5,TimeUnit.SECONDS),"Overload reports did not arrive");
            require(reports.equals(Arrays.asList("0:1:0:0",
                    "0:127:-127:0","0:127:-127:0",
                    "1:0:0:0","0:0:0:0","0:7:0:0")), "Bounded backlog or click order");
            System.out.println("PASS: bounded overload, ordered clicks and fresh motion");
        } finally {
            resume.countDown();
            output.close();
        }
    }

    private static void checkRate(int rate) throws Exception {
        MouseOutput output = new MouseOutput();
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
        MouseOutput output = new MouseOutput();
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
            require(timestamps.get(2)-timestamps.get(1) >= TimeUnit.MILLISECONDS.toNanos(32),
                    "Rejected report was retried too quickly");

            System.out.println("PASS: rejected release retried with backoff");
        } finally {
            output.close();
        }
    }

    private static void checkRejectedMotion() throws Exception {
        MouseOutput output = new MouseOutput();
        List<Integer> attempts = Collections.synchronizedList(new ArrayList<>());
        CountDownLatch delivered = new CountDownLatch(2);
        try {
            output.setTarget((buttons,x,y,wheel) -> {
                attempts.add(x);
                delivered.countDown();
                return attempts.size() != 1;
            });
            output.enqueue(0,17,0,0,false);
            require(delivered.await(2,TimeUnit.SECONDS), "Rejected movement was not retried");
            require(attempts.equals(Arrays.asList(17,17)), "Movement changed on retry");
            System.out.println("PASS: rejected movement retried");
        } finally { output.close(); }
    }

    private static void checkDiscardDuringSend() throws Exception {
        MouseOutput output = new MouseOutput();
        List<Integer> reports = Collections.synchronizedList(new ArrayList<>());
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch resume = new CountDownLatch(1);
        CountDownLatch finished = new CountDownLatch(1);
        try {
            output.setTarget((buttons,x,y,wheel) -> {
                reports.add(x);
                started.countDown();
                try {
                    if (!resume.await(2, TimeUnit.SECONDS)) return false;
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return false;
                } finally {
                    finished.countDown();
                }
                return true;
            });
            output.enqueue(0,200,0,0,false);
            require(started.await(2,TimeUnit.SECONDS), "Movement did not start");
            output.discardMotion();
            resume.countDown();
            require(finished.await(2,TimeUnit.SECONDS), "Movement did not finish");
            Thread.sleep(100);
            require(reports.equals(Arrays.asList(127)), "Discarded movement was sent again");
            System.out.println("PASS: discard during send prevents stale movement retry");
        } finally {
            resume.countDown();
            output.close();
        }
    }

    private static void checkSendTimeDoesNotAddToInterval() throws Exception {
        MouseOutput output = new MouseOutput();
        output.setReportRate(20);
        List<Long> times = Collections.synchronizedList(new ArrayList<>());
        CountDownLatch delivered = new CountDownLatch(4);
        try {
            output.setTarget((buttons,x,y,wheel) -> {
                times.add(System.nanoTime());
                try { Thread.sleep(25); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
                delivered.countDown();
                return true;
            });
            for (int i=0; i<4; i++) output.enqueue(i%2,0,0,0,true);
            require(delivered.await(3,TimeUnit.SECONDS), "Slow transport reports missing");
            long average = (times.get(3)-times.get(0))/3;
            require(average < TimeUnit.MILLISECONDS.toNanos(70), "Send duration added to every interval");
            System.out.println("PASS: send time included in pacing interval");
        } finally { output.close(); }
    }
}


