package com.sett.batteryalarm;
class AlarmLogicTest {
    static void check(AlarmLogic.Event got,AlarmLogic.Event expected){if(got!=expected)throw new AssertionError(got+" != "+expected);}
    public static void main(String[] args){
        AlarmLogic a=new AlarmLogic();
        check(a.update(399,true,true,40,32),AlarmLogic.Event.NONE);
        check(a.update(400,true,true,40,32),AlarmLogic.Event.HOT);
        check(a.update(420,true,true,40,32),AlarmLogic.Event.NONE);
        check(a.update(350,false,true,40,32),AlarmLogic.Event.NONE);
        check(a.update(320,false,true,40,32),AlarmLogic.Event.COOL);
        check(a.update(319,false,true,40,32),AlarmLogic.Event.NONE);
        check(a.update(410,false,true,40,32),AlarmLogic.Event.NONE);
        check(a.update(410,true,true,40,32),AlarmLogic.Event.HOT);
        check(a.update(Integer.MIN_VALUE,false,true,40,32),AlarmLogic.Event.NONE);
        check(a.update(320,false,true,40,32),AlarmLogic.Event.COOL);
        check(a.update(400,false,false,40,32),AlarmLogic.Event.HOT);
        System.out.println("11 alarm state checks passed.");
    }
}
