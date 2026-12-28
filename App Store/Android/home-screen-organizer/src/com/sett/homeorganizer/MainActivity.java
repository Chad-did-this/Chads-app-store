package com.sett.homeorganizer;
import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.*;
import android.widget.*;
import java.util.*;
public class MainActivity extends Activity {
 static final String PREF="layout"; SharedPreferences p;LinearLayout root;EditText plan,columns,rows,pages,left,right,top,bottom;TextView service,planMode;
 int bg=0xff10151f, panel=0xff1d2838, ink=0xffe8effa,muted=0xffa8b8ce,blue=0xffa8cbff;
 int dp(int n){return (int)(n*getResources().getDisplayMetrics().density+.5f);}
 GradientDrawable shape(int c){GradientDrawable d=new GradientDrawable();d.setColor(c);d.setCornerRadius(dp(14));return d;}
 TextView text(String s,int size,int color){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);return t;}
 void gap(int n){root.addView(new Space(this),new LinearLayout.LayoutParams(1,dp(n)));}
 Button action(String s,int color,int text,View.OnClickListener l){Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setTextColor(text);b.setBackground(shape(color));b.setOnClickListener(l);root.addView(b,new LinearLayout.LayoutParams(-1,dp(52)));gap(8);return b;}
 EditText num(LinearLayout row,String title,String key,int initial){LinearLayout c=new LinearLayout(this);c.setOrientation(1);c.setPadding(dp(5),0,dp(5),0);row.addView(c,new LinearLayout.LayoutParams(0,-2,1));c.addView(text(title,13,muted));EditText e=new EditText(this);e.setSingleLine();e.setInputType(2);e.setText(""+p.getInt(key,initial));c.addView(e);return e;}
 LinearLayout row(){LinearLayout l=new LinearLayout(this);root.addView(l);return l;}
 public void onCreate(Bundle b){super.onCreate(b);p=getSharedPreferences(PREF,0);if(!p.getBoolean("v2grid",false)){p.edit().putInt("cols",4).putInt("rows",6).putInt("pages",16).putInt("left",15).putInt("right",85).putInt("top",12).putInt("bottom",67).putBoolean("v2grid",true).apply();}ScrollView sv=new ScrollView(this);root=new LinearLayout(this);root.setOrientation(1);root.setPadding(dp(20),dp(20),dp(20),dp(26));root.setBackgroundColor(bg);sv.addView(root);setContentView(sv);
 root.addView(text("Home Screen Organizer",28,ink));gap(4);root.addView(text("Keep your current launcher. Apply a layout on-device.",15,muted));gap(16);
 service=text("",15,blue);root.addView(service);gap(8);action("Enable accessibility service",panel,ink,v->startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
 root.addView(text("Screen controls and Wi-Fi viewer",20,ink));gap(8);
 Switch hide=new Switch(this);hide.setText("Hide overlay while scanning / moving");hide.setTextColor(ink);hide.setChecked(p.getBoolean("hideWhileRunning",true));root.addView(hide);hide.setOnCheckedChangeListener((v,on)->p.edit().putBoolean("hideWhileRunning",on).apply());
 Switch wifi=new Switch(this);wifi.setText("Wi-Fi status viewer");wifi.setTextColor(ink);wifi.setChecked(p.getBoolean("wifiStatus",true));root.addView(wifi);wifi.setOnCheckedChangeListener((v,on)->{p.edit().putBoolean("wifiStatus",on).apply();if(OrganizerService.instance!=null)OrganizerService.instance.configureStatusViewer();});gap(6);
 TextView pair=text("Pairing code: "+formatCode(StatusServer.pairingCode(p))+"\nWi-Fi addresses: "+StatusServer.addresses()+"\nViewer port: "+StatusWire.PORT,14,muted);root.addView(pair);action("Copy pairing code",panel,ink,v->{((ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("Organizer viewer code",StatusServer.pairingCode(p)));Toast.makeText(this,"Pairing code copied",Toast.LENGTH_SHORT).show();});
 action("Enable Stop notification",panel,ink,v->{if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},421);else Toast.makeText(this,"Stop notification enabled",Toast.LENGTH_SHORT).show();});gap(6);
 root.addView(text("Operation logs",20,ink));root.addView(text("Each run is recorded automatically in Downloads / Home Screen Organizer Logs.",14,muted));String lastLog=p.getString("lastRunLog","");if(!lastLog.isEmpty())root.addView(text("Last log: "+lastLog,13,blue));String logError=p.getString("lastLogError","");if(!logError.isEmpty())root.addView(text("Last log error: "+logError,13,muted));if(Build.VERSION.SDK_INT<29&&checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)!=PackageManager.PERMISSION_GRANTED)action("Grant storage permission for logs",panel,ink,v->requestPermissions(new String[]{android.Manifest.permission.WRITE_EXTERNAL_STORAGE},422));gap(6);
 root.addView(text("Home screen commands",20,ink));root.addView(text("One instruction per line. Use 'Chrome, front' to place it in the flexible front group, or 'Chrome, page 1' to request a specific page. Front-group apps fill available pages in any order. Everything else is compacted behind them.",14,muted));gap(8);
 plan=new EditText(this);plan.setTextColor(ink);plan.setGravity(Gravity.TOP);plan.setMinLines(5);plan.setHint("Chrome, front\nYouTube, front");plan.setText(p.getString("planDraft",p.getString("plan","")));plan.setBackground(shape(panel));plan.setPadding(dp(12),dp(10),dp(12),dp(10));root.addView(plan,new LinearLayout.LayoutParams(-1,-2));gap(8);
 action("Copy installed app names",panel,ink,v->{TreeSet<String> names=new TreeSet<>(String.CASE_INSENSITIVE_ORDER);Intent i=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);for(ResolveInfo r:getPackageManager().queryIntentActivities(i,0))names.add(r.loadLabel(getPackageManager()).toString());((ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("App names",String.join("\n",names)));Toast.makeText(this,"App names copied. Shortcuts may use different labels.",Toast.LENGTH_LONG).show();});
 root.addView(text("Match your home screen grid",20,ink));root.addView(text("Pixel grid preset: 4 × 6. Page limit is the maximum allowed scan / expansion. Adjust icon-center percentages if you change the launcher grid.",14,muted));gap(6);
 LinearLayout a=row();columns=num(a,"Columns","cols",4);rows=num(a,"Rows","rows",6);pages=num(a,"Page limit","pages",16);
 LinearLayout c=row();left=num(c,"Left %","left",15);right=num(c,"Right %","right",85);
 LinearLayout d=row();top=num(d,"Top %","top",12);bottom=num(d,"Bottom %","bottom",67);
 gap(12);planMode=text("",15,blue);root.addView(planMode);gap(8);action("Build this layout",blue,bg,v->startScan(false));
 action("Scan only (no changes)",panel,ink,v->startScan(true));
 action("Stop active operation",panel,ink,v->{if(OrganizerService.instance!=null)OrganizerService.instance.stop("Stopped by you.");});
 if(!p.getString("journal","").isEmpty()){root.addView(text("Last operation: "+p.getString("journal",""),13,muted));gap(8);}String injected=getIntent().getStringExtra("command");if(injected!=null)plan.setText(injected);saveDraftAndMode();plan.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int start,int count,int after){}public void onTextChanged(CharSequence s,int start,int before,int count){saveDraftAndMode();}public void afterTextChanged(Editable e){}});root.addView(text("The app scans your native Pixel Launcher and builds immediately, retrying recoverable failures until you stop it. Empty old pages disappear through Pixel Launcher. Widgets and unrelated dock icons stay in place.",13,muted));
 }
 protected void onNewIntent(Intent i){super.onNewIntent(i);setIntent(i);String c=i.getStringExtra("command");if(c!=null)plan.setText(c);}
 // The editable draft is independent of the last launched operation.
 void saveDraftAndMode(){
  String draft=plan.getText().toString();p.edit().putString("planDraft",draft).apply();
  if(planMode!=null)planMode.setText(LayoutPlan.modeDescription(draft,p.getInt("cols",4),p.getInt("rows",6),p.getInt("pages",16)));
 }
 String formatCode(String c){return c.substring(0,4)+"-"+c.substring(4,8)+"-"+c.substring(8);}
 int val(EditText e){return Integer.parseInt(e.getText().toString());}
 void startScan(boolean scanOnly){try{int x=val(columns),y=val(rows),n=val(pages),l=val(left),r=val(right),t=val(top),b=val(bottom);if(x<2||x>8||y<2||y>10||n<1||n>16||l<3||r>97||t<5||b>92||l>=r||t>=b)throw new IllegalArgumentException("Check grid and percentage values.");String input=plan.getText().toString().trim();scanOnly=scanOnly||(input.equalsIgnoreCase("scan")||input.equalsIgnoreCase("get_layout"));boolean command=!scanOnly&&LayoutPlan.commands(input);if(command)LayoutPlan.parseCommands(input,x,y,n);else if(!scanOnly)LayoutPlan.parse(input,x,y,n);SharedPreferences.Editor editor=p.edit().putBoolean("scanOnly",scanOnly).putBoolean("commandMode",command);if(!scanOnly)editor.putString("plan",plan.getText().toString()).putString("planDraft",plan.getText().toString());editor.putInt("cols",x).putInt("rows",y).putInt("pages",n).putInt("left",l).putInt("right",r).putInt("top",t).putInt("bottom",b).apply();
 if(OrganizerService.instance==null){Toast.makeText(this,"Enable the accessibility service first.",Toast.LENGTH_LONG).show();return;}
 Intent home=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
 ResolveInfo ri=getPackageManager().resolveActivity(home,PackageManager.MATCH_DEFAULT_ONLY);if(ri==null||ri.activityInfo==null||ri.activityInfo.name.contains("ResolverActivity"))throw new IllegalArgumentException("Select your default launcher first.");
 OrganizerService.instance.arm(ri.activityInfo.packageName);startActivity(home);
 }catch(Exception e){new AlertDialog.Builder(this).setTitle("Check layout").setMessage(e.getMessage()).setPositiveButton("OK",null).show();}}
 final Handler statusHandler=new Handler(Looper.getMainLooper());final Runnable statusCheck=new Runnable(){public void run(){if(service!=null)service.setText(OrganizerService.instance==null?"Accessibility: off":"Accessibility: enabled");statusHandler.postDelayed(this,800);}};public void onResume(){super.onResume();statusHandler.post(statusCheck);}public void onPause(){statusHandler.removeCallbacks(statusCheck);super.onPause();}
}
