package com.sett.homeorganizerlab;

import android.graphics.Rect;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.*;

final class LauncherMap {
 static final String HOME="com.google.android.apps.nexuslauncher";
 static final int APP=0,FOLDER=1,WIDGET=2;
 static final class Item {
  final String name;final int type;final Rect bounds;final Set<Integer> cells=new TreeSet<>();
  Item(String n,int t,Rect r){name=n;type=t;bounds=new Rect(r);}
  String description(){return (type==WIDGET?"Widget: ":type==FOLDER?"Folder: ":"App: ")+name+" bounds="+bounds+" cells="+cells;}
 }
 static final class Grid {
  final int columns,rows,width,height;final float left,right,top,bottom,dx,dy;
  Grid(int c,int r,int w,int h){columns=c;rows=r;width=w;height=h;left=w*.15f;right=w*.85f;top=h*.12f;bottom=h*.67f;dx=(right-left)/(c-1);dy=(bottom-top)/(r-1);}
  float x(int c){return left+dx*c;}float y(int r){return top+dy*r;}
  int cell(float x,float y){int c=Math.round((x-left)/dx),r=Math.round((y-top)/dy);return c>=0&&c<columns&&r>=0&&r<rows&&Math.abs(x-x(c))<=dx*.49&&Math.abs(y-y(r))<=dy*.49?r*columns+c:-1;}
  void map(Item item){
   if(item.type==WIDGET){for(int r=0;r<rows;r++)for(int c=0;c<columns;c++)if(item.bounds.contains(Math.round(x(c)),Math.round(y(r))))item.cells.add(r*columns+c);}
   else {int p=cell(item.bounds.exactCenterX(),item.bounds.top+item.bounds.height()*.40f);if(p>=0)item.cells.add(p);}
  }
  int row(int i){return i/columns+1;}int col(int i){return i%columns+1;}
 }
 static final class Screen {
  final String panel;final List<Item> items;final Grid grid;final Rect region;final Set<Integer> protectedCells=new TreeSet<>();
  Screen(String p,List<Item> items,Grid g,Rect bounds){panel=p;this.items=items;grid=g;region=new Rect(bounds);}
  String signature(){List<String> entries=new ArrayList<>();for(Item i:items)entries.add(i.name+"|"+i.type+"|"+(panel.equals("Workspace")?i.cells:i.bounds));Collections.sort(entries);return panel+entries;}
  int reserved(){Set<Integer> cells=new HashSet<>(protectedCells);for(Item i:items)if(i.type==WIDGET)cells.addAll(i.cells);return cells.size();}
  String describe(){StringBuilder b=new StringBuilder(panel+" — "+items.size()+" visible objects\n");for(Item i:items){b.append(i.type==WIDGET?"Widget: ":i.type==FOLDER?"Folder: ":"App: ").append(i.name).append(" | ").append(i.bounds).append(" | ");for(int cell:i.cells)b.append(CsvMap.cell(grid.row(cell),grid.col(cell))).append(" ");if(i.type==WIDGET)b.append("reserved cells=").append(i.cells.size());b.append('\n');}for(int c:protectedCells)b.append("Protected: ").append(CsvMap.cell(grid.row(c),grid.col(c))).append(" (not confirmed empty)\n");return b.toString();}
  Item pick(String name,int desiredType,int row,int col){List<Item> hits=new ArrayList<>();int slot=(row-1)*grid.columns+col-1;
   for(Item item:items)if(item.type==desiredType&&(name.isEmpty()?item.cells.contains(slot):item.name.equalsIgnoreCase(name)||("Folder: "+item.name).equalsIgnoreCase(name)))hits.add(item);
   if(hits.size()>1&&panel.equals("Workspace"))hits.removeIf(i->!i.cells.contains(slot));
   if(hits.size()!=1)throw new IllegalStateException(hits.isEmpty()?"Source not visible: use exact label or source cell.":"More than one source: choose its row and column.");
   return hits.get(0);
  }
  void preserveProtection(Screen prior){for(int cell:prior.protectedCells){boolean observed=false;for(Item i:items)if(i.cells.contains(cell))observed=true;if(!observed)protectedCells.add(cell);}}
  boolean free(int row,int col,int rs,int cs,Item ignore){
   if(row<1||col<1||row+rs-1>grid.rows||col+cs-1>grid.columns)return false;
   for(int c:protectedCells)if(grid.row(c)>=row&&grid.row(c)<row+rs&&grid.col(c)>=col&&grid.col(c)<col+cs)return false;
   for(Item item:items)if(item!=ignore)for(int c:item.cells)if(grid.row(c)>=row&&grid.row(c)<row+rs&&grid.col(c)>=col&&grid.col(c)<col+cs)return false;
   return true;
  }
 }
 static String str(CharSequence c){return c==null?"":c.toString().trim();}
 static AccessibilityNodeInfo id(AccessibilityNodeInfo root,String suffix){
  if(root==null)return null;List<AccessibilityNodeInfo> nodes=root.findAccessibilityNodeInfosByViewId(HOME+":id/"+suffix);
  AccessibilityNodeInfo found=null;for(AccessibilityNodeInfo n:nodes){if(found==null&&n.isVisibleToUser())found=n;else n.recycle();}return found;
 }
 static Screen read(AccessibilityNodeInfo root,Grid grid){
  if(root==null||!HOME.equals(str(root.getPackageName())))throw new IllegalStateException("Pixel Launcher is not visible.");
  AccessibilityNodeInfo folder=id(root,"folder_content"),drawer=id(root,"apps_list_view"),workspace=null;String panel;AccessibilityNodeInfo scope;
  if(folder!=null){panel="Folder";scope=folder;}else if(drawer!=null){panel="Drawer";scope=drawer;}else{workspace=id(root,"workspace");if(workspace==null)throw new IllegalStateException("Home workspace is not visible.");panel="Workspace";scope=workspace;}
  Rect region=new Rect();scope.getBoundsInScreen(region);List<Item> items=new ArrayList<>();collect(scope,grid,panel,items,0);if(folder!=null)folder.recycle();if(drawer!=null)drawer.recycle();if(workspace!=null)workspace.recycle();
  return new Screen(panel,items,grid,region);
 }
 static void collect(AccessibilityNodeInfo node,Grid grid,String panel,List<Item> items,int depth){
  if(node==null||!node.isVisibleToUser()||depth>18)return;Rect rect=new Rect();node.getBoundsInScreen(rect);
  if(rect.right<=0||rect.left>=grid.width||rect.bottom<=0||rect.top>=grid.height)return;
  String desc=str(node.getContentDescription()),text=str(node.getText()),rid=str(node.getViewIdResourceName()),cls=str(node.getClassName());
  Item found=null;
  if(panel.equals("Workspace")&&desc.startsWith("Folder: "))found=new Item(desc.substring(8),FOLDER,rect);
  else if(panel.equals("Workspace")&&(cls.contains("AppWidgetHostView")||rid.contains("smartspace")||rid.endsWith("/search_container_workspace")||rid.endsWith("/widget_host_view")))found=new Item(desc.isEmpty()?(text.isEmpty()?"Widget":text):desc,WIDGET,rect);
  else if(node.isClickable()&&node.isLongClickable()&&cls.contains("TextView")&&!text.isEmpty())found=new Item(text,APP,rect);
  if(found!=null){grid.map(found);if(!panel.equals("Workspace")||!found.cells.isEmpty())items.add(found);return;}
  for(int i=0;i<node.getChildCount();i++){AccessibilityNodeInfo child=node.getChild(i);if(child!=null){collect(child,grid,panel,items,depth+1);child.recycle();}}
 }
}
