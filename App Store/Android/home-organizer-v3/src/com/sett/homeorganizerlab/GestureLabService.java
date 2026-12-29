package com.sett.homeorganizerlab;

import android.accessibilityservice.*;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.os.*;
import android.view.*;
import android.view.accessibility.*;
import android.widget.*;
import java.io.*;
import java.util.*;

public final class GestureLabService extends AccessibilityService {
 static GestureLabService instance;
 final Handler h=new Handler(Looper.getMainLooper());
 WindowManager wm; LinearLayout control; TestSpec spec; LauncherMap.Grid grid;
 LauncherMap.Screen lastWorkspace; final List<LauncherMap.Screen> pages=new ArrayList<>();final Map<String,CsvMap.FolderInfo> folders=new LinkedHashMap<>();int mappedSource=-1;boolean mapStale,attemptedDrag;String mapLoadStatus="";LauncherMap.Screen expectedLanding;
 boolean running,held; int token; PrintWriter log; String logName="";
 SharedPreferences prefs; AutomaticBuilder auto;
 interface Next {void run();}
 @Override public void onServiceConnected(){instance=this;wm=(WindowManager)getSystemService(WINDOW_SERVICE);prefs=getSharedPreferences("lab",0);}
 @Override public void onAccessibilityEvent(AccessibilityEvent event){
  if(spec!=null&&!running&&LauncherMap.HOME.equals(LauncherMap.str(event.getPackageName())))try{LauncherMap.Screen current=read();if(current.panel.equals("Workspace"))lastWorkspace=current;}catch(Exception ignored){}
 }
 @Override public void onInterrupt(){if(auto!=null&&running)finish(false,"Launcher interrupted: Android interrupted accessibility");else stop("Interrupted");}
 @Override public void onDestroy(){stop("Service disconnected");instance=null;super.onDestroy();}
 void arm(TestSpec test){
  if(running)throw new IllegalStateException("Stop the current test first.");
  if(grid!=null&&(grid.columns!=test.cols||grid.rows!=test.rows)){pages.clear();folders.clear();lastWorkspace=null;markMapStale();}spec=test;android.util.DisplayMetrics m=new android.util.DisplayMetrics();wm.getDefaultDisplay().getRealMetrics(m);
  grid=new LauncherMap.Grid(test.cols,test.rows,m.widthPixels,m.heightPixels);
  restoreMap();
  showControl("Ready: "+TestSpec.NAMES[test.kind],true);performGlobalAction(GLOBAL_ACTION_HOME);
 }
 void markMapStale(){mapStale=true;if(prefs!=null)prefs.edit().putBoolean("mapStale",true).apply();}
 void restoreMap(){
  // Read the editable on-device CSV each time we arm a test. A service
  // restart no longer destroys the page map, and manual edits are visible.
  if(prefs.getInt("scanCols",-1)!=grid.columns||prefs.getInt("scanRows",-1)!=grid.rows){pages.clear();folders.clear();mapLoadStatus="No saved map for the selected grid";mapStale=true;return;}
  try{
   CsvMap.Loaded restored=CsvMap.load(LocalRecords.readCurrentCsv(this,prefs),grid);
   pages.clear();pages.addAll(restored.pages);folders.clear();folders.putAll(restored.folders);
   mapStale=prefs.getBoolean("mapStale",false);
   mapLoadStatus="Reloaded "+pages.size()+" pages and "+folders.size()+" folder records from Current Layout.csv"+(mapStale?" (needs verification)":"");
  }catch(Exception ex){pages.clear();folders.clear();mapStale=true;mapLoadStatus="Saved CSV could not be loaded: "+ex.getMessage();}
 }
 int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
 void showControl(String title,boolean ready){
  hideControl();control=new LinearLayout(this);control.setOrientation(1);control.setPadding(dp(8),dp(5),dp(8),dp(5));control.setBackgroundColor(0xee16283c);
  TextView label=new TextView(this);label.setTextColor(Color.WHITE);label.setText(title);control.addView(label);
  LinearLayout buttons=new LinearLayout(this);control.addView(buttons);
  Button start=new Button(this);start.setText(ready?"Run once":"Open organizer");start.setAllCaps(false);buttons.addView(start);start.setOnClickListener(v->{if(ready)runOnce();else{hideControl();startActivity(new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));}});
  Button stop=new Button(this);stop.setText("Close");stop.setAllCaps(false);buttons.addView(stop);stop.setOnClickListener(v->stop("Closed"));
  WindowManager.LayoutParams lp=new WindowManager.LayoutParams(dp(235),-2,WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,PixelFormat.TRANSLUCENT);lp.gravity=Gravity.TOP|Gravity.END;wm.addView(control,lp);
 }
 void hideControl(){if(control!=null){try{wm.removeView(control);}catch(Exception ignored){}control=null;}}
 void notification(boolean show){
  NotificationManager nm=getSystemService(NotificationManager.class);if(nm==null)return;
  if(!show){nm.cancel(6061);return;}if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED)return;
  nm.createNotificationChannel(new NotificationChannel("lab","Organizer controls",NotificationManager.IMPORTANCE_LOW));
  PendingIntent stop=PendingIntent.getBroadcast(this,0,new Intent(this,StopReceiver.class),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
  nm.notify(6061,new Notification.Builder(this,"lab").setSmallIcon(R.drawable.icon).setContentTitle(auto==null?"One gesture test running":"Automatic batch build running").addAction(new Notification.Action.Builder(null,"Stop",stop).build()).setOngoing(true).build());
 }
 void trace(String msg){if(log!=null){log.println(LocalRecords.timestamp()+" | "+msg);log.flush();}}
 void closeLog(){if(log!=null){log.close();log=null;}}
 void runOnce(){
  if(spec==null||running)return;hideControl();running=true;held=false;attemptedDrag=false;expectedLanding=null;token++;
  try{
   logName="Gesture Test "+LocalRecords.timestamp()+".txt";log=new PrintWriter(new OutputStreamWriter(LocalRecords.create(this,logName),java.nio.charset.StandardCharsets.UTF_8));
   trace("START "+TestSpec.NAMES[spec.kind]+"; grid="+spec.cols+"x"+spec.rows+"; label="+spec.label+"; source=R"+spec.sourceRow+"C"+spec.sourceCol+"; destination=R"+spec.targetRow+"C"+spec.targetCol+"; page offset="+spec.delta+"; hold="+spec.hold+" lift="+spec.lift+" edge="+spec.edge+" settle="+spec.settle);
   trace("MAP "+mapLoadStatus);notification(true);later(400,this::startTest);
  }catch(Exception e){finish(false,"Cannot start log: "+e.getMessage());}
 }
 void stop(String why){
  if(auto!=null){prefs.edit().putString("buildResult","Stopped: "+why).putString("buildLog",logName).apply();auto=null;}if(running&&attemptedDrag)markMapStale();token++;if(held)performGlobalAction(GLOBAL_ACTION_BACK);held=false;running=false;hideControl();notification(false);trace("STOP "+why);closeLog();spec=null;
 }
 void finish(boolean passed,String detail){
  if(!running)return;if(auto!=null){if(!passed&&attemptedDrag)markMapStale();if(!passed&&held&&interruption().isEmpty())performGlobalAction(GLOBAL_ACTION_BACK);held=false;token++;auto.onResult(passed,detail==null?"Unknown error":detail);return;}if(!passed&&attemptedDrag)markMapStale();if(!passed&&held)performGlobalAction(GLOBAL_ACTION_BACK);trace((passed?"OBSERVED PASS ":"NOT VERIFIED ")+detail);closeLog();held=false;running=false;token++;notification(false);
  prefs.edit().putString("lastResult",TestSpec.NAMES[spec.kind]+": "+detail).putString("lastLog",logName).putInt("lastKind",spec.kind).putBoolean("lastObserved",passed).apply();
  showControl(passed?"Observed: "+detail:"Not verified: "+detail,false);
 }
 void later(long delay,Next done){int t=token;h.postDelayed(()->{if(running&&t==token)try{done.run();}catch(Exception e){finish(false,e.getMessage()==null?"Test failed":e.getMessage());}},delay);}
 boolean locked(){
  KeyguardManager keyguard=getSystemService(KeyguardManager.class);
  PowerManager power=getSystemService(PowerManager.class);
  return (keyguard!=null&&keyguard.isKeyguardLocked())||(power!=null&&!power.isInteractive());
 }
 String interruption(){
  if(locked())return "Screen locked or asleep";
  AccessibilityNodeInfo root=getRootInActiveWindow();
  String owner="";
  if(root!=null){owner=LauncherMap.str(root.getPackageName());root.recycle();}
  if(!LauncherMap.HOME.equals(owner))return owner.isEmpty()?"Active window unavailable":"Unexpected foreground: "+owner;
  // A heads-up notification can cover launcher cells without taking focus.
  for(AccessibilityWindowInfo window:getWindows()){
   if(window.getType()!=AccessibilityWindowInfo.TYPE_SYSTEM)continue;
   AccessibilityNodeInfo overlay=window.getRoot();if(overlay==null)continue;
   try{
    if(!"com.android.systemui".equals(LauncherMap.str(overlay.getPackageName())))continue;
    for(String id:new String[]{"heads_up_status_bar_view","heads_up_notification"}){
     List<AccessibilityNodeInfo> nodes=overlay.findAccessibilityNodeInfosByViewId("com.android.systemui:id/"+id);
     boolean visible=false;for(AccessibilityNodeInfo node:nodes){visible|=node.isVisibleToUser();node.recycle();}
     if(visible)return "Heads-up notification visible";
    }
   }finally{overlay.recycle();}
  }
  return "";
 }
 AccessibilityNodeInfo launcherRoot(){
  if(auto!=null){String obstruction=interruption();if(!obstruction.isEmpty())throw new IllegalStateException("Launcher interrupted: "+obstruction);}
  AccessibilityNodeInfo rt=getRootInActiveWindow();if(rt!=null&&LauncherMap.HOME.equals(LauncherMap.str(rt.getPackageName())))return rt;if(rt!=null)rt.recycle();
  if(auto!=null)throw new IllegalStateException("Pixel Launcher is not visible.");
  for(AccessibilityWindowInfo win:getWindows()){if(win.getType()!=AccessibilityWindowInfo.TYPE_APPLICATION)continue;rt=win.getRoot();if(rt!=null&&LauncherMap.HOME.equals(LauncherMap.str(rt.getPackageName())))return rt;if(rt!=null)rt.recycle();}
  throw new IllegalStateException("Pixel Launcher is not visible.");
 }
 LauncherMap.Screen read(){AccessibilityNodeInfo root=launcherRoot();try{return LauncherMap.read(root,grid);}finally{root.recycle();}}
 LauncherMap.Screen workspace(){LauncherMap.Screen s=read();if(!s.panel.equals("Workspace"))throw new IllegalStateException("Return to the home workspace first.");lastWorkspace=s;return s;}
 GestureDescription.StrokeDescription segment(GestureDescription.StrokeDescription prior,float ax,float ay,float bx,float by,long ms,boolean more){
  Path p=new Path();p.moveTo(ax,ay);if(ax==bx&&ay==by){p.lineTo(ax+1,ay);p.lineTo(ax,ay);}else p.lineTo(bx,by);
  return prior==null?new GestureDescription.StrokeDescription(p,0,ms,more):prior.continueStroke(p,0,ms,more);
 }
 void send(GestureDescription.StrokeDescription stroke,Next done){
  if(auto!=null){String obstruction=interruption();if(!obstruction.isEmpty()){finish(false,"Launcher interrupted: "+obstruction);return;}}
  int t=token;held=stroke.willContinue(); PathMeasure pm=new PathMeasure(stroke.getPath(),false);float[] a=new float[2],b=new float[2];pm.getPosTan(0,a,null);pm.getPosTan(pm.getLength(),b,null);
  trace("GESTURE "+Math.round(a[0])+","+Math.round(a[1])+" -> "+Math.round(b[0])+","+Math.round(b[1])+" ms="+stroke.getDuration()+" held="+stroke.willContinue());
  if(!dispatchGesture(new GestureDescription.Builder().addStroke(stroke).build(),new GestureResultCallback(){
   @Override public void onCompleted(GestureDescription g){if(!running||token!=t)return;trace("ANDROID completed stroke");try{done.run();}catch(Exception e){if(auto==null&&held)performGlobalAction(GLOBAL_ACTION_BACK);finish(false,e.getMessage());}}
   @Override public void onCancelled(GestureDescription g){if(running&&token==t){trace("ANDROID cancelled stroke");held=false;finish(false,"Android cancelled the gesture.");}}
  },h)){finish(false,"Android rejected the gesture.");}
 }
 void tap(float x,float y,Next done){send(segment(null,x,y,x,y,70,false),()->later(500,done));}
 void swipe(boolean next,Next done){float x=grid.width*(next?.85f:.15f);send(segment(null,x,grid.height*.54f,grid.width-x,grid.height*.54f,350,false),()->later(500,done));}
 void startTest(){
  if(spec.kind==TestSpec.SCAN){pages.clear();if(mapStale)folders.clear();mapStale=false;trace("SCAN Return to Home before looking for page boundaries.");goHome(()->EmptyCellVerifier.settled(this,home->seekBeginning(0,0)));return;}
  LauncherMap.Screen from=read();trace("BEFORE "+from.describe());
  switch(spec.kind){
   case TestSpec.INSPECT: prefs.edit().putString("visibleInventory",from.describe()).apply();if(from.panel.equals("Workspace"))lastWorkspace=from;finish(true,from.items.size()+" visible objects");return;
   case TestSpec.SCAN:return;
   case TestSpec.EMPTY: workspace();EmptyCellVerifier.probe(this,spec.targetRow,spec.targetCol,true,(empty,page,reason)->{trace("CELL TEST "+reason);finish(true,empty?"CONFIRMED EMPTY":"OCCUPIED OR UNCONFIRMED — do not use");});return;
   case TestSpec.NEXT: workspace();swipe(true,()->{LauncherMap.Screen after=workspace();trace("AFTER "+after.describe());finish(!after.signature().equals(from.signature()),after.signature().equals(from.signature())?"Same page or launcher edge":"Page changed");});return;
   case TestSpec.PREV: workspace();swipe(false,()->readPrevious(from,0,(after,discover)->{trace("AFTER "+after.describe());if(discover){finish(false,"Left edge reached; returned to Home.");return;}finish(!after.signature().equals(from.signature()),after.signature().equals(from.signature())?"Same page or launcher edge":"Page changed");}));return;
   case TestSpec.DRAWER: workspace();send(segment(null,grid.width*.5f,grid.height*.78f,grid.width*.5f,grid.height*.20f,380,false),()->later(600,()->finish(read().panel.equals("Drawer"),"Drawer "+(read().panel.equals("Drawer")?"visible":"not visible"))));return;
   case TestSpec.FOLDER: workspace();LauncherMap.Item folder=from.pick(spec.label,LauncherMap.FOLDER,spec.sourceRow,spec.sourceCol);tap(folder.bounds.exactCenterX(),folder.bounds.top+folder.bounds.height()*.40f,()->{LauncherMap.Screen open=read();trace("AFTER "+open.describe());finish(open.panel.equals("Folder"),"Folder "+(open.panel.equals("Folder")?"visible":"not visible"));});return;
   default: dragTest(from);
  }
 }
 void goHome(Next done){
  performGlobalAction(GLOBAL_ACTION_HOME);
  later(550,()->{performGlobalAction(GLOBAL_ACTION_HOME);later(650,done);});
 }
 interface PreviousResult {void accept(LauncherMap.Screen after,boolean leftPanel);}
 void readPrevious(LauncherMap.Screen before,int attempt,PreviousResult done){
  LauncherMap.Screen current;
  try{current=workspace();}
  catch(IllegalStateException ex){
   if(attempt<2){later(350,()->readPrevious(before,attempt+1,done));return;}
   // A deliberate previous-page swipe on Pixel may open Discover.
   // Do not treat the Google feed as a page. Return Home and confirm
   // we see the same first workspace that was visible before the swipe.
   trace("LEFT BOUNDARY Non-workspace after previous swipe: "+ex.getMessage()+"; returning Home.");
   goHome(()->{
    LauncherMap.Screen home=workspace();
    boolean confirmed=home.signature().equals(before.signature());
    trace("LEFT BOUNDARY Home signature "+(confirmed?"matches previous page; left edge confirmed":"changed; find edge again"));
    done.accept(home,confirmed);
   });return;
  }
  done.accept(current,false);
 }
 void seekBeginning(int swipes,int repeats){
  if(swipes>=20)throw new IllegalStateException("Could not establish left edge.");LauncherMap.Screen before=workspace();
  swipe(false,()->readPrevious(before,0,(after,leftPanel)->{
   int n=before.signature().equals(after.signature())?repeats+1:0;
   if(leftPanel||n>=3){EmptyCellVerifier.settled(this,settled->{pages.add(settled);trace("PAGE 1 verified; scan right.");scanForward(0,0);});}
   else seekBeginning(swipes+1,n);
  }));
 }
 void scanForward(int swipes,int repeats){
  if(swipes>=24)throw new IllegalStateException("Could not establish right edge.");String before=pages.get(pages.size()-1).signature();
  swipe(true,()->EmptyCellVerifier.settled(this,now->{if(now.signature().equals(before)){if(repeats+1>=3){if(auto!=null)auto.reuseFolders();scanPageFolders(pages.size()-1,0);return;}scanForward(swipes+1,repeats+1);}else{pages.add(now);scanForward(swipes+1,0);}}));
 }
 void scanPageFolders(int pg,int index){EmptyCellVerifier.settled(this,live->scanPageFoldersReady(pg,index,live));}
 void scanPageFoldersReady(int pg,int index,LauncherMap.Screen live){
  LauncherMap.Screen expected=pages.get(pg);
  if(!expected.signature().equals(live.signature())){if(!EmptyCellVerifier.canEnrich(expected,live))throw new IllegalStateException("Page changed while reading folders; scan again.");live.preserveProtection(expected);pages.set(pg,live);expected=live;trace("SCAN additional objects revealed on P"+(pg+1));}
  List<LauncherMap.Item> list=new ArrayList<>();for(LauncherMap.Item i:expected.items)if(i.type==LauncherMap.FOLDER)list.add(i);
  if(index>=list.size()){if(pg==0){saveInventory();return;}swipe(false,()->scanPageFolders(pg-1,0));return;}
  LauncherMap.Item folder=list.get(index);String key=CsvMap.key(pg,folder);
  if(folders.containsKey(key)&&!folders.get(key).screens.isEmpty()){trace("FOLDER CACHE "+key);scanPageFolders(pg,index+1);return;}
  CsvMap.FolderInfo info=new CsvMap.FolderInfo();folders.put(key,info);
  tap(folder.bounds.exactCenterX(),folder.bounds.top+folder.bounds.height()*.4f,()->{
   LauncherMap.Screen panel=read();
   if(!panel.panel.equals("Folder")){info.status="Unreadable folder";trace("FOLDER unreadable "+key);scanPageFolders(pg,index+1);return;}
   info.screens.add(panel);trace("FOLDER "+key+"\n"+panel.describe());readFolderPages(pg,index,info,0,0);
  });
 }
 void readFolderPages(int pg,int index,CsvMap.FolderInfo info,int steps,int unchanged){
  LauncherMap.Screen panel=read();if(!panel.panel.equals("Folder"))throw new IllegalStateException("Folder closed unexpectedly.");
  if(steps>=8||unchanged>=2){
   if(steps>=8)info.status="Visible members; folder page limit reached";
   performGlobalAction(GLOBAL_ACTION_BACK);later(500,()->scanPageFolders(pg,index+1));return;
  }
  Rect r=panel.region;float left=r.left+r.width()*.20f,right=r.left+r.width()*.80f,y=r.exactCenterY();String signature=panel.signature();
  send(segment(null,right,y,left,y,350,false),()->later(450,()->{
   LauncherMap.Screen after=read();if(!after.panel.equals("Folder"))throw new IllegalStateException("Folder panel closed while scanning.");
   if(after.signature().equals(signature)){readFolderPages(pg,index,info,steps+1,unchanged+1);return;}
   info.screens.add(after);trace("FOLDER PAGE "+info.screens.size()+"\n"+after.describe());readFolderPages(pg,index,info,steps+1,0);
  }));
 }
 void writeCurrentMap(){
  StringBuilder b=new StringBuilder();org.json.JSONArray reserved=new org.json.JSONArray();Set<String> keys=new HashSet<>();
  for(int i=0;i<pages.size();i++){LauncherMap.Screen page=pages.get(i);b.append("PAGE ").append(i+1).append('\n').append(page.describe()).append('\n');reserved.put(page.reserved());for(LauncherMap.Item item:page.items)if(item.type==LauncherMap.FOLDER)keys.add(CsvMap.key(i,item));}
  folders.keySet().retainAll(keys);
  try{LocalRecords.saveCurrentCsv(this,prefs,CsvMap.render(pages,folders));mapStale=false;prefs.edit().putString("inventory",b.toString()).putString("reserved",reserved.toString()).putInt("scanCols",spec.cols).putInt("scanRows",spec.rows).putBoolean("mapStale",false).apply();trace("CSV updated: Downloads / Home Screen Organizer V3 / Current Layout.csv");}catch(Exception e){markMapStale();trace("CSV export failed: "+e.getMessage());throw new IllegalStateException("CSV update failed: "+e.getMessage());}
 }
 void saveInventory(){
  writeCurrentMap();String value=prefs.getString("inventory","");trace("PAGE MAP\n"+value);try{LocalRecords.save(this,"Inventory "+LocalRecords.timestamp()+".txt",value);}catch(Exception e){trace("Inventory export failed: "+e.getMessage());}finish(true,pages.size()+" pages recorded to CSV");
 }
 int findPage(LauncherMap.Screen current){int found=-1;for(int i=0;i<pages.size();i++)if(pages.get(i).signature().equals(current.signature())){if(found>=0)return -1;found=i;}return found;}
 void dragTest(LauncherMap.Screen from){dragTest(from,null);}
 void dragTest(LauncherMap.Screen from,LauncherMap.Item chosen){
  boolean removal=spec.kind==TestSpec.REMOVE,widget=spec.kind==TestSpec.WIDGET,external=spec.kind==TestSpec.EXTRACT_FOLDER||spec.kind==TestSpec.EXTRACT_DRAWER;
  String expected=spec.kind==TestSpec.EXTRACT_FOLDER?"Folder":spec.kind==TestSpec.EXTRACT_DRAWER?"Drawer":"Workspace";
  if(!from.panel.equals(expected))throw new IllegalStateException("Open "+expected+" before running the test.");
  LauncherMap.Item item=chosen!=null?chosen:from.pick(spec.label,widget?LauncherMap.WIDGET:LauncherMap.APP,spec.sourceRow,spec.sourceCol);
  if(!external)lastWorkspace=from;
  LauncherMap.Screen source=external?lastWorkspace:from;
  if(source==null)throw new IllegalStateException("Inspect the home page before opening the source panel.");mappedSource=mapStale?-1:findPage(source);
  int rs=1,cs=1;if(widget){if(item.cells.isEmpty())throw new IllegalStateException("Widget footprint not visible.");int minr=grid.rows,maxr=0,minc=grid.columns,maxc=0;for(int cell:item.cells){minr=Math.min(minr,grid.row(cell));maxr=Math.max(maxr,grid.row(cell));minc=Math.min(minc,grid.col(cell));maxc=Math.max(maxc,grid.col(cell));}rs=maxr-minr+1;cs=maxc-minc+1;}
  final int spanR=rs,spanC=cs;
  if(!removal){LauncherMap.Screen dest=source;if(spec.delta!=0){int pg=mappedSource;int requested=pg+spec.delta;if(pg<0||requested<0||requested>pages.size()||(requested==pages.size()&&auto==null))throw new IllegalStateException("Scan all pages first to verify the source and destination.");dest=requested==pages.size()?auto.emptyPage():pages.get(requested);}
   if(!dest.free(spec.targetRow,spec.targetCol,rs,cs,external||spec.delta!=0?null:item))throw new IllegalStateException("Destination is occupied or widget will not fit. Choose an empty square.");expectedLanding=dest;
  }
  float ax=item.bounds.exactCenterX(),ay=widget?item.bounds.exactCenterY():item.bounds.top+item.bounds.height()*.40f;
  float lx=external?grid.width*.5f:ax,ly=external?grid.height*.49f:Math.max(grid.height*.19f,ay-dp(75));if(removal){
   float[] waypoint=GestureGeometry.removalPickup(ax,ay,grid.width,grid.height,dp(34));
   lx=waypoint[0];ly=waypoint[1];trace("REMOVE PICKUP: recorded diagonal lift to "+Math.round(lx)+","+Math.round(ly));
  }
  if(spec.kind==TestSpec.EXTRACT_FOLDER){
   float[] exit=GestureGeometry.folderExit(ax,ay,from.region.left,from.region.top,from.region.right,from.region.bottom,grid.width,grid.height,dp(95));
   lx=exit[0];ly=exit[1];trace("FOLDER EXIT actual panel="+from.region+" waypoint="+Math.round(lx)+","+Math.round(ly));
  }
  if(spec.kind!=TestSpec.EXTRACT_FOLDER&&Math.hypot(lx-ax,ly-ay)<dp(28))ly=Math.min(grid.height*.72f,ay+dp(95));
  final float x=lx,y=ly;Path path=new Path();path.moveTo(ax,ay);float speed=Math.max(.5f,(float)Math.hypot(lx-ax,ly-ay)/spec.lift);
  dwell(path,ax,ay,speed*spec.hold);path.lineTo(x,y);dwell(path,x,y,speed*spec.settle);
  GestureDescription.StrokeDescription pick=new GestureDescription.StrokeDescription(path,0,spec.hold+spec.lift+spec.settle,true);
  attemptedDrag=true;send(pick,()->{if(removal){remove(pick,x,y,item,source);return;}if(spec.kind==TestSpec.EXTRACT_FOLDER){awaitFolderExit(pick,x,y,item,spanR,spanC,0);return;}if(external&&panelStillOpen(expected)){abortHeld(pick,x,y,"Source panel did not close; pickup not verified.");return;}route(pick,x,y,item,spec.delta,spanR,spanC);});
 }
 void awaitFolderExit(GestureDescription.StrokeDescription st,float x,float y,LauncherMap.Item item,int rs,int cs,int attempt){
  if(!panelStillOpen("Folder")){trace("FOLDER EXIT verified: panel closed while contact held.");route(st,x,y,item,spec.delta,rs,cs);return;}
  if(attempt>=2){abortHeld(st,x,y,"Folder did not close at the verified outside waypoint.");return;}
  GestureDescription.StrokeDescription pause=segment(st,x,y,x,y,250,true);
  send(pause,()->awaitFolderExit(pause,x,y,item,rs,cs,attempt+1));
 }
 void dwell(Path p,float x,float y,float distance){while(distance>=4f){p.lineTo(x+2,y);p.lineTo(x,y);distance-=4;}if(distance>.01){p.lineTo(x+distance/2,y);p.lineTo(x,y);}}
 boolean panelStillOpen(String expected){AccessibilityNodeInfo root=launcherRoot();try{AccessibilityNodeInfo p=LauncherMap.id(root,expected.equals("Folder")?"folder_content":"apps_list_view");if(p==null)return false;p.recycle();return true;}finally{root.recycle();}}
 void route(GestureDescription.StrokeDescription st,float ax,float ay,LauncherMap.Item item,int remaining,int spanR,int spanC){
  if(remaining!=0){float edge=grid.width*(remaining>0?.90f:.10f),cy=grid.height*.47f,cx=grid.width*.5f;
   GestureDescription.StrokeDescription move=segment(st,ax,ay,edge,cy,420,true);send(move,()->{
    GestureDescription.StrokeDescription pause=segment(move,edge,cy,edge,cy,spec.edge,true);send(pause,()->{
     GestureDescription.StrokeDescription center=segment(pause,edge,cy,cx,cy,300,true);send(center,()->route(center,cx,cy,item,remaining+(remaining>0?-1:1),spanR,spanC));
    });});return;}
  // Pixel spring-loaded geometry measured on the previous organizer. The
  // lab reports the observed landing cell; it never silently retries.
  float scale=.85f,pivotX=grid.width*.5f,pivotY=grid.height*.49f;
  float normalX=grid.x(spec.targetCol-1)+(spanC-1)*grid.dx/2,normalY=grid.y(spec.targetRow-1)+(spanR-1)*grid.dy/2;
  float tx=pivotX+(normalX-pivotX)*scale,ty=Math.max(grid.height*.25f,pivotY+(normalY-pivotY)*scale);
  GestureDescription.StrokeDescription hover=segment(st,ax,ay,tx,ty,380,true);send(hover,()->{
   GestureDescription.StrokeDescription pause=segment(hover,tx,ty,tx,ty,spec.settle,true);send(pause,()->{
    send(segment(pause,tx,ty,tx,ty,120,false),()->later(1000,()->verifyLanding(item,spanR,spanC)));
   });
  });
 }
 void verifyLanding(LauncherMap.Item item,int rs,int cs){if(auto!=null){EmptyCellVerifier.settled(this,after->verifyLandingObserved(after,item,rs,cs,0));return;}verifyLanding(item,rs,cs,0);}
 List<String> nonWidgetSignature(LauncherMap.Screen page){
  List<String> values=new ArrayList<>();for(LauncherMap.Item i:page.items)if(i.type!=LauncherMap.WIDGET)values.add(i.type+"|"+i.name+"|"+i.cells);Collections.sort(values);return values;
 }
 void verifyLanding(LauncherMap.Item item,int rs,int cs,int tries){
  boolean dismissed=tries>0;
  LauncherMap.Screen after;
  try{after=workspace();}catch(IllegalStateException ex){
   if(item.type==LauncherMap.WIDGET&&!dismissed){dismissWidgetResize(item,rs,cs);return;}if(item.type==LauncherMap.WIDGET&&tries<4){later(1400,()->verifyLanding(item,rs,cs,tries+1));return;}throw ex;
  }
  verifyLandingObserved(after,item,rs,cs,tries);
 }
 void verifyLandingObserved(LauncherMap.Screen after,LauncherMap.Item item,int rs,int cs,int tries){
  boolean dismissed=tries>0;
  trace("AFTER "+after.describe());int target=(spec.targetRow-1)*grid.columns+spec.targetCol-1;
  boolean context=item.type!=LauncherMap.WIDGET||expectedLanding==null||nonWidgetSignature(expectedLanding).equals(nonWidgetSignature(after));
  if(!context&&dismissed){if(item.type==LauncherMap.WIDGET&&tries<4){later(1200,()->verifyLanding(item,rs,cs,tries+1));return;}finish(false,"Destination page or surrounding apps changed; widget needs manual inspection.");return;}
  for(LauncherMap.Item i:after.items)if(i.type==item.type&&i.name.equalsIgnoreCase(item.name)&&i.cells.contains(target)){
   boolean exact=true;if(item.type==LauncherMap.WIDGET){
     Set<Integer> footprint=new HashSet<>();for(int r=0;r<rs;r++)for(int c=0;c<cs;c++)footprint.add(target+r*grid.columns+c);
     exact=i.cells.equals(footprint);
     if(spec.delta==0)for(int sourceCell:item.cells)if(!footprint.contains(sourceCell))for(LauncherMap.Item other:after.items)if(other.cells.contains(sourceCell))exact=false;
    }
   if(exact&&context){if(auto!=null){auto.landing(after,item);return;}updateLandingMap(after,item,rs,cs);return;}
   if(item.type!=LauncherMap.WIDGET){finish(false,"Target footprint differs");return;}if(dismissed&&tries>=4){finish(false,"Widget footprint differs");return;}
  }
  if(item.type==LauncherMap.WIDGET&&!dismissed){
   // Pixel keeps a widget in edit/resize mode after a successful drag;
   // accessibility may omit it until that mode closes. Exit once, then
   // read the actual cells again; never issue a second drag automatically.
   dismissWidgetResize(item,rs,cs);return;
  }
  if(item.type==LauncherMap.WIDGET&&tries<4){trace("WIDGET VERIFY host temporarily absent; wait for settled launcher tree, no additional drag.");later(1500,()->verifyLanding(item,rs,cs,tries+1));return;}
  finish(false,"Target not observed; inspect actual landing.");
 }
 void dismissWidgetResize(LauncherMap.Item item,int rs,int cs){
  AccessibilityNodeInfo root=launcherRoot();root.recycle();
  trace("WIDGET VERIFY dismiss resize mode and verify the same page again.");
  performGlobalAction(GLOBAL_ACTION_BACK);later(1500,()->verifyLanding(item,rs,cs,1));
 }
 void invalidateFolderPage(int page){folders.keySet().removeIf(key->key.startsWith(page+"|"));}
 void updateLandingMap(LauncherMap.Screen after,LauncherMap.Item item,int rs,int cs){
  if(mappedSource<0||mappedSource+spec.delta<0||mappedSource+spec.delta>=pages.size()){markMapStale();trace("CSV source page not uniquely mapped; scan again to sync.");finish(true,"Target cell observed; scan to update map");return;}
  int destination=mappedSource+spec.delta;
  if(spec.delta==0){
   pages.set(destination,after);
   if(spec.kind==TestSpec.EXTRACT_FOLDER)invalidateFolderPage(mappedSource); // Re-read only the affected page's folder memberships.
   writeCurrentMap();finish(true,"Target verified; CSV updated");return;
  }
  LauncherMap.Screen oldTarget=pages.get(destination);List<String> before=new ArrayList<>(),now=new ArrayList<>();
  for(LauncherMap.Item i:oldTarget.items)before.add(i.type+"|"+i.name);
  for(LauncherMap.Item i:after.items)now.add(i.type+"|"+i.name);
  before.add(item.type+"|"+item.name);Collections.sort(before);Collections.sort(now);
  if(!now.equals(before)){markMapStale();trace("CSV destination differs beyond the moved object; scan to reconcile.");finish(true,"Target observed; map needs scan");return;}
  LauncherMap.Screen oldSource=pages.get(mappedSource);
  if(oldSource.items.size()==1){markMapStale();trace("Source page may have collapsed; scan to reconcile.");finish(true,"Target observed; page count needs scan");return;}
  verifyChangedSource(after,destination,oldSource,item,Math.abs(spec.delta));
 }
 void verifyChangedSource(LauncherMap.Screen after,int destination,LauncherMap.Screen oldSource,LauncherMap.Item item,int remaining){
  if(remaining>0){swipe(spec.delta<0,()->verifyChangedSource(after,destination,oldSource,item,remaining-1));return;}
  LauncherMap.Screen actual=workspace();List<String> expected=new ArrayList<>(),observed=new ArrayList<>();
  for(LauncherMap.Item i:oldSource.items)expected.add(i.type+"|"+i.name);
  if(spec.kind!=TestSpec.EXTRACT_FOLDER&&spec.kind!=TestSpec.EXTRACT_DRAWER)expected.remove(item.type+"|"+item.name);
  for(LauncherMap.Item i:actual.items)observed.add(i.type+"|"+i.name);Collections.sort(expected);Collections.sort(observed);
  if(!expected.equals(observed)){markMapStale();trace("Source changed unexpectedly; scan before editing the CSV.");finish(true,"Target observed; map needs scan");return;}
  pages.set(destination,after);pages.set(mappedSource,actual);if(spec.kind==TestSpec.EXTRACT_FOLDER)invalidateFolderPage(mappedSource);writeCurrentMap();finish(true,"Both pages verified; CSV updated");
 }
 Rect removeTarget(AccessibilityNodeInfo node,int depth){
  if(node==null||depth>24||!node.isVisibleToUser())return null;Rect r=new Rect();node.getBoundsInScreen(r);
  if(GestureGeometry.isRemoveTarget(LauncherMap.str(node.getText()),LauncherMap.str(node.getContentDescription()),r.left,r.top,r.right,r.bottom,grid.width,grid.height))return r;
  for(int i=0;i<node.getChildCount();i++){AccessibilityNodeInfo c=node.getChild(i);if(c==null)continue;Rect hit=removeTarget(c,depth+1);c.recycle();if(hit!=null)return hit;}return null;
 }
 Rect removeTarget(){AccessibilityNodeInfo rt=launcherRoot();try{return removeTarget(rt,0);}finally{rt.recycle();}}
 void remove(GestureDescription.StrokeDescription st,float ax,float ay,LauncherMap.Item item,LauncherMap.Screen source){
  Rect r=removeTarget();if(r==null){abortHeld(st,ax,ay,"Explicit Remove control not visible after recorded diagonal pickup; no release on removal target.");return;}
  float tx=r.exactCenterX(),ty=r.exactCenterY();trace("Verified explicit Remove control "+r);
  GestureDescription.StrokeDescription hover=segment(st,ax,ay,tx,ty,650,true);send(hover,()->{
   Rect live=removeTarget();if(live==null||!live.contains((int)tx,(int)ty)){retreat(hover,tx,ty,ax,ay);return;}
   GestureDescription.StrokeDescription pause=segment(hover,tx,ty,tx,ty,300,true);send(pause,()->{
    Rect check=removeTarget();if(check==null||!check.contains((int)tx,(int)ty)){retreat(pause,tx,ty,ax,ay);return;}
    send(segment(pause,tx,ty,tx,ty,120,false),()->later(850,()->{
     if(auto!=null){EmptyCellVerifier.settled(this,after->auto.removal(source,after,item));return;}LauncherMap.Screen after=workspace();trace("AFTER "+after.describe());long before=source.items.stream().filter(i->i.name.equalsIgnoreCase(item.name)).count(),now=after.items.stream().filter(i->i.name.equalsIgnoreCase(item.name)).count();if(now==before-1&&mappedSource>=0&&after.items.size()>0){pages.set(mappedSource,after);writeCurrentMap();}else if(now==before-1){markMapStale();}finish(now==before-1,now==before-1?"One shortcut removed, not uninstalled":"Removal needs manual verification");
    }));
   });
  });
 }
 void retreat(GestureDescription.StrokeDescription st,float ax,float ay,float x,float y){GestureDescription.StrokeDescription retreat=segment(st,ax,ay,x,y,350,true);send(retreat,()->abortHeld(retreat,x,y,"Remove control changed; cancelled."));}
 void abortHeld(GestureDescription.StrokeDescription st,float x,float y,String why){performGlobalAction(GLOBAL_ACTION_BACK);send(segment(st,x,y,x,y,120,false),()->finish(false,why));}
}
