package com.sett.homeorganizerlab;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.util.*;

public final class MainActivity extends Activity {
 static final int BG=0xff111827,PANEL=0xff1f3045,INK=0xffecf3ff,MUTED=0xffa5bad2,ACCENT=0xff80c8ff;
 SharedPreferences p;LinearLayout root,body,top;int selectedTab;
 final List<List<String>> batches=new ArrayList<>();
 Spinner testKind;EditText sourceLabel,cols,rows,sr,sc,tr,tc,delta,hold,lift,edge,settle;
 TextView lastResult,access;
 int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
 TextView text(String s,int size,int color){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setPadding(0,dp(4),0,dp(4));return t;}
 Button button(String name,View.OnClickListener listener){Button b=new Button(this);b.setText(name);b.setAllCaps(false);b.setTextColor(INK);b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(PANEL));b.setOnClickListener(listener);return b;}
 void action(String name,View.OnClickListener click){body.addView(button(name,click),new LinearLayout.LayoutParams(-1,-2));}
 void heading(String name){TextView t=text(name,21,ACCENT);t.setTypeface(null,Typeface.BOLD);body.addView(t);}
 void paragraph(String s){body.addView(text(s,14,MUTED));}
 LinearLayout row(){LinearLayout r=new LinearLayout(this);r.setOrientation(0);body.addView(r,new LinearLayout.LayoutParams(-1,-2));return r;}
 EditText field(LinearLayout parent,String name,String key,String fallback,boolean numeric){
  LinearLayout block=new LinearLayout(this);block.setOrientation(1);block.setPadding(dp(4),0,dp(4),0);parent.addView(block,new LinearLayout.LayoutParams(0,-2,1));
  block.addView(text(name,12,MUTED));EditText t=new EditText(this);t.setTextColor(INK);t.setSingleLine(true);if(numeric)t.setInputType(android.text.InputType.TYPE_CLASS_NUMBER|android.text.InputType.TYPE_NUMBER_FLAG_SIGNED);t.setText(p.getString(key,fallback));block.addView(t,new LinearLayout.LayoutParams(-1,-2));return t;
 }
 int num(EditText e){return Integer.parseInt(e.getText().toString().trim());}
 @Override public void onCreate(Bundle state){
  super.onCreate(state);p=getSharedPreferences("lab",0);loadBatches();root=new LinearLayout(this);root.setOrientation(1);root.setBackgroundColor(BG);root.setPadding(dp(14),dp(10),dp(14),dp(10));setContentView(root);
  root.addView(text("Home Screen Organizer V2",26,INK));TextView badge=text("1.0.10 • Recorded diagonal removal",13,ACCENT);root.addView(badge);
  top=new LinearLayout(this);root.addView(top);String[] tabs={"Gesture lab","Batches","Inventory"};
  for(int i=0;i<tabs.length;i++){final int tab=i;top.addView(button(tabs[i],v->switchTab(tab)),new LinearLayout.LayoutParams(0,-2,1));}
  ScrollView scroll=new ScrollView(this);body=new LinearLayout(this);body.setOrientation(1);scroll.addView(body);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));switchTab(0);
 }
 void switchTab(int index){if(selectedTab==0&&testKind!=null)saveGestureFields();selectedTab=index;body.removeAllViews();if(index==0)gestureTab();else if(index==1)batchesTab();else inventoryTab();}
 void gestureTab(){
  heading("Step 1 • Gesture lab");access=text(GestureLabService.instance==null?"Accessibility: off":"Accessibility: enabled",15,INK);body.addView(access);
  action("Enable lab accessibility",v->startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
  action("Allow Stop notification",v->{if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},1);else Toast.makeText(this,"Notification permission ready",Toast.LENGTH_SHORT).show();});
  paragraph("Choose ONE test. Verify cell occupancy uses the target row and column without moving anything. The lab opens Pixel Launcher; prepare the source, then tap Run once in the small control. It disappears during the gesture. The lab stops after the attempt, even if it fails. Automatic building is separate under Batches.");
  testKind=new Spinner(this);ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,TestSpec.NAMES);testKind.setAdapter(adapter);testKind.setSelection(p.getInt("kind",0));body.addView(testKind,new LinearLayout.LayoutParams(-1,-2));
  LinearLayout z=row();sourceLabel=field(z,"Exact source label (blank = source cell)","sourceLabel","",false);
  LinearLayout g=row();cols=field(g,"Columns","cols","4",true);rows=field(g,"Rows","rows","6",true);
  LinearLayout source=row();sr=field(source,"Source row (A=1)","sr","1",true);sc=field(source,"Source column","sc","1",true);
  LinearLayout target=row();tr=field(target,"Target row (A=1)","tr","1",true);tc=field(target,"Target column","tc","2",true);
  LinearLayout page=row();delta=field(page,"Page offset (0 same, +1 right, -1 left)","delta","0",true);
  paragraph("For cross-page movement, scan first so the destination can be checked. To extract, open the folder or drawer and make the source visible before pressing Run once. Remove test moves one chosen shortcut to Remove only, never Uninstall.");
  heading("Timing (milliseconds)");
  LinearLayout times=row();hold=field(times,"Hold","hold","880",true);lift=field(times,"Lift","lift","400",true);
  LinearLayout times2=row();edge=field(times2,"Edge hold","edge","950",true);settle=field(times2,"Settle","settle","250",true);
  action("Arm selected test",v->arm());action("Stop / disarm test",v->{if(GestureLabService.instance!=null)GestureLabService.instance.stop("Stopped by you");refreshResult();});
  heading("Step 2 • Confirm outcome");
  lastResult=text("",15,INK);body.addView(lastResult);refreshResult();
  LinearLayout result=row();result.addView(button("Mark PASS",v->mark(true)),new LinearLayout.LayoutParams(0,-2,1));result.addView(button("Mark FAIL",v->mark(false)),new LinearLayout.LayoutParams(0,-2,1));
  paragraph("Review Downloads / Home Screen Organizer V2 for the test trace. Only the user can confirm a gesture is actually correct. No successful mark is assumed from Android's delivery callback.");
 }
 void saveGestureFields(){if(testKind==null||sourceLabel==null)return;p.edit().putInt("kind",testKind.getSelectedItemPosition()).putString("sourceLabel",sourceLabel.getText().toString()).putString("cols",cols.getText().toString()).putString("rows",rows.getText().toString()).putString("sr",sr.getText().toString()).putString("sc",sc.getText().toString()).putString("tr",tr.getText().toString()).putString("tc",tc.getText().toString()).putString("delta",delta.getText().toString()).putString("hold",hold.getText().toString()).putString("lift",lift.getText().toString()).putString("edge",edge.getText().toString()).putString("settle",settle.getText().toString()).apply();}
 void arm(){
  try{saveGestureFields();if(GestureLabService.instance==null)throw new IllegalStateException("Enable the lab accessibility service first.");
   if(Build.VERSION.SDK_INT<29&&checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{android.Manifest.permission.WRITE_EXTERNAL_STORAGE},2);return;}
   TestSpec spec=new TestSpec(testKind.getSelectedItemPosition(),num(cols),num(rows),num(sr),num(sc),num(tr),num(tc),num(delta),num(hold),num(lift),num(edge),num(settle),sourceLabel.getText().toString());
   GestureLabService.instance.arm(spec);
  }catch(Exception e){dialog(e.getMessage());}
 }
 void refreshResult(){if(access!=null)access.setText(GestureLabService.instance==null?"Accessibility: off":"Accessibility: enabled");if(lastResult!=null)lastResult.setText(p.getString("lastResult","No gesture tested yet.")+"\n"+p.getString("lastLog",""));}
 void mark(boolean passed){int k=p.getInt("lastKind",-1);if(k<0){dialog("Run a test first.");return;}String status=passed?"PASS":"FAIL";p.edit().putString("test."+k,status).apply();try{LocalRecords.save(this,"Gesture Assessment "+LocalRecords.timestamp()+".txt",TestSpec.NAMES[k]+" | "+status+"\n"+p.getString("lastResult","")+"\nTrace: "+p.getString("lastLog",""));}catch(Exception e){dialog(e.getMessage());return;}Toast.makeText(this,status+" saved",Toast.LENGTH_SHORT).show();refreshResult();}
 @Override protected void onResume(){super.onResume();if(selectedTab==0)refreshResult();else if(selectedTab==2){body.removeAllViews();inventoryTab();}}
 @Override protected void onPause(){if(selectedTab==0&&testKind!=null)saveGestureFields();super.onPause();}
 void dialog(String s){new AlertDialog.Builder(this).setTitle("Home Screen Organizer V2").setMessage(s==null?"Check the input.":s).setPositiveButton("OK",null).show();}
 List<String> installed(){
  Intent i=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);TreeSet<String> values=new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
  for(ResolveInfo r:getPackageManager().queryIntentActivities(i,0))if(r.activityInfo!=null)values.add(r.loadLabel(getPackageManager()).toString()+" ["+r.activityInfo.packageName+"]");
  return new ArrayList<>(values);
 }
 void loadBatches(){try{JSONArray array=new JSONArray(p.getString("batches","[]"));for(int j=0;j<array.length();j++){JSONArray a=array.getJSONArray(j);List<String> group=new ArrayList<>();for(int k=0;k<a.length();k++)group.add(a.getString(k));if(!group.isEmpty())batches.add(group);}}catch(Exception ignored){}}
 void saveBatches(){JSONArray a=new JSONArray();for(List<String> group:batches)a.put(new JSONArray(group));p.edit().putString("batches",a.toString()).apply();}
 void batchesTab(){
  heading("App batches");paragraph("Select apps by package and label. Each batch fills consecutive pages in any order; the next batch starts on a new page. For a mostly blank page select exactly one app. Pixel Launcher removes truly empty pages. Other apps and folders should remain after the selected groups.");
  for(int i=0;i<batches.size();i++){final int at=i;TextView title=text("Batch "+(i+1)+" • "+batches.get(i).size()+" apps",17,INK);body.addView(title);paragraph(String.join("\n",batches.get(i)));LinearLayout controls=row();controls.addView(button("Edit",v->choose(at)),new LinearLayout.LayoutParams(0,-2,1));controls.addView(button("Up",v->{if(at>0){Collections.swap(batches,at,at-1);batchChanged();}}),new LinearLayout.LayoutParams(0,-2,1));controls.addView(button("Down",v->{if(at<batches.size()-1){Collections.swap(batches,at,at+1);batchChanged();}}),new LinearLayout.LayoutParams(0,-2,1));controls.addView(button("Remove",v->{batches.remove(at);batchChanged();}),new LinearLayout.LayoutParams(0,-2,1));}
  action("Add app batch",v->choose(-1));
  action("Preview page batches",v->{try{dialog(preview());}catch(Exception e){dialog(e.getMessage());}});
  action("Save versioned plan TXT",v->{try{int version=p.getInt("planVersion",0)+1;String result=preview();LocalRecords.save(this,"Current Plan V"+version+".txt",result);p.edit().putInt("planVersion",version).apply();dialog("Saved to Downloads / Home Screen Organizer V2 / Current Plan V"+version+".txt");}catch(Exception e){dialog(e.getMessage());}});
  heading("Automatic build");paragraph("Build the saved batches using the tested gestures. Apps fill available cells in any order. Other shortcuts and folders follow; widgets stay reserved. Each destination is positively checked before pickup; unconfirmed cells are protected and avoided. Each verified move updates Current Layout.csv. Stop from the notification or this screen.");
  paragraph(p.getString("buildResult","No automatic build yet.")+"\n"+p.getString("buildLog",""));
  action("Start Build",v->confirmBuild());action("Stop Build",v->{if(GestureLabService.instance!=null)GestureLabService.instance.stop("Stopped by you");body.removeAllViews();batchesTab();});
  StringBuilder status=new StringBuilder();for(int i=2;i<TestSpec.NAMES.length;i++)status.append(TestSpec.NAMES[i]).append(": ").append(p.getString("test."+i,"not confirmed")).append('\n');paragraph(status.toString());
 }
 void confirmBuild(){
  if(batches.isEmpty()){dialog("Add a batch first.");return;}
  if(GestureLabService.instance==null){dialog("Enable V2 accessibility first.");return;}
  if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},1);dialog("Allow the Stop notification, then press Start Build again.");return;}
  new AlertDialog.Builder(this).setTitle("Build this layout?").setMessage("Move selected apps into the front batches, move other shortcuts and folders behind them, and remove extra selected home-screen shortcuts only after a kept copy is verified. Nothing is uninstalled. Widgets remain in reserved cells. Stop at any time.").setPositiveButton("Start Build",(d,w)->{
   try{
    int c=Integer.parseInt(p.getString("cols","4")),r=Integer.parseInt(p.getString("rows","6"));
    TestSpec timing=new TestSpec(TestSpec.SCAN,c,r,1,1,1,1,0,Integer.parseInt(p.getString("hold","880")),Integer.parseInt(p.getString("lift","400")),Integer.parseInt(p.getString("edge","950")),Integer.parseInt(p.getString("settle","250")),"");
    new AutomaticBuilder(GestureLabService.instance,batches,timing).start();
   }catch(Exception ex){dialog(ex.getMessage());}
  }).setNegativeButton("Cancel",null).show();
 }
 void choose(int index){
  Set<String> used=new HashSet<>();for(int j=0;j<batches.size();j++)if(j!=index)used.addAll(batches.get(j));
  List<String> candidates=installed();if(index>=0)for(String old:batches.get(index))if(!candidates.contains(old))candidates.add(old);candidates.removeIf(used::contains);Collections.sort(candidates,String.CASE_INSENSITIVE_ORDER);
  boolean[] checked=new boolean[candidates.size()];if(index>=0)for(int j=0;j<candidates.size();j++)checked[j]=batches.get(index).contains(candidates.get(j));
  new AlertDialog.Builder(this).setTitle(index<0?"Select the next batch":"Edit batch "+(index+1)).setMultiChoiceItems(candidates.toArray(new String[0]),checked,(d,which,on)->checked[which]=on).setPositiveButton("Save batch",(d,w)->{
   List<String> group=new ArrayList<>();for(int j=0;j<checked.length;j++)if(checked[j])group.add(candidates.get(j));if(group.isEmpty()){dialog("Select at least one app. Pixel Launcher cannot keep a completely blank page.");return;}if(index<0)batches.add(group);else batches.set(index,group);batchChanged();
  }).setNegativeButton("Cancel",null).show();
 }
 void batchChanged(){saveBatches();body.removeAllViews();batchesTab();}
 String preview()throws Exception {
  if(batches.isEmpty())throw new IllegalStateException("Add a batch first.");int c=Integer.parseInt(p.getString("cols","4")),r=Integer.parseInt(p.getString("rows","6"));
  JSONArray a=new JSONArray(p.getString("reserved","[]"));boolean match=p.getInt("scanCols",-1)==c&&p.getInt("scanRows",-1)==r;int[] reserved=new int[match?a.length():0];for(int j=0;j<reserved.length;j++)reserved[j]=a.getInt(j);
  List<BatchPlanner.Page> layout=BatchPlanner.plan(batches,c*r,reserved);StringBuilder b=new StringBuilder("BATCH LAYOUT PLAN | "+c+" x "+r+"\n"+(match?"Known widget footprints reserved.":"No current widget scan; capacity is an estimate.")+"\n");
  for(int j=0;j<layout.size();j++){BatchPlanner.Page page=layout.get(j);b.append("\nPage ").append(j+1).append(" • batch ").append(page.batch+1).append(" • ").append(page.apps.size()).append("/").append(page.capacity).append(" available cells\n");for(String item:page.apps)b.append("  ").append(item).append('\n');}
  b.append("\nUnassigned apps/folders follow all selected batches. No individual fixed rows or columns.\n");return b.toString();
 }
 void inventoryTab(){
  heading("Visible page map");paragraph("Run Inspect visible screen or Scan all home pages in Gesture lab. A scan records pages, A1–F4 occupied and empty cells, folder members and recognized widget footprints to the editable Downloads / Home Screen Organizer V2 / Current Layout.csv. Verified test moves update changed pages.");
  action("Go to gesture lab",v->switchTab(0));String value=p.getString("inventory","No scan saved yet.");body.addView(text(value,14,INK));
  action("Copy inventory",v->{((android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("Lab inventory",value));Toast.makeText(this,"Copied",Toast.LENGTH_SHORT).show();});
 }
}
