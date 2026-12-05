import com.chad.laptopreplacement.screen.MouseModeSessionState;

public final class MouseModeSessionStateCheck {
    private static void check(boolean value,String message) {
        if(!value) throw new AssertionError(message);
    }

    public static void main(String[] args) {
        MouseModeSessionState session=new MouseModeSessionState();
        session.connected(true);
        session.foreground(true);
        for(int i=0;i<1000;i++) {
            session.mode(true);
            session.mousePage(true);
            check(session.aimEnabled(),"Relative aim not restored");
            session.clutch(true);
            check(!session.aimEnabled(),"Clutch ignored");
            session.mousePage(false);
            check(!session.aimEnabled() && !session.clutch(),"Old clutch survived Settings");
            session.mousePage(true);
            check(session.aimEnabled(),"Settings return failed");
            session.mode(false);
            check(!session.aimEnabled(),"Gyro active during trackpad");
            session.mode(true);
            session.foreground(false);
            check(!session.aimEnabled(),"Gyro active while backgrounded");
            session.foreground(true);
            session.connected(false);
            check(!session.aimEnabled(),"Gyro active when disconnected");
            session.connected(true);
            check(session.aimEnabled(),"Reconnection failed");
        }
        System.out.println("PASS: 1000 simulated navigation and session recovery cycles");
    }
}
