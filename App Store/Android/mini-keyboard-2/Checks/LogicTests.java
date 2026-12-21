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

        check("Wispr package accepted", WisprSkinPlacement.isWispr("com.wispr.flowapp"));
        check("other packages rejected", !WisprSkinPlacement.isWispr("com.wispr.flowapp.fake"));
        check("missing package rejected", !WisprSkinPlacement.isWispr(null));

        WisprSkinPlacement.Box screen = new WisprSkinPlacement.Box(0, 24, 400, 600);
        WisprSkinPlacement.Box right = new WisprSkinPlacement.Box(350, 310, 400, 370);
        WisprSkinPlacement.Box left = new WisprSkinPlacement.Box(0, 310, 50, 370);

        WisprSkinPlacement.Box box = WisprSkinPlacement.automatic(screen, right, 84, 36, 10);
        check("right-hand native bubble has decoration to its left", box != null && box.right <= 340);
        check("automatic placement retains full size when space exists", box.width() == 84);
        check("automatic placement stays on screen", screen.contains(box));
        check("automatic placement never covers native hit area", !box.intersects(right.expand(10)));

        box = WisprSkinPlacement.automatic(screen, left, 84, 36, 10);
        check("left-hand native bubble has decoration to its right", box != null && box.left >= 60);
        check("left placement preserves touch gap", !box.intersects(left.expand(10)));

        WisprSkinPlacement.Box expanded = new WisprSkinPlacement.Box(0, 330, 400, 400);
        box = WisprSkinPlacement.automatic(screen, expanded, 84, 36, 10);
        check("expanded recording bar uses above or below", box != null
                && (box.bottom <= 320 || box.top >= 410));
        check("expanded bar is never covered", !box.intersects(expanded.expand(10)));

        check("no verified window means no automatic overlay",
                WisprSkinPlacement.automatic(screen, null, 84, 36, 10) == null);
        check("fullscreen Wispr window hides decoration",
                WisprSkinPlacement.automatic(screen, screen, 84, 36, 10) == null);

        WisprSkinPlacement.Box narrow = new WisprSkinPlacement.Box(0, 0, 100, 100);
        WisprSkinPlacement.Box wide = new WisprSkinPlacement.Box(60, 0, 100, 100);
        box = WisprSkinPlacement.automatic(narrow, wide, 84, 36, 10);
        check("small screen shrinks decoration", box != null && box.width() == 50);
        check("too little room hides decoration",
                WisprSkinPlacement.automatic(narrow, wide, 84, 60, 10) == null);

        box = WisprSkinPlacement.manual(screen, null, true, 60, 86, 84, 36, 10);
        check("manual placement works without a detected window", box != null && box.right == 314);
        check("manual placement is within available area", screen.contains(box));

        box = WisprSkinPlacement.manual(screen, null, false, 100, 60, 84, 36, 10);
        check("manual left coordinate obeys inset", box != null && box.left == 60);
        check("manual vertical position stays inside area", box.bottom == screen.bottom);

        check("manual position refuses overlap with known Wispr native window",
                WisprSkinPlacement.manual(screen, screen, true, 60, 86, 84, 36, 10) == null);
        check("manual position refuses unavailable screen space",
                WisprSkinPlacement.manual(narrow, null, true, 60, 86, 84, 36, 10) == null);

        for (int x = -40; x <= 420; x += 13) {
            for (int y = 0; y <= 620; y += 17) {
                WisprSkinPlacement.Box anchor = new WisprSkinPlacement.Box(x, y, x + 60, y + 74);
                WisprSkinPlacement.Box placed = WisprSkinPlacement.automatic(screen, anchor, 84, 36, 10);
                if (placed != null && (!screen.contains(placed)
                        || placed.intersects(anchor.expand(10)))) {
                    throw new AssertionError("automatic placement crossed protected bounds");
                }
            }
        }
        check("placement sweep never intersects protected area", true);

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
