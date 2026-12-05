import com.chad.laptopreplacement.gestures.TrackpadGestureClassifier;

public final class TrackpadGestureClassificationCheck {
    private static void check(boolean v) { if(!v) throw new AssertionError("Gesture classification"); }

    public static void main(String[] args) {
        check(TrackpadGestureClassifier.classifyTwoFinger(1,1,10)==0);
        check(TrackpadGestureClassifier.classifyTwoFinger(30,3,10)==1);
        check(TrackpadGestureClassifier.classifyTwoFinger(3,30,10)==2);
        check(TrackpadGestureClassifier.classifyTwoFinger(3,-30,10)==2);
        check(TrackpadGestureClassifier.direction(-60,10,45)==1);
        check(TrackpadGestureClassifier.direction(60,10,45)==2);
        check(TrackpadGestureClassifier.direction(10,-60,45)==3);
        check(TrackpadGestureClassifier.direction(10,60,45)==4);
        check(TrackpadGestureClassifier.direction(4,3,45)==0);
        System.out.println("PASS: pinch, scroll and swipe direction classification");
    }
}
