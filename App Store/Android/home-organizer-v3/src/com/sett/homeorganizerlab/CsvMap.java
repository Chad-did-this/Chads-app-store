package com.sett.homeorganizerlab;
import java.util.*;
import android.graphics.Rect;
import java.util.regex.*;

final class CsvMap {
 static String cell(int row,int col){return String.valueOf((char)('A'+row-1))+col;}
 static String esc(String s){return "\""+s.replace("\"","\"\"")+"\"";}
 static void line(StringBuilder b,String... values){for(int i=0;i<values.length;i++){if(i>0)b.append(',');b.append(esc(values[i]));}b.append('\n');}
 static String key(int page,LauncherMap.Item item){return page+"|"+(item.cells.isEmpty()?"?":item.cells.iterator().next())+"|"+item.name;}
 static final class FolderInfo {
  final List<LauncherMap.Screen> screens=new ArrayList<>();String status="verified visible members";
 }
 static List<Integer> anchors(List<LauncherMap.Item> items,boolean x,int tolerance){
  List<Integer> sorted=new ArrayList<>(),result=new ArrayList<>();for(LauncherMap.Item item:items)sorted.add(Math.round(x?item.bounds.exactCenterX():item.bounds.exactCenterY()));Collections.sort(sorted);for(int value:sorted)if(result.isEmpty()||Math.abs(result.get(result.size()-1)-value)>tolerance)result.add(value);return result;
 }
 static int nearest(List<Integer> values,int v){int best=0;for(int i=1;i<values.size();i++)if(Math.abs(values.get(i)-v)<Math.abs(values.get(best)-v))best=i;return best+1;}
 static final class Loaded {
  final List<LauncherMap.Screen> pages=new ArrayList<>();
  final Map<String,FolderInfo> folders=new LinkedHashMap<>();
 }
 private static Rect rect(String value){
  Matcher m=Pattern.compile("\\[(-?\\d+),(-?\\d+)\\]\\[(-?\\d+),(-?\\d+)\\]").matcher(value);
  if(!m.matches())throw new IllegalArgumentException("Invalid saved bounds: "+value);
  Rect r=new Rect(Integer.parseInt(m.group(1)),Integer.parseInt(m.group(2)),Integer.parseInt(m.group(3)),Integer.parseInt(m.group(4)));
  if(r.isEmpty())throw new IllegalArgumentException("Empty saved bounds.");
  return r;
 }
 private static final class SavedPage {
  final Map<Integer,LauncherMap.Item> occupied=new HashMap<>();
  final Map<String,LauncherMap.Item> objects=new LinkedHashMap<>();
  final BitSet cells=new BitSet();final Set<Integer> protectedCells=new TreeSet<>();
 }
 private static final class SavedFolderPage {
  Rect region;final List<LauncherMap.Item> members=new ArrayList<>();
 }
 static Loaded load(String input,LauncherMap.Grid grid){
  List<List<String>> rows=CsvRows.parse(input);
  List<String> header=Arrays.asList("Page","Cell","Type","Label","RowSpan","ColumnSpan","FolderPage","FolderMemberCell","Bounds","Status");
  if(rows.isEmpty()||!rows.get(0).equals(header))throw new IllegalArgumentException("Layout CSV header does not match V2.");
  TreeMap<Integer,SavedPage> byPage=new TreeMap<>();List<List<String>> children=new ArrayList<>();
  for(int i=1;i<rows.size();i++){
   List<String> v=rows.get(i);if(v.size()!=10)throw new IllegalArgumentException("Invalid CSV row "+(i+1));
   int pg=Integer.parseInt(v.get(0))-1;if(pg<0||pg>=64)throw new IllegalArgumentException("Invalid page number.");
   int cell=CsvRows.cellIndex(v.get(1),grid.rows,grid.columns);String type=v.get(2);
   if(type.startsWith("Folder ")){children.add(v);continue;}
   SavedPage p=byPage.computeIfAbsent(pg,k->new SavedPage());
   if(p.cells.get(cell))throw new IllegalArgumentException("Two objects at page "+(pg+1)+" "+v.get(1));
   p.cells.set(cell);if(type.equals("Empty"))continue;if(type.equals("Protected")){p.protectedCells.add(cell);continue;}
   int kind=type.equals("App")?LauncherMap.APP:type.equals("Folder")?LauncherMap.FOLDER:type.equals("Widget")?LauncherMap.WIDGET:-1;
   if(kind<0||v.get(3).isEmpty())throw new IllegalArgumentException("Unknown CSV object type or label.");
   Rect bounds=rect(v.get(8));if(bounds.right<0||bounds.bottom<0||bounds.left>=grid.width||bounds.top>=grid.height)throw new IllegalArgumentException("Saved object outside screen.");
   String id=kind+"|"+v.get(3)+"|"+bounds.toShortString();
   LauncherMap.Item item=p.objects.get(id);if(item==null){item=new LauncherMap.Item(v.get(3),kind,bounds);p.objects.put(id,item);}
   if(kind!=LauncherMap.WIDGET&&!item.cells.isEmpty())throw new IllegalArgumentException("App or folder occupies more than one cell.");
   item.cells.add(cell);p.occupied.put(cell,item);
  }
  if(byPage.isEmpty())throw new IllegalArgumentException("CSV has no workspace pages.");
  Loaded out=new Loaded();int count=grid.columns*grid.rows;
  for(int pg=0;pg<byPage.size();pg++){
   SavedPage p=byPage.get(pg);if(p==null||p.cells.cardinality()!=count)throw new IllegalArgumentException("Page "+(pg+1)+" is incomplete in saved CSV.");
   for(LauncherMap.Item item:p.objects.values())if(item.type==LauncherMap.WIDGET){
    int minr=grid.rows,maxr=0,minc=grid.columns,maxc=0;
    for(int cell:item.cells){minr=Math.min(minr,grid.row(cell));maxr=Math.max(maxr,grid.row(cell));minc=Math.min(minc,grid.col(cell));maxc=Math.max(maxc,grid.col(cell));}
    if(item.cells.size()!=(maxr-minr+1)*(maxc-minc+1))throw new IllegalArgumentException("Invalid widget footprint.");
   }
   LauncherMap.Screen screen=new LauncherMap.Screen("Workspace",new ArrayList<>(p.objects.values()),grid,new Rect(0,0,grid.width,grid.height));screen.protectedCells.addAll(p.protectedCells);out.pages.add(screen);
  }
  Map<String,TreeMap<Integer,SavedFolderPage>> panels=new LinkedHashMap<>();
  for(List<String> v:children){
   int pg=Integer.parseInt(v.get(0))-1,cell=CsvRows.cellIndex(v.get(1),grid.rows,grid.columns);SavedPage p=byPage.get(pg);
   LauncherMap.Item owner=p==null?null:p.occupied.get(cell);if(owner==null||owner.type!=LauncherMap.FOLDER)throw new IllegalArgumentException("Folder member without matching folder.");
   String folder=key(pg,owner);FolderInfo info=out.folders.computeIfAbsent(folder,k->new FolderInfo());
   if(v.get(2).equals("Folder status")){info.status=v.get(9);continue;}
   int index=Integer.parseInt(v.get(6))-1;if(index<0||index>=64)throw new IllegalArgumentException("Invalid folder page.");
   SavedFolderPage panel=panels.computeIfAbsent(folder,k->new TreeMap<>()).computeIfAbsent(index,k->new SavedFolderPage());
   if(v.get(2).equals("Folder grid"))panel.region=rect(v.get(8));
   else if(v.get(2).equals("Folder member")){panel.members.add(new LauncherMap.Item(v.get(3),LauncherMap.APP,rect(v.get(8))));info.status=v.get(9);}
   else throw new IllegalArgumentException("Unknown folder CSV record.");
  }
  for(Map.Entry<String,TreeMap<Integer,SavedFolderPage>> entry:panels.entrySet()){
   FolderInfo info=out.folders.get(entry.getKey());
   for(int i=0;i<entry.getValue().size();i++){SavedFolderPage p=entry.getValue().get(i);if(p==null||p.region==null)throw new IllegalArgumentException("Incomplete folder page.");info.screens.add(new LauncherMap.Screen("Folder",p.members,grid,p.region));}
  }
  return out;
 }
 static String render(List<LauncherMap.Screen> pages,Map<String,FolderInfo> folders){
  StringBuilder b=new StringBuilder();line(b,"Page","Cell","Type","Label","RowSpan","ColumnSpan","FolderPage","FolderMemberCell","Bounds","Status");
  for(int pg=0;pg<pages.size();pg++){
   LauncherMap.Screen page=pages.get(pg);String pageNo=String.valueOf(pg+1);
   for(int c=0;c<page.grid.columns*page.grid.rows;c++){
    LauncherMap.Item found=null;for(LauncherMap.Item i:page.items)if(i.cells.contains(c)){found=i;break;}
    String coordinate=cell(page.grid.row(c),page.grid.col(c));
    if(found==null){if(page.protectedCells.contains(c))line(b,pageNo,coordinate,"Protected","Unknown occupancy","1","1","","","","Not confirmed empty");else line(b,pageNo,coordinate,"Empty","","","","","","","Observed");continue;}
    int minr=page.grid.rows,maxr=0,minc=page.grid.columns,maxc=0;for(int slot:found.cells){minr=Math.min(minr,page.grid.row(slot));maxr=Math.max(maxr,page.grid.row(slot));minc=Math.min(minc,page.grid.col(slot));maxc=Math.max(maxc,page.grid.col(slot));}
    String type=found.type==LauncherMap.WIDGET?"Widget":found.type==LauncherMap.FOLDER?"Folder":"App";
    line(b,pageNo,coordinate,type,found.name,String.valueOf(maxr-minr+1),String.valueOf(maxc-minc+1),"","",found.bounds.toShortString(),"Observed");
    if(found.type!=LauncherMap.FOLDER||c!=found.cells.iterator().next())continue;
    FolderInfo info=folders.get(key(pg,found));if(info==null||info.screens.isEmpty()){line(b,pageNo,coordinate,"Folder status",found.name,"","","","","",info==null?"Members not scanned":info.status);continue;}
    for(int fp=0;fp<info.screens.size();fp++){
     LauncherMap.Screen panel=info.screens.get(fp);int tolerance=Math.max(8,page.grid.width/30);List<Integer> xs=anchors(panel.items,true,tolerance),ys=anchors(panel.items,false,tolerance);
     line(b,pageNo,coordinate,"Folder grid",found.name,String.valueOf(ys.size()),String.valueOf(xs.size()),String.valueOf(fp+1),"",panel.region.toShortString(),"Visible occupied rows and columns");
     for(LauncherMap.Item member:panel.items){String pos=cell(nearest(ys,Math.round(member.bounds.exactCenterY())),nearest(xs,Math.round(member.bounds.exactCenterX())));line(b,pageNo,coordinate,"Folder member",member.name,"1","1",String.valueOf(fp+1),pos,member.bounds.toShortString(),info.status);}
    }
   }
  }
  return b.toString();
 }
}
