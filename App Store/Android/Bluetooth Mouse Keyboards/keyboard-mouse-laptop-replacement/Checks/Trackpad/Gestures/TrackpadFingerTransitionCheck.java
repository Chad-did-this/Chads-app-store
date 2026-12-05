import com.chad.laptopreplacement.gestures.TrackpadGestureState;
import com.chad.laptopreplacement.gestures.TrackpadGestureState.Mode;

public final class TrackpadFingerTransitionCheck {
    private static int assertions;





    public static void main(String[] args) {
        checkAdjacentFingerCounts();
        checkTapCompletion();
        checkResumeAfterMovement();
        checkReplacementAndUnsupportedCount();
        checkSwipeCompletion();
        checkCancellationAndFreshContact();
        System.out.println("PASS: "+assertions+" gesture-state assertions (finger transitions, taps, swipes, hold eligibility and cancellation)");
    }





    private static void require(boolean condition,String message) {
        assertions++;
        if (!condition) throw new AssertionError(message);
    }





    private static void checkAdjacentFingerCounts() {
        Mode[] modes = {Mode.IDLE,Mode.SINGLE,Mode.TWO,Mode.THREE,Mode.FOUR,Mode.UNSUPPORTED,Mode.UNSUPPORTED};

        for (int cycle = 0; cycle < 100; cycle++) {
            TrackpadGestureState state = new TrackpadGestureState();
            state.begin();

            for (int count = 1; count <= 6; count++) {
                state.changeFingerCount(count);
                require(state.activeCount()==count && state.mode()==modes[count],"Incorrect increasing finger mode");
            }

            for (int count = 5; count >= 1; count--) {
                state.changeFingerCount(count);
                require(state.activeCount()==count && state.mode()==modes[count],"Incorrect decreasing finger mode");
            }

            require(state.finishTap(100,300)==0,"Unsupported count generated a tap");
            require(state.mode()==Mode.IDLE,"Final release did not reset state");
        }
    }





    private static void checkTapCompletion() {
        int[] masks = {0,1,2,4,0};

        for (int peak = 1; peak <= 4; peak++) {
            TrackpadGestureState state = new TrackpadGestureState();
            state.begin();

            for (int count = 2; count <= peak; count++) state.changeFingerCount(count);
            for (int count = peak-1; count >= 1; count--) state.changeFingerCount(count);

            require(state.finishTap(250,300)==masks[peak],"Incorrect tap mask for "+peak+" fingers");
            require(state.finishTap(250,300)==0,"Tap completed twice");
        }

        TrackpadGestureState state = new TrackpadGestureState();
        state.begin();
        require(state.finishTap(301,300)==0,"Long press generated tap");
        state.begin();
        require(state.finishTap(-1,300)==0,"Negative duration generated tap");
    }





    private static void checkResumeAfterMovement() {
        for (int peak = 2; peak <= 4; peak++) {
            TrackpadGestureState state = new TrackpadGestureState();
            state.begin();

            for (int count = 2; count <= peak; count++) state.changeFingerCount(count);
            state.markMovement();

            for (int count = peak-1; count >= 1; count--) {
                state.changeFingerCount(count);
                require(state.activeCount()==count,"Prior peak blocked the current finger count");
                require(!state.tapEligible(),"Movement restored tap eligibility");
            }

            require(state.mode()==Mode.SINGLE,"Cursor mode did not resume");
            require(!state.canHoldToDrag(),"Returning finger armed unexpected drag");
            require(state.finishTap(100,300)==0,"Transition generated accidental click");
        }
    }





    private static void checkReplacementAndUnsupportedCount() {
        TrackpadGestureState state = new TrackpadGestureState();
        state.begin();
        state.changeFingerCount(2);
        state.changeFingerCount(1);
        require(state.tapEligible(),"Ordinary staggered two-finger release lost tap");
        state.changeFingerCount(2);
        require(!state.tapEligible(),"Replacing a lifted finger incorrectly preserved tap");
        state.changeFingerCount(1);
        require(state.finishTap(100,300)==0,"Replacement generated tap");

        state.begin();
        state.changeFingerCount(5);
        require(state.mode()==Mode.UNSUPPORTED,"Five fingers not suppressed");
        require(!state.consumeSwipe(),"Unsupported gesture produced shortcut");
        state.changeFingerCount(4);
        require(state.mode()==Mode.FOUR,"Supported mode not restored");
        state.changeFingerCount(2);
        require(state.mode()==Mode.TWO,"Two-finger mode not restored");
        state.changeFingerCount(1);
        require(state.mode()==Mode.SINGLE,"Single-finger mode not restored");
        require(state.finishTap(100,300)==0,"Unsupported count generated a click");
    }





    private static void checkSwipeCompletion() {
        TrackpadGestureState state = new TrackpadGestureState();
        state.begin();
        require(!state.consumeSwipe(),"Single finger completed swipe");
        state.changeFingerCount(2);
        require(!state.consumeSwipe(),"Two fingers completed shortcut swipe");
        state.changeFingerCount(4);
        require(state.consumeSwipe(),"Four-finger shortcut not allowed");
        state.changeFingerCount(3);
        require(!state.consumeSwipe(),"Duplicate shortcut after lifting a finger");
        state.changeFingerCount(1);
        require(state.mode()==Mode.SINGLE && !state.tapEligible(),"Swipe did not transition to safe cursor mode");
        require(state.finishTap(100,300)==0,"Swipe produced click");
        state.begin();
        state.changeFingerCount(3);
        require(state.consumeSwipe(),"New contact did not reset swipe eligibility");
    }





    private static void checkCancellationAndFreshContact() {
        TrackpadGestureState state = new TrackpadGestureState();
        state.begin();
        require(state.canHoldToDrag(),"Fresh single contact cannot drag");
        state.markMovement();
        require(!state.canHoldToDrag(),"Moved contact armed hold");
        state.changeFingerCount(2);
        state.cancel();
        require(state.mode()==Mode.IDLE && !state.tapEligible(),"Cancel retained active gesture");
        require(state.finishTap(100,300)==0,"Cancel generated click");
        state.begin();
        require(state.canHoldToDrag(),"Cancellation corrupted new contact");
        require(state.finishTap(100,300)==1,"Fresh tap did not work");
    }
}
