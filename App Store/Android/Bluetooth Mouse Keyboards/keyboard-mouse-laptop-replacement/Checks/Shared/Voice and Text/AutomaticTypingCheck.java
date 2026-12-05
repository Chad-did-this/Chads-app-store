import com.chad.laptopreplacement.screen.AutomaticTypingState;
import com.chad.laptopreplacement.screen.VoiceMessageHistoryLimit;

public final class AutomaticTypingCheck {
    private static int assertions;





    public static void main(String[] args) {
        checkTiming();
        checkCancellation();
        checkHistory();
        System.out.println("PASS: "+assertions+" automatic typing timing, cancellation and history capacity assertions");
    }





    private static void require(boolean condition,String message) {
        assertions++;
        if (!condition) throw new AssertionError(message);
    }





    private static void checkTiming() {
        AutomaticTypingState state = new AutomaticTypingState();
        state.setActive(true);
        state.edited(1000);
        require(!state.pending(),"Auto typing must default off");
        require(AutomaticTypingState.HOLD_MILLISECONDS==3000,"Incorrect hold time");
        state.setEnabled(true,1000);
        require(state.remaining(1000)==2000,"Incorrect idle time");
        require(!state.ready(2999),"Premature submission");
        state.edited(2900);
        require(!state.ready(3000),"New edit did not reset deadline");
        require(!state.ready(4899),"Submitted before final idle period");
        require(state.ready(4900),"Idle message not ready after two seconds");
        state.cancelPending();
        require(!state.ready(9000),"Previously handled text submitted twice");
        state.edited(9100);
        require(state.ready(11100),"New message did not arm timer");
        state.setEnabled(false,11200);
        require(!state.pending(),"Disabled automatic typing still pending");
    }





    private static void checkCancellation() {
        AutomaticTypingState state = new AutomaticTypingState();
        state.setActive(true);
        state.setEnabled(true,1000);
        state.setActive(false);
        require(!state.ready(5000),"Inactive editor submitted a message");
        state.edited(5100);
        require(!state.pending(),"Background edit armed submission");
        state.setActive(true);
        require(state.enabled(),"Auto selection lost during navigation");
        require(!state.ready(9000),"Reopening automatically resent existing draft");
        state.edited(9000);
        require(state.ready(11000),"New edit after resume not armed");
        state.cancelPending();
        require(!state.pending(),"Manual action did not cancel pending send");
    }





    private static void checkHistory() {
        require(VoiceMessageHistoryLimit.MAXIMUM_MESSAGES==50,"Incorrect history limit");
        for (int count = 0; count <= 100; count++) {
            require(VoiceMessageHistoryLimit.retainedOldCount(count,false)==Math.min(50,count),"Existing history limit");
            require(VoiceMessageHistoryLimit.retainedOldCount(count,true)==Math.min(49,count),"New message retention limit");
        }
    }
}
