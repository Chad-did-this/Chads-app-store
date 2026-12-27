package com.sett.homeorganizer;
class RetryPolicyTest {
    public static void main(String[] args){
        if(RetryPolicy.confirmEnd(0)||RetryPolicy.confirmEnd(1)||RetryPolicy.confirmEnd(2)||!RetryPolicy.confirmEnd(3))throw new AssertionError();
        if(!RetryPolicy.recoverable("Home workspace is not visible.")||!RetryPolicy.recoverable("Navigation gesture cancelled."))throw new AssertionError();
        if(RetryPolicy.recoverable("Cannot save public run log")||RetryPolicy.recoverable("Same name may be different apps")||RetryPolicy.recoverable("Protected widget")||RetryPolicy.recoverable("Cannot verify all folders: unnamed"))throw new AssertionError();
        if(RetryPolicy.delay(0)>=RetryPolicy.delay(1)||RetryPolicy.delay(10000)>8000)throw new AssertionError();
        System.out.println("Passed retry backoff, repeated-end confirmation and fail-closed classification.");
    }
}
