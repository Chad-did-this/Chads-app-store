package com.chad.laptopreplacement.transmission;

public final class MouseReportLaneArbitrationCheck {
    private static final MouseReportTransmissionController.Target TARGET = (buttons,x,y,wheel) -> true;
    private static final long NOW = 1_000_000_000L;
    private static int assertions;





    public static void main(String[] args) {
        checkIndependentBudgets();
        checkFairSelection();
        checkButtonBarriers();
        checkMergingAndRetry();
        checkResetAndExpiry();
        System.out.println("PASS: "+assertions+" lane arbitration assertions (independent budgets, fairness, button barriers, merging, retry and reset)");
    }





    private static void require(boolean condition,String message) {
        assertions++;
        if (!condition) throw new AssertionError(message);
    }





    private static PendingMouseReport motion(int mask,int value,long timestamp) {
        return new PendingMouseReport(TARGET,mask,value,0,0,false,false,timestamp);
    }





    private static PendingMouseReport scroll(int mask,int value,boolean pan,long timestamp) {
        return new PendingMouseReport(TARGET,mask,0,0,value,false,pan,timestamp);
    }





    private static PendingMouseReport edge(int mask) {
        return new PendingMouseReport(TARGET,mask,0,0,0,true,false,NOW);
    }





    private static void checkIndependentBudgets() {
        MouseReportTransmissionController output = new MouseReportTransmissionController();

        try {
            synchronized (output.queueLock) {
                output.clock.setRate(60);
                PendingMouseReportLanes lanes = output.queue;
                PendingMouseReport fresh = motion(0,17,NOW);
                lanes.add(fresh);

                for (int i = 0; i < 1000; i++) {
                    lanes.add(scroll(0,1,false,NOW+i));
                    lanes.add(scroll(0,1,true,NOW+i));
                    PendingMouseReportBacklogLimit.trim(output,NOW+i);
                    require(lanes.movement.peekFirst()==fresh,"Scroll overflow consumed cursor movement");
                    require(lanes.verticalScroll.size()<=4 && lanes.horizontalScroll.size()<=4,"Scroll lane exceeded budget");
                    require(lanes.size()<=64,"Total queue exceeded global limit");
                }

                require(lanes.size()==9,"Independent scroll budgets incorrect");
                require(output.statistics().contains("vertical scroll 996 | horizontal scroll 996"),"Scroll loss not accounted for");
            }
        } finally {
            output.close();
        }
    }





    private static void checkFairSelection() {
        PendingMouseReportLanes lanes = new PendingMouseReportLanes();

        for (int i = 0; i < 8; i++) lanes.add(motion(0,127,NOW+i));

        PendingMouseReport vertical = scroll(0,3,false,NOW);
        PendingMouseReport horizontal = scroll(0,4,true,NOW);
        lanes.add(vertical);
        lanes.add(horizontal);

        require(lanes.selectNext().x==127,"Oldest movement not selected");
        require(lanes.selectNext()==vertical,"Vertical scroll starved by movement");
        require(lanes.selectNext().x==127,"Movement not resumed");
        require(lanes.selectNext()==horizontal,"Horizontal scroll starved by movement");
        require(lanes.movement.size()==6,"Selection discarded pending movement");
    }





    private static void checkButtonBarriers() {
        PendingMouseReportLanes lanes = new PendingMouseReportLanes();
        PendingMouseReport press = edge(1);
        PendingMouseReport release = edge(0);
        PendingMouseReport secondPress = edge(1);
        PendingMouseReport drag = motion(1,5,NOW);
        PendingMouseReport wheel = scroll(1,2,false,NOW);
        PendingMouseReport free = motion(0,7,NOW);
        PendingMouseReport secondDrag = motion(1,9,NOW);

        lanes.add(press);
        lanes.add(drag);
        lanes.add(wheel);
        lanes.add(release);
        lanes.add(free);
        lanes.add(secondPress);
        lanes.add(secondDrag);

        require(lanes.selectNext()==press,"Drag began before press");
        require(lanes.selectNext()==drag,"Drag motion reordered");
        require(lanes.selectNext()==wheel,"Scroll passed release");
        require(lanes.selectNext()==release,"Release passed earlier drag data");
        require(lanes.selectNext()==free,"Later press passed free cursor movement");
        require(lanes.selectNext()==secondPress,"Repeated button state crossed barrier");
        require(lanes.selectNext()==secondDrag,"Repeated drag had wrong button epoch");
        require(lanes.isEmpty(),"Queue failed to drain");
    }





    private static void checkMergingAndRetry() {
        MouseReportTransmissionController output = new MouseReportTransmissionController();

        try {
            synchronized (output.queueLock) {
                PendingMouseReportLanes lanes = output.queue;
                PendingMouseReport first = motion(1,5,NOW);
                PendingMouseReport vertical = scroll(1,2,false,NOW+1);
                PendingMouseReport barrier = edge(0);
                PendingMouseReport future = motion(0,8,NOW+2);

                lanes.add(first);
                lanes.add(vertical);
                lanes.add(barrier);
                require(lanes.mergeTail(1,0,0,false)==null,"Input merged across pending button transition");
                lanes.add(future);

                PendingMouseReport selected = lanes.selectNext();
                require(selected==first,"Unexpected first report");
                AdjacentMouseMovementReportCombiner.combine(output,selected,NOW+2);
                require(selected.x==5 && selected.wheel==2 && selected.updated==NOW+1,"Compatible movement and wheel did not combine");
                require(lanes.selectNext()==barrier,"Combiner crossed button barrier");
                lanes.addFirst(barrier);
                require(lanes.selectNext()==barrier,"Retry lost original position");
                require(lanes.selectNext()==future,"Fresh movement blocked after retry");
            }
        } finally {
            output.close();
        }
    }





    private static void checkResetAndExpiry() {
        MouseReportTransmissionController output = new MouseReportTransmissionController();

        try {
            synchronized (output.queueLock) {
                PendingMouseReportLanes lanes = output.queue;
                PendingMouseReport press = edge(1);
                lanes.add(press);
                lanes.add(motion(1,3,NOW));
                lanes.add(scroll(1,4,false,NOW));
                lanes.add(scroll(1,5,true,NOW));
                PendingMouseReport fresh = motion(1,6,NOW+100_000_000L);
                lanes.add(fresh);

                PendingMouseReportBacklogLimit.trim(output,NOW+121_000_000L);
                require(lanes.size()==2 && lanes.movement.peekFirst()==fresh,"Expiry did not preserve fresh movement");
                require(lanes.buttons.peekFirst()==press,"Expiry removed button edge");
                output.discardMotion();
                require(lanes.size()==1 && lanes.peekFirst()==press,"Motion reset removed edge or retained data");
                lanes.clear();
                require(lanes.isEmpty(),"Full reset retained reports");
            }
        } finally {
            output.close();
        }
    }
}
