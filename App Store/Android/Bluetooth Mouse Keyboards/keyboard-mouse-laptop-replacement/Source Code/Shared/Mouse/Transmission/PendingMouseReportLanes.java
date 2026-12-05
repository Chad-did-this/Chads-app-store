package com.chad.laptopreplacement.transmission;

import java.util.ArrayDeque;

final class PendingMouseReportLanes {
    final ArrayDeque<PendingMouseReport> buttons = new ArrayDeque<>();
    final ArrayDeque<PendingMouseReport> movement = new ArrayDeque<>();
    final ArrayDeque<PendingMouseReport> verticalScroll = new ArrayDeque<>();
    final ArrayDeque<PendingMouseReport> horizontalScroll = new ArrayDeque<>();

    private long nextOrder;
    private int lastDataLane = -1;





    ArrayDeque<PendingMouseReport> lane(PendingMouseReport report) {
        if (report.edge) return buttons;
        if (report.pan) return horizontalScroll;
        if (report.x != 0 || report.y != 0) return movement;
        return verticalScroll;
    }





    ArrayDeque<PendingMouseReport> dataLane(int index) {
        if (index == 0) return movement;
        if (index == 1) return verticalScroll;
        return horizontalScroll;
    }





    void addLast(PendingMouseReport report) {
        report.order = nextOrder++;
        lane(report).addLast(report);
    }





    void add(PendingMouseReport report) { addLast(report); }





    void addFirst(PendingMouseReport report) {
        lane(report).addFirst(report);
    }





    PendingMouseReport mergeTail(int x,int y,int wheel,boolean pan) {
        ArrayDeque<PendingMouseReport> lane = pan ? horizontalScroll
                : (x != 0 || y != 0 ? movement : verticalScroll);
        PendingMouseReport tail = lane.peekLast();
        PendingMouseReport barrier = buttons.peekLast();
        return tail != null && (barrier == null || tail.order > barrier.order) ? tail : null;
    }





    void remove(PendingMouseReport report) {
        buttons.remove(report);
        movement.remove(report);
        verticalScroll.remove(report);
        horizontalScroll.remove(report);
    }





    PendingMouseReport peekFirst() {
        PendingMouseReport oldest = buttons.peekFirst();
        for (int i = 0; i < 3; i++) {
            PendingMouseReport candidate = dataLane(i).peekFirst();
            if (candidate != null && (oldest == null || candidate.order < oldest.order)) oldest = candidate;
        }
        return oldest;
    }





    PendingMouseReport peek() { return peekFirst(); }





    PendingMouseReport peekLast() {
        PendingMouseReport newest = buttons.peekLast();
        for (int i = 0; i < 3; i++) {
            PendingMouseReport candidate = dataLane(i).peekLast();
            if (candidate != null && (newest == null || candidate.order > newest.order)) newest = candidate;
        }
        return newest;
    }





    PendingMouseReport selectNext() {
        PendingMouseReport oldest = peekFirst();
        if (oldest == null) return null;
        if (oldest.edge) {
            lastDataLane = -1;
            return buttons.pollFirst();
        }

        int oldestLane = lane(oldest) == movement ? 0 : (oldest.pan ? 2 : 1);
        int selected = MouseReportLaneArbitration.choose(this,oldestLane,lastDataLane);
        lastDataLane = selected;
        return dataLane(selected).pollFirst();
    }





    int size() {
        return buttons.size()+movement.size()+verticalScroll.size()+horizontalScroll.size();
    }





    boolean isEmpty() { return size() == 0; }





    void clearMotion() {
        movement.clear();
        verticalScroll.clear();
        horizontalScroll.clear();
        lastDataLane = -1;
    }





    void clear() {
        clearMotion();
        buttons.clear();
    }
}
