package com.sett.homeorganizerlab;
import android.graphics.Rect;
import java.util.*;

public class AutomaticPlannerTest {
 static final LauncherMap.Grid GRID=new LauncherMap.Grid(2,2,1000,2000);
 static LauncherMap.Item item(String n,int t,int cell){LauncherMap.Item i=new LauncherMap.Item(n,t,new Rect(10,10,80,80));if(cell>=0)i.cells.add(cell);return i;}
 static LauncherMap.Screen page(LauncherMap.Item... items){return new LauncherMap.Screen("Workspace",Arrays.asList(items),GRID,new Rect(0,0,1000,2000));}
 static List<List<String>> batch(String... names){List<String> a=new ArrayList<>();for(String n:names)a.add(n+" [app."+n+"]");return Collections.singletonList(a);}
 static LauncherMap.Item app(String n,int c){return item(n,LauncherMap.APP,c);}
 static void check(boolean b,String msg){if(!b)throw new AssertionError(msg);}
 static AutomaticPlanner.Decision next(List<List<String>> batches,List<LauncherMap.Screen> pages,Map<String,CsvMap.FolderInfo> folders,Set<String> blocked){AutomaticPlanner.Outcome out=AutomaticPlanner.next(batches,pages,folders,blocked);check(out.move!=null,out.message);return out.move;}
 public static void main(String[] args){
  Map<String,CsvMap.FolderInfo> folders=new HashMap<>();Set<String> blocked=new HashSet<>();
  LauncherMap.Item w=item("Widget",LauncherMap.WIDGET,3);
  List<LauncherMap.Screen> p=Arrays.asList(page(app("B",0),app("Unassigned",1),w),page(app("A",1),app("C",2)));
  AutomaticPlanner.Decision d=next(batch("A","B","C"),p,folders,blocked);check(d.kind==AutomaticPlanner.MOVE&&d.source==1&&d.target==0&&d.targetCell==2,"Fill actual hole before evicting");
  blocked.add(d.key());AutomaticPlanner.Decision other=next(batch("A","B","C"),p,folders,blocked);check(!other.label.equals(d.label)&&other.targetCell==2,"Skip blocked app");blocked.clear();
  p=Arrays.asList(page(app("B",0),app("Unassigned",1),app("A",2),w),page(app("C",2)));
  d=next(batch("A","B","C"),p,folders,blocked);check(d.label.equals("Unassigned")&&d.target==1,"Move unrelated item to existing tail");
  p=Arrays.asList(page(app("B",0),app("A",2),w),page(app("C",2),app("Unassigned",0)));
  d=next(batch("A","B","C"),p,folders,blocked);check(d.label.equals("C")&&d.targetCell==1,"Flexible cells");
  p=Arrays.asList(page(app("B",0),app("C",1),app("A",2),w),page(app("Unassigned",0),app("A",1)));
  d=next(batch("A","B","C"),p,folders,blocked);check(d.kind==AutomaticPlanner.REMOVE&&d.source==1&&d.label.equals("A"),"Remove extra only after kept copy exists");
  p=Arrays.asList(page(app("B",0),app("C",1),app("A",2),w),page(app("Unassigned",0)));
  check(AutomaticPlanner.next(batch("A","B","C"),p,folders,blocked).complete,"No unnecessary moves");
  LauncherMap.Item f=item("Tools, 2 items",LauncherMap.FOLDER,2);
  CsvMap.FolderInfo info=new CsvMap.FolderInfo();info.screens.add(new LauncherMap.Screen("Folder",Arrays.asList(app("A",-1),app("Other",-1)),GRID,new Rect(1,1,500,500)));
  p=Arrays.asList(page(app("B",0)),page(f));folders.put(CsvMap.key(1,f),info);
  d=next(batch("A","B"),p,folders,blocked);check(d.kind==AutomaticPlanner.EXTRACT&&d.source==1&&d.target==0&&d.targetCell==1,"Known folder member before drawer");
  folders.clear();p=Arrays.asList(page(app("B",0)),page(app("Other",0)));
  d=next(batch("A","B"),p,folders,blocked);check(d.kind==AutomaticPlanner.DRAWER&&d.label.equals("A"),"Drawer is fallback");
  p=Arrays.asList(page(app("Other",0),app("Other2",1),app("Other3",2),app("Other4",3)),page(app("A",0),app("X",1),app("Y",2),app("Z",3)));
  d=next(batch("A"),p,folders,blocked);check(d.target==2&&d.label.startsWith("Other"),"Append only if no space on existing tail");
  List<List<String>> two=Arrays.asList(Arrays.asList("A [a]"),Arrays.asList("B [b]"));
  p=Arrays.asList(page(app("A",0),app("B",1)),page(app("X",0)));
  d=next(two,p,folders,blocked);check(d.kind==AutomaticPlanner.MOVE&&d.label.equals("B")&&d.target==1,"Second batch starts later");
  p=Arrays.asList(page(app("A",0)),page(app("B",0)));p.get(0).protectedCells.add(1);d=next(batch("A","B"),p,folders,blocked);check(d.targetCell==2,"Protected cell cannot be picked as empty");
  // A duplicate must never trigger deletion while any selected app is missing.
  p=Arrays.asList(page(app("A",0),app("A",1),app("C",2),app("X",3)),page(app("B",0),app("A",1)));
  d=next(batch("A","B","C"),p,folders,blocked);check(d.kind==AutomaticPlanner.MOVE&&d.label.equals("X"),"Organize before duplicate cleanup");
  p=Arrays.asList(page(app("A",0),app("A",1),app("A",2),app("C",3)),page(app("B",0),app("A",1)));
  d=next(batch("A","B","C"),p,folders,blocked);check(d.kind==AutomaticPlanner.MOVE&&d.label.equals("A")&&d.target==1,"Relocate duplicate; do not delete before placement");
  p=Arrays.asList(page(app("A",0),app("B",1),app("C",2),app("A",3)),page(app("A",0),app("B",1)));
  d=next(batch("A","B","C"),p,folders,blocked);check(d.kind==AutomaticPlanner.REMOVE&&d.source==1,"Remove outside batch first");
  check(AutomaticPlanner.copies("A",p,folders)==3,"Count all home shortcuts");
  blocked.add(d.key());other=next(batch("A","B","C"),p,folders,blocked);check(other.kind==AutomaticPlanner.REMOVE&&!other.key().equals(d.key()),"Blocked removal does not stop other duplicates");blocked.clear();
  p=Arrays.asList(page(app("A",0)),page(app("B",0),app("C",1),app("D",2),app("E",3)));
  check(AutomaticPlanner.next(batch("A","B","C","D","E"),p,folders,blocked).complete,"No assigned page within a batch");
  p=Arrays.asList(page(app("A",0),app("B",1)),page(f));
  folders.put(CsvMap.key(1,f),info);
  check(AutomaticPlanner.copies("A",p,folders)==2,"Count folder member as shortcut");
  d=next(batch("A","B"),p,folders,blocked);check(d.kind==AutomaticPlanner.EXTRACT&&d.label.equals("A"),"Extract duplicate only after organization");
  folders.clear();
  p=Arrays.asList(page(app("A",0),app("B",1)),page(app("A",0),app("A",1),app("A",2)));
  check(AutomaticPlanner.copies("A",p,folders)==4,"Four copies counted");
  p=Arrays.asList(page(app("A",0),app("B",1)),page(app("A",0),app("A",1)));
  check(AutomaticPlanner.copies("A",p,folders)==3,"Observed removal reduces count exactly one");
  p=Arrays.asList(page(app("A",0),app("B",1)),page(app("Other",0)));
  check(AutomaticPlanner.copies("A",p,folders)==1&&AutomaticPlanner.next(batch("A","B"),p,folders,blocked).complete,"Never remove last copy");
  System.out.println("Automatic planner: placement, cleanup, and copy-count cases passed.");
 }
}
