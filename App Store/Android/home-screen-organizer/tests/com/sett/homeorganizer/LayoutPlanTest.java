package com.sett.homeorganizer;
import java.util.*;
class LayoutPlanTest {
 public static void main(String[] args){
 Map<Integer,String> t=LayoutPlan.parse("Page 1: B, A\nPage 2: -, C",2,2,2);
 String[] grid={"A","B",null,null,"C",null,null,null};
 List<LayoutPlan.Move> ms=LayoutPlan.moves(t,grid);for(LayoutPlan.Move m:ms){if(grid[m.to]!=null)throw new AssertionError();grid[m.to]=grid[m.from];grid[m.from]=null;}
 for(Map.Entry<Integer,String> e:t.entrySet())if(!e.getValue().equals(grid[e.getKey()]))throw new AssertionError();
 try{LayoutPlan.moves(LayoutPlan.parse("Page 1: B",2,2,1),new String[]{"Other","B",null,null});throw new AssertionError();}catch(IllegalArgumentException expected){}
 try{LayoutPlan.moves(LayoutPlan.parse("Page 1: Missing",2,2,1),new String[]{"A",null,null,null});throw new AssertionError();}catch(IllegalArgumentException expected){}
 try{LayoutPlan.parse("Page 1: A,A",2,2,1);throw new AssertionError();}catch(IllegalArgumentException expected){}
 System.out.println("Layout parsing, cross-page placement, safe cycles, occupied and missing checks passed.");
 }
}
