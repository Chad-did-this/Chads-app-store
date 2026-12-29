package com.sett.homeorganizerlab;
import android.graphics.Rect;
import java.util.*;
public class CsvMapRoundTripTest {
 static void check(boolean b){if(!b)throw new AssertionError();}
 static LauncherMap.Item item(String name,int type,Rect bounds,Integer... cells){
  LauncherMap.Item i=new LauncherMap.Item(name,type,bounds);i.cells.addAll(Arrays.asList(cells));return i;
 }
 public static void main(String[] args){
  LauncherMap.Grid grid=new LauncherMap.Grid(4,6,1080,2400);
  Rect full=new Rect(0,0,1080,2400);
  LauncherMap.Item w=item("At a glance",LauncherMap.WIDGET,new Rect(50,160,1030,399),0,1,2,3);
  LauncherMap.Item x=item("Docs",LauncherMap.APP,new Rect(50,426,266,666),4);
  LauncherMap.Item f=item("Tools, 4 or more items",LauncherMap.FOLDER,new Rect(305,426,521,666),5);
  LauncherMap.Item x2=item("Docs",LauncherMap.APP,new Rect(560,426,776,666),6);
  LauncherMap.Screen p1=new LauncherMap.Screen("Workspace",Arrays.asList(w,x,f,x2),grid,full);
  LauncherMap.Item b=item("B",LauncherMap.APP,new Rect(50,693,266,933),8);
  LauncherMap.Screen p2=new LauncherMap.Screen("Workspace",Arrays.asList(b),grid,full);
  CsvMap.FolderInfo info=new CsvMap.FolderInfo();
  LauncherMap.Item child1=item("A \"quoted\" app",LauncherMap.APP,new Rect(100,600,300,800));
  LauncherMap.Item child2=item("With, commas",LauncherMap.APP,new Rect(400,600,600,800));
  info.screens.add(new LauncherMap.Screen("Folder",Arrays.asList(child1,child2),grid,new Rect(60,420,900,1200)));
  p2.protectedCells.add(9);Map<String,CsvMap.FolderInfo> folders=new HashMap<>();folders.put(CsvMap.key(0,f),info);
  String csv=CsvMap.render(Arrays.asList(p1,p2),folders);
  CsvMap.Loaded loaded=CsvMap.load(csv,grid);
  check(loaded.pages.size()==2&&loaded.pages.get(0).signature().equals(p1.signature())&&loaded.pages.get(1).signature().equals(p2.signature()));
  check(loaded.pages.get(0).reserved()==4&&loaded.folders.size()==1&&loaded.folders.get(CsvMap.key(0,f)).screens.get(0).items.size()==2);
  check(CsvMap.render(loaded.pages,loaded.folders).equals(csv));
  check(loaded.pages.get(1).protectedCells.contains(9)&&!loaded.pages.get(1).free(3,2,1,1,null)&&loaded.pages.get(1).reserved()==1);
  try{CsvMap.load(csv.replaceFirst("\"1\",\"A1\"","\"1\",\"A2\""),grid);throw new AssertionError();}catch(IllegalArgumentException expected){}
  System.out.println("Editable workspace CSV round-trip passed.");
 }
}
