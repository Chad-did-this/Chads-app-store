package com.sets.minikeyboard2;

public final class LogicTests {

    private static int passed;

    public static void main(String[] args) {
        CubeGesture gesture = new CubeGesture(8, 500);

        check("transparent area rejected", !gesture.start(0, 0, 0, false));
        check("transparent area never taps", gesture.finish(0, 0, 100, false) == CubeGesture.Result.IGNORE);

        check("visible artwork accepted", gesture.start(0, 0, 0, true));
        check("short tap switches", gesture.finish(2, 3, 120, false) == CubeGesture.Result.TAP);

        gesture.start(0, 0, 0, true);
        check("long press ignored", gesture.finish(0, 0, 600, false) == CubeGesture.Result.IGNORE);

        gesture.start(0, 0, 0, true);
        check("minor movement stays a tap", gesture.move(3, 3) == CubeGesture.Result.IGNORE);
        check("minor movement release switches", gesture.finish(3, 3, 100, false) == CubeGesture.Result.TAP);

        gesture.start(0, 0, 0, true);
        check("movement starts drag", gesture.move(20, 0) == CubeGesture.Result.DRAG);
        check("drag does not become tap", gesture.finish(0, 0, 140, false) == CubeGesture.Result.DROP);

        gesture.start(0, 0, 0, true);
        gesture.move(50, 50);
        check("drop on X dismisses", gesture.finish(50, 50, 400, true) == CubeGesture.Result.DISMISS);

        gesture.start(0, 0, 0, true);
        gesture.cancel();
        check("canceled tap ignored", gesture.finish(0, 0, 100, false) == CubeGesture.Result.IGNORE);

        gesture.start(0, 0, 0, true);
        gesture.move(50, 20);
        gesture.cancel();
        check("canceled drag cannot dismiss", gesture.finish(50, 20, 100, true) == CubeGesture.Result.IGNORE);
        check("canceled motion stays ignored", gesture.move(90, 90) == CubeGesture.Result.IGNORE);

        gesture.start(0, 0, 0, true);
        check("large release without move ignored", gesture.finish(50, 0, 100, false) == CubeGesture.Result.IGNORE);

        check("edge of X accepted", CubeGesture.insideCircle(36, 0, 0, 0, 36));
        check("outside X rejected", !CubeGesture.insideCircle(37, 0, 0, 0, 36));
        check("outside circular corner rejected", !CubeGesture.insideCircle(35, 35, 0, 0, 36));

        check("persistent cube when text focus lost", CubeVisibility.shouldShow(true, true, true, true, false));
        check("selected cube when typing", CubeVisibility.shouldShow(true, true, true, false, true));
        check("hidden when persistence disabled and no text focus", !CubeVisibility.shouldShow(true, true, true, false, false));
        check("Gboard selected hides cube", !CubeVisibility.shouldShow(false, true, true, true, true));
        check("revoked overlay permission hides cube", !CubeVisibility.shouldShow(true, false, true, true, true));
        check("dismissed cube remains hidden", !CubeVisibility.shouldShow(true, true, false, true, true));

        check("Wispr package accepted", WisprControlMatcher.isWispr("com.wispr.flowapp"));
        check("other packages rejected", !WisprControlMatcher.isWispr("com.wispr.flowapp.fake"));
        check("missing package rejected", !WisprControlMatcher.isWispr(null));
        check("start recording recognized", WisprControlMatcher.classify("Start recording") == WisprControlMatcher.Control.START);
        check("tap to dictate recognized", WisprControlMatcher.classify("Tap to dictate") == WisprControlMatcher.Control.START);
        check("case and spaces normalized", WisprControlMatcher.classify("  START   DICTATION ") == WisprControlMatcher.Control.START);
        check("done recognized", WisprControlMatcher.classify("Done") == WisprControlMatcher.Control.FINISH);
        check("finish recording recognized", WisprControlMatcher.classify("Finish recording") == WisprControlMatcher.Control.FINISH);
        check("cancel rejected", WisprControlMatcher.classify("Cancel") == WisprControlMatcher.Control.NONE);
        check("permission prompt rejected", WisprControlMatcher.classify("Allow") == WisprControlMatcher.Control.NONE);
        check("unlabeled bubble rejected", WisprControlMatcher.classify("Flow Bubble") == WisprControlMatcher.Control.NONE);
        check("loading rejected", WisprControlMatcher.classify("Loading") == WisprControlMatcher.Control.NONE);
        check("substring not matched", WisprControlMatcher.classify("How to start recording") == WisprControlMatcher.Control.NONE);
        check("empty label rejected", WisprControlMatcher.classify(null) == WisprControlMatcher.Control.NONE);
        check("conflicting labels rejected", WisprControlMatcher.identify("Start dictation", "Done") == WisprControlMatcher.Control.NONE);
        check("accessible description works", WisprControlMatcher.identify("Start dictation", null) == WisprControlMatcher.Control.START);
        check("button text works", WisprControlMatcher.identify(null, "Done") == WisprControlMatcher.Control.FINISH);

        check("tap to record recognized", WisprControlMatcher.classify("Tap to record") == WisprControlMatcher.Control.START);
        check("stop and insert recognized", WisprControlMatcher.classify("Stop and insert") == WisprControlMatcher.Control.FINISH);
        check("click action label recognized", WisprControlMatcher.identify(null, null, "Start recording") == WisprControlMatcher.Control.START);
        check("conflicting action label rejected", WisprControlMatcher.identify("Done", null, "Start recording") == WisprControlMatcher.Control.NONE);
        check("three empty labels rejected", WisprControlMatcher.identify(null, null, null) == WisprControlMatcher.Control.NONE);
        check("generic accessibility label ignored", WisprControlMatcher.classify("Button") == WisprControlMatcher.Control.NONE);
        check("cancel recording still rejected", WisprControlMatcher.classify("Cancel recording") == WisprControlMatcher.Control.NONE);

        System.out.println("PASSED " + passed + " logic checks");
    }

    private static void check(String name, boolean condition) {
        if (!condition) {
            throw new AssertionError(name);
        }
        passed++;
        System.out.println("PASS: " + name);
    }
}
