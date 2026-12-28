package com.sett.homeorganizerlab;
import java.util.*;
public class BatchPlannerTest {
 static void check(boolean b){if(!b)throw new AssertionError();}
 public static void main(String[] args){
  List<List<String>> groups=Arrays.asList(Arrays.asList("A","B","C","D","E"),Arrays.asList("Solo"),Arrays.asList("F","G"));
  List<BatchPlanner.Page> pages=BatchPlanner.plan(groups,4,new int[]{1,0,0,2});
  check(pages.size()==4&&pages.get(0).apps.size()==3&&pages.get(1).apps.size()==2);
  check(pages.get(2).apps.equals(Arrays.asList("Solo"))&&pages.get(3).apps.size()==2);
  check(pages.get(3).capacity==2);
  check(BatchPlanner.plan(Arrays.asList(Arrays.asList("A")),4,new int[]{4}).get(0).apps.isEmpty());
  try{BatchPlanner.plan(Arrays.asList(Arrays.asList("A"),Arrays.asList("A")),4,new int[0]);throw new AssertionError();}catch(IllegalArgumentException expected){}
  try{BatchPlanner.plan(Arrays.asList(Collections.emptyList()),4,new int[0]);throw new AssertionError();}catch(IllegalArgumentException expected){}
  System.out.println("Batch planner tests passed");
 }
}
