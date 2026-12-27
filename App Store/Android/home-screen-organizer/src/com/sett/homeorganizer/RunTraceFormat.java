package com.sett.homeorganizer;
import java.text.SimpleDateFormat;
import java.util.*;
final class RunTraceFormat {
    static String line(long time,String category,String details){
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS Z",Locale.US).format(new Date(time))
                +" | "+category+" | "+String.valueOf(details).replace("\\","\\\\").replace("\r","\\r").replace("\n","\\n");
    }
}
