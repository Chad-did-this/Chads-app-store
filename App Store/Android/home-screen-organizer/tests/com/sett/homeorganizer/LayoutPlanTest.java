package com.sett.homeorganizer;
import java.util.*;
class LayoutPlanTest {
 static void check(boolean b){if(!b)throw new AssertionError();}
 static String[] simulate(String[] grid,LayoutPlan.Result r,int cells){String[] a=Arrays.copyOf(grid,Math.max(grid.length,r.finalGrid.length+cells));for(LayoutPlan.Move m:r.moves){if(m.to>=a.length)a=Arrays.copyOf(a,m.to+cells);check(a[m.to]==null);if(m.from>=0){check(LayoutPlan.eq(a[m.from],m.name));a[m.from]=null;}a[m.to]=m.name;}return a;}
 static void verify(Map<Integer,String> t,String[] g){for(Map.Entry<Integer,String> e:t.entrySet())check(LayoutPlan.eq(g[e.getKey()],e.getValue()));}
 public static void main(String[] args){
 Map<Integer,String> t=LayoutPlan.parse("Page 1: B, A\nPage 2: -, C",2,2,16);
 String[] original={"A","B",null,null,"C",null,null,null};
 verify(t,simulate(original,LayoutPlan.plan(t,original,4,Collections.emptySet()),4));
 // Completely full cycle creates one transient page, then empties it.
 Map<Integer,String> cycle=LayoutPlan.parse("Page 1: B,A,D,C",2,2,16);String[] full={"A","B","C","D"};
 LayoutPlan.Result r=LayoutPlan.plan(cycle,full,4,Collections.emptySet());verify(cycle,simulate(full,r,4));check(r.finalGrid.length==4);check(r.moves.stream().anyMatch(m->m.staging&&m.to>=4));
 // Unrequested occupant is relocated, never dropped. Drawer / folder source uses external move.
 Map<Integer,String> add=LayoutPlan.parse("Page 1: New",2,2,16);r=LayoutPlan.plan(add,full,4,new HashSet<>(Arrays.asList("new")));String[] added=simulate(full,r,4);verify(add,added);for(String n:full)check(LayoutPlan.find(added,n)>=0);check(r.finalGrid.length==8&&r.overflow==1);
 // New page and reserved widget mapping.
 Map<Integer,String> newPage=LayoutPlan.parse("Page 2: A",2,2,16);r=LayoutPlan.plan(newPage,full,4,Collections.emptySet());verify(newPage,simulate(full,r,4));
 Map<Integer,String> fitted=LayoutPlan.fit(LayoutPlan.parse("Page 1: A,B",2,2,16),new String[]{"[widget]","[widget]","A","B"},4);check(fitted.get(2).equals("A")&&fitted.get(3).equals("B"));
 try{LayoutPlan.plan(LayoutPlan.parse("Page 3: A",2,2,16),full,4,Collections.emptySet());throw new AssertionError();}catch(IllegalArgumentException expected){}
 try{LayoutPlan.plan(add,full,4,Collections.emptySet());throw new AssertionError();}catch(IllegalArgumentException expected){}
 try{LayoutPlan.parse("Page 1: A,A",2,2,16);throw new AssertionError();}catch(IllegalArgumentException expected){}
 Map<Integer,String> cmd=LayoutPlan.commandTargets(LayoutPlan.parseCommands("put Chrome on page 1\nmove GitHub to page 2 row 2 column 1",2,2,16),new String[]{"[widget]","A",null,"B"},2,2);check(cmd.get(2).equals("Chrome")&&cmd.get(6).equals("GitHub"));
 System.out.println("Passed: cross-page, full-grid swap, staging cleanup, overflow preservation, external apps, new pages, widgets, invalid gaps, missing/duplicate labels.");
 }
}
