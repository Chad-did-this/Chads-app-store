package com.sets.minikeyboard2;

public final class SwordMotionTests {

    private static int passed;

    private static void check(boolean condition, String name) {
        if (!condition) throw new AssertionError(name);
        passed++;
    }

    public static void main(String[] args) {
        check(SwordMotion.swordWeight(.505f,.475f)==1f, "sword center moves");
        check(SwordMotion.swordWeight(.18f,.34f)==0f, "left prism fixed");
        check(SwordMotion.swordWeight(.81f,.30f)==0f, "right prism fixed");
        check(SwordMotion.swordWeight(.51f,.88f)==0f, "bottom prism fixed");
        check(SwordMotion.pose(0,0).angle!=SwordMotion.pose(1000,0).angle, "sword sways");
        check(SwordMotion.pose(0,0).dy!=SwordMotion.pose(1000,0).dy, "sword floats");
        check(SwordMotion.pose(1000,.5f).angle!=SwordMotion.pose(1000,0).angle, "tap slash changes angle");
        check(Math.abs(SwordMotion.pose(1000,1).angle-SwordMotion.pose(1000,0).angle)<.0001, "tap returns to idle");
        check(SwordMotion.phase(-5)==0f, "phase lower bound");
        check(SwordMotion.phase(SwordMotion.SWING_MS)==1f, "phase upper bound");
        check(SwordMotion.actionFrame(1,15)==14, "last slash frame");
        check(SwordMotion.loopFrame(3000,45,3000)==0, "flame loop wraps");
        check(SwordMotion.loopFrame(2999,45,3000)==44, "last flame frame");
        for (int t=0;t<=10000;t+=16) {
            SwordMotion.Pose p=SwordMotion.pose(t,SwordMotion.phase(t%500));
            if (Math.abs(p.angle)>.32f || Math.abs(p.dx)>.04f || Math.abs(p.dy)>.04f)
                throw new AssertionError("motion bounds");
        }
        check(true,"motion stays within safe bounds");
        System.out.println("PASSED "+passed+" sword and timing checks");
    }
}
