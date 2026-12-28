package com.sett.homeorganizer;
import android.accessibilityservice.*;
import android.app.*;
import android.text.*;
import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.view.*;
import android.view.accessibility.*;
import android.widget.*;
import java.util.*;

public class OrganizerService extends AccessibilityService {
 static OrganizerService instance;
 RunHistory history;int historySession;StatusServer statusServer;String statusText="Idle",statusJournal="";boolean stopNotificationShown;final java.util.concurrent.ExecutorService statusWorker=java.util.concurrent.Executors.newSingleThreadExecutor();
 Handler h=new Handler(Looper.getMainLooper());String home;boolean armed,busy,applying,autoScan;int token,moved;
 WindowManager wm;LinearLayout overlay;TextView message;Button go;SharedPreferences p;
 int cols,rows,limit,cells,w,hh,page;float l,r,t,b;
 String[] grid;Map<Integer,String> raw,targets;List<LayoutPlan.Command> commands; RebuildPlan rebuild; boolean finalVerification,dragging; int fullScans,quickScans,cachedUpdates,gestureRetries; boolean workspaceQuick;String[] quickBefore;LayoutPlan.Move quickPending,fullPending; boolean autoRun; int recoveryAttempts; LayoutPlan.Move activeMove; Source activeExternalSource; final Set<String> excludedExternal=new HashSet<>(); final Map<String,String> skippedCommands=new LinkedHashMap<>(); final Map<String,Integer> externalFailures=new HashMap<>();final Map<Integer,LinkedHashSet<String>> stagedGroups=new LinkedHashMap<>(); float[] dragGrid; final Map<String,float[]> dropAdjustments=new HashMap<>(); final Map<String,Integer> dropFailures=new HashMap<>(); int removedCopies; String activeRemovalName; final Set<String> cleanupSkipped=new HashSet<>();final Map<String,Integer> removalFailures=new HashMap<>(); String[] pendingRemovalGrid; int pendingRemovalPage=-1;
 final List<String[]> scanned=new ArrayList<>();final Map<String,List<Source>> external=new HashMap<>();final Set<String> installed=new HashSet<>(),duplicateInstalled=new HashSet<>();final Set<String> states=new HashSet<>();final List<String> unreadFolders=new ArrayList<>(); final Set<String> failedFolderReads=new HashSet<>(); final Map<Integer,List<Icon>> folderQueue=new TreeMap<>(); String[] folderCacheGrid; final List<Source> folderCacheSources=new ArrayList<>();
 static final class Icon {String name;float x,y;boolean block,folder;int memberCount=-1;boolean countMinimum;Icon(String n,float x,float y,boolean block,boolean folder){name=n;this.x=x;this.y=y;this.block=block;this.folder=folder;}}
 static final class Source {int page;Icon parent,icon;Source(int p,Icon parent,Icon icon){page=p;this.parent=parent;this.icon=icon;}}
 public void onServiceConnected(){instance=this;wm=(WindowManager)getSystemService(WINDOW_SERVICE);p=getSharedPreferences(MainActivity.PREF,0);history=new RunHistory(this);statusServer=new StatusServer(this);StatusServer.pairingCode(p);configureStatusViewer();publishStatus("Ready to organize");}
 public void onAccessibilityEvent(AccessibilityEvent e){if(!armed)return;if(home!=null&&home.contentEquals(e.getPackageName()==null?"":e.getPackageName())&&overlay==null)show();}
 final Runnable overlayWatch=new Runnable(){public void run(){if(!armed)return;try{if(launcherActive()){if(overlay==null)show();if(overlay!=null&&!busy&&autoScan){autoScan=false;scan();}}else if(!busy)hide();}catch(Exception ex){android.util.Log.w("HomeOrganizer","Overlay check",ex);}h.postDelayed(this,800);}};
 public void onInterrupt(){stop("Interrupted.");}
 public void onDestroy(){stop("Service stopped.");if(history!=null)history.shutdown();if(statusServer!=null)statusWorker.execute(()->statusServer.stop());statusWorker.shutdown();instance=null;super.onDestroy();}
 void arm(String pkg){stop("");home=pkg;armed=true;autoScan=true;p=getSharedPreferences(MainActivity.PREF,0);h.postDelayed(overlayWatch,450);}
 int dp(int d){return (int)(d*getResources().getDisplayMetrics().density+.5f);}
 void show(){if(overlay!=null||!armed)return;overlay=new LinearLayout(this);overlay.setOrientation(1);overlay.setPadding(dp(10),dp(5),dp(10),dp(5));GradientDrawable bg=new GradientDrawable();bg.setColor(0xf01d2838);bg.setCornerRadius(dp(12));overlay.setBackground(bg);
 message=new TextView(this);message.setTextColor(0xffe8effa);message.setTextSize(12);message.setText("Go to first page, then scan.");message.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int start,int count,int after){}public void onTextChanged(CharSequence s,int start,int before,int count){publishStatus(s.toString());}public void afterTextChanged(Editable e){}});overlay.addView(message);
 LinearLayout bar=new LinearLayout(this);overlay.addView(bar);go=new Button(this);go.setAllCaps(false);go.setText("Scan");go.setOnClickListener(v->scan());bar.addView(go,new LinearLayout.LayoutParams(0,dp(40),1));Button stopButton=new Button(this);stopButton.setAllCaps(false);stopButton.setText("Stop");stopButton.setOnClickListener(v->stop("Stopped by you. Rescan to resume."));bar.addView(stopButton,new LinearLayout.LayoutParams(0,dp(40),1));
 WindowManager.LayoutParams lp=new WindowManager.LayoutParams(Math.min(dp(340),getResources().getDisplayMetrics().widthPixels),-2,WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,PixelFormat.TRANSLUCENT);lp.gravity=Gravity.TOP|Gravity.CENTER_HORIZONTAL;lp.setTitle("Home Organizer Controls");try{wm.addView(overlay,lp);syncOverlayVisibility();android.util.Log.i("HomeOrganizer","Overlay attached");}catch(Exception e){android.util.Log.e("HomeOrganizer","Overlay failed",e);overlay=null;}}
 void hide(){if(overlay!=null){try{wm.removeView(overlay);}catch(Exception ignored){}overlay=null;}}
 void trace(String category,String detail){if(history!=null)history.record(category,detail);}
 void log(String s){trace("EVENT",s);android.util.Log.i("HomeOrganizer",s);statusJournal=s;if(p!=null)p.edit().putString("journal",s).apply();publishStatus(null);}
 void configureStatusViewer(){if(statusServer==null||p==null)return;final boolean enabled=p.getBoolean("wifiStatus",true);statusWorker.execute(()->{if(enabled)statusServer.start();else statusServer.stop();});}
 void publishStatus(String text){if(text!=null&&!text.equals(statusText)){statusText=text;trace("STATUS",text);}String phase=busy?(applying?"Rebuilding":"Scanning"):applying?"Paused":statusText.startsWith("Rebuild complete")||statusText.startsWith("Done")||statusText.startsWith("Completed:")?"Complete":armed?"Waiting":"Idle";if(statusServer!=null)statusServer.publish(phase,statusText,statusJournal,moved,removedCopies,scanned.size(),fullScans);syncOverlayVisibility();}
 void syncOverlayVisibility(){boolean concealed=busy&&p!=null&&p.getBoolean("hideWhileRunning",true);if(overlay!=null){int value=concealed?View.GONE:View.VISIBLE;if(overlay.getVisibility()!=value)overlay.setVisibility(value);overlayTouch(!concealed&&!dragging);}updateStopNotification();}
 void updateStopNotification(){NotificationManager nm=(NotificationManager)getSystemService(NOTIFICATION_SERVICE);if(nm==null)return;boolean allowed=Build.VERSION.SDK_INT<33||checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED;if(!busy||!allowed){if(stopNotificationShown)nm.cancel(42178);stopNotificationShown=false;return;}if(stopNotificationShown)return;NotificationChannel ch=new NotificationChannel("organizer-control","Organizer control",NotificationManager.IMPORTANCE_LOW);nm.createNotificationChannel(ch);Intent stop=new Intent(this,StopOperationReceiver.class).setAction("com.sett.homeorganizer.STOP");PendingIntent pi=PendingIntent.getBroadcast(this,0,stop,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);Notification note=new Notification.Builder(this,"organizer-control").setSmallIcon(R.drawable.ic_organizer).setContentTitle("Organizer is running").setContentText("Tap Stop to end the operation").setOngoing(true).addAction(new Notification.Action.Builder(null,"Stop",pi).build()).build();nm.notify(42178,note);stopNotificationShown=true;}
 public void stop(String why){historySession++;if(history!=null)history.end(why.isEmpty()?"Stopped or replaced":why);if(!why.isEmpty())android.util.Log.w("HomeOrganizer","Stop: "+why);dragging=false;overlayTouch(true);if(applying&&!why.isEmpty())log("Interrupted after "+moved+" verified moves. "+why);token++;armed=false;busy=false;applying=false;h.removeCallbacksAndMessages(null);hide();publishStatus(why.isEmpty()?"Idle":why);if(!why.isEmpty())Toast.makeText(this,why,Toast.LENGTH_LONG).show();}
 void fail(String text){if(armed&&busy&&autoRun&&RetryPolicy.recoverable(text)){if(activeMove!=null&&activeMove.from<0&&noteExternalFailure(activeMove.name,text)){scheduleRescan("Skipped "+activeMove.name+": "+text);return;}scheduleRescan(text);return;}trace("ERROR",text);historySession++;if(history!=null)history.end("Paused: "+text);android.util.Log.e("HomeOrganizer",text);dragging=false;overlayTouch(true);if(applying)log("Paused after "+moved+" verified moves: "+text);token++;busy=false;applying=false;if(overlay!=null){message.setText(text+" Return to page 1 and rescan.");go.setText("Rescan");go.setEnabled(true);go.setOnClickListener(v->scan());}else stop(text);}
 AccessibilityNodeInfo root(){AccessibilityNodeInfo a=getRootInActiveWindow();if(a!=null&&home!=null&&home.contentEquals(a.getPackageName()))return a;if(a!=null)a.recycle();AccessibilityWindowInfo top=null;for(AccessibilityWindowInfo win:getWindows())if(win.getType()==AccessibilityWindowInfo.TYPE_APPLICATION&&(top==null||win.getLayer()>top.getLayer()))top=win;if(top!=null){a=top.getRoot();if(a!=null&&a.isVisibleToUser()&&home!=null&&home.contentEquals(a.getPackageName()))return a;if(a!=null)a.recycle();}return null;}
 boolean launcherActive(){AccessibilityNodeInfo a=root();if(a==null)return false;a.recycle();return true;}
 AccessibilityNodeInfo id(AccessibilityNodeInfo a,String suffix){if(a==null)return null;java.util.List<AccessibilityNodeInfo> found=a.findAccessibilityNodeInfosByViewId(home+":id/"+suffix);AccessibilityNodeInfo ret=null;for(AccessibilityNodeInfo n:found){if(ret==null&&n.isVisibleToUser())ret=n;else n.recycle();}return ret!=null?ret:findId(a,suffix,0);}
 AccessibilityNodeInfo findId(AccessibilityNodeInfo a,String suffix,int depth){if(a==null||depth>20||!a.isVisibleToUser())return null;if(str(a.getViewIdResourceName()).endsWith("/"+suffix))return AccessibilityNodeInfo.obtain(a);for(int i=0;i<a.getChildCount();i++){AccessibilityNodeInfo c=a.getChild(i);if(c==null)continue;AccessibilityNodeInfo hit=findId(c,suffix,depth+1);c.recycle();if(hit!=null)return hit;}return null;}
 Rect bounds(AccessibilityNodeInfo a){Rect rect=new Rect();a.getBoundsInScreen(rect);return rect;}
 String str(CharSequence s){return s==null?"":s.toString().trim();}
 float x(int cell){return l+(r-l)*(cell%cols)/(cols-1);}
 float y(int cell){return t+(b-t)*(cell/cols)/(rows-1);}
 int cellAt(float cx,float cy){float dx=(r-l)/(cols-1),dy=(b-t)/(rows-1);int c=Math.round((cx-l)/dx),rr=Math.round((cy-t)/dy);if(c<0||c>=cols||rr<0||rr>=rows||Math.abs(cx-x(rr*cols+c))>dx*.49f||Math.abs(cy-y(rr*cols+c))>dy*.49f)return -1;return rr*cols+c;}
 void scan(){if(!armed||busy)return;if(history==null){fail("Run history unavailable");return;}busy=true;go.setEnabled(false);publishStatus("Creating public run log…");final int run=++historySession;history.begin("Home Screen Organizer 3.0.37; device="+Build.MODEL,new RunHistory.Listener(){public void ready(String path){if(armed&&historySession==run){trace("CONFIG","Public log: "+path);scanNow();}}public void failed(String error){if(armed&&historySession==run){fail("Cannot save public run log: "+error);}}});}
 void scanNow(){try{if(!armed)return;if(!"com.google.android.apps.nexuslauncher".equals(home))throw new IllegalArgumentException("Version 3 requires Pixel Launcher.");cols=p.getInt("cols",4);rows=p.getInt("rows",6);limit=p.getInt("pages",16);cells=cols*rows;trace("CONFIG","Grid "+cols+" x "+rows+"; max pages="+limit+"; scanOnly="+p.getBoolean("scanOnly",false)+"; commandMode="+p.getBoolean("commandMode",false));trace("PLAN",p.getBoolean("scanOnly",false)?"Scan only":p.getString("plan",""));commands=null;targets=null;rebuild=null;finalVerification=false;fullScans=0;quickScans=0;workspaceQuick=false;quickBefore=null;quickPending=null;fullPending=null;cachedUpdates=0;autoRun=!p.getBoolean("scanOnly",false);skippedCommands.clear();externalFailures.clear();excludedExternal.clear();activeExternalSource=null;stagedGroups.clear();failedFolderReads.clear();dropAdjustments.clear();dropFailures.clear();recoveryAttempts=0;activeMove=null;gestureRetries=0;removedCopies=0;activeRemovalName=null;cleanupSkipped.clear();removalFailures.clear();pendingRemovalGrid=null;pendingRemovalPage=-1;if(p.getBoolean("scanOnly",false))raw=Collections.emptyMap();else if(p.getBoolean("commandMode",false)){commands=LayoutPlan.parseCommands(p.getString("plan",""),cols,rows,limit);raw=Collections.emptyMap();}else raw=LayoutPlan.parse(p.getString("plan",""),cols,rows,limit);android.util.DisplayMetrics dm=new android.util.DisplayMetrics();wm.getDefaultDisplay().getRealMetrics(dm);w=dm.widthPixels;hh=dm.heightPixels;l=w*p.getInt("left",15)/100f;r=w*p.getInt("right",85)/100f;t=hh*p.getInt("top",12)/100f;b=hh*p.getInt("bottom",67)/100f;installed.clear();duplicateInstalled.clear();
 Intent intent=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);for(ResolveInfo ri:getPackageManager().queryIntentActivities(intent,0)){String k=LayoutPlan.key(str(ri.loadLabel(getPackageManager())));if(!installed.add(k))duplicateInstalled.add(k);}
 busy=true;applying=false;moved=0;states.clear();go.setEnabled(false);publishStatus("Starting layout scan");grid=null;external.clear();if(autoRun)loadSavedInventory();resetScan(true);
 }catch(Exception e){fail(e.getMessage());}}
 void resetScan(boolean returnHome){workspaceQuick=false;quickBefore=null;quickPending=null;fullScans++;trace("SCAN","Begin page-map scan #"+fullScans+"; reuse known folder memberships; return to first page="+returnHome);folderCacheGrid=grid==null?null:grid.clone();folderCacheSources.clear();for(List<Source> list:external.values())folderCacheSources.addAll(list);
 scanned.clear();external.clear();unreadFolders.clear();folderQueue.clear();page=0;if(returnHome){performGlobalAction(GLOBAL_ACTION_HOME);later(800,()->{performGlobalAction(GLOBAL_ACTION_HOME);later(600,()->scanPage(0,null));});}else scanPage(0,null);}
 // Direct Pixel workspace children only. Never mistake a folder label, dock, notification badge, or widget text for an app.
 static final class WorkspaceUnavailable extends IllegalStateException {WorkspaceUnavailable(String text){super(text);}}
 Icon[] readPage(){AccessibilityNodeInfo rt=root();if(rt==null)throw new WorkspaceUnavailable("Cannot read Pixel Launcher.");AccessibilityNodeInfo workspace=id(rt,"workspace"),folder=id(rt,"folder_content"),drawer=id(rt,"apps_list_view");
 try{if(workspace==null||folder!=null||drawer!=null)throw new WorkspaceUnavailable("Home workspace is not visible.");Icon[] icons=new Icon[cells];collectWorkspace(workspace,icons,0);return icons;}finally{if(workspace!=null)workspace.recycle();if(folder!=null)folder.recycle();if(drawer!=null)drawer.recycle();rt.recycle();}}
 // Retry the exact read, not the whole caller; no extra drag or destructive action is repeated.
 void withWorkspace(String context,java.util.function.Consumer<Icon[]> done){waitForWorkspace(context,done,0);}
 void waitForWorkspace(String context,java.util.function.Consumer<Icon[]> done,int attempt){
 Icon[] icons;
 try{icons=readPage();}catch(WorkspaceUnavailable e){if(!autoRun){fail(e.getMessage());return;}trace("RETRY",context+": "+e.getMessage()+"; attempt "+(attempt+1));message.setText("Waiting for home workspace • "+context+" • retry "+(attempt+1));if(attempt>=3&&launcherActive()&&!dragging&&(folderOpen()||sourcePanelOpen(true))){performGlobalAction(GLOBAL_ACTION_BACK);trace("RECOVERY","Closed a launcher folder/drawer before reading workspace");}later(RetryPolicy.delay(attempt),()->waitForWorkspace(context,done,Math.min(100000,attempt+1)));return;}
 done.accept(icons);
 }
 void collectWorkspace(AccessibilityNodeInfo a,Icon[] icons,int depth){if(!a.isVisibleToUser()||depth>8)return;Rect q=bounds(a);String desc=str(a.getContentDescription()),text=str(a.getText()),rid=str(a.getViewIdResourceName()),cls=str(a.getClassName());
 if(q.right<=0||q.left>=w)return;
 if(desc.startsWith("Folder: ")){put(icons,folderIcon(desc,q));return;}
 if(rid.endsWith("/search_container_workspace")||cls.contains("AppWidgetHostView")||rid.contains("smartspace")||rid.contains("widget")){for(int i=0;i<cells;i++)if(q.contains((int)x(i),(int)y(i)))icons[i]=new Icon("[protected widget]",x(i),y(i),true,false);return;}
 if(!text.isEmpty()&&a.isLongClickable()&&a.isClickable()&&cls.contains("TextView")){put(icons,new Icon(text,q.exactCenterX(),q.exactCenterY(),false,false));return;}
 if(depth==3){boolean occupied=false;for(int i=0;i<cells;i++)if(q.contains((int)x(i),(int)y(i))){icons[i]=new Icon("[unrecognized workspace object]",x(i),y(i),true,false);occupied=true;}if(occupied)return;}
 for(int i=0;i<a.getChildCount();i++){AccessibilityNodeInfo c=a.getChild(i);if(c!=null){collectWorkspace(c,icons,depth+1);c.recycle();}}
 }
 void put(Icon[] grid,Icon icon){int cell=cellAt(icon.x,icon.y);if(cell<0)throw new IllegalArgumentException("Grid mismatch at "+icon.name+". Adjust icon-center settings.");if(grid[cell]!=null)grid[cell]=new Icon("[overlapping or ambiguous cell]",x(cell),y(cell),true,false);else grid[cell]=icon;}
 String[] names(Icon[] icons){String[] a=new String[icons.length];for(int i=0;i<icons.length;i++)if(icons[i]!=null)a[i]=icons[i].name;return a;}
 String sig(String[] a){return Arrays.toString(a);}
 boolean same(String[] a,String[] z){if(a.length!=z.length)return false;for(int i=0;i<a.length;i++)if(!LayoutPlan.eq(a[i],z[i]))return false;return true;}
 List<Icon> listIcons(AccessibilityNodeInfo a,boolean folders){List<Icon> out=new ArrayList<>();extract(a,out,folders);return out;}
 void extract(AccessibilityNodeInfo a,List<Icon> out,boolean folders){if(a==null||!a.isVisibleToUser())return;Rect q=bounds(a);String text=str(a.getText()),desc=str(a.getContentDescription()),cls=str(a.getClassName()),rid=str(a.getViewIdResourceName());
 if(rid.contains("search_container"))return;
 if(folders&&desc.startsWith("Folder: ")){out.add(folderIcon(desc,q));return;}
 if(!desc.startsWith("Predicted app: ")&&!text.isEmpty()&&a.isClickable()&&a.isLongClickable()&&cls.contains("TextView")){out.add(new Icon(text,q.exactCenterX(),q.top+q.height()*.40f,false,false));return;}
 for(int i=0;i<a.getChildCount();i++){AccessibilityNodeInfo c=a.getChild(i);if(c!=null){extract(c,out,folders);c.recycle();}}
 }
 Icon folderIcon(String desc,Rect q){
  java.util.regex.Matcher m=java.util.regex.Pattern.compile(", (\\d+) (or more )?items?$").matcher(desc);
  Icon f=new Icon(m.find()?desc.substring(0,m.start()):desc,q.exactCenterX(),q.exactCenterY(),false,true);
  if(m.find(0)){f.memberCount=Integer.parseInt(m.group(1));f.countMinimum=m.group(2)!=null;}
  return f;
 }
 boolean cachedCountMatches(Icon f,int count){return f.memberCount<0||(f.countMinimum?count>=f.memberCount:count==f.memberCount);}
 void addSource(Icon ic,Icon parent,int pg){trace("SCAN SOURCE","P"+(pg+1)+" "+(parent==null?"dock":parent.name)+" → "+ic.name+" at "+Math.round(ic.x)+","+Math.round(ic.y));String k=LayoutPlan.key(ic.name);external.computeIfAbsent(k,z->new ArrayList<>()).add(new Source(pg,parent,ic));}
 void later(long ms,Runnable task){int old=token;h.postDelayed(()->{if(armed&&old==token){try{task.run();}catch(Exception e){fail(e.getMessage()==null?"Automation interrupted.":e.getMessage());}}},ms);}
 void scanPage(int index,String prior){scanPage(index,prior,0);}
 void scanPage(int index,String prior,int repeated){later(450,()->withWorkspace("scan page "+(index+1),icons->{String[] here=names(icons);String signature=sig(here);if(prior!=null&&signature.equals(prior)){if(!RetryPolicy.confirmEnd(repeated+1)){trace("RETRY","Page unchanged after swipe; confirming end of workspace "+(repeated+1)+"/3");later(350,()->swipe(1,()->scanPage(index,prior,repeated+1)));return;}page=index-1;if(workspaceQuick)finishScan();else finishPageInventory();return;}
 if(index>=limit){fail("Page scan exceeded configured limit.");return;}
 scanned.add(here);page=index;trace("SCAN PAGE","P"+(index+1)+" row-major slots: "+Arrays.toString(here));int singles=0,folderCount=0,protectedCount=0;for(Icon ic:icons)if(ic!=null){if(ic.block)protectedCount++;else if(ic.folder)folderCount++;else singles++;}message.setText("Page "+(index+1)+": "+singles+" regular apps, "+folderCount+" folders, "+protectedCount+" reserved cells. "+" Page map saved.");
 if(workspaceQuick){trace("QUICK PAGE","P"+(index+1)+": "+LayoutPlan.countApps(here)+" apps/folders; no folder contents opened.");later(200,()->swipe(1,()->scanPage(index+1,signature)));return;}
 List<Icon> folders=new ArrayList<>();for(Icon ic:icons)if(ic!=null&&ic.folder)folders.add(ic);
 if(index==0){AccessibilityNodeInfo rt=root(),dock=id(rt,"hotseat");if(dock!=null){for(Icon ic:listIcons(dock,true)){if(ic.folder)folders.add(ic);else addSource(ic,null,index);}dock.recycle();}if(rt!=null)rt.recycle();}

 if(!folders.isEmpty())folderQueue.put(index,folders);later(200,()->swipe(1,()->scanPage(index+1,signature)));
 }));}
 // Finish the whole page map before opening a folder. Reuse remembered
 // memberships when a folder's identity is still known, even after page collapse.
 void finishPageInventory(){
  String[] now=new String[scanned.size()*cells];for(int i=0;i<scanned.size();i++)System.arraycopy(scanned.get(i),0,now,i*cells,cells);
  Map<Integer,Integer> mapped=folderCacheGrid==null?Collections.emptyMap():LayoutPlan.remapKnownFolders(folderCacheGrid,now,cells);
  Map<String,Icon> liveDockFolders=new HashMap<>();for(Icon f:folderQueue.getOrDefault(0,Collections.emptyList()))if(cellAt(f.x,f.y)<0)liveDockFolders.put(LayoutPlan.key(f.name),f);
  int reused=0;
  for(Source src:folderCacheSources){if(src.parent==null)continue;int cell=cellAt(src.parent.x,src.parent.y);
   Integer pos=cell<0?null:mapped.get(src.page*cells+cell);Icon parent;int pg;
   if(cell<0){parent=liveDockFolders.get(LayoutPlan.key(src.parent.name));pg=0;if(parent==null)continue;}
   else{if(pos==null)continue;pg=pos/cells;parent=new Icon(src.parent.name,x(pos%cells),y(pos%cells),false,true);}
   external.computeIfAbsent(LayoutPlan.key(src.icon.name),k->new ArrayList<>()).add(new Source(pg,parent,src.icon));reused++;
  }
  grid=now;folderCacheGrid=null;folderCacheSources.clear();
  trace("PAGE MAP","Found "+scanned.size()+" pages; reused "+reused+" cached folder members; inspecting only unknown folders.");
  List<Integer> pages=new ArrayList<>(folderQueue.keySet());readUncachedFolders(pages,0);
 }
 String folderReadKey(Icon folder,int pg){int cell=cellAt(folder.x,folder.y);if(cell<0)return "dock:"+LayoutPlan.key(folder.name);int count=0;for(String n:grid)if(LayoutPlan.eq(n,folder.name))count++;return count==1?LayoutPlan.key(folder.name):pg+":"+cell+":"+LayoutPlan.key(folder.name);}
 void readUncachedFolders(List<Integer> pages,int index){
  if(index>=pages.size()){folderQueue.clear();finishScan();return;}
  int pg=pages.get(index);List<Icon> missing=new ArrayList<>();
  for(Icon f:folderQueue.get(pg)){
   Source source=new Source(pg,f,f);int cached=folderMembers(source).size();if(cached>0&&cachedCountMatches(f,cached)){trace("CACHE FOLDER","Reused "+f.name+" P"+(pg+1));continue;}
   if(cached>0){clearFolderSources(source);trace("CACHE FOLDER","Visible item count changed for "+f.name+"; refreshing only this folder.");}
   if(failedFolderReads.contains(folderReadKey(f,pg))){unreadFolders.add("P"+(pg+1)+" "+f.name);continue;}
   missing.add(f);
  }
  if(missing.isEmpty()){readUncachedFolders(pages,index+1);return;}
  nav(pg,()->scanFolders(missing,0,pg,()->readUncachedFolders(pages,index+1)));
 }
 // Confirm the actual folder window before reading or moving anything. Accessibility click avoids the overlay intercepting a coordinate tap.
 AccessibilityNodeInfo folderNode(AccessibilityNodeInfo a,Icon wanted,int depth){if(a==null||depth>18||!a.isVisibleToUser())return null;
 String desc=str(a.getContentDescription());Rect q=bounds(a);
 if(desc.startsWith("Folder: ")&&a.isClickable()&&q.contains((int)wanted.x,(int)wanted.y))return AccessibilityNodeInfo.obtain(a);
 for(int i=0;i<a.getChildCount();i++){AccessibilityNodeInfo c=a.getChild(i);if(c==null)continue;AccessibilityNodeInfo n=folderNode(c,wanted,depth+1);c.recycle();if(n!=null)return n;}return null;}
 boolean isExpectedFolder(Icon folder){AccessibilityNodeInfo rt=root(),content=id(rt,"folder_content"),name=id(rt,"folder_name");boolean unnamed=LayoutPlan.eq(folder.name,"Folder: Unnamed folder");boolean ok=content!=null&&(name!=null&&(LayoutPlan.eq("Folder: "+str(name.getText()),folder.name)||LayoutPlan.eq("Folder: "+str(name.getContentDescription()),folder.name))||unnamed&&(name==null||str(name.getText()).isEmpty()));if(content!=null)content.recycle();if(name!=null)name.recycle();if(rt!=null)rt.recycle();return ok;}
 boolean folderOpen(){AccessibilityNodeInfo rt=root(),c=id(rt,"folder_content");boolean open=c!=null;if(c!=null)c.recycle();if(rt!=null)rt.recycle();return open;}
 void openFolder(Icon folder,int attempt,Runnable done,Runnable failed){
 if(isExpectedFolder(folder)){done.run();return;}
 if(folderOpen()){if(attempt>=2){failed.run();return;}performGlobalAction(GLOBAL_ACTION_BACK);later(600,()->openFolder(folder,attempt+1,done,failed));return;}
 AccessibilityNodeInfo rt=root(),n=folderNode(rt,folder,0);boolean sent=n!=null&&n.performAction(AccessibilityNodeInfo.ACTION_CLICK);if(n!=null)n.recycle();if(rt!=null)rt.recycle();
 if(sent)later(350,()->awaitFolder(folder,attempt,0,done,failed));
 else tap(folder.x,folder.y,()->later(350,()->awaitFolder(folder,attempt,0,done,failed)));
 }
 void awaitFolder(Icon folder,int attempt,int tick,Runnable done,Runnable failed){if(isExpectedFolder(folder)){done.run();return;}
 if(tick<8){later(200,()->awaitFolder(folder,attempt,tick+1,done,failed));return;}
 if(attempt<1){openFolder(folder,attempt+1,done,failed);return;}
 failed.run();}
 void closeFolder(int tick,Runnable done){if(tick==0&&folderOpen())performGlobalAction(GLOBAL_ACTION_BACK);
 later(250,()->{if(!folderOpen()){done.run();return;}if(tick<10)closeFolder(tick+1,done);else fail("Folder did not close. No further gestures.");});}
 void scanFolders(List<Icon> folders,int i,int pg,Runnable done){if(i==folders.size()){done.run();return;}Icon folder=folders.get(i);
 int regular=0;for(String n:scanned.get(pg))if(n!=null&&!LayoutPlan.blocked(n)&&!n.startsWith("Folder: "))regular++;message.setText("Page "+(pg+1)+": "+regular+" regular apps saved • folder "+(i+1)+"/"+folders.size()+" • "+folder.name);
 Runnable next=()->closeFolder(0,()->withWorkspace("return from folder",icons->{if(!same(names(icons),scanned.get(pg))){fail("Workspace changed while reading a folder.");return;}scanFolders(folders,i+1,pg,done);}));
 Runnable skipped=()->{clearFolderSources(new Source(pg,folder,folder));unreadFolders.add("P"+(pg+1)+" "+folder.name);failedFolderReads.add(folderReadKey(folder,pg));trace("UNREAD FOLDER","Preserving "+folder.name+" as one shortcut; continuing with known apps.");next.run();};
 openFolder(folder,0,()->scanFolderPages(folder,pg,new HashSet<>(),new HashSet<>(),0,0,next,skipped),skipped);}
 void scanFolderPages(Icon parent,int pg,Set<String> signatures,Set<String> seen,int count,int retry,Runnable done,Runnable skipped){
 AccessibilityNodeInfo rt=root(),content=id(rt,"folder_content");if(rt!=null)rt.recycle();
 if(content==null){if(retry<8){later(200,()->scanFolderPages(parent,pg,signatures,seen,count,retry+1,done,skipped));return;}skipped.run();return;}
 List<Icon> icons=listIcons(content,false);if(icons.isEmpty()){content.recycle();if(retry<8){later(200,()->scanFolderPages(parent,pg,signatures,seen,count,retry+1,done,skipped));return;}skipped.run();return;}
 StringBuilder b=new StringBuilder();for(Icon ic:icons)b.append(ic.name).append('|');String s=b.toString();
 if(!signatures.add(s)){trace("SCAN FOLDER","Finished "+parent.name+"; repeated last folder page");content.recycle();done.run();return;}trace("SCAN FOLDER",parent.name+" P"+(pg+1)+" members: "+s);
 for(Icon ic:icons){String k=count+":"+LayoutPlan.key(ic.name)+":"+Math.round(ic.x)+":"+Math.round(ic.y);if(seen.add(k))addSource(ic,parent,pg);}
 boolean more=content.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD);trace("DECISION","Folder "+parent.name+" scroll forward="+more);content.recycle();if(more&&count<15)later(650,()->scanFolderPages(parent,pg,signatures,seen,count+1,0,done,skipped));else if(more)skipped.run();else done.run();}
 String[] stableIds(){return LayoutPlan.stableIdentities(grid);}
 // A prior verified inventory survives app restarts. Reconcile its visible pages
 // before relying on it; requested folder members are still looked up live.
 boolean loadSavedInventory(){
 try{
  java.io.File dir=getExternalFilesDir(null),file=dir==null?null:new java.io.File(dir,"layout.json");
  if(file==null||!file.isFile()||file.length()>2*1024*1024)return false;
  String json;try(java.io.FileInputStream in=new java.io.FileInputStream(file);java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream()){byte[] b=new byte[8192];for(int n;(n=in.read(b))!=-1;)out.write(b,0,n);json=new String(out.toByteArray(),java.nio.charset.StandardCharsets.UTF_8);}
  org.json.JSONObject saved=new org.json.JSONObject(json);
  if(saved.optInt("columns")!=cols||saved.optInt("rows")!=rows)return false;
  if(saved.has("screenWidth")&&(saved.optInt("screenWidth")!=w||saved.optInt("screenHeight")!=hh||saved.optInt("leftPercent")!=p.getInt("left",15)||saved.optInt("rightPercent")!=p.getInt("right",85)||saved.optInt("topPercent")!=p.getInt("top",12)||saved.optInt("bottomPercent")!=p.getInt("bottom",67)))return false;
  org.json.JSONArray pages=saved.getJSONArray("pages"),dock=saved.getJSONArray("dock");
  if(pages.length()<1||pages.length()>limit)return false;
  String[] cached=new String[pages.length()*cells];Map<String,List<Source>> members=new HashMap<>();
  for(int pg=0;pg<pages.length();pg++){
   org.json.JSONObject pageData=pages.getJSONObject(pg);if(pageData.getInt("page")!=pg+1)return false;
   org.json.JSONArray slots=pageData.getJSONArray("slots");
   for(int j=0;j<slots.length();j++){
    org.json.JSONObject slot=slots.getJSONObject(j);int row=slot.getInt("row"),col=slot.getInt("column");
    if(row<1||row>rows||col<1||col>cols)return false;
    int cell=(row-1)*cols+col-1,at=pg*cells+cell;
    String name=slot.getString("name");if(cached[at]!=null||name.isEmpty())return false;cached[at]=name;
    if(name.startsWith("Folder: ")){org.json.JSONArray items=slot.optJSONArray("contents");if(items==null)continue;Icon parent=new Icon(name,x(cell),y(cell),false,true);
     for(int m=0;m<items.length();m++){String label=items.getString(m);members.computeIfAbsent(LayoutPlan.key(label),z->new ArrayList<>()).add(new Source(pg,parent,new Icon(label,0,0,false,false)));}}
   }
  }
  // A dock folder needs live geometry; direct dock shortcuts can be validated by label.
  for(int i=0;i<dock.length();i++){org.json.JSONObject item=dock.getJSONObject(i);if(!item.isNull("folder"))continue;String label=item.getString("name");members.computeIfAbsent(LayoutPlan.key(label),z->new ArrayList<>()).add(new Source(0,null,new Icon(label,0,0,false,false)));}
  grid=cached;scanned.clear();for(int i=0;i<grid.length;i+=cells)scanned.add(Arrays.copyOfRange(grid,i,i+cells));external.clear();external.putAll(members);unreadFolders.clear();trace("CACHE","Loaded "+pages.length()+" saved home-screen pages.");return true;
 }catch(Exception e){trace("CACHE","Saved inventory unavailable: "+e.getMessage());return false;}
 }
 void exportLayout(){
 try{org.json.JSONObject data=new org.json.JSONObject();data.put("pageCount",scanned.size());data.put("currentPage",page+1);data.put("columns",cols);data.put("rows",rows);data.put("screenWidth",w);data.put("screenHeight",hh);data.put("leftPercent",p.getInt("left",15));data.put("rightPercent",p.getInt("right",85));data.put("topPercent",p.getInt("top",12));data.put("bottomPercent",p.getInt("bottom",67));data.put("complete",unreadFolders.isEmpty());data.put("unreadFolders",new org.json.JSONArray(unreadFolders));data.put("timestamp",System.currentTimeMillis());data.put("verifiedMoves",moved);data.put("fullScans",fullScans);data.put("quickScans",quickScans);data.put("cachedMoves",cachedUpdates);
 org.json.JSONArray pages=new org.json.JSONArray(),dock=new org.json.JSONArray();
 for(int pg=0;pg<scanned.size();pg++){org.json.JSONArray slots=new org.json.JSONArray();for(int j=0;j<cells;j++){String n=scanned.get(pg)[j];if(n==null)continue;org.json.JSONObject obj=new org.json.JSONObject();obj.put("name",n);obj.put("row",j/cols+1);obj.put("column",j%cols+1);if(n.startsWith("Folder: ")){org.json.JSONArray items=new org.json.JSONArray();for(List<Source> values:external.values())for(Source src:values)if(src.page==pg&&src.parent!=null&&cellAt(src.parent.x,src.parent.y)==j&&LayoutPlan.eq(src.parent.name,n))items.put(src.icon.name);obj.put("contents",items);}slots.put(obj);}pages.put(new org.json.JSONObject().put("page",pg+1).put("slots",slots));}
 for(List<Source> values:external.values())for(Source src:values)if(src.parent==null||cellAt(src.parent.x,src.parent.y)<0)dock.put(new org.json.JSONObject().put("name",src.icon.name).put("folder",src.parent==null?org.json.JSONObject.NULL:src.parent.name));
 data.put("pages",pages);data.put("dock",dock);data.put("installedApps",new org.json.JSONArray(new TreeSet<>(installed)));trace("LAYOUT SNAPSHOT",data.toString());
 java.io.File dir=getExternalFilesDir(null);if(dir!=null){java.io.File tmp=new java.io.File(dir,"layout.tmp");try(java.io.FileOutputStream out=new java.io.FileOutputStream(tmp)){out.write(data.toString(2).getBytes(java.nio.charset.StandardCharsets.UTF_8));}if(!tmp.renameTo(new java.io.File(dir,"layout.json")))throw new java.io.IOException("Could not replace layout export");}
 }catch(Exception e){trace("ERROR","Layout export failed: "+e.getMessage());android.util.Log.e("HomeOrganizer","Layout export failed",e);}
 }
 void skipCommand(String name,String reason){if(skippedCommands.containsKey(name))return;skippedCommands.put(name,reason);if(commands!=null)commands.removeIf(c->LayoutPlan.eq(c.name,name));else if(raw!=null)raw.entrySet().removeIf(e->LayoutPlan.eq(e.getValue(),name));trace("SKIPPED",name+": "+reason);log("Skipped "+name+" • "+reason);}
 boolean noteExternalFailure(String name,String reason){int count=externalFailures.getOrDefault(LayoutPlan.key(name),0)+1;externalFailures.put(LayoutPlan.key(name),count);if(count<3)return false;skipExternalCopy(name,"scanned source failed three times: "+reason);return true;}
 void skipExternalCopy(String name,String reason){
  if(commands!=null&&LayoutPlan.find(grid,name)>=0){excludedExternal.add(LayoutPlan.key(name));trace("SKIPPED COPY","Remaining copy of "+name+" could not be extracted: "+reason+"; existing shortcut retained in plan.");}
  else skipCommand(name,reason);
 }
 Source selectedSource(String name){
  List<Source> all=new ArrayList<>(external.getOrDefault(LayoutPlan.key(name),Collections.emptyList()));
  all.sort(Comparator.comparingInt((Source x)->x.page).thenComparing(x->x.parent==null?"":x.parent.name).thenComparingDouble(x->x.icon.y).thenComparingDouble(x->x.icon.x));
  return all.isEmpty()?null:all.get(0);
 }
 void filterKnownCommands(){for(LayoutPlan.Command c:new ArrayList<>(commands)){boolean onWorkspace=false;for(String n:grid)if(LayoutPlan.eq(n,c.name)){onWorkspace=true;break;}if(onWorkspace)continue;List<Source> sources=external.getOrDefault(LayoutPlan.key(c.name),Collections.emptyList());String k=LayoutPlan.key(c.name);if(sources.isEmpty()&&(!installed.contains(k)||duplicateInstalled.contains(k)))skipCommand(c.name,"no installed or scanned source");}}
 void fullRebuild(){
 if(!unreadFolders.isEmpty())trace("DECISION","Unreadable folders preserved as whole shortcuts. Continue with known apps: "+unreadFolders);
 if(rebuild==null){
 filterKnownCommands();if(commands.isEmpty()){finish();return;}
 // Handle every source normally, but clean extra standalone shortcuts
 // once they exist. This frees cells before further extractions.
 if(LayoutPlan.frontGroup(commands)){
  LayoutPlan.Move membership=LayoutPlan.frontMembershipMove(grid,cells,limit,commands);
  if(membership!=null){if(moved>limit*cells*3)throw new IllegalStateException("Front membership moves exceeded limit.");trace("FRONT GROUP","Move misplaced workspace shortcut first: "+membership.name);execute(membership);return;}
 }else{List<Integer> cleanup=cleanupCandidates();if(!cleanup.isEmpty()){executeRemoval(cleanup.get(0));return;}}
 }
 String[] ids=stableIds();
 // A requested folder/dock/drawer app may first be turned into a visible workspace shortcut; skip only after actual failure or ambiguous identity.
 // All other icons and folders are then migrated by the same rebuild algorithm.
 if(rebuild==null){
 LayoutPlan.Move extract=null;
 List<LayoutPlan.Command> extractionOrder=new ArrayList<>(commands);extractionOrder.sort(Comparator.comparingInt(c->c.page));for(LayoutPlan.Command c:extractionOrder){int existing=0;for(String n:grid)if(LayoutPlan.eq(n,c.name))existing++;
 List<Source> sources=external.getOrDefault(LayoutPlan.key(c.name),Collections.emptyList());
 if(!excludedExternal.contains(LayoutPlan.key(c.name))&&(existing==0||!sources.isEmpty())){
 if(sources.isEmpty()&&(!installed.contains(LayoutPlan.key(c.name))||duplicateInstalled.contains(LayoutPlan.key(c.name)))){skipExternalCopy(c.name,"no verified source");scheduleRescan("Skipped unlocated "+c.name);return;}
 // Fill the temporary group from its first available slot. Exact positions
 // belong to the final layout, not the empty replacement page.
 int spot=LayoutPlan.frontGroup(commands)?frontExtractionSlot(c.name):c.page<retainedPageCount()?protectedExtractionSlot(c.page):LayoutPlan.stagingExtractionSlot(grid,cols,rows,stagedGroups.getOrDefault(c.page,new LinkedHashSet<>()),limit);trace("STAGING",(LayoutPlan.frontGroup(commands)?"Front group":"Logical page "+(c.page+1))+" → available P"+(spot<0?"unavailable":String.valueOf(spot/cells+1))+"; slot "+(spot<0?"none":String.valueOf(spot%cells+1)));
 if(spot<0)throw new IllegalArgumentException("No space for a new replacement page for "+c.name+". Increase the page limit.");
 if(extract==null)extract=new LayoutPlan.Move(-1,spot,c.name,true);
 }}
 // Check all present identities and protected page limitations before any extraction.
 for(String id:ids)if(LayoutPlan.blocked(id)&&!id.equals("[protected widget]"))throw new IllegalStateException("Protected or unrecognized object prevents complete rebuild.");
 
 final LayoutPlan.Move first=extract;
 if(first==null&&LayoutPlan.frontGroup(commands)){List<Integer> cleanup=cleanupCandidates();if(!cleanup.isEmpty()){trace("FRONT GROUP","Known apps grouped and extractions complete; cleaning verified extra shortcuts.");executeRemoval(cleanup.get(0));return;}}
 if(first==null){rebuild=new RebuildPlan(ids,grid,cells,limit,commands,cols,stagedGroups);trace("FINAL TARGET",rebuild.targetSummary());trace("DECISION","Created one final rebuild plan; planned moves="+rebuild.count());}else trace("DECISION","Extract "+first.name+" into temporary "+cellDescription(first.to));
 message.setText("Full rebuild • "+scanned.size()+" existing pages • "+(rebuild==null?"extract requested shortcut":rebuild.count()+" icon moves"));
 if(first!=null){
   // Do not let a missing drawer/folder app stall the confirmed workspace apps.
   // Build known group pages first, then extract the unresolved shortcuts into them.
   LayoutPlan.Move known=nextKnownStagingMove();
   if(moved>limit*cells*3)throw new IllegalStateException("Requested shortcut staging did not converge.");
   execute(known!=null?known:first);return;
  }
 }
 advanceRebuild();
 }
 LayoutPlan.Command commandFor(String name){if(commands==null)return null;for(LayoutPlan.Command c:commands)if(LayoutPlan.eq(c.name,name))return c;return null;}
 boolean verifiedPrestage(LayoutPlan.Move m){
  if(rebuild!=null||commands==null||m.from<0||LayoutPlan.frontGroup(commands))return false;
  LayoutPlan.Command c=commandFor(m.name);if(c==null)return false;
  if(c.page<retainedPageCount()){int at=LayoutPlan.find(grid,c.name);return at>=0&&at/cells==c.page&&(c.row==0||at%cells==(c.row-1)*cols+c.col-1);}
  LinkedHashSet<String> group=stagedGroups.computeIfAbsent(c.page,k->new LinkedHashSet<>());
  if(!LayoutPlan.onStagingPage(grid,cells,m.name,group))return false;
  group.add(c.name);trace("STAGING","Verified known shortcut "+c.name+" on logical group "+(c.page+1));return true;
 }
 int retainedPageCount(){int retained=0;for(int i=0;i<grid.length;i++)if(LayoutPlan.blocked(grid[i]))retained=i/cells+1;return retained;}
 int protectedExtractionSlot(int requestedPage){
  if(requestedPage<grid.length/cells)for(int j=0;j<cells;j++)if(grid[requestedPage*cells+j]==null)return requestedPage*cells+j;
  // Reuse existing space. A new page is needed only if the workspace is full.
  for(int i=Math.min(retainedPageCount()*cells,grid.length);i<grid.length;i++)if(grid[i]==null)return i;
  for(int i=0;i<grid.length;i++)if(grid[i]==null)return i;
  return grid.length/cells<limit?grid.length:-1;
 }
 boolean wouldCollapseBeforeWidget(int from,int to){
  int pg=from/cells;if(pg==to/cells||pg>=retainedPageCount())return false;
  for(int j=0;j<cells;j++)if(pg*cells+j!=from&&grid[pg*cells+j]!=null)return false;
  return true;
 }
 int frontExtractionSlot(String name){
  int boundary=LayoutPlan.frontPages(grid,cells,commands.size(),limit)*cells;
  boolean hasFrontCopy=false;for(int i=0;i<Math.min(boundary,grid.length);i++)if(LayoutPlan.eq(grid[i],name)){hasFrontCopy=true;break;}
  if(hasFrontCopy)for(int i=boundary;i<grid.length;i++)if(grid[i]==null)return i;
  for(int i=0;i<grid.length;i++)if(grid[i]==null)return i;
  return grid.length/cells<limit?grid.length:-1;
 }
 LayoutPlan.Move nextKnownStagingMove(){
  if(LayoutPlan.frontGroup(commands))return null;
  List<LayoutPlan.Command> ordered=new ArrayList<>(commands);ordered.sort(Comparator.comparingInt(c->c.page));
  for(LayoutPlan.Command c:ordered){
   int from=LayoutPlan.find(grid,c.name);if(from<0)continue;
   if(c.page<retainedPageCount()){
    int to=-1;if(c.row>0){int explicit=c.page*cells+(c.row-1)*cols+c.col-1;if(explicit<grid.length&&grid[explicit]==null)to=explicit;}
    else if(from/cells!=c.page)for(int j=0;j<cells;j++)if(grid[c.page*cells+j]==null){to=c.page*cells+j;break;}
    if(to>=0&&!wouldCollapseBeforeWidget(from,to)){trace("STAGING","Keep protected page "+(c.page+1)+"; move known "+c.name+" directly into it.");return new LayoutPlan.Move(from,to,c.name,true);}
    continue;
   }
   LinkedHashSet<String> group=stagedGroups.computeIfAbsent(c.page,k->new LinkedHashSet<>());
   if(group.contains(c.name))continue;
   if(LayoutPlan.onStagingPage(grid,cells,c.name,group)){group.add(c.name);continue;}
   int to=LayoutPlan.stagingExtractionSlot(grid,cols,rows,group,limit);
   if(to<0)continue;
   trace("STAGING","Known workspace shortcut first: "+c.name+" "+cellDescription(from)+" → "+cellDescription(to));
   return new LayoutPlan.Move(from,to,c.name,true);
  }
  return null;
 }
 void advanceRebuild(){LayoutPlan.Move m=rebuild.next(stableIds());trace("DECISION",m==null?"No further moves required; check final layout.":"Next rebuild move: "+m.name+" from "+cellDescription(m.from)+" to "+cellDescription(m.to)+"; staging="+m.staging);if(m==null){if(!finalVerification){finalVerification=true;message.setText("Final page-map verification (no unchanged folders reopened)…");quickBefore=grid.clone();quickPending=null;workspaceQuick=true;quickScans++;beginQuickMap();return;}finish();return;}if(finalVerification)finalVerification=false;if(moved>limit*cells*3)throw new IllegalStateException("Rebuild exceeded verified move limit.");execute(m);}
 void finishScan(){if(scanned.isEmpty()){fail("No home pages found.");return;}grid=new String[scanned.size()*cells];for(int i=0;i<scanned.size();i++)System.arraycopy(scanned.get(i),0,grid,i*cells,cells);
 if(workspaceQuick){if(!finishQuickMap())return;}
 if(rebuild!=null&&fullPending!=null){rebuild.reconcileAfterPageMap(fullPending,stableIds());fullPending=null;trace("FINAL TARGET","Retaining original target after refresh: "+rebuild.targetSummary());}
 if(pendingRemovalGrid!=null){
 String[] expected=pendingRemovalGrid;int pg=pendingRemovalPage;pendingRemovalGrid=null;pendingRemovalPage=-1;
 boolean verified=same(grid,expected);
 if(!verified&&expected.length>cells&&LayoutPlan.emptyPage(expected,pg*cells,(pg+1)*cells)){
  String[] compact=new String[expected.length-cells];System.arraycopy(expected,0,compact,0,pg*cells);
  System.arraycopy(expected,(pg+1)*cells,compact,pg*cells,expected.length-(pg+1)*cells);verified=same(grid,compact);
 }
 if(!verified){fail("Removal changed an unexpected workspace cell. Inspect layout before continuing.");return;}
 confirmedRemoval();log("Verified "+removedCopies+" extra shortcuts removed; installed apps unchanged.");
 }
 exportLayout();
 if(commands!=null){applying=true;fullRebuild();return;}
 if(raw.isEmpty()&&commands==null&&!autoRun){int icons=0,folders=0;StringBuilder inventory=new StringBuilder();for(int pg=0;pg<scanned.size();pg++){inventory.append("Page ").append(pg+1).append(": ");for(String name:scanned.get(pg))if(name!=null&&!LayoutPlan.blocked(name)){icons++;if(name.startsWith("Folder: "))folders++;inventory.append(name);if(name.startsWith("Folder: ")){int slot=-1;for(int j=0;j<cells;j++)if(scanned.get(pg)[j]==name){slot=j;break;}List<String> members=new ArrayList<>();for(List<Source> values:external.values())for(Source src:values)if(src.page==pg&&src.parent!=null&&cellAt(src.parent.x,src.parent.y)==slot&&LayoutPlan.eq(src.parent.name,name))members.add(src.icon.name);inventory.append(" [").append(String.join(", ",members)).append("]");}inventory.append(", ");}inventory.append("\n");}if(!unreadFolders.isEmpty())inventory.append("Unreadable: ").append(unreadFolders);busy=false;message.setText("Scan complete: "+scanned.size()+" pages, "+icons+" workspace icons, "+folders+" folders. "+(unreadFolders.isEmpty()?"":"Unreadable: "+unreadFolders.size()+". ")+"No changes.");go.setText("Copy inventory");go.setEnabled(true);if(history!=null)history.end("Scan-only inventory completed.");go.setOnClickListener(v->{((android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("Home screen inventory",inventory.toString()));stop("Inventory copied. No icons moved.");});return;}
 applying=true;for(String name:new ArrayList<>(raw.values())){String reason=LayoutPlan.unavailableReason(name,grid,external.getOrDefault(LayoutPlan.key(name),Collections.emptyList()).size());if(reason!=null&&(!installed.contains(LayoutPlan.key(name))||duplicateInstalled.contains(LayoutPlan.key(name))||external.getOrDefault(LayoutPlan.key(name),Collections.emptyList()).size()>1))skipCommand(name,reason);}if(raw.isEmpty()){finish();return;}targets=LayoutPlan.fit(raw,grid,cells);Set<String> available=new HashSet<>();
 for(String n:targets.values()){String k=LayoutPlan.key(n);int count=0;for(String v:grid)if(LayoutPlan.eq(v,n))count++;List<Source> ext=external.getOrDefault(k,Collections.emptyList());count+=ext.size();if(count>1)throw new IllegalArgumentException("Multiple existing shortcuts for "+n+". Resolve the duplicate first.");if(count==0&&!unreadFolders.isEmpty())throw new IllegalArgumentException("Cannot safely add "+n+": unreadable folders "+unreadFolders+". This avoids duplicate shortcuts.");if(count==0&&duplicateInstalled.contains(k))throw new IllegalArgumentException("Several installed apps are called "+n+".");if(ext.size()==1||installed.contains(k))available.add(k);}
 LayoutPlan.Result result=LayoutPlan.plan(targets,grid,cells,available);trace("DECISION","Layout plan created: "+result.moves.size()+" moves; overflow="+result.overflow+"; targets="+targets);
 if(result.moves.isEmpty()){finish();return;}String state=sig(grid)+external.keySet().toString()+result.moves.get(0).name;if(!states.add(state)||moved>limit*cells*3)throw new IllegalStateException("Repeated layout or move limit. Stopped to protect shortcuts.");execute(result.moves.get(0));
 }
 void finish(){trace("SKIPPED SUMMARY",skippedCommands.toString());trace("SKIPPED COPY SUMMARY",excludedExternal.toString());trace("SKIPPED CLEANUP SUMMARY",cleanupSkipped.toString());log("Completed: "+moved+" moves, "+(skippedCommands.isEmpty()?(commands!=null?"complete replacement layout verified.":"all requested placements verified."):"verified reachable placements; skipped "+skippedCommands));busy=false;applying=false;int trailing=0;for(int i=scanned.size()-1;i>0;i--){boolean blank=true;for(String v:scanned.get(i))if(v!=null){blank=false;break;}if(!blank)break;trailing++;}message.setText((commands!=null?"Rebuild complete":"Done")+" • "+moved+" verified moves, "+removedCopies+" extra shortcuts removed. "+(trailing>0?"Launcher retained "+trailing+" empty trailing page(s); review manually.":"No empty trailing pages detected.")+" Unrelated shortcuts preserved."+(skippedCommands.isEmpty()?"":"\nSkipped: "+String.join(", ",skippedCommands.keySet())));go.setEnabled(true);go.setText("Done");go.setOnClickListener(v->stop("Layout complete."));if(history!=null)history.end("Completed; verified moves="+moved+", removed copies="+removedCopies+", final pages="+scanned.size()+", skipped="+skippedCommands);}
 void swipe(int dir,Runnable done){gesture(w*(dir>0?.85f:.15f),hh*.54f,w*(dir>0?.15f:.85f),hh*.54f,350,done);}
 void tap(float x,float y,Runnable done){gesture(x,y,x,y,70,done);}
 void gesture(float x,float y,float xx,float yy,long dur,Runnable done){Path p=new Path();p.moveTo(x,y);if(x!=xx||y!=yy)p.lineTo(xx,yy);else{p.lineTo(x+1,y);p.lineTo(x,y);}dispatch(new GestureDescription.StrokeDescription(p,0,dur),done);}
 void overlayTouch(boolean enabled){if(overlay==null)return;if(busy&&p!=null&&p.getBoolean("hideWhileRunning",true))enabled=false;try{WindowManager.LayoutParams lp=(WindowManager.LayoutParams)overlay.getLayoutParams();int before=lp.flags;if(enabled)lp.flags&=~WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;else lp.flags|=WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;if(before!=lp.flags)wm.updateViewLayout(overlay,lp);}catch(Exception ignored){}}
 void dispatch(GestureDescription.StrokeDescription s,Runnable done){PathMeasure measure=new PathMeasure(s.getPath(),false);float[] start=new float[2],end=new float[2];measure.getPosTan(0,start,null);measure.getPosTan(measure.getLength(),end,null);trace("GESTURE","Dispatch "+Math.round(start[0])+","+Math.round(start[1])+" → "+Math.round(end[0])+","+Math.round(end[1])+"; duration="+s.getDuration()+"ms; pathLength="+Math.round(measure.getLength())+"px; continues="+s.willContinue());if(!dragging&&!launcherActive()){fail("Launcher not active.");return;}int old=token;overlayTouch(false);boolean sent=dispatchGesture(new GestureDescription.Builder().addStroke(s).build(),new GestureResultCallback(){public void onCompleted(GestureDescription g){trace("GESTURE RESULT","Android completed gesture");if(!dragging)overlayTouch(true);if(old==token&&armed){if(dragging){try{done.run();}catch(Exception e){fail(e.getMessage()==null?"Drag interrupted.":e.getMessage());}}else later(16,done);}}public void onCancelled(GestureDescription g){trace("GESTURE RESULT","Android cancelled gesture");boolean wasDrag=dragging;dragging=false;overlayTouch(true);if(old==token&&armed){if(wasDrag&&activeRemovalName!=null)recoverCancelledRemoval("Android cancelled duplicate pickup or drag");else if(wasDrag&&applying&&activeMove!=null)retryGesture("Android cancelled the drag");else fail("Navigation gesture cancelled.");}}},h);if(!sent){trace("GESTURE RESULT","Android rejected gesture dispatch");boolean wasDrag=dragging;dragging=false;overlayTouch(true);if(wasDrag&&activeRemovalName!=null)recoverCancelledRemoval("Android rejected duplicate drag");else if(wasDrag&&applying&&activeMove!=null)retryGesture("Android rejected the drag");else fail("Android rejected gesture.");}}
 // A verified external extraction changes one destination and at most its own source.
 boolean sameFolder(Source a,Source b){
 if(a.parent==null||b.parent==null||a.page!=b.page||!LayoutPlan.eq(a.parent.name,b.parent.name))return false;
 int ac=cellAt(a.parent.x,a.parent.y),bc=cellAt(b.parent.x,b.parent.y);
 return ac>=0||bc>=0?ac==bc:Math.hypot(a.parent.x-b.parent.x,a.parent.y-b.parent.y)<dp(12);
 }
 List<String> folderMembers(Source folder){
 List<String> members=new ArrayList<>();for(List<Source> list:external.values())for(Source s:list)if(sameFolder(s,folder))members.add(LayoutPlan.key(s.icon.name));
 Collections.sort(members);return members;
 }
 void clearFolderSources(Source folder){
 Iterator<Map.Entry<String,List<Source>>> entries=external.entrySet().iterator();
 while(entries.hasNext()){Map.Entry<String,List<Source>> e=entries.next();e.getValue().removeIf(s->sameFolder(s,folder));if(e.getValue().isEmpty())entries.remove();}
 }
 void removeSource(Source source){
 String key=LayoutPlan.key(source.icon.name);List<Source> match=external.get(key);if(match!=null){match.remove(source);if(match.isEmpty())external.remove(key);}
 }
 void continueCachedExtraction(String name){
 cachedUpdates++;exportLayout();trace("CACHE VERIFIED","Cached extraction of "+name+" without a full scan.");
 if(commands!=null)fullRebuild();else finishScan();
 }
 boolean cacheExternalDrop(LayoutPlan.Move m,String[] actual,int actualSlot){
 String[] updated=LayoutPlan.cachedExternalMove(grid,cells,m,actualSlot,actual);if(updated==null)return false;
 if(LayoutPlan.frontGroup(commands))trace("FRONT GROUP","Verified "+m.name+" in available workspace slot; final group position is flexible.");
 else if(commands!=null)for(LayoutPlan.Command c:commands)if(LayoutPlan.eq(c.name,m.name)){stagedGroups.computeIfAbsent(c.page,k->new LinkedHashSet<>()).add(c.name);trace("STAGING","Verified "+m.name+" on replacement page "+(m.to/cells+1)+" for logical page "+(c.page+1));break;}
 final Source src=activeExternalSource;
 final List<String> expectedMembers=src!=null&&src.parent!=null?folderMembers(src):Collections.emptyList();
 if(src!=null&&src.parent!=null&&(expectedMembers.size()<=2||!expectedMembers.remove(LayoutPlan.key(m.name)))){
 trace("DECISION","Affected folder may collapse; refresh page map and only this folder.");clearFolderSources(src);return false;
 }
 boolean appended=updated.length>grid.length;grid=updated;scanned.clear();for(int i=0;i<grid.length;i+=cells)scanned.add(Arrays.copyOfRange(grid,i,i+cells));page=m.to/cells;
 if(src==null){trace("CACHE","Drawer added "+m.name+"; no existing folder changed. Pages="+scanned.size());if(appended&&page>0){nav(page-1,()->continueCachedExtraction(m.name));}else continueCachedExtraction(m.name);return true;}
 if(src.parent==null){
 AccessibilityNodeInfo rt=root(),dock=id(rt,"hotseat");if(rt!=null)rt.recycle();
 if(dock==null){scheduleRescan("Cannot verify changed dock.");return true;}
 List<Icon> live=listIcons(dock,false);dock.recycle();int before=0,after=0;for(Source copy:external.getOrDefault(LayoutPlan.key(m.name),Collections.emptyList()))if(copy.parent==null)before++;for(Icon icon:live)if(LayoutPlan.eq(icon.name,m.name))after++;if(after!=before-1){scheduleRescan("Dock copy count did not decrease by one.");return true;}
 removeSource(src);trace("CACHE","Verified only the changed dock for "+m.name);continueCachedExtraction(m.name);return true;
 }
 // Reread this one changed folder, not every other folder on every page.
 nav(src.page,()->openFolder(src.parent,0,()->{
 clearFolderSources(src);
 Runnable failed=()->scheduleRescan("Cannot verify changed folder "+src.parent.name);
 Runnable done=()->{
  if(!folderMembers(src).equals(expectedMembers)){failed.run();return;}
  closeFolder(0,()->withWorkspace("verify changed folder page",icons->{
   if(!same(names(icons),scanned.get(src.page))){failed.run();return;}
   trace("CACHE","Verified only changed folder "+src.parent.name+" after extracting "+m.name);continueCachedExtraction(m.name);
  }));
 };
 scanFolderPages(src.parent,src.page,new HashSet<>(),new HashSet<>(),0,0,done,failed);
 },()->scheduleRescan("Cannot reopen changed folder "+src.parent.name)));
 return true;
 }
 // Update cached membership and positions without opening every folder again.
 boolean cacheDrop(LayoutPlan.Move m,String[] observed){
 if(m.from<0)return false;
 LayoutPlan.CachedMove change=LayoutPlan.cachedMove(grid,cells,m);
 if(!same(change.destination,observed)){trace("DECISION","Cached movement does not match observed page; rescan.");return false;}trace("CACHE CANDIDATE","Observed destination matches; removed empty page index="+change.removedPage+", new destination page="+change.destinationPage);
 int fromPage=m.from/cells,fromSlot=m.from%cells,toPage=m.to/cells,toSlot=m.to%cells;
 for(Map.Entry<String,List<Source>> entry:external.entrySet()){
 List<Source> next=new ArrayList<>();
 for(Source src:entry.getValue()){
 int pg=src.page;Icon parent=src.parent;
 int slot=parent==null?-1:cellAt(parent.x,parent.y);
 if(slot<0){next.add(new Source(0,parent,src.icon));continue;} // Dock is independent of workspace pages.
 if(pg==fromPage&&slot==fromSlot&&LayoutPlan.eq(parent.name,m.name)){pg=toPage;parent=new Icon(parent.name,x(toSlot),y(toSlot),false,true);}
 if(change.removedPage>=0&&pg>change.removedPage)pg--;
 next.add(new Source(pg,parent,src.icon));
 }
 entry.setValue(next);
 }
 grid=change.grid;scanned.clear();for(int j=0;j<grid.length;j+=cells)scanned.add(Arrays.copyOfRange(grid,j,j+cells));
 page=change.destinationPage;return true;
 }
 // Retain the exact move, cached layout and folder membership after an OS-cancelled gesture.
 String dropKey(LayoutPlan.Move m){return LayoutPlan.key(m.name)+":"+m.to%cells;}
 boolean recordDropMismatch(LayoutPlan.Move planned,LayoutPlan.Move located){
  String key=dropKey(planned);int failures=dropFailures.getOrDefault(key,0)+1;dropFailures.put(key,failures);
  if(located!=null){
   int wanted=planned.to%cells,actual=located.to%cells;
   float[] adjustment=dropAdjustments.computeIfAbsent(key,k->new float[2]);
   adjustment[0]=Math.max(-1.5f,Math.min(1.5f,adjustment[0]+(wanted%cols-actual%cols)*.80f));
   adjustment[1]=Math.max(-1.5f,Math.min(1.5f,adjustment[1]+(wanted/cols-actual/cols)*.80f));
   trace("DROP ADJUST","Retry "+failures+" for "+planned.name+"; column/row offset="+Arrays.toString(adjustment));
  }
  if(failures>=5){fail("Cannot safely place "+planned.name+" after five placement attempts. Verified layout saved; no further repetitive moves.");return false;}
  return true;
 }
 void verifyWorkspaceDrop(LayoutPlan.Move planned,String[] actual){
  LayoutPlan.Move located=LayoutPlan.locateWorkspaceDrop(grid,cells,planned,actual);
  if(located==null){trace("DROP MISMATCH","Cannot uniquely identify actual destination by app count and positions.");if(recordDropMismatch(planned,null))schedulePageMapRecovery("Dropped page does not match cached map");return;}
  LayoutPlan.CachedMove prediction=LayoutPlan.cachedMove(grid,cells,located);
  LayoutPlan.CachedMove intended=LayoutPlan.cachedMove(grid,cells,planned);
  final boolean exact=LayoutPlan.samePage(prediction.grid,intended.grid);
  final boolean flexible=rebuild!=null?rebuild.flexibleProgress(grid,prediction.grid):LayoutPlan.frontGroup(commands)&&LayoutPlan.frontMembershipScore(prediction.grid,cells,limit,commands)>LayoutPlan.frontMembershipScore(grid,cells,limit,commands);
  trace("PAGE VERIFY","Cached total pages="+grid.length/cells+"; observed resulting P"+(prediction.destinationPage+1)+" with "+LayoutPlan.countApps(actual)+" apps/folders; intended "+cellDescription(planned.to)+"; actual "+cellDescription(prediction.destinationPage*cells+located.to%cells));
  if(!cacheDrop(located,actual)){if(recordDropMismatch(planned,located))schedulePageMapRecovery("Observed drop did not match predicted page");return;}
  final boolean grouped=rebuild!=null?rebuild.groupedDrop(stableIds(),planned):verifiedPrestage(planned);
  final boolean correct=exact||grouped||flexible;
  if(!correct&&rebuild!=null)rebuild.reconcileAfterPageMap(planned,stableIds());
  Runnable confirmed=()->{cachedUpdates++;exportLayout();
   if(correct){moved++;recoveryAttempts=0;dropFailures.remove(dropKey(planned));dropAdjustments.remove(dropKey(planned));log((grouped||flexible)&&!exact?"Verified "+planned.name+" in an acceptable group placement; no fixed cell required.":"Verified move and source page: "+planned.name+"; "+moved+" moves.");}
   else{trace("SELF CORRECT","Misplaced "+planned.name+"; using actual collapsed page and slot rather than repeating the same target coordinates.");if(!recordDropMismatch(planned,located))return;}
   if(rebuild!=null)advanceRebuild();else if(commands!=null)fullRebuild();else finishScan();};
  int originalSource=located.from/cells,destination=prediction.destinationPage;
  int check=prediction.removedPage<0?originalSource:(destination>0?destination-1:destination+1);
  if(check>=0&&check<scanned.size()&&check!=destination){nav(check,confirmed);}else confirmed.run();
 }
 void retryGesture(String reason){
 dragging=false;overlayTouch(true);token++;
 LayoutPlan.Move m=activeMove;
 if(m==null){scheduleRescan(reason);return;}
 if(m.from<0&&noteExternalFailure(m.name,reason)){scheduleRescan("Skipped "+m.name+": "+reason);return;}
 gestureRetries=Math.min(gestureRetries+1,100000);
 log(reason+"; retry "+gestureRetries+" for "+m.name+"; retaining scan.");
 message.setText("Retry "+gestureRetries+" • "+m.name+" • saved plan kept");
 later(RetryPolicy.delay(gestureRetries),()->recoverGesture(m,0));
 }
 void invalidateExtractionSource(LayoutPlan.Move m){Source source=activeExternalSource;if(source!=null){if(source.parent!=null)clearFolderSources(source);else removeSource(source);}}
 void schedulePageMapRecovery(String reason){
 if(!armed||!autoRun||workspaceQuick||activeMove==null||activeMove.from<0||activeMove.name.startsWith("Folder: ")||grid==null){scheduleRescan(reason);return;}
 dragging=false;busy=true;overlayTouch(false);token++;recoveryAttempts=Math.min(100000,recoveryAttempts+1);
 quickBefore=grid.clone();quickPending=activeMove;workspaceQuick=true;quickScans++;
 trace("QUICK MAP","Refresh page counts/positions only after "+reason+"; preserve cached folders.");message.setText("Checking page map • no folder rescan");
 later(RetryPolicy.delay(recoveryAttempts),this::beginQuickMap);
 }
 void beginQuickMap(){if(!launcherActive()){later(1200,this::beginQuickMap);return;}scanned.clear();page=0;performGlobalAction(GLOBAL_ACTION_HOME);later(850,()->{performGlobalAction(GLOBAL_ACTION_HOME);later(600,()->scanPage(0,null));});}
 boolean finishQuickMap(){
 Map<Integer,Integer> remap=LayoutPlan.remapUnchangedFolders(quickBefore,grid,cells);
 if(remap==null){trace("QUICK MAP","Some folder identities changed; refresh only unmatched folder memberships.");grid=quickBefore.clone();if(finalVerification&&quickPending==null)resetScan(true);else scheduleRescan("Folder layout changed unexpectedly");return false;}
 for(Map.Entry<String,List<Source>> e:external.entrySet()){
 List<Source> mapped=new ArrayList<>();for(Source s:e.getValue()){
 int slot=s.parent==null?-1:cellAt(s.parent.x,s.parent.y);if(slot<0){mapped.add(new Source(0,s.parent,s.icon));continue;}
 Integer position=remap.get(s.page*cells+slot);if(position==null){scheduleRescan("Cannot identify cached folder");return false;}
 mapped.add(new Source(position/cells,new Icon(s.parent.name,x(position%cells),y(position%cells),false,true),s.icon));}
 e.setValue(mapped);}
 trace("QUICK MAP VERIFIED","Pages="+scanned.size()+"; reused "+remap.size()+" unchanged folder locations.");
 if(rebuild!=null)rebuild.reconcileAfterPageMap(quickPending,stableIds());else if(quickPending!=null)verifiedPrestage(quickPending);
 workspaceQuick=false;quickBefore=null;quickPending=null;activeMove=null;return true;
 }
 void scheduleRescan(String reason){
 if(!armed||!autoRun){fail(reason);return;}
 recordRemovalRecovery();
 if(activeMove!=null&&activeMove.from<0)invalidateExtractionSource(activeMove);
 dragging=false;busy=true;overlayTouch(false);token++;
 recoveryAttempts=Math.min(recoveryAttempts+1,100000);
 trace("RECOVERY","Refresh actual workspace after "+reason+"; backoff attempt "+recoveryAttempts);
 message.setText("Recovering • "+reason+" • retry "+recoveryAttempts);
 // Replan from verified reality, never continue using invalid source coordinates.
 if(rebuild!=null){if(activeMove!=null)fullPending=activeMove;trace("FINAL TARGET","Retain the same planned pages during recovery: "+rebuild.targetSummary());}else fullPending=null;
 activeMove=null;workspaceQuick=false;quickBefore=null;quickPending=null;finalVerification=false;states.clear();
 later(RetryPolicy.delay(recoveryAttempts),this::waitForLauncherAndRescan);
 }
 void waitForLauncherAndRescan(){
 if(!launcherActive()){message.setText("Waiting for Pixel home screen • automatic recovery");later(2000,this::waitForLauncherAndRescan);return;}
 resetScan(true);
 }
 boolean dismissShade(){
 AccessibilityNodeInfo rt=getRootInActiveWindow();if(rt==null)return false;
 boolean system="com.android.systemui".contentEquals(rt.getPackageName());
 boolean shade=false;
 if(system)for(String name:new String[]{"notification_panel","notification_stack_scroller","quick_settings_panel","qs_frame","shade_header"}){AccessibilityNodeInfo n=findId(rt,name,0);if(n!=null){shade=true;n.recycle();break;}}
 rt.recycle();return shade&&performGlobalAction(GLOBAL_ACTION_BACK);
 }
 void recoverGesture(LayoutPlan.Move m,int tick){
 if(m==null){fail("Missing move to retry.");return;}
 if(!launcherActive()){
 if(tick<2&&dismissShade()){log("Dismissed notification shade; retrying saved move");later(800,()->recoverGesture(m,tick+1));return;}
 message.setText("Waiting for Pixel home screen • retrying "+m.name);later(RetryPolicy.delay(Math.min(tick,20)),()->recoverGesture(m,Math.min(tick+1,100000)));return;}

 AccessibilityNodeInfo rt=root(),popup=id(rt,"popup_container");if(rt!=null)rt.recycle();
 if(popup!=null){popup.recycle();performGlobalAction(GLOBAL_ACTION_BACK);later(450,()->recoverGesture(m,tick+1));return;}
 if(folderOpen()){
 if(m.from<0&&activeExternalSource!=null&&activeExternalSource.parent!=null&&isExpectedFolder(activeExternalSource.parent)){
 page=activeExternalSource.page;findExternal("folder_content",m,page,0,new HashSet<>());return;
 }
 closeFolder(0,()->recoverGesture(m,tick+1));return;
 }
 withWorkspace("recover "+m.name,icons->{String[] visible=names(icons);
 int found=-1;for(int pg=0;pg<scanned.size();pg++)if(same(visible,scanned.get(pg))){if(found>=0){schedulePageMapRecovery("Visible page is ambiguous.");return;}found=pg;}
 if(found<0){schedulePageMapRecovery("Visible page changed during cancellation.");return;}
 page=found;execute(m);});
 }
 void navigationMismatch(){schedulePageMapRecovery("Page no longer matches saved scan.");}
 void nav(int dest,Runnable done){
 if(page==dest){withWorkspace("verify page "+(page+1),icons->{if(!same(names(icons),scanned.get(page))){navigationMismatch();return;}done.run();});return;}
 final int dir=dest>page?1:-1;swipe(dir,()->later(420,()->withWorkspace("navigate to page "+(page+dir+1),icons->{int next=page+dir;if(next<0||next>=scanned.size()||!same(names(icons),scanned.get(next))){navigationMismatch();return;}page=next;nav(dest,done);})));}
 // Removal is a separate gesture state. Never interpret a missing target as an allowed drop.
 List<Integer> cleanupCandidates(){
  Map<String,Integer> count=new HashMap<>();for(String n:grid)if(n!=null&&!LayoutPlan.blocked(n)&&!n.startsWith("Folder: "))count.merge(LayoutPlan.key(n),1,Integer::sum);
  for(Map.Entry<String,Integer> e:count.entrySet())if(e.getValue()>1&&(!installed.contains(e.getKey())||duplicateInstalled.contains(e.getKey()))&&cleanupSkipped.add(e.getKey()))trace("SKIPPED CLEANUP","Preserving uncertain same-name shortcuts: "+e.getKey());
  List<Integer> candidates=LayoutPlan.duplicateRemovals(grid,commands,cols,rows,installed,duplicateInstalled);
  candidates.removeIf(i->cleanupSkipped.contains(LayoutPlan.key(grid[i])));
  return candidates;
 }
 void recordRemovalRecovery(){
  if(activeRemovalName==null)return;
  String key=LayoutPlan.key(activeRemovalName);int attempts=removalFailures.merge(key,1,Integer::sum);
  if(attempts>=3){cleanupSkipped.add(key);trace("SKIPPED CLEANUP","Could not safely remove another "+activeRemovalName+" shortcut after three recovery attempts; preserving it.");}
  activeRemovalName=null;
 }
 void recoverCancelledRemoval(String reason){
  trace("REMOVE RECOVERY",reason+"; verify source page before any rescan.");
  recordRemovalRecovery();final int pg=page;
  later(800,()->{
   try{
    String[] live=names(readPage());
    if(pg>=0&&pg<scanned.size()&&same(live,scanned.get(pg))){trace("REMOVE RECOVERY","Source page unchanged; keep current page and folder map.");fullRebuild();return;}
   }catch(WorkspaceUnavailable ignored){}
   scheduleRescan("Duplicate removal source changed or not visible after "+reason);
  });
 }
 void confirmedRemoval(){if(activeRemovalName!=null)removalFailures.remove(LayoutPlan.key(activeRemovalName));activeRemovalName=null;removedCopies++;recoveryAttempts=0;}
 void executeRemoval(int from){
 trace("REMOVE DECISION","Selected extra shortcut at "+cellDescription(from)+"; retain one workspace copy.");activeMove=null;
 if(from<0||from>=grid.length){fail("Invalid duplicate shortcut location.");return;}
 final String name=grid[from];final int pg=from/cells,slot=from%cells;activeRemovalName=name;
 List<Integer> planned=cleanupCandidates();
 if(!planned.contains(from)){fail("Duplicate selection changed. No shortcut removed.");return;}
 message.setText("Removing extra "+name+" • keeping one copy");
 nav(pg,()->withWorkspace("duplicate removal source",icons->{
  Icon src=icons[slot];
  if(src==null||src.block||src.folder||!LayoutPlan.eq(src.name,name)){fail("Duplicate source changed.");return;}
  if(!launcherActive()){fail("Launcher not active.");return;}
  final float ax=src.x,ay=src.y;
  int attempt=removalFailures.getOrDefault(LayoutPlan.key(name),0);
  // First use the measured path that verified real shortcut removals.
  // Only vary the pickup after Android cancels or the target is absent.
  float lift=ay<hh*.65f?Math.min(hh*.70f,ay+dp(85)):ay-dp(85);
  final float lx=attempt>=2?w*.5f:ax,ly=attempt>=2?hh*.49f:lift;
  long hold=Math.max(ViewConfiguration.getLongPressTimeout()+120,attempt==1?710:880);
  long liftMs=attempt>=2?500:400,settleMs=180;
  dragging=true;overlayTouch(false);
  trace("REMOVE PICKUP","Measured removal pickup for "+name+"; hold="+hold+"ms; lift="+liftMs+"ms; attempt="+(attempt+1));
  GestureDescription.StrokeDescription first=pickupStroke(ax,ay,lx,ly,hold,liftMs,settleMs);
  dispatch(first,()->awaitRemoveTarget(first,lx,ly,src,from,0));
 }));
 }
 Rect findRemoveTarget(AccessibilityNodeInfo node,int depth){
 if(node==null||depth>22||!node.isVisibleToUser())return null;
 Rect r=bounds(node);String label=str(node.getText()),desc=str(node.getContentDescription());
 if((LayoutPlan.safeRemoveTarget(label,r.left,r.top,r.right,r.bottom,w,hh)||LayoutPlan.safeRemoveTarget(desc,r.left,r.top,r.right,r.bottom,w,hh)))return r;
 for(int i=0;i<node.getChildCount();i++){AccessibilityNodeInfo child=node.getChild(i);if(child==null)continue;Rect hit=findRemoveTarget(child,depth+1);child.recycle();if(hit!=null)return hit;}
 return null;
 }
 Rect removeTarget(){
 AccessibilityNodeInfo rt=root();if(rt==null)return null;
 try{return findRemoveTarget(rt,0);}finally{rt.recycle();}
 }
 void cancelRemoval(GestureDescription.StrokeDescription prev,float ax,float ay,String reason){
 // Cancel via Back, away from either drop target, and end the held contact.
 performGlobalAction(GLOBAL_ACTION_BACK);
 GestureDescription.StrokeDescription end=seg(prev,ax,ay,ax,ay,120,false);
 dispatch(end,()->{dragging=false;overlayTouch(true);recoverCancelledRemoval(reason);});
 }
 void awaitRemoveTarget(GestureDescription.StrokeDescription prev,float ax,float ay,Icon src,int from,int attempt){
 Rect target=removeTarget();
 if(target==null){
  if(attempt>=3){cancelRemoval(prev,ax,ay,"Cannot confirm the left Remove target. No deletion authorized.");return;}
  GestureDescription.StrokeDescription hold=seg(prev,ax,ay,ax,ay,250,true);dispatch(hold,()->awaitRemoveTarget(hold,ax,ay,src,from,attempt+1));return;
 }
 final float tx=target.exactCenterX(),ty=target.exactCenterY();trace("REMOVE TARGET","Confirmed left Remove control at "+Math.round(tx)+","+Math.round(ty)+" bounds="+target);
 GestureDescription.StrokeDescription hover=seg(prev,ax,ay,tx,ty,650,true);
 dispatch(hover,()->{
  Rect live=removeTarget();
  if(live==null||!live.contains((int)tx,(int)ty)){// Move back toward the center before cancelling.
   GestureDescription.StrokeDescription retreat=seg(hover,tx,ty,ax,ay,350,true);dispatch(retreat,()->cancelRemoval(retreat,ax,ay,"Remove target changed; stopped."));return;
  }
  GestureDescription.StrokeDescription settle=seg(hover,tx,ty,tx,ty,300,true);
  dispatch(settle,()->{
   Rect confirmed=removeTarget();
   if(confirmed==null||!confirmed.contains((int)tx,(int)ty)){GestureDescription.StrokeDescription retreat=seg(settle,tx,ty,ax,ay,350,true);dispatch(retreat,()->cancelRemoval(retreat,ax,ay,"Remove target changed before release."));return;}
   GestureDescription.StrokeDescription drop=seg(settle,tx,ty,tx,ty,120,false);
   dispatch(drop,()->{dragging=false;overlayTouch(true);later(850,()->verifyRemoval(from,src.name));});
  });
 });
 }
 void verifyRemoval(int from,String name){trace("VERIFY REMOVAL",name+" at "+cellDescription(from)+"; read current workspace and compare expected removal.");
 String[] expected=LayoutPlan.afterRemoval(grid,from);int pg=from/cells;
 String[] expectedPage=Arrays.copyOfRange(expected,pg*cells,(pg+1)*cells);
 withWorkspace("verify duplicate removal",icons->{if(!LayoutPlan.emptyPage(expected,pg*cells,(pg+1)*cells)&&same(expectedPage,names(icons))){
  grid=expected;scanned.set(pg,expectedPage);confirmedRemoval();exportLayout();log("Verified shortcut removed: "+name+"; copy retained.");fullRebuild();return;
 }
 // An emptied page can collapse; verify the complete resulting workspace before continuing.
 pendingRemovalGrid=expected;pendingRemovalPage=pg;resetScan(true);});
 }
 String cellDescription(int at){return at<0?"external source":("P"+(at/cells+1)+" R"+((at%cells)/cols+1)+" C"+((at%cells)%cols+1));}
 void execute(LayoutPlan.Move m){trace("MOVE DECISION",m.name+" from "+cellDescription(m.from)+" to "+cellDescription(m.to)+"; staging="+m.staging);if(activeMove!=m)gestureRetries=0;activeMove=m;if(m.to/cells>scanned.size()){fail("Cannot skip empty pages.");return;}message.setText("Moving "+m.name+" → P"+(m.to/cells+1)+" • "+moved+" done");log("In progress: "+m.name+" → P"+(m.to/cells+1)+" slot "+(m.to%cells+1)+"; "+moved+" verified moves.");
 if(m.from>=0){nav(m.from/cells,()->withWorkspace("verify source "+m.name,icons->{Icon src=icons[m.from%cells];if(src==null||src.block||!LayoutPlan.eq(src.name,m.name)){fail("Source icon changed.");return;}beginDrag(src,page,m,false);}));return;}
 Source src=selectedSource(m.name);activeExternalSource=src;
 if(src!=null){nav(src.page,()->{if(src.parent==null){AccessibilityNodeInfo rt=root(),dock=id(rt,"hotseat");List<Icon> icons=listIcons(dock,false);if(dock!=null)dock.recycle();if(rt!=null)rt.recycle();Icon match=unique(icons,m.name);if(match==null){fail("Dock shortcut changed.");return;}beginDrag(match,page,m,false);}else openFolder(src.parent,0,()->findExternal("folder_content",m,page,0,new HashSet<>()),()->fail("Source folder did not open: "+src.parent.name));});return;}
 if(!installed.contains(LayoutPlan.key(m.name))||duplicateInstalled.contains(LayoutPlan.key(m.name))){skipExternalCopy(m.name,"no unique source");scheduleRescan("Skipped "+m.name);return;}
 nav(Math.min(m.to/cells,scanned.size()-1),()->gesture(w*.5f,hh*.73f,w*.5f,hh*.22f,360,()->later(450,()->findExternal("apps_list_view",m,page,0,new HashSet<>()))));
 }
 Icon unique(List<Icon> icons,String name){List<Icon> hits=new ArrayList<>();for(Icon i:icons)if(LayoutPlan.eq(i.name,name))hits.add(i);if(hits.isEmpty())return null;if(hits.size()>1&&commandFor(name)==null)throw new IllegalArgumentException("Ambiguous visible label "+name);hits.sort(Comparator.comparingDouble((Icon i)->i.y).thenComparingDouble(i->i.x));if(hits.size()>1)trace("COPY SOURCE","Found "+hits.size()+" visible copies of "+name+"; picking one by position, then verifying the remaining source.");return hits.get(0);}
 void findExternal(String container,LayoutPlan.Move m,int pg,int tries,Set<String> seen){
  findExternal(container,m,pg,tries,seen,false);
 }
 void findExternal(String container,LayoutPlan.Move m,int pg,int tries,Set<String> seen,boolean repositioned){
  AccessibilityNodeInfo rt=root(),list=id(rt,container);if(rt!=null)rt.recycle();if(list==null)throw new IllegalStateException("Source list not available.");
  List<Icon> icons=listIcons(list,false);Icon icon=unique(icons,m.name);
  boolean drawer="apps_list_view".equals(container);
  if(icon!=null){
   list.recycle();
   // Successful bottom drawer pickups used the lower row. If this label
   // already failed at mid-screen, scroll back gently, then re-read its
   // actual bounds. Never use the old coordinates after scrolling.
   if(drawer&&gestureRetries>0&&!repositioned&&icon.y>hh*.50f&&icon.y<hh*.80f){
    float amount=Math.min(hh*.23f,hh*.88f-icon.y);
    trace("DRAWER REPOSITION","Retry "+m.name+" at y="+Math.round(icon.y)+"; scroll toward upper inventory to bring its icon lower.");
    gesture(w*.5f,hh*.40f,w*.5f,hh*.40f+amount,550,()->later(550,()->findExternal(container,m,pg,0,new HashSet<>(),true)));
    return;
   }
   beginDrag(icon,pg,m,drawer);return;
  }
  StringBuilder key=new StringBuilder();for(Icon i:icons)key.append(i.name).append('|');
  boolean more=seen.add(key.toString())&&tries<80&&list.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD);list.recycle();
  if(!more){skipExternalCopy(m.name,"not found in "+(drawer?"app drawer":"scanned folder"));scheduleRescan("Skipped "+m.name+": shortcut unavailable");return;}
  later(350,()->findExternal(container,m,pg,tries+1,seen,repositioned));
 }
 GestureDescription.StrokeDescription seg(GestureDescription.StrokeDescription prev,float ax,float ay,float bx,float by,long ms,boolean keep){Path p=new Path();p.moveTo(ax,ay);if(ax!=bx||ay!=by)p.lineTo(bx,by);else{p.lineTo(ax+1,ay);p.lineTo(ax,ay);}return prev==null?new GestureDescription.StrokeDescription(p,0,ms,keep):prev.continueStroke(p,0,ms,keep);}
 void beginDrag(Icon src,int pg,LayoutPlan.Move m,boolean fromDrawer){
 if(!launcherActive()){fail("Launcher not active before pickup.");return;}
 final boolean fromFolder=folderOpen();
 final boolean bottomDrawer=fromDrawer&&src.y>=hh*.82f;
 final float liftX=fromDrawer&&(gestureRetries==0||bottomDrawer)?w*.5f:src.x;
 float liftY=Math.max(hh*.19f,src.y-dp(75));
 if(fromFolder){
 AccessibilityNodeInfo rt=root(),content=id(rt,"folder_content"),title=id(rt,"folder_name");
 Rect area=content==null?new Rect(0,(int)(src.y-dp(100)),w,(int)(src.y+dp(100))):bounds(content);
 if(title!=null){area.union(bounds(title));title.recycle();}if(content!=null)content.recycle();if(rt!=null)rt.recycle();
 float down=area.bottom+dp(65),up=area.top-dp(65);
 liftY=down<hh*.75f?down:Math.max(hh*.13f,up);
 }else if(m.from<0)liftY=fromDrawer&&gestureRetries>=2&&!bottomDrawer?hh*.38f:hh*.49f;
 if(Math.hypot(liftX-src.x,liftY-src.y)<dp(30))liftY=Math.min(hh*.7f,src.y+dp(95));
 final float yy=liftY;
 dragging=true;dragGrid=null;overlayTouch(false);
 log("Pickup "+m.name+" at "+Math.round(src.x)+","+Math.round(src.y)+"; source="+(fromDrawer?"drawer":fromFolder?"folder":"workspace/dock")+"; exit="+Math.round(liftX)+","+Math.round(yy));
 long holdMs=Math.max(ViewConfiguration.getLongPressTimeout()+100,gestureRetries==0||bottomDrawer?(fromDrawer?680:710):gestureRetries==1?(fromDrawer?850:650):950);
 float travel=(float)Math.hypot(liftX-src.x,yy-src.y);
 long liftMs=Math.max(250,Math.min(650,Math.round(travel/1.5f))),waitMs=fromFolder?650:fromDrawer?250:150;
 log("Continuous pickup path: "+holdMs+"ms hold, "+liftMs+"ms lift, "+waitMs+"ms settle; retry "+gestureRetries);
 GestureDescription.StrokeDescription move=pickupStroke(src.x,src.y,liftX,yy,holdMs,liftMs,waitMs);
 dispatch(move,()->{
 if((fromFolder||fromDrawer)&&sourcePanelOpen(fromDrawer)){
 log("Source panel still open; waiting for exit before staging "+m.name);
 awaitSourceExit(move,src,liftX,yy,pg,m,fromDrawer,0);return;
 }
 log("Picked up "+m.name+"; route to P"+(m.to/cells+1));drag(move,liftX,yy,pg,m);
 });
 }
 GestureDescription.StrokeDescription pickupStroke(float sx,float sy,float tx,float ty,long holdMs,long liftMs,long waitMs){
  float speed=Math.max(.5f,(float)Math.hypot(tx-sx,ty-sy)/liftMs);
  Path pickup=new Path();pickup.moveTo(sx,sy);dwellPath(pickup,sx,sy,speed*holdMs);pickup.lineTo(tx,ty);dwellPath(pickup,tx,ty,speed*waitMs);
  return new GestureDescription.StrokeDescription(pickup,0,holdMs+liftMs+waitMs,true);
 }
 // Keep contact inside touch slop while providing a nonzero trajectory.
 void dwellPath(Path p,float x,float y,float distance){
 while(distance>=4f){p.lineTo(x+2f,y);p.lineTo(x,y);distance-=4f;}
 if(distance>.01f){p.lineTo(x+distance/2f,y);p.lineTo(x,y);}
 }
 boolean sourcePanelOpen(boolean drawer){
 if(!drawer)return folderOpen();
 AccessibilityNodeInfo rt=root(),panel=id(rt,"apps_list_view");
 boolean open=panel!=null;if(panel!=null)panel.recycle();if(rt!=null)rt.recycle();return open;
 }
 void awaitSourceExit(GestureDescription.StrokeDescription prev,Icon src,float ax,float ay,int pg,LayoutPlan.Move m,boolean drawer,int attempt){
 if(!sourcePanelOpen(drawer)){log("Confirmed source panel closed");drag(prev,ax,ay,pg,m);return;}
 if(attempt>=2){
 GestureDescription.StrokeDescription cancel=seg(prev,ax,ay,src.x,src.y,450,false);
 dispatch(cancel,()->{dragging=false;overlayTouch(true);retryGesture("Source panel did not release "+m.name);});return;
 }
 GestureDescription.StrokeDescription wait=seg(prev,ax,ay,ax,ay,drawer?350:750,true);
 dispatch(wait,()->awaitSourceExit(wait,src,ax,ay,pg,m,drawer,attempt+1));
 }
 // In spring-loaded drag mode the launcher can scale and shift the workspace.
 // Derive its live grid from existing, uniquely named shortcut bounds, not the normal-mode coordinates.
 void dragAnchors(AccessibilityNodeInfo a,List<Icon> out,int depth){
 if(a==null||depth>12||!a.isVisibleToUser())return;
 Rect r=bounds(a);if(r.right<=0||r.left>=w)return;
 String d=str(a.getContentDescription()),n=str(a.getText()),cls=str(a.getClassName()),rid=str(a.getViewIdResourceName());
 if(d.startsWith("Folder: ")){out.add(new Icon(d.substring(0).replaceFirst(", \\d+ (or more )?items?$",""),r.exactCenterX(),r.exactCenterY(),false,true));return;}
 if(rid.contains("widget")||rid.contains("smartspace")||rid.endsWith("/search_container_workspace")||cls.contains("AppWidgetHostView"))return;
 if(!n.isEmpty()&&a.isClickable()&&a.isLongClickable()&&cls.contains("TextView")){out.add(new Icon(n,r.exactCenterX(),r.exactCenterY(),false,false));return;}
 for(int j=0;j<a.getChildCount();j++){AccessibilityNodeInfo c=a.getChild(j);if(c!=null){dragAnchors(c,out,depth+1);c.recycle();}}
 }
 float[] axisFit(List<float[]> pairs,int nominalAxis,int observedAxis,float normalStep){
 double sx=0,sy=0,sxx=0,sxy=0;
 for(float[] p:pairs){double x=p[nominalAxis],y=p[observedAxis];sx+=x;sy+=y;sxx+=x*x;sxy+=x*y;}
 int n=pairs.size();double den=n*sxx-sx*sx;if(n<3||den<1)return null;
 float step=(float)((n*sxy-sx*sy)/den),start=(float)((sy-step*sx)/n);
 if(step<normalStep*.5f||step>normalStep*1.25f)return null;
 float error=0;for(float[] p:pairs)error+=Math.abs(p[observedAxis]-start-step*p[nominalAxis]);
 if(error/n>step*.20f)return null;
 return new float[]{start,step};
 }
 void calibrateDragGrid(int pg,String movedName){
 if(pg>=scanned.size())return;
 AccessibilityNodeInfo rt=root(),ws=id(rt,"workspace");
 List<Icon> live=new ArrayList<>();if(ws!=null){dragAnchors(ws,live,0);ws.recycle();}if(rt!=null)rt.recycle();
 List<float[]> pairs=new ArrayList<>();String[] expected=scanned.get(pg);
 for(int j=0;j<cells;j++){String name=expected[j];if(name==null||LayoutPlan.blocked(name)||LayoutPlan.eq(name,movedName))continue;int expectedCount=0;for(String v:expected)if(LayoutPlan.eq(v,name))expectedCount++;if(expectedCount!=1)continue;
 Icon found=null;int count=0;for(Icon ic:live)if(LayoutPlan.eq(ic.name,name)){found=ic;count++;}
 if(count==1)pairs.add(new float[]{j%cols,j/cols,found.x,found.y});
 }
 float[] fx=axisFit(pairs,0,2,(r-l)/(cols-1)),fy=axisFit(pairs,1,3,(b-t)/(rows-1));
 if(fx!=null&&fy!=null){dragGrid=new float[]{fx[0],fx[1],fy[0],fy[1]};log("Live drag grid P"+(pg+1)+" from "+pairs.size()+" shortcut anchors: "+Arrays.toString(dragGrid));}
 else {
 // Pixel Launcher hides accessibility children during spring-loaded drag mode.
 // Observed on Pixel 8: from normal x=158/413/668/922 to x=215/431/648/865,
 // and from y=546/813 to y≈640/867. The measured scale is 0.85.
 if(dragGrid==null){float scale=.85f,pivotX=w*.5f,pivotY=hh*.49f;dragGrid=new float[]{pivotX+(l-pivotX)*scale,(r-l)*scale/(cols-1),pivotY+(t-pivotY)*scale,(b-t)*scale/(rows-1)};}
 log("Live drag anchors unavailable on P"+(pg+1)+"; using measured Pixel spring-loaded grid "+Arrays.toString(dragGrid));
 }
 }
 void drag(GestureDescription.StrokeDescription prev,float ax,float ay,int pg,LayoutPlan.Move m){int dest=m.to/cells;calibrateDragGrid(pg,m.name);int slot=m.to%cells;
 float[] adjust=dropAdjustments.getOrDefault(dropKey(m),new float[2]);
 float dx=dragGrid==null?(r-l)/(cols-1):dragGrid[1],dy=dragGrid==null?(b-t)/(rows-1):dragGrid[3];
 float baseX=dragGrid==null?x(slot):dragGrid[0]+dx*(slot%cols),baseY=dragGrid==null?y(slot):dragGrid[2]+dy*(slot/cols);
 // Never release an ordinary shortcut in the top Remove/Uninstall strip.
 final float tx=Math.max(w*.12f,Math.min(w*.88f,baseX+dx*adjust[0])),ty=Math.max(hh*.25f,Math.min(hh*.81f,baseY+dy*adjust[1]));
 if(pg==dest){log("Hover drop slot "+slot+" at "+Math.round(tx)+","+Math.round(ty));
 GestureDescription.StrokeDescription hover=seg(prev,ax,ay,tx,ty,380,true);dispatch(hover,()->{
 GestureDescription.StrokeDescription settle=seg(hover,tx,ty,tx,ty,250,true);dispatch(settle,()->{
 GestureDescription.StrokeDescription drop=seg(settle,tx,ty,tx,ty,120,false);dispatch(drop,()->{dragging=false;overlayTouch(true);log("Released "+m.name+" at target; verifying");later(1000,()->withWorkspace("verify drop "+m.name,icons->{
 String[] actual=names(icons);trace("VERIFY DROP",m.name+" expected "+cellDescription(m.to)+"; observed "+LayoutPlan.countApps(actual)+" apps/folders; actual page="+Arrays.toString(actual));if(m.from>=0){verifyWorkspaceDrop(m,actual);return;}
  int added=LayoutPlan.locateExternalDrop(grid,cells,m,actual);
  if(added<0){retryGesture("Drop not verified; cannot identify the newly added copy of "+m.name);return;}
  moved++;externalFailures.remove(LayoutPlan.key(m.name));recoveryAttempts=0;
  if(cacheExternalDrop(m,actual,added))return;
  log("Verified "+moved+" moves. Changed source needs a page-map refresh.");invalidateExtractionSource(m);resetScan(true);}));});});});return;}
 int dir=dest>pg?1:-1;float edge=dir>0?w*.90f:w*.10f,cy=hh*.36f;log("Holding "+m.name+" at page edge P"+(pg+1)+" → P"+(pg+dir+1));GestureDescription.StrokeDescription slide=seg(prev,ax,ay,edge,cy,420,true);dispatch(slide,()->{int misses=dropFailures.getOrDefault(dropKey(m),0);long edgeHold=misses==0?1250:misses%2==1?850:1050;GestureDescription.StrokeDescription pause=seg(slide,edge,cy,edge,cy,edgeHold,true);dispatch(pause,()->{float mid=w*.5f;GestureDescription.StrokeDescription enter=seg(pause,edge,cy,mid,cy,300,true);dispatch(enter,()->drag(enter,mid,cy,pg+dir,m));});});}
}
