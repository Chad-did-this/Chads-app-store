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
        output.close();System.out.println("Game Pad checks passed.");
    }
}
