package com.sett.homeorganizerlab;
import java.util.*;
public class EmptyCellRulesTest {
 static void check(boolean b){if(!b)throw new AssertionError();}
 public static void main(String[] args){
  Set<String> full=new HashSet<>(Arrays.asList("Wallpaper & style","Widgets","Home settings"));
  check(EmptyCellRules.blankMenu(true,full,false));
  check(!EmptyCellRules.blankMenu(false,full,false));
  check(!EmptyCellRules.blankMenu(true,full,true));
  check(!EmptyCellRules.blankMenu(true,Collections.singleton("Widgets"),false));
  check(!EmptyCellRules.blankMenu(false,Collections.singleton("Widget Resize Frame"),true));
  System.out.println("Empty cell evidence rules passed.");
 }
}
