package com.sett.homeorganizerlab;
public final class RecoveryPolicyTest {
 static void expect(boolean value){if(!value)throw new AssertionError();}
 public static void main(String[] args){
  expect(RecoveryPolicy.shouldRecover("Launcher interrupted: Unexpected foreground: app","",false));
  expect(RecoveryPolicy.shouldRecover("Pixel Launcher is not visible.","",false));
  expect(RecoveryPolicy.shouldRecover("Home workspace is not visible.","",true));
  expect(RecoveryPolicy.shouldRecover("Wrong destination page","Heads-up notification visible",false));
  expect(RecoveryPolicy.shouldRecover("Android cancelled the gesture.","",true));
  expect(!RecoveryPolicy.shouldRecover("Wrong destination page","",false));
  expect(!RecoveryPolicy.shouldRecover("Duplicate count did not decrease by exactly one.","",false));
  expect(!RecoveryPolicy.shouldRecover("Android cancelled the gesture.","",false));
  expect(RecoveryPolicy.delay(1)==2000&&RecoveryPolicy.delay(100)==10000);
  System.out.println("Interruption recovery policy passed");
 }
}
