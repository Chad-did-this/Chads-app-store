package com.sett.homeorganizerlab;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.*;

/** Read a settled workspace and require positive launcher evidence before a drop. */
final class EmptyCellVerifier {
 interface PageResult {void accept(LauncherMap.Screen page);}
 interface Result {void accept(boolean empty,LauncherMap.Screen page,String reason);}
 static void settled(GestureLabService s,PageResult result){sample(s,null,0,result);}
 static void sample(GestureLabService s,LauncherMap.Screen prior,int count,PageResult result){
  LauncherMap.Screen page;
  try{page=s.workspace();}catch(IllegalStateException e){
   if(count>=5)throw e;s.later(350,()->sample(s,prior,count+1,result));return;
  }
  if(prior!=null&&page.signature().equals(prior.signature())){result.accept(page);return;}
  if(count>=5)throw new IllegalStateException("Workspace did not settle; do not assume empty cells.");
  s.later(400,()->sample(s,page,count+1,result));
 }
 static Set<String> observed(LauncherMap.Screen p){Set<String> r=new HashSet<>();for(LauncherMap.Item i:p.items)r.add(i.type+"|"+i.name+"|"+i.cells);return r;}
 // Only add newly revealed objects, never silently drop previously observed ones.
 static boolean canEnrich(LauncherMap.Screen prior,LauncherMap.Screen live){
  Set<String> a=observed(prior),b=observed(live);
  return !a.isEmpty()&&b.containsAll(a);
 }
 static void probe(GestureLabService s,int row,int col,boolean force,Result result){
  settled(s,before->{
   if(!force&&!before.free(row,col,1,1,null)){result.accept(false,before,"Occupied object already observed");return;}
   float x=s.grid.x(col-1),y=s.grid.y(row-1);
   s.trace("EMPTY CHECK "+CsvMap.cell(row,col)+"; long press without moving or releasing over another cell");
   s.send(s.segment(null,x,y,x,y,880,false),()->s.later(450,()->{
    AccessibilityNodeInfo root=s.launcherRoot();
    boolean menu;
    try{
     Set<String> labels=new HashSet<>();boolean[] resize={false};collect(root,labels,resize,0);
     AccessibilityNodeInfo wallpaper=LauncherMap.id(root,"wallpaper_container");boolean wallpaperVisible=wallpaper!=null;if(wallpaper!=null)wallpaper.recycle();
     menu=EmptyCellRules.blankMenu(wallpaperVisible,labels,resize[0]);
     s.trace("EMPTY CHECK home menu="+menu+" resize frame="+resize[0]);
    }finally{root.recycle();}
    // Close the launcher menu or resize frame, never click a menu action.
    s.performGlobalAction(GestureLabService.GLOBAL_ACTION_BACK);
    s.later(500,()->settled(s,after->{
     boolean same=before.signature().equals(after.signature())||canEnrich(before,after);
     boolean confirmed=menu&&same&&after.free(row,col,1,1,null);
     s.trace("EMPTY CHECK "+CsvMap.cell(row,col)+": "+(confirmed?"CONFIRMED EMPTY":"OCCUPIED OR UNCONFIRMED"));
     if(!same)throw new IllegalStateException("Workspace changed during cell verification.");
     result.accept(confirmed,after,confirmed?"Verified blank home menu":"No positive blank-cell confirmation");
    }));
   }));
  });
 }
 static void collect(AccessibilityNodeInfo n,Set<String> labels,boolean[] resize,int depth){
  if(n==null||depth>32||!n.isVisibleToUser())return;
  String text=LauncherMap.str(n.getText()),desc=LauncherMap.str(n.getContentDescription());
  labels.add(text);labels.add(desc);if(desc.startsWith("Widget Resize Frame"))resize[0]=true;
  for(int i=0;i<n.getChildCount();i++){AccessibilityNodeInfo c=n.getChild(i);if(c!=null){collect(c,labels,resize,depth+1);c.recycle();}}
 }
}
