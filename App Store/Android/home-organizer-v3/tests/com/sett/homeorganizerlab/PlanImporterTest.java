package com.sett.homeorganizerlab;
import java.util.*;
public final class PlanImporterTest {
 public static void main(String[] args){
  String header="BATCH LAYOUT PLAN | 4 x 6\nKnown widget footprints reserved.\n";
  String input=header+"\nPage 1 • batch 1 • 1/20 available cells\n  One [com.example.one]\n\nPage 2 • batch 1 • 1/24 available cells\n  Two [com.example.two]\n\nPage 3 • batch 2 • 1/24 available cells\n  Three [com.example.three]\n";
  List<List<String>> groups=PlanImporter.parse(input);
  if(groups.size()!=2||groups.get(0).size()!=2||!PlanImporter.packageOf(groups.get(1).get(0)).equals("com.example.three"))throw new AssertionError("Import grouping lost");
  invalid(input.replace("com.example.three","com.example.two"));invalid(input.replace("Page 2","Page 4"));invalid(input.replace("1/24","2/24"));invalid("other file");
  System.out.println("Plan import tests passed.");
 }
 static void invalid(String s){try{PlanImporter.parse(s);}catch(IllegalArgumentException expected){return;}throw new AssertionError("Accepted invalid plan");}
}
