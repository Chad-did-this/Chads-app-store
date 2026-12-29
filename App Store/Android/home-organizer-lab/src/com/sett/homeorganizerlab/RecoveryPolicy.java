package com.sett.homeorganizerlab;

/** Retry interruptions without retrying unrelated verification failures. */
final class RecoveryPolicy {
 static boolean shouldRecover(String reason,String obstruction,boolean scanning){
  return !obstruction.isEmpty()||reason.startsWith("Launcher interrupted:")||
    reason.contains("Pixel Launcher is not visible")||
    reason.contains("Home workspace is not visible")||
    reason.contains("Return to the home workspace first")||
    reason.contains("Workspace did not settle")||
    (scanning&&(reason.equals("Android cancelled the gesture.")||reason.equals("Android rejected the gesture.")));
 }
 static long delay(int attempts){return Math.min(10000L,2000L+1000L*Math.max(0,attempts-1));}
}
