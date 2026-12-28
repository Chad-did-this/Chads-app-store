package com.sett.homeorganizerlab;
import java.util.*;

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
 static String render(List<LauncherMap.Screen> pages,Map<String,FolderInfo> folders){
  StringBuilder b=new StringBuilder();line(b,"Page","Cell","Type","Label","RowSpan","ColumnSpan","FolderPage","FolderMemberCell","Bounds","Status");
  for(int pg=0;pg<pages.size();pg++){
   LauncherMap.Screen page=pages.get(pg);String pageNo=String.valueOf(pg+1);
   for(int c=0;c<page.grid.columns*page.grid.rows;c++){
    LauncherMap.Item found=null;for(LauncherMap.Item i:page.items)if(i.cells.contains(c)){found=i;break;}
    String coordinate=cell(page.grid.row(c),page.grid.col(c));
    if(found==null){line(b,pageNo,coordinate,"Empty","","","","","","","Observed");continue;}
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
