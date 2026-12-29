package com.sett.homeorganizerlab;

import android.graphics.Rect;
import android.os.*;
import java.io.*;
import java.util.*;

/** Drives the already tested one-shot gesture primitives using observed pages. */
final class AutomaticBuilder {
 final GestureLabService s;
 final List<List<String>> batches=new ArrayList<>();
 final TestSpec timing;
 final Set<String> blocked=new HashSet<>();
 final Map<String,Integer> attempts=new HashMap<>();
 AutomaticPlanner.Decision current;
 int moves,decisions,scans,removalBefore,recoveryAttempts;
 boolean scanning;
 List<String> topologyExpected;
 List<LauncherMap.Screen> oldPages;
 Map<String,CsvMap.FolderInfo> oldFolders;
 AutomaticBuilder(GestureLabService s,List<List<String>> batches,TestSpec timing){
  this.s=s;this.timing=timing;for(List<String> group:batches)this.batches.add(new ArrayList<>(group));
 }
 TestSpec spec(int kind,int sr,int sc,int tr,int tc,int delta,String label){
  return new TestSpec(kind,timing.cols,timing.rows,sr,sc,tr,tc,delta,timing.hold,timing.lift,timing.edge,timing.settle,label);
 }
 void start() throws Exception {
  if(s.running)throw new IllegalStateException("Stop the previous test first.");
  if(batches.isEmpty())throw new IllegalArgumentException("Add a batch first.");
  for(int i=2;i<=TestSpec.REMOVE;i++)if(!"PASS".equals(s.prefs.getString("test."+i,"")))throw new IllegalStateException("Confirm "+TestSpec.NAMES[i]+" in Gesture lab first.");
  if(Build.VERSION.SDK_INT>=33&&s.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED)throw new IllegalStateException("Allow the Stop notification first.");
  android.util.DisplayMetrics m=new android.util.DisplayMetrics();s.wm.getDefaultDisplay().getRealMetrics(m);
  if(m.widthPixels>=m.heightPixels)throw new IllegalStateException("Hold the phone upright before starting.");
  s.spec=spec(TestSpec.SCAN,1,1,1,1,0,"");s.grid=new LauncherMap.Grid(timing.cols,timing.rows,m.widthPixels,m.heightPixels);s.restoreMap();
  String stamp=LocalRecords.timestamp();StringBuilder plan=new StringBuilder("AUTOMATIC BATCH PLAN\n");
  for(int i=0;i<batches.size();i++)plan.append("\nBatch ").append(i+1).append("\n").append(String.join("\n",batches.get(i))).append("\n");
  LocalRecords.save(s,"Build Plan "+stamp+".txt",plan.toString());
  s.logName="Automatic Build "+stamp+".txt";s.log=new PrintWriter(new OutputStreamWriter(LocalRecords.create(s,s.logName),java.nio.charset.StandardCharsets.UTF_8));
  s.auto=this;s.running=true;s.held=false;s.attemptedDrag=false;s.token++;s.hideControl();s.notification(true);
  s.trace("START AUTOMATIC BUILD: "+batches.size()+" batches.");scan("Initial workspace check");
 }
 void scan(String reason){scan(reason,false);}
 void scan(String reason,boolean recovery){
  if(!recovery&&++scans>30){end(false,"Too many map recoveries; inspect the logs.");return;}
  oldPages=new ArrayList<>(s.pages);oldFolders=new LinkedHashMap<>(s.folders);
  s.trace("SCAN "+reason+"; reuse unchanged folder records.");scanning=true;
  s.spec=spec(TestSpec.SCAN,1,1,1,1,0,"");s.attemptedDrag=false;s.expectedLanding=null;s.mapStale=false;s.startTest();
 }
 // Called after page enumeration, before reading folders.
 void reuseFolders(){
  if(oldPages==null)return;s.folders.clear();
  for(int p=0;p<s.pages.size();p++){
   LauncherMap.Screen now=s.pages.get(p);int old=-1;
   for(int j=0;j<oldPages.size();j++)if(oldPages.get(j).signature().equals(now.signature())||EmptyCellVerifier.canEnrich(oldPages.get(j),now)){if(old>=0){old=-1;break;}old=j;}
   if(old<0)continue;now.preserveProtection(oldPages.get(old));for(LauncherMap.Item f:now.items)if(f.type==LauncherMap.FOLDER){
    CsvMap.FolderInfo info=oldFolders.get(CsvMap.key(old,f));if(info!=null&&!info.screens.isEmpty())s.folders.put(CsvMap.key(p,f),info);
   }
  }
 }
 void onResult(boolean passed,String reason){
  s.held=false;s.trace((passed?"OBSERVED PASS ":"NOT VERIFIED ")+reason);
  if(!passed){
   String interruption=s.interruption();
   if(RecoveryPolicy.shouldRecover(reason,interruption,scanning)){recover(reason);return;}
   if(scanning||current==null){end(false,reason);return;}
   int n=attempts.getOrDefault(current.key(),0)+1;attempts.put(current.key(),n);
   if(n>=2){blocked.add(current.key());s.trace("SKIP after two unsuccessful attempts: "+current.describe());}
   if(current.kind==AutomaticPlanner.EXTRACT&&current.source<s.pages.size())s.folders.remove(folderKey(current.source,current.sourceCell));
   s.markMapStale();scan("Reconcile unverified move before retrying");return;
  }
  recoveryAttempts=0;
  if(scanning){
   scanning=false;
   if(topologyExpected!=null){
    List<String> got=new ArrayList<>();for(LauncherMap.Screen p:s.pages)got.add(p.signature());
    if(!got.equals(topologyExpected)){topologyExpected=null;end(false,"Page topology changed unexpectedly; inspect the saved map.");return;}
    topologyExpected=null;if(current!=null&&current.kind==AutomaticPlanner.REMOVE&&!verifyRemovalCount()){end(false,"Duplicate count did not verify after page collapse.");return;}moves++;s.trace("Both page count and moved item verified.");
   }
  }else if(current!=null){moves++;attempts.remove(current.key());s.trace("VERIFIED "+current.describe());}
  current=null;s.attemptedDrag=false;s.expectedLanding=null;s.later(400,this::next);
 }
 // Abandon the unverified decision, not the build. Keep the last complete
 // map and unchanged folder records; never replay an uncertain removal.
 void recover(String reason){
  s.trace("RECOVERY "+reason+"; return Home and replan from observed layout.");
  if(scanning&&oldPages!=null){
   s.pages.clear();s.pages.addAll(oldPages);s.folders.clear();s.folders.putAll(oldFolders);
  }
  if(current!=null&&current.kind==AutomaticPlanner.EXTRACT&&current.source>=0&&current.source<s.pages.size())
   s.folders.remove(folderKey(current.source,current.sourceCell));
  current=null;topologyExpected=null;scanning=false;s.expectedLanding=null;s.attemptedDrag=false;s.markMapStale();
  s.later(RecoveryPolicy.delay(++recoveryAttempts),this::recoverHome);
 }
 void recoverHome(){
  if(s.locked()){
   s.trace("RECOVERY waiting for an unlocked, interactive screen.");
   s.later(RecoveryPolicy.delay(++recoveryAttempts),this::recoverHome);return;
  }
  s.goHome(()->{
   if(!s.interruption().isEmpty()){
    s.trace("RECOVERY Home not ready; wait and retry.");
    s.later(RecoveryPolicy.delay(++recoveryAttempts),this::recoverHome);return;
   }
   EmptyCellVerifier.settled(s,home->{
    s.trace("RECOVERY workspace verified; resume the same batches.");
    scan("Interrupted build; reconcile actual pages and copy counts",true);
   });
  });
 }
 void next(){
  if(++decisions>400){end(false,"Decision limit reached; review or resume.");return;}
  if(s.mapStale){scan("Map needs reconciliation");return;}
  AutomaticPlanner.Outcome o=AutomaticPlanner.next(batches,s.pages,s.folders,blocked);
  if(o.move==null){end(o.complete,o.message);return;}
  current=o.move;removalBefore=0;s.trace("IF "+o.message+" THEN "+current.describe());
  EmptyCellVerifier.settled(s,live->{
   int p=s.findPage(live);
   if(p<0){int found=-1;for(int j=0;j<s.pages.size();j++)if(EmptyCellVerifier.canEnrich(s.pages.get(j),live)){if(found>=0){found=-1;break;}found=j;}
    if(found<0){s.finish(false,"Current page does not match the saved map.");return;}
    updateObserved(found,live);replan("Newly observed objects on current page");return;
   }
   if(current.kind==AutomaticPlanner.REMOVE||current.target==s.pages.size()){navigate(p,current.source,this::prepare);return;}
   navigate(p,current.target,this::verifyDestination);
  });
 }
 void replan(String why){s.trace("REPLAN "+why);current=null;s.attemptedDrag=false;s.expectedLanding=null;s.later(200,this::next);}
 void updateObserved(int p,LauncherMap.Screen page){
  LauncherMap.Screen old=s.pages.get(p);page.preserveProtection(old);if(!old.signature().equals(page.signature()))s.trace("Observed additional objects on P"+(p+1)+"; updating map.");
  s.pages.set(p,page);
 }
 void verifyDestination(){
  final int p=current.target,c=current.targetCell;final int row=s.grid.row(c),col=s.grid.col(c);
  EmptyCellVerifier.probe(s,row,col,false,(empty,live,reason)->{
   LauncherMap.Screen old=s.pages.get(p);
   if(!old.signature().equals(live.signature())&&!EmptyCellVerifier.canEnrich(old,live))throw new IllegalStateException("Destination page changed during preflight.");
   updateObserved(p,live);
   if(!empty){
    if(live.free(row,col,1,1,null))live.protectedCells.add(c);
    s.trace("BLOCK P"+(p+1)+" "+CsvMap.cell(row,col)+": "+reason+"; choose another destination without dragging.");
    s.writeCurrentMap();replan("Target not proven empty");return;
   }
   if(!live.free(row,col,1,1,null)){s.writeCurrentMap();replan("Destination remains protected");return;}
   s.trace("PRE-FLIGHT PASS P"+(p+1)+" "+CsvMap.cell(row,col));if(!old.signature().equals(live.signature()))s.writeCurrentMap();
   navigate(p,current.source,this::prepare);
  });
 }
 void navigate(int from,int to,GestureLabService.Next ready){
  if(from==to){ready.run();return;}int p=from+(to>from?1:-1);
  if(p<0||p>=s.pages.size())throw new IllegalStateException("Requested page outside map.");
  s.swipe(to>from,()->EmptyCellVerifier.settled(s,live->{
   LauncherMap.Screen old=s.pages.get(p);
   if(!live.signature().equals(old.signature())){if(!EmptyCellVerifier.canEnrich(old,live))throw new IllegalStateException("Page mismatch while navigating.");updateObserved(p,live);s.writeCurrentMap();}
   navigate(p,to,ready);
  }));
 }
 String folderKey(int p,int c){for(LauncherMap.Item f:s.pages.get(p).items)if(f.type==LauncherMap.FOLDER&&f.cells.contains(c))return CsvMap.key(p,f);return "";}
 LauncherMap.Item at(LauncherMap.Screen page,int c,int type){for(LauncherMap.Item i:page.items)if(i.cells.contains(c)&&i.type==type)return i;throw new IllegalStateException("Saved source cell not observed.");}
 void prepare(){
  LauncherMap.Screen live=s.workspace();if(!live.signature().equals(s.pages.get(current.source).signature()))throw new IllegalStateException("Source page changed before pickup.");
  s.lastWorkspace=live;
  if(current.kind==AutomaticPlanner.REMOVE){
   removalBefore=AutomaticPlanner.copies(current.label,s.pages,s.folders);
   AutomaticPlanner.Layout layout=new AutomaticPlanner.Layout(batches,s.pages);
   String n=AutomaticPlanner.norm(current.label);
   int survivors=layout.placed.getOrDefault(n,0)-(layout.belongs(current.source,n)?1:0);
   if(removalBefore<2||survivors<1){s.finish(false,"No confirmed surviving shortcut in its batch; removal cancelled.");return;}
   s.trace("COPY COUNT BEFORE "+current.label+": "+removalBefore);
  }
  int c=Math.max(0,current.sourceCell),t=Math.max(0,current.targetCell);
  int kind=current.kind==AutomaticPlanner.REMOVE?TestSpec.REMOVE:current.kind==AutomaticPlanner.EXTRACT?TestSpec.EXTRACT_FOLDER:current.kind==AutomaticPlanner.DRAWER?TestSpec.EXTRACT_DRAWER:TestSpec.APP;
  s.spec=spec(kind,s.grid.row(c),s.grid.col(c),s.grid.row(t),s.grid.col(t),current.target-current.source,current.label);
  s.expectedLanding=null;s.attemptedDrag=false;
  if(current.kind==AutomaticPlanner.EXTRACT){LauncherMap.Item f=at(live,current.sourceCell,LauncherMap.FOLDER);s.tap(f.bounds.exactCenterX(),f.bounds.top+f.bounds.height()*.4f,()->findFolder(0,new HashSet<>()));}
  else if(current.kind==AutomaticPlanner.DRAWER){s.send(s.segment(null,s.grid.width*.5f,s.grid.height*.78f,s.grid.width*.5f,s.grid.height*.20f,380,false),()->s.later(600,()->findDrawer(0,new HashSet<>())));}
  else{
   LauncherMap.Item i=at(live,current.sourceCell,current.kind==AutomaticPlanner.FOLDER?LauncherMap.FOLDER:LauncherMap.APP);
   if(!i.name.equalsIgnoreCase(current.label))throw new IllegalStateException("Source label changed.");s.dragTest(live,i);
  }
 }
 LauncherMap.Item exact(LauncherMap.Screen p,String name){for(LauncherMap.Item i:p.items)if(i.type==LauncherMap.APP&&i.name.equalsIgnoreCase(name))return i;return null;}
 void findFolder(int n,Set<String> seen){
  LauncherMap.Screen p=s.read();if(!p.panel.equals("Folder"))throw new IllegalStateException("Folder did not open.");
  LauncherMap.Item i=exact(p,current.label);if(i!=null){s.dragTest(p,i);return;}
  if(n>=12||!seen.add(p.signature())){s.performGlobalAction(GestureLabService.GLOBAL_ACTION_BACK);throw new IllegalStateException("Folder member not visible: "+current.label);}
  Rect r=p.region;float x=r.left+r.width()*.8f,y=r.exactCenterY();s.send(s.segment(null,x,y,r.left+r.width()*.2f,y,350,false),()->s.later(500,()->findFolder(n+1,seen)));
 }
 void findDrawer(int n,Set<String> seen){
  LauncherMap.Screen p=s.read();if(!p.panel.equals("Drawer"))throw new IllegalStateException("Drawer not visible.");
  LauncherMap.Item i=exact(p,current.label);if(i!=null){s.dragTest(p,i);return;}
  if(n>=40||!seen.add(p.signature())){s.performGlobalAction(GestureLabService.GLOBAL_ACTION_BACK);throw new IllegalStateException("Drawer app not found: "+current.label);}
  Rect r=p.region;float x=r.exactCenterX();s.send(s.segment(null,x,r.top+r.height()*.80f,x,r.top+r.height()*.22f,450,false),()->s.later(500,()->findDrawer(n+1,seen)));
 }
 static List<String> without(LauncherMap.Screen p,int... cells){
  List<String> result=new ArrayList<>();for(LauncherMap.Item i:p.items){boolean skip=false;for(int c:cells)if(i.cells.contains(c))skip=true;if(!skip)result.add(i.type+"|"+i.name+"|"+i.cells);}Collections.sort(result);return result;
 }
 static boolean sameExcept(LauncherMap.Screen before,LauncherMap.Screen after,int b,int a){return without(before,b).equals(without(after,a));}
 LauncherMap.Screen emptyPage(){return new LauncherMap.Screen("Workspace",new ArrayList<>(),s.grid,new Rect(0,0,s.grid.width,s.grid.height));}
 void landing(LauncherMap.Screen after,LauncherMap.Item item){
  AutomaticPlanner.Decision d=current;LauncherMap.Screen source=s.pages.get(d.source);
  LauncherMap.Screen target=d.target==s.pages.size()?emptyPage():s.pages.get(d.target);
  if(d.source==d.target){
   int skip=d.kind==AutomaticPlanner.DRAWER?-1:d.sourceCell;
   if(!without(source,skip).equals(without(after,d.targetCell,skip))){s.finish(false,"Unrelated objects changed during same-page move.");return;}
   if((d.kind==AutomaticPlanner.MOVE||d.kind==AutomaticPlanner.FOLDER)&&!after.free(s.grid.row(skip),s.grid.col(skip),1,1,null)){s.finish(false,"Original cell not cleared.");return;}
   reconcile(source,after,after,item);return;
  }
  if(!sameExcept(target,after,-1,d.targetCell)){s.finish(false,"Wrong destination page or surrounding items changed.");return;}
  boolean collapse=(d.kind==AutomaticPlanner.MOVE||d.kind==AutomaticPlanner.FOLDER)&&source.items.size()==1&&source.protectedCells.isEmpty();
  if(collapse){
   List<LauncherMap.Screen> expected=new ArrayList<>(s.pages);
   after.preserveProtection(target);if(d.target==expected.size())expected.add(after);else expected.set(d.target,after);
   expected.remove(d.source);migrateFolder(item,after);s.pages.clear();s.pages.addAll(expected);shiftFolderKeys(d.source);
   expectTopology(expected,"Source page may have disappeared");return;
  }
  backToSource(after,item,d.target);
 }
 void backToSource(LauncherMap.Screen dest,LauncherMap.Item item,int at){
  int target=current.source;
  if(at!=target){int p=at+(target>at?1:-1);s.swipe(target>at,()->EmptyCellVerifier.settled(s,live->{if(p!=target&&!live.signature().equals(s.pages.get(p).signature()))throw new IllegalStateException("Unexpected page during source verification.");backToSource(dest,item,p);}));return;}
  EmptyCellVerifier.settled(s,now->sourceObserved(dest,item,target,now));
 }
 void sourceObserved(LauncherMap.Screen dest,LauncherMap.Item item,int target,LauncherMap.Screen now){
  LauncherMap.Screen old=s.pages.get(target);
  int skip=current.kind==AutomaticPlanner.DRAWER?-1:current.sourceCell;
  if(!sameExcept(old,now,skip,current.kind==AutomaticPlanner.EXTRACT?skip:-1)){s.finish(false,"Unexpected source changes.");return;}
  if((current.kind==AutomaticPlanner.MOVE||current.kind==AutomaticPlanner.FOLDER)&&!now.free(s.grid.row(skip),s.grid.col(skip),1,1,null)){s.finish(false,"Source cell not empty.");return;}
  reconcile(old,now,dest,item);
 }
 void migrateFolder(LauncherMap.Item item,LauncherMap.Screen dest){
  if(current.kind!=AutomaticPlanner.FOLDER)return;
  CsvMap.FolderInfo info=s.folders.remove(CsvMap.key(current.source,item));
  for(LauncherMap.Item f:dest.items)if(f.type==LauncherMap.FOLDER&&f.cells.contains(current.targetCell)&&f.name.equalsIgnoreCase(item.name)&&info!=null)s.folders.put(CsvMap.key(current.target,f),info);
 }
 void shiftFolderKeys(int removed){
  Map<String,CsvMap.FolderInfo> shifted=new LinkedHashMap<>();
  for(Map.Entry<String,CsvMap.FolderInfo> e:s.folders.entrySet()){
   String k=e.getKey();int b=k.indexOf('|');if(b<0)continue;int p=Integer.parseInt(k.substring(0,b));
   if(p!=removed)shifted.put((p>removed?p-1:p)+k.substring(b),e.getValue());
  }
  s.folders.clear();s.folders.putAll(shifted);
 }
 void expectTopology(List<LauncherMap.Screen> pages,String why){topologyExpected=new ArrayList<>();for(LauncherMap.Screen p:pages)topologyExpected.add(p.signature());scan(why);}
 void reconcile(LauncherMap.Screen old,LauncherMap.Screen now,LauncherMap.Screen dest,LauncherMap.Item item){
  AutomaticPlanner.Decision d=current;migrateFolder(item,dest);
  CsvMap.FolderInfo previous=null;if(d.kind==AutomaticPlanner.EXTRACT)previous=s.folders.remove(folderKey(d.source,d.sourceCell));
  now.preserveProtection(old);if(d.target<s.pages.size()&&d.target!=d.source)dest.preserveProtection(s.pages.get(d.target));s.pages.set(d.source,now);if(d.target==s.pages.size())s.pages.add(dest);else s.pages.set(d.target,dest);
  if(d.kind==AutomaticPlanner.EXTRACT){
   final CsvMap.FolderInfo before=previous;LauncherMap.Item f=null;
   for(LauncherMap.Item i:now.items)if(i.type==LauncherMap.FOLDER&&i.cells.contains(d.sourceCell))f=i;
   if(f==null){
    List<String> remaining=members(before);boolean removed=remaining.remove(AutomaticPlanner.norm(item.name));boolean observed=false;
    if(removed&&remaining.size()==1)for(LauncherMap.Item i:now.items)if(i.type==LauncherMap.APP&&i.cells.contains(d.sourceCell)&&AutomaticPlanner.norm(i.name).equals(remaining.get(0)))observed=true;
    if(!observed){s.finish(false,"Folder dissolved but remaining member was not verified.");return;}commitStep();return;
   }
   final LauncherMap.Item folder=f;CsvMap.FolderInfo refreshed=new CsvMap.FolderInfo();
   s.tap(folder.bounds.exactCenterX(),folder.bounds.top+folder.bounds.height()*.4f,()->readChangedFolder(folder,before,refreshed,0,new HashSet<>()));return;
  }
  commitStep();
 }
 static List<String> members(CsvMap.FolderInfo info){
  List<String> out=new ArrayList<>();if(info!=null)for(LauncherMap.Screen p:info.screens)for(LauncherMap.Item i:p.items)out.add(AutomaticPlanner.norm(i.name));Collections.sort(out);return out;
 }
 void readChangedFolder(LauncherMap.Item folder,CsvMap.FolderInfo before,CsvMap.FolderInfo fresh,int n,Set<String> seen){
  LauncherMap.Screen p=s.read();if(!p.panel.equals("Folder"))throw new IllegalStateException("Changed folder not visible.");
  if(!seen.add(p.signature())){
   List<String> previous=members(before),now=members(fresh);
   if(!previous.remove(AutomaticPlanner.norm(current.label))||!previous.equals(now))throw new IllegalStateException("Folder contents did not verify exactly one extraction.");
   s.folders.put(CsvMap.key(current.source,folder),fresh);s.performGlobalAction(GestureLabService.GLOBAL_ACTION_BACK);
   s.later(500,()->{if(!s.workspace().signature().equals(s.pages.get(current.source).signature()))throw new IllegalStateException("Workspace changed after folder inspection.");commitStep();});return;
  }
  if(n>=12)throw new IllegalStateException("Folder exceeds verification limit.");fresh.screens.add(p);Rect r=p.region;float x=r.left+r.width()*.8f,y=r.exactCenterY();
  s.send(s.segment(null,x,y,r.left+r.width()*.2f,y,350,false),()->s.later(500,()->readChangedFolder(folder,before,fresh,n+1,seen)));
 }
 void removal(LauncherMap.Screen before,LauncherMap.Screen after,LauncherMap.Item item){
  if(before.items.size()==1&&before.protectedCells.isEmpty()){List<LauncherMap.Screen> expected=new ArrayList<>(s.pages);expected.remove(current.source);s.pages.clear();s.pages.addAll(expected);shiftFolderKeys(current.source);expectTopology(expected,"Duplicate-only page may have disappeared");return;}
  if(!sameExcept(before,after,current.sourceCell,-1)||!after.free(s.grid.row(current.sourceCell),s.grid.col(current.sourceCell),1,1,null)){s.finish(false,"Duplicate removal not verified at source.");return;}
  after.preserveProtection(before);s.pages.set(current.source,after);if(!verifyRemovalCount()){s.finish(false,"Duplicate count did not decrease by exactly one.");return;}commitStep();
 }
 boolean verifyRemovalCount(){
  int after=AutomaticPlanner.copies(current.label,s.pages,s.folders);
  s.trace("COPY COUNT "+current.label+": "+removalBefore+" -> "+after);
  return removalBefore>=2&&after==removalBefore-1&&after>=1;
 }
 void commitStep(){s.writeCurrentMap();s.finish(true,"Source and target verified; CSV updated");}
 void end(boolean complete,String reason){
  s.trace((complete?"BUILD COMPLETE ":"BUILD PAUSED ")+reason+"; verified moves="+moves);s.closeLog();s.running=false;s.held=false;s.attemptedDrag=false;s.token++;s.notification(false);s.hideControl();
  s.prefs.edit().putString("buildResult",reason+" | "+moves+" verified moves").putString("buildLog",s.logName).apply();
  s.auto=null;s.spec=null;s.showControl((complete?"Build complete: ":"Build paused: ")+reason,false);
 }
}
