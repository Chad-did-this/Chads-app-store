import com.chad.gyromouse.gestures.GestureMath;

public final class GestureMathCheck {
    private static void check(boolean v) { if(!v) throw new AssertionError("Gesture classification"); }

    public static void main(String[] args) {
        check(GestureMath.classifyTwoFinger(1,1,10)==0);
        check(GestureMath.classifyTwoFinger(30,3,10)==1);
        check(GestureMath.classifyTwoFinger(3,30,10)==2);
        check(GestureMath.classifyTwoFinger(3,-30,10)==2);
        check(GestureMath.direction(-60,10,45)==1);
        check(GestureMath.direction(60,10,45)==2);
        check(GestureMath.direction(10,-60,45)==3);
        check(GestureMath.direction(10,60,45)==4);
        check(GestureMath.direction(4,3,45)==0);
        System.out.println("PASS: pinch, scroll and swipe direction classification");
    }
}
