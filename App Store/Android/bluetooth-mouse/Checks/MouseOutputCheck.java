import com.chad.bluetoothmouse.mouse.MouseOutput;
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
}
