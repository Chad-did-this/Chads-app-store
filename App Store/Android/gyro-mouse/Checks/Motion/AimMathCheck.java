import com.chad.gyromouse.motion.AimMath;

public final class AimMathCheck {
    private static void check(boolean condition) {
        if (!condition) throw new AssertionError("Aim motion check failed");
    }

    public static void main(String[] args) {
        AimMath aim = new AimMath();
        long t = 1_000_000_000L;
        check(aim.update(0, 1, 0, t, 1000, 0, false, false)[0] == 0);
        int[] right = aim.update(Math.sin(0.1), Math.cos(0.1), 0, t + 10_000_000, 1000, 0, false, false);
        check(right[0] >= 99 && right[0] <= 100 && right[1] == 0);
        int[] up = aim.update(Math.sin(0.1)*Math.cos(0.1), Math.cos(0.1)*Math.cos(0.1), Math.sin(0.1), t + 20_000_000, 1000, 0, false, false);
        check(up[1] <= -99 && up[1] >= -100);
        aim.reset();
        aim.update(Math.sin(3.13), Math.cos(3.13), 0, t, 1000, 0, false, false);
        check(Math.abs(aim.update(Math.sin(-3.13), Math.cos(-3.13), 0, t+10_000_000, 1000, 0, false, false)[0]) < 30);
        check(aim.update(0, 0, 1, t+20_000_000, 1000, 0, false, false)[0] == 0);
        check(aim.update(0, 1, 0, t+30_000_000, 1000, 0, false, false)[0] == 0);
        check(aim.update(1, 0, 0, t+300_000_000, 1000, 0, false, false)[0] == 0);
        aim.reset();
        aim.update(0, 1, 0, t, 1000, 0, true, false);
        check(aim.update(Math.sin(0.1), Math.cos(0.1), 0, t+10_000_000, 1000, 0, true, false)[0] < 0);
        System.out.println("Aim motion checks passed");
    }
}
