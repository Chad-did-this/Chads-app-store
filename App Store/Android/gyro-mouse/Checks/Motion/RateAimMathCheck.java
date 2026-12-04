import com.chad.gyromouse.motion.RateAimMath;

public final class RateAimMathCheck {
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }





    public static void main(String[] args) {
        RateAimMath aim = new RateAimMath();
        long time = 1_000_000_000L;
        aim.update(0, 0, 0, time, 900, 0.003, true, false, false);

        for (int i = 0; i < 20; i++) {
            time += 10_000_000;
            aim.update(0, 0, -2, time, 900, 0.003, true, false, false);
        }

        int sum = 0;
        for (int i = 0; i < 100; i++) {
            time += 10_000_000;
            sum += aim.update(0, 0, 0, time, 900, 0.003, true, false, false)[0];
        }
        check(sum > 400, "Holding a right tilt must keep moving");

        for (int i = 0; i < 20; i++) {
            time += 10_000_000;
            aim.update(0, 0, 2, time, 900, 0.003, true, false, false);
        }

        time += 10_000_000;
        check(aim.update(0, 0, 0, time, 900, 0.003, true, false, false)[0] == 0,
                "Returning to neutral must stop");

        for (int i = 0; i < 20; i++) {
            time += 10_000_000;
            aim.update(2, 0, 0, time, 900, 0.003, true, false, false);
        }

        time += 10_000_000;
        check(aim.update(0, 0, 0, time, 900, 0.003, true, false, false)[1] < 0,
                "Holding up must continue upward");

        aim.reset();
        time += 10_000_000;
        int[] neutral = aim.update(0, 0, 0, time, 900, 0.003, true, false, false);
        check(neutral[0] == 0 && neutral[1] == 0, "Recenter must stop motion");

        for (int i = 0; i < 20; i++) {
            time += 10_000_000;
            aim.update(0, 0, 2, time, 900, 0.003, true, false, false);
        }

        time += 10_000_000;
        check(aim.update(0, 0, 0, time, 900, 0.003, true, false, false)[0] < 0,
                "Left tilt must continue left");

        time += 1_000_000_000;
        check(aim.update(0, 0, 0, time, 900, 0.003, true, false, false)[0] == 0,
                "Stale sensor readings must stop motion");

        System.out.println("PASS: continuous tilt, neutral return, recenter and stale readings");
    }
}
