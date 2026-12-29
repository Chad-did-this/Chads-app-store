package com.sett.homeorganizerlab;
import java.util.*;
public class MapAndGestureTest {
 static void check(boolean b){if(!b)throw new AssertionError();}
 public static void main(String[] args){
  List<List<String>> rows=CsvRows.parse("\"Page\",\"Cell\",\"Type\",\"Label\"\r\n\"1\",\"F4\",\"Folder\",\"Tools, 4 or more items\"\n\"2\",\"A1\",\"App\",\"A \"\"quoted\"\" app\nlabel\"\n");
  check(rows.size()==3&&rows.get(1).get(3).equals("Tools, 4 or more items")&&rows.get(2).get(3).equals("A \"quoted\" app\nlabel"));
  check(CsvRows.parse("a,b,\n").get(0).equals(Arrays.asList("a","b","")));
  check(CsvRows.cellIndex("F4",6,4)==23);check(CsvRows.cellIndex("A1",6,4)==0);
  try{CsvRows.cellIndex("G4",6,4);throw new AssertionError();}catch(IllegalArgumentException expected){}
  try{CsvRows.parse("\"bad");throw new AssertionError();}catch(IllegalArgumentException expected){}
  // Actual failed folder test: former exit y=1176 was inside the panel.
  float[] exit=GestureGeometry.folderExit(740,883,52,428,900,1205,1080,2400,297);
  check(exit[1]>1205&&exit[1]<2400*.81f);
  float[] upper=GestureGeometry.folderExit(400,1700,30,1000,1050,2050,1080,2400,297);
  check(upper[1]<1000&&upper[1]>=2400*.19f);
  try{GestureGeometry.folderExit(540,1200,0,0,1080,2400,1080,2400,297);throw new AssertionError();}catch(IllegalStateException expected){}
  float[] removeLeft=GestureGeometry.removalPickup(153,795,1080,2400,100);
  check(removeLeft[0]==253&&removeLeft[1]==895);
  float[] removeRight=GestureGeometry.removalPickup(923,255,1080,2400,100);
  check(removeRight[0]==823&&removeRight[1]>=288);
  float[] removeBottom=GestureGeometry.removalPickup(923,1590,1080,2400,100);
  check(removeBottom[0]==823&&removeBottom[1]==1490);
  check(GestureGeometry.isRemoveTarget("Remove","",139,232,491,407,1080,2400));
  check(GestureGeometry.isRemoveTarget("Remove","",364,232,716,407,1080,2400));
  check(GestureGeometry.isRemoveTarget("","Remove",502,300,668,340,1080,2400));
  check(!GestureGeometry.isRemoveTarget("Uninstall","",364,232,716,407,1080,2400));
  check(!GestureGeometry.isRemoveTarget("Remove","",364,1000,716,1100,1080,2400));
  System.out.println("Editable CSV, folder exit, removal geometry and explicit target checks passed.");
 }
}
