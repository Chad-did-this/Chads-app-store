package com.sett.homeorganizerlab;
import android.content.*;
import android.os.*;
import android.provider.MediaStore;
import android.net.Uri;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.*;

final class LocalRecords {
 static String timestamp(){return new SimpleDateFormat("yyyyMMdd-HHmmss-SSS",Locale.US).format(new Date());}
 static final String FOLDER="Home Screen Organizer V2";
 static OutputStream create(Context c,String name)throws IOException{
  if(Build.VERSION.SDK_INT>=29){
   ContentValues v=new ContentValues();v.put(MediaStore.MediaColumns.DISPLAY_NAME,name);v.put(MediaStore.MediaColumns.MIME_TYPE,name.endsWith(".csv")?"text/csv":"text/plain");v.put(MediaStore.MediaColumns.RELATIVE_PATH,Environment.DIRECTORY_DOWNLOADS+"/"+FOLDER);
   Uri uri=c.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,v);if(uri==null)throw new IOException("Cannot create Downloads file.");
   OutputStream out=c.getContentResolver().openOutputStream(uri,"w");if(out==null)throw new IOException("Cannot open Downloads file.");return out;
  }
  File dir=new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),FOLDER);if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Cannot create log folder.");return new FileOutputStream(new File(dir,name));
 }
 static void saveCurrentCsv(Context c,SharedPreferences prefs,String value)throws IOException{
  if(Build.VERSION.SDK_INT>=29){
   Uri uri=null;String stored=prefs.getString("currentCsvUri","");
   if(!stored.isEmpty())try{uri=Uri.parse(stored);try(OutputStream out=c.getContentResolver().openOutputStream(uri,"wt")){if(out==null)throw new IOException("Cannot reopen CSV");out.write(value.getBytes(StandardCharsets.UTF_8));return;}}catch(Exception ignored){uri=null;}
   ContentValues v=new ContentValues();v.put(MediaStore.MediaColumns.DISPLAY_NAME,"Current Layout.csv");v.put(MediaStore.MediaColumns.MIME_TYPE,"text/csv");v.put(MediaStore.MediaColumns.RELATIVE_PATH,Environment.DIRECTORY_DOWNLOADS+"/"+FOLDER);
   uri=c.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,v);if(uri==null)throw new IOException("Cannot create layout CSV.");
   try(OutputStream out=c.getContentResolver().openOutputStream(uri,"wt")){if(out==null)throw new IOException("Cannot write layout CSV.");out.write(value.getBytes(StandardCharsets.UTF_8));}
   prefs.edit().putString("currentCsvUri",uri.toString()).apply();
  }else save(c,"Current Layout.csv",value);
 }
 // Read the same editable CSV that the scanner writes, rather than
 // depending on the accessibility service's process-local page list.
 static String readCurrentCsv(Context c,SharedPreferences prefs)throws IOException{
  InputStream in;
  if(Build.VERSION.SDK_INT>=29){
   String stored=prefs.getString("currentCsvUri","");
   if(stored.isEmpty())throw new FileNotFoundException("No saved layout CSV.");
   in=c.getContentResolver().openInputStream(Uri.parse(stored));
  }else in=new FileInputStream(new File(new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),FOLDER),"Current Layout.csv"));
  if(in==null)throw new IOException("Layout CSV unavailable.");
  try(InputStream src=in;ByteArrayOutputStream bytes=new ByteArrayOutputStream()){
   byte[] buffer=new byte[8192];int n;while((n=src.read(buffer))!=-1){if(bytes.size()+n>2*1024*1024)throw new IOException("Layout CSV exceeds two megabytes.");bytes.write(buffer,0,n);}
   return new String(bytes.toByteArray(),StandardCharsets.UTF_8);
  }
 }
 static void save(Context c,String name,String value)throws IOException{try(OutputStream o=create(c,name)){o.write(value.getBytes(StandardCharsets.UTF_8));}}
}
