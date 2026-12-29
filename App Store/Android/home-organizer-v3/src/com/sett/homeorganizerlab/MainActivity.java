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
 int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
 TextView text(String s,int size,int color){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setPadding(0,dp(4),0,dp(4));return t;}
 Button button(String name,View.OnClickListener listener){Button b=new Button(this);b.setText(name);b.setAllCaps(false);b.setTextColor(INK);b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(PANEL));b.setOnClickListener(listener);return b;}
 void action(String name,View.OnClickListener click){body.addView(button(name,click),new LinearLayout.LayoutParams(-1,-2));}
 void heading(String name){TextView t=text(name,21,ACCENT);t.setTypeface(null,Typeface.BOLD);body.addView(t);}
 void paragraph(String s){body.addView(text(s,14,MUTED));}
 LinearLayout row(){LinearLayout r=new LinearLayout(this);r.setOrientation(0);body.addView(r,new LinearLayout.LayoutParams(-1,-2));return r;}
 @Override public void onCreate(Bundle state){
  super.onCreate(state);p=getSharedPreferences("lab",0);loadBatches();root=new LinearLayout(this);root.setOrientation(1);root.setBackgroundColor(BG);root.setPadding(dp(14),dp(10),dp(14),dp(10));setContentView(root);
  root.addView(text("Home Screen Organizer V3",26,INK));root.addView(text("3.0.1",13,ACCENT));
  top=new LinearLayout(this);root.addView(top);String[] tabs={"Batches","Inventory"};
  for(int i=0;i<tabs.length;i++){final int tab=i;top.addView(button(tabs[i],v->switchTab(tab)),new LinearLayout.LayoutParams(0,-2,1));}
  ScrollView scroll=new ScrollView(this);body=new LinearLayout(this);body.setOrientation(1);scroll.addView(body);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));switchTab(0);
 }
 void switchTab(int index){selectedTab=index;body.removeAllViews();if(index==0)batchesTab();else inventoryTab();}
 @Override protected void onResume(){super.onResume();if(body!=null)switchTab(selectedTab);}
 void dialog(String s){new AlertDialog.Builder(this).setTitle("Home Screen Organizer V3").setMessage(s==null?"Check the input.":s).setPositiveButton("OK",null).show();}
 boolean otherOrganizerEnabled(){
  android.view.accessibility.AccessibilityManager am=getSystemService(android.view.accessibility.AccessibilityManager.class);
  if(am==null)return false;for(android.accessibilityservice.AccessibilityServiceInfo info:am.getEnabledAccessibilityServiceList(android.accessibilityservice.AccessibilityServiceInfo.FEEDBACK_ALL_MASK)){
   String id=info.getId();if(id!=null&&(id.startsWith("com.sett.homeorganizerlab/")||id.startsWith("com.sett.homeorganizer/")))return true;
  }return false;
 }
 void savePlan(){try{int version=p.getInt("planVersion",0)+1;LocalRecords.save(this,"Current Plan V"+version+".txt",preview());p.edit().putInt("planVersion",version).apply();dialog("Saved to Downloads / "+LocalRecords.FOLDER+" / Current Plan V"+version+".txt");}catch(Exception e){dialog(e.getMessage());}}
 void openPlan(){
  Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("text/plain");startActivityForResult(i,40);
 }
 @Override protected void onActivityResult(int request,int result,Intent data){
  super.onActivityResult(request,result,data);if(request!=40||result!=RESULT_OK||data==null||data.getData()==null)return;
  try(java.io.InputStream in=getContentResolver().openInputStream(data.getData());java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream()){
   if(in==null)throw new java.io.IOException("Cannot read plan.");byte[] buffer=new byte[8192];int n;while((n=in.read(buffer))!=-1){if(out.size()+n>512*1024)throw new java.io.IOException("Plan too large.");out.write(buffer,0,n);}
   List<List<String>> incoming=PlanImporter.parse(new String(out.toByteArray(),java.nio.charset.StandardCharsets.UTF_8));
   Map<String,String> current=new HashMap<>();for(String app:installed())current.put(PlanImporter.packageOf(app),app);
   int count=0;List<String> missing=new ArrayList<>();for(List<String> group:incoming)for(int j=0;j<group.size();j++){
    String pkg=PlanImporter.packageOf(group.get(j)),present=current.get(pkg);if(present==null)missing.add(group.get(j));else group.set(j,present);count++;
   }
   if(!missing.isEmpty())throw new IllegalArgumentException("Plan contains missing launchable apps. Nothing was changed:\n"+String.join("\n",missing));
   final int total=count;
   new AlertDialog.Builder(this).setTitle("Import plan?").setMessage("Replace V3's batches with "+incoming.size()+" batches and "+total+" installed apps? This does not change V2 or start a build.").setPositiveButton("Import",(d,w)->{batches.clear();batches.addAll(incoming);batchChanged();}).setNegativeButton("Cancel",null).show();
  }catch(Exception ex){dialog(ex.getMessage());}
 }
 List<String> installed(){
  Intent i=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);TreeSet<String> values=new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
  for(ResolveInfo r:getPackageManager().queryIntentActivities(i,0))if(r.activityInfo!=null)values.add(r.loadLabel(getPackageManager()).toString()+" ["+r.activityInfo.packageName+"]");
  return new ArrayList<>(values);
 }
 void loadBatches(){try{JSONArray array=new JSONArray(p.getString("batches","[]"));for(int j=0;j<array.length();j++){JSONArray a=array.getJSONArray(j);List<String> group=new ArrayList<>();for(int k=0;k<a.length();k++)group.add(a.getString(k));if(!group.isEmpty())batches.add(group);}}catch(Exception ignored){}}
 void saveBatches(){JSONArray a=new JSONArray();for(List<String> group:batches)a.put(new JSONArray(group));p.edit().putString("batches",a.toString()).apply();}
 void batchesTab(){
  heading("App batches");
  paragraph(GestureLabService.instance==null?"Accessibility: off":"Accessibility: enabled");
  action("Accessibility settings",v->startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
  LinearLayout buildControls=row();buildControls.addView(button("Start Build",v->confirmBuild()),new LinearLayout.LayoutParams(0,-2,1));buildControls.addView(button("Stop Build",v->{if(GestureLabService.instance!=null)GestureLabService.instance.stop("Stopped by you");switchTab(0);}),new LinearLayout.LayoutParams(0,-2,1));
  paragraph(p.getString("buildResult","No automatic build yet.")+"\n"+p.getString("buildLog",""));
  action("Import saved V2 / V3 plan TXT",v->openPlan());
  action("Add app batch",v->choose(-1));
  action("Preview page batches",v->{try{dialog(preview());}catch(Exception e){dialog(e.getMessage());}});
  action("Save versioned plan TXT",v->savePlan());
  paragraph("Select apps by package and label. Each batch fills consecutive pages in any order; the next batch starts on a new page. For a mostly blank page select exactly one app. Pixel Launcher removes truly empty pages. Other apps and folders should remain after the selected groups.");
  for(int i=0;i<batches.size();i++){final int at=i;TextView title=text("Batch "+(i+1)+" • "+batches.get(i).size()+" apps",17,INK);body.addView(title);paragraph(String.join("\n",batches.get(i)));LinearLayout controls=row();controls.addView(button("Edit",v->choose(at)),new LinearLayout.LayoutParams(0,-2,1));controls.addView(button("Up",v->{if(at>0){Collections.swap(batches,at,at-1);batchChanged();}}),new LinearLayout.LayoutParams(0,-2,1));controls.addView(button("Down",v->{if(at<batches.size()-1){Collections.swap(batches,at,at+1);batchChanged();}}),new LinearLayout.LayoutParams(0,-2,1));controls.addView(button("Remove",v->{batches.remove(at);batchChanged();}),new LinearLayout.LayoutParams(0,-2,1));}
 }
 void confirmBuild(){
  if(batches.isEmpty()){dialog("Add a batch first.");return;}
  if(GestureLabService.instance==null){dialog("Enable Home Screen Organizer V3 accessibility first.");return;}
  if(otherOrganizerEnabled()){dialog("Stop the other organizer and turn off its accessibility service before starting V3. Both apps may remain installed.");return;}
  if(Build.VERSION.SDK_INT<29&&checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{android.Manifest.permission.WRITE_EXTERNAL_STORAGE},2);return;}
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
  heading("Layout map");paragraph("Start Build scans the home pages first. The current map is saved to Downloads / "+LocalRecords.FOLDER+" / Current Layout.csv. Unchanged folder records are reused; verified moves update the map. Build logs and versioned plans are in the same folder.");
  String value=p.getString("inventory","No scan saved yet.");body.addView(text(value,14,INK));
  action("Copy inventory",v->{((android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("Organizer inventory",value));Toast.makeText(this,"Copied",Toast.LENGTH_SHORT).show();});
  action("Back to batches",v->switchTab(0));
 }
}
