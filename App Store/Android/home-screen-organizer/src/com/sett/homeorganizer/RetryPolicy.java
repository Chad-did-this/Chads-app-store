package com.sett.homeorganizer;

final class RetryPolicy {
    // Repeated transient failures wait longer, but are not stopped by a fixed retry count.
    static long delay(int attempt){return Math.min(8000L,400L*(1L<<Math.min(5,Math.max(0,attempt))));}
    static boolean confirmEnd(int repeated){return repeated>=3;}
    static boolean recoverable(String message){
        if(message==null)return false;
        return message.startsWith("Home workspace is not visible")||message.startsWith("Cannot read Pixel Launcher")
            ||message.startsWith("Launcher not active")||message.startsWith("Launcher is not active")
            ||message.startsWith("Navigation gesture cancelled")||message.startsWith("Android rejected gesture")
            ||message.startsWith("Page no longer matches scan")||message.startsWith("Workspace changed while reading")
            ||message.startsWith("Folder did not close")||message.startsWith("Source folder did not open")
            ||message.startsWith("Source list not available")||message.startsWith("Source icon changed")
            ||message.startsWith("Duplicate source changed")||message.startsWith("Cannot verify all folders")
            ||message.startsWith("Remove target changed")||message.startsWith("Cannot confirm the left Remove target")
            ||message.startsWith("Source panel did not release");
    }
}
