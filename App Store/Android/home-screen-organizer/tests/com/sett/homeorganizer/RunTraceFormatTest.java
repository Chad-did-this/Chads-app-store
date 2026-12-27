package com.sett.homeorganizer;
class RunTraceFormatTest {
    public static void main(String[] args){
        String line=RunTraceFormat.line(0,"SCAN","Page 1\nDocs\r\nDrive");
        if(!line.contains(" | SCAN | Page 1\\nDocs\\r\\nDrive")||line.contains("\n")||line.contains("\r"))throw new AssertionError(line);
        String path=RunTraceFormat.line(1,"MOVE","Docs: P1 R1 C2 → P2 R3 C4");
        if(!path.contains("Docs: P1 R1 C2 → P2 R3 C4"))throw new AssertionError(path);
        System.out.println("Passed operation log timestamp, category and single-line event formatting.");
    }
}
