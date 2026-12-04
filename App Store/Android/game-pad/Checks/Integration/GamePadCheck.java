import com.chad.gamepad.controls.Bindings;
import com.chad.gamepad.reports.GameReports;
import com.chad.gamepad.transmission.GameOutput;
import java.util.*;

public class GamePadCheck {
    private static void check(boolean value) {if(!value)throw new AssertionError();}
    public static void main(String[] args) throws Exception {
        int[] keys={26,4,22,7};
        check(Bindings.direction(0,0,.2f,keys).isEmpty());
        check(Bindings.direction(0,-1,.2f,keys).equals(Set.of(26)));
        check(Bindings.direction(-1,-1,.2f,keys).equals(Set.of(26,4)));
        check(Bindings.direction(1,-1,.2f,keys).equals(Set.of(26,7)));
        check(Bindings.direction(-1,1,.2f,keys).equals(Set.of(22,4)));
        check(Bindings.direction(1,1,.2f,keys).equals(Set.of(22,7)));
        check(Bindings.direction(1,0,.2f,keys).equals(Set.of(7)));
        check(Bindings.direction(-1,0,.2f,keys).equals(Set.of(4)));
        check(Bindings.direction(0,1,.2f,keys).equals(Set.of(22)));
        check(Arrays.equals(GameReports.KEYBOARD_DESCRIPTOR,Arrays.copyOf(GameReports.DESCRIPTOR,GameReports.KEYBOARD_DESCRIPTOR.length)));
        check(GameReports.DESCRIPTOR.length==GameReports.KEYBOARD_DESCRIPTOR.length+GameReports.MOUSE_DESCRIPTOR.length);
        check(GameReports.STANDALONE_KEYBOARD_DESCRIPTOR.length==GameReports.KEYBOARD_DESCRIPTOR.length-2);
        check(GameReports.wireId(1,true,false)==0);
        check(GameReports.wireId(1,true,true)==1);
        check(GameReports.wireId(2,true,false)==-1);
        check(GameReports.wireId(2,true,true)==-1);
        check(GameReports.wireId(1,false,false)==1&&GameReports.wireId(2,false,false)==2);
        check(GameReports.logicalId(0,true,false)==1&&GameReports.logicalId(1,true,false)==-1);
        check(GameReports.logicalId(1,true,true)==1&&GameReports.logicalId(2,true,true)==-1);
        for(String name:List.of("W","A","S","D","R","Space")) {
            int key=Bindings.OPTIONS.get(name);
            byte[] single=GameReports.keyboard(Set.of(key));
            check(single.length==8&&single[0]==0&&single[1]==0&&(single[2]&255)==key);
            for(int i=3;i<8;i++)check(single[i]==0);
        }
        byte[] keyboard=GameReports.keyboard(Set.of(26,4,225));
        check(keyboard.length==8&&keyboard[0]==2&&keyboard[2]==4&&keyboard[3]==26);
        check(Arrays.equals(GameReports.mouse(3,200,-200,1),new byte[]{3,127,-127,1}));
        GameOutput output=new GameOutput();
        List<String> reports=Collections.synchronizedList(new ArrayList<>());
        output.setTarget((id,data)->{reports.add(id+":"+Arrays.toString(data));return true;});
        output.state(Set.of(26,4),3);output.move(17,-9,0);
        Thread.sleep(200);
        check(reports.contains("1:[0, 0, 4, 26, 0, 0, 0, 0]"));
        check(reports.contains("2:[3, 0, 0, 0]"));
        check(reports.contains("2:[3, 17, -9, 0]"));
        output.release();Thread.sleep(200);
        check(reports.get(reports.size()-2).equals("1:[0, 0, 0, 0, 0, 0, 0, 0]"));
        check(reports.get(reports.size()-1).equals("2:[0, 0, 0, 0]"));
        output.close();
        check(Bindings.OPTIONS.get("W")==26&&Bindings.OPTIONS.get("A")==4&&Bindings.OPTIONS.get("S")==22&&Bindings.OPTIONS.get("D")==7);
        check(Bindings.OPTIONS.get("Left click")==1001&&Bindings.OPTIONS.get("Right click")==1002);
        GameOutput slow=new GameOutput();
        java.util.concurrent.CountDownLatch entered=new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.CountDownLatch unblock=new java.util.concurrent.CountDownLatch(1);
        slow.setTarget((id,data)->{entered.countDown();try {unblock.await(2,java.util.concurrent.TimeUnit.SECONDS);}catch(InterruptedException ignored){}return true;});
        check(entered.await(1,java.util.concurrent.TimeUnit.SECONDS));
        java.util.concurrent.ExecutorService ui=java.util.concurrent.Executors.newSingleThreadExecutor();
        try {
            ui.submit(()->{slow.state(Set.of(26,4),3);slow.move(9,3,0);slow.release();}).get(200,java.util.concurrent.TimeUnit.MILLISECONDS);
        } finally {unblock.countDown();ui.shutdownNow();slow.close();}
        System.out.println("Game Pad checks passed.");
    }
}
