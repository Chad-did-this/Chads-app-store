import com.sets.minikeyboard3.gesture.Gestures;
public class GestureChecks {
    static void check(boolean b){if(!b)throw new AssertionError();}
    public static void main(String[] args){
        check(Gestures.taps(1)==Gestures.Action.NONE);
        check(Gestures.taps(2)==Gestures.Action.BAR);
        check(Gestures.taps(3)==Gestures.Action.NONE);
        check(Gestures.release(479,0,8)==Gestures.Action.NONE);
        check(Gestures.release(480,0,8)==Gestures.Action.MODES);
        check(!Gestures.canDrag(479,20,8));
        check(Gestures.canDrag(480,20,8));
        check(Gestures.release(480,20,8)==Gestures.Action.DRAG);
        System.out.println("Gesture checks passed");
    }
}
