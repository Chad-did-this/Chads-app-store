package com.sett.homeorganizerlab;
import java.util.*;
import java.util.regex.*;

/** Imports the existing versioned plan, using packages instead of ambiguous labels. */
final class PlanImporter {
 private static final Pattern PAGE=Pattern.compile("^Page ([0-9]+) • batch ([0-9]+) • ([0-9]+)/([0-9]+) available cells$");
 private static final Pattern APP=Pattern.compile("^  (.+) \\[([A-Za-z0-9_.]+)\\]$");
 static String packageOf(String app){int pos=app.lastIndexOf(" [");if(pos<0||!app.endsWith("]"))throw new IllegalArgumentException("Invalid app entry");return app.substring(pos+2,app.length()-1);}
 static List<List<String>> parse(String text){
  List<List<String>> groups=new ArrayList<>();Set<String> packages=new HashSet<>();int page=0,batch=0,expected=0,seen=0;boolean header=false;
  for(String line:text.split("\\r?\\n")){
   if(line.trim().isEmpty())continue;
   if(!header){if(!line.startsWith("BATCH LAYOUT PLAN | "))throw new IllegalArgumentException("Choose a versioned organizer plan TXT.");header=true;continue;}
   if(line.equals("Known widget footprints reserved.")||line.equals("No current widget scan; capacity is an estimate."))continue;
   if(line.startsWith("Unassigned apps/folders follow all selected batches."))continue;
   Matcher p=PAGE.matcher(line);
   if(p.matches()){
    if(seen!=expected||Integer.parseInt(p.group(1))!=page+1)throw new IllegalArgumentException("Plan page count is incomplete or out of order.");
    page++;int next=Integer.parseInt(p.group(2));expected=Integer.parseInt(p.group(3));int capacity=Integer.parseInt(p.group(4));seen=0;
    if(expected<1||expected>capacity||next<1||next<batch||next>batch+1)throw new IllegalArgumentException("Invalid batch/page.");
    if(next!=batch){groups.add(new ArrayList<>());batch=next;}continue;
   }
   Matcher a=APP.matcher(line);
   if(!a.matches()||batch==0||seen>=expected)throw new IllegalArgumentException("Unexpected line in plan: "+line);
   if(!packages.add(a.group(2)))throw new IllegalArgumentException("Package appears twice: "+a.group(2));groups.get(batch-1).add(line.substring(2));seen++;
  }
  if(!header||groups.isEmpty()||seen!=expected)throw new IllegalArgumentException("Plan is incomplete.");
  return groups;
 }
}
