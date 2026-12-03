import com.chad.securitycamera.health.ThermalPolicy;
import com.chad.securitycamera.storage.StoragePolicy;

public final class PolicyChecks {
    private static int checks;
    private static void check(boolean result) {
        checks++;
        if (!result) throw new AssertionError("Check " + checks);
    }

    public static void main(String[] args) {
        var record = ThermalPolicy.Decision.RECORD;
        var pause = ThermalPolicy.Decision.PAUSE;
        var stop = ThermalPolicy.Decision.STOP;
        check(ThermalPolicy.decide(320, 0, true, false) == record);
        check(ThermalPolicy.decide(399, 0, true, false) == record);
        check(ThermalPolicy.decide(400, 0, true, false) == pause);
        check(ThermalPolicy.decide(361, 0, true, true) == pause);
        check(ThermalPolicy.decide(360, 0, true, true) == record);
        check(ThermalPolicy.decide(360, 1, true, true) == pause);
        check(ThermalPolicy.decide(300, 2, true, false) == pause);
        check(ThermalPolicy.decide(300, 3, true, false) == stop);
        check(ThermalPolicy.decide(300, 6, true, false) == stop);
        check(ThermalPolicy.decide(300, -1, true, false) == stop);
        check(ThermalPolicy.decide(-1000, 0, true, false) == stop);
        check(ThermalPolicy.decide(300, 0, false, false) == stop);
        long budget = StoragePolicy.limitBytes(250);
        long segment = StoragePolicy.SEGMENT_MAX;
        long free = StoragePolicy.FREE_RESERVE + segment;
        check(StoragePolicy.enoughRoom(budget - segment, free, budget, segment));
        check(!StoragePolicy.enoughRoom(budget - segment + 1, free, budget, segment));
        check(!StoragePolicy.enoughRoom(0, free - 1, budget, segment));
        check(StoragePolicy.limitBytes(1024) == 1073741824L);
        check(StoragePolicy.limitBytes(4096) == 4294967296L);
        try { StoragePolicy.limitBytes(-1); throw new AssertionError("Accepted invalid limit"); }
        catch (IllegalArgumentException expected) { checks++; }
        System.out.println(checks + " policy checks passed");
    }
}
