package com.sets.minikeyboard3.panels;
import android.content.*;
import android.content.pm.*;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.text.*;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import java.util.*;
import java.util.function.Consumer;
import com.sets.minikeyboard3.tools.BarcodeView;
import com.sets.minikeyboard3.art.RiftPanelDrawable;
import com.sets.minikeyboard3.art.SearchFlameDrawable;

public final class Panels {
    final Context c;final SharedPreferences prefs;final Consumer<String> open;final Runnable close;
    int dp(int n){return Math.round(n*c.getResources().getDisplayMetrics().density);}
    public Panels(Context c,SharedPreferences p,Consumer<String> o,Runnable x){this.c=c;prefs=p;open=o;close=x;}
    GradientDrawable bg(int fill,int edge){GradientDrawable d=new GradientDrawable();d.setColor(fill);d.setCornerRadius(dp(12));d.setStroke(dp(1),edge);return d;}
    TextView text(String s,int size){TextView t=new TextView(c);t.setText(s);t.setTextSize(size);t.setTextColor(-1);t.setPadding(dp(8),dp(5),dp(8),dp(5));return t;}
    LinearLayout col(){LinearLayout l=new LinearLayout(c);l.setOrientation(LinearLayout.VERTICAL);return l;}
    Button button(String s,Runnable r){Button b=new Button(c);b.setText(s);b.setTextColor(-1);b.setAllCaps(false);b.setBackground(bg(0xff321945,0xff8e32c4));b.setOnClickListener(v->r.run());return b;}
    void add(LinearLayout l,View v){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.setMargins(0,dp(3),0,dp(3));l.addView(v,p);}
    EditText field(String hint,String value){EditText e=new EditText(c);e.setTextColor(-1);e.setHintTextColor(0xffcfb9dc);e.setHint(hint);e.setText(value);e.setSingleLine();e.setPadding(dp(8),dp(6),dp(8),dp(6));e.setBackground(bg(0xff351c48,0xff8e32c4));return e;}
    void toggle(LinearLayout l,String label,String key,boolean def){Switch s=new Switch(c);s.setText(label);s.setTextColor(-1);s.setChecked(prefs.getBoolean(key,def));s.setOnCheckedChangeListener((b,on)->prefs.edit().putBoolean(key,on).apply());add(l,s);}
    public View make(String name){
        LinearLayout shell=col();shell.setPadding(dp(22),dp(42),dp(22),dp(42));shell.setBackground(new RiftPanelDrawable(c,prefs.getBoolean("motion",true)));
        LinearLayout title=new LinearLayout(c);title.setGravity(Gravity.CENTER_VERTICAL);title.addView(text(name,21),new LinearLayout.LayoutParams(0,-2,1));title.addView(button("✕",close),new LinearLayout.LayoutParams(dp(46),dp(44)));add(shell,title);
        ScrollView scroll=new ScrollView(c){
            @Override protected void onMeasure(int w,int h){int limit=Math.min(dp(265),Math.max(dp(76),c.getResources().getDisplayMetrics().heightPixels-dp(320)));super.onMeasure(w,View.MeasureSpec.makeMeasureSpec(limit,View.MeasureSpec.AT_MOST));}
        };scroll.setFillViewport(false);LinearLayout l=col();scroll.addView(l);shell.addView(scroll,new LinearLayout.LayoutParams(-1,-2));
        switch(name){
            case "Settings":
                String[] labels={"Gestures","Appearance","Animations","Floating behavior","Wispr integration"};
                String[] icons={"☝","◉","✦","▱","◈"};
                for(int i=0;i<labels.length;i++){String k=labels[i];LinearLayout r=new LinearLayout(c);r.setGravity(Gravity.CENTER_VERTICAL);r.setPadding(dp(10),0,dp(8),0);r.setBackground(bg(0xee240d38,0xff9d27d7));r.addView(text(icons[i],20),new LinearLayout.LayoutParams(dp(39),dp(44)));r.addView(text(k,15),new LinearLayout.LayoutParams(0,dp(44),1));r.addView(text("›",24),new LinearLayout.LayoutParams(dp(30),dp(44)));r.setOnClickListener(v->open.accept(k));add(l,r);}break;
            case "Gestures":add(l,text("Single tap: none\nDouble tap: action bar\nTriple tap: reserved\nHold: Modes\nHold and drag: move",16));break;
            case "Appearance":
                add(l,text("Sword size (changes after reopening overlay)",16));SeekBar size=new SeekBar(c);size.setMax(40);size.setProgress(prefs.getInt("size",64)-44);size.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar s){}public void onStopTrackingTouch(SeekBar s){prefs.edit().putInt("size",44+s.getProgress()).apply();}public void onProgressChanged(SeekBar s,int p,boolean u){}});add(l,size);break;
            case "Animations":toggle(l,"Animated shadow flames and reveal","motion",true);break;
            case "Floating behavior":toggle(l,"Stay floating after service restart","stay",true);add(l,text("Use the notification Stop button to disable the sword. Android can still stop overlays.",14));break;
            case "Wispr integration":add(l,text("Automatic Wispr alignment is not enabled in this build. Position the sword manually using hold and drag.",16));break;
            case "Modes":add(l,text("No custom modes configured yet.",16));add(l,button("Choose Android keyboard",()->((InputMethodManager)c.getSystemService(Context.INPUT_METHOD_SERVICE)).showInputMethodPicker()));break;
            case "Search":search(l);break;
            case "Tools":for(String[] row:new String[][]{{"Clipboard","Barcode"},{"Calculator","Notes"},{"Screenshot","Timer"}}){LinearLayout r=new LinearLayout(c);for(String t:row){Button b=button(t,()->open.accept(t));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(76),1);p.setMargins(dp(3),dp(3),dp(3),dp(3));r.addView(b,p);}add(l,r);}break;
            case "Clipboard":{EditText e=field("Long press to paste","");e.setSingleLine(false);add(l,e);add(l,button("Copy text",()->{((android.content.ClipboardManager)c.getSystemService(Context.CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("Mini Keyboard",e.getText()));Toast.makeText(c,"Copied",Toast.LENGTH_SHORT).show();}));add(l,text("Paste explicitly using Android’s selection menu. No background clipboard collection.",14));break;}
            case "Notes":{EditText e=field("Write a note",prefs.getString("note",""));e.setSingleLine(false);e.setMinLines(4);add(l,e);add(l,button("Save note",()->{prefs.edit().putString("note",e.getText().toString()).apply();Toast.makeText(c,"Saved locally",Toast.LENGTH_SHORT).show();}));break;}
            case "Barcode":{add(l,button("Open Checkout Barcode",()->{Intent i=c.getPackageManager().getLaunchIntentForPackage("com.chaddidthis.checkout");if(i!=null){c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));close.run();}else Toast.makeText(c,"Checkout Barcode is not installed",Toast.LENGTH_SHORT).show();}));EditText e=field("Code 39 (A–Z, 0–9)",prefs.getString("barcode",""));add(l,e);BarcodeView code=new BarcodeView(c);add(l,code);code.getLayoutParams().height=dp(100);code.setCode(e.getText().toString());add(l,button("Save and show",()->{if(code.setCode(e.getText().toString()))prefs.edit().putString("barcode",e.getText().toString()).apply();else Toast.makeText(c,"Enter 1–20 Code 39 characters",Toast.LENGTH_SHORT).show();}));break;}
            case "Calculator":{EditText a=field("First number",""),b=field("Second number","");a.setInputType(8194|4096);b.setInputType(8194|4096);add(l,a);add(l,b);TextView result=text("",20);LinearLayout r=new LinearLayout(c);for(String op:new String[]{"+","−","×","÷"})r.addView(button(op,()->{try{double x=Double.parseDouble(a.getText().toString()),y=Double.parseDouble(b.getText().toString());double z=op.equals("+")?x+y:op.equals("−")?x-y:op.equals("×")?x*y:x/y;result.setText(Double.isFinite(z)?String.valueOf(z):"Undefined");}catch(Exception ex){result.setText("Enter two numbers");}}),new LinearLayout.LayoutParams(0,dp(48),1));add(l,r);add(l,result);break;}
            case "Timer":{EditText e=field("Minutes","5");e.setInputType(2);add(l,e);add(l,button("Start system timer",()->{try{int n=Integer.parseInt(e.getText().toString());if(n<1||n>1440)throw new Exception();Intent i=new Intent(android.provider.AlarmClock.ACTION_SET_TIMER).putExtra(android.provider.AlarmClock.EXTRA_LENGTH,n*60).putExtra(android.provider.AlarmClock.EXTRA_SKIP_UI,false).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);c.startActivity(i);}catch(Exception ex){Toast.makeText(c,"Enter minutes or install a clock app",Toast.LENGTH_SHORT).show();}}));break;}
            case "Screenshot":add(l,text("Use Android’s system screenshot shortcut. In-overlay screen capture requires a separate consent flow and is not enabled yet.",16));break;
        }
        return shell;
    }
    void search(LinearLayout l){
        EditText query=field("Search applications","");query.setBackground(new SearchFlameDrawable(c,prefs.getBoolean("motion",true)));query.setPadding(dp(22),dp(12),dp(22),dp(6));query.setMinHeight(dp(68));query.setTextSize(16);android.graphics.drawable.Drawable searchIcon=c.getDrawable(com.sets.minikeyboard3.R.drawable.ic_search);if(searchIcon!=null){searchIcon=searchIcon.mutate();searchIcon.setTint(Color.WHITE);searchIcon.setBounds(0,0,dp(20),dp(20));query.setCompoundDrawables(searchIcon,null,null,null);query.setCompoundDrawablePadding(dp(8));}add(l,query);LinearLayout apps=col();add(l,apps);
        Runnable render=new Runnable(){
            List<ResolveInfo> list;
            @Override public void run(){
                apps.removeAllViews();
                String q=query.getText().toString().trim().toLowerCase(Locale.ROOT);
                if(q.isEmpty()){apps.setVisibility(View.GONE);return;}
                apps.setVisibility(View.VISIBLE);
                if(list==null){
                    Intent launcher=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
                    list=new ArrayList<>(c.getPackageManager().queryIntentActivities(launcher,0));
                    list.sort(Comparator.comparing(a->a.loadLabel(c.getPackageManager()).toString().toLowerCase(Locale.ROOT)));
                }
                LinearLayout row=null;int n=0;
                for(ResolveInfo info:list){String label=info.loadLabel(c.getPackageManager()).toString();if(!label.toLowerCase(Locale.ROOT).contains(q))continue;
                    if(n%4==0){row=new LinearLayout(c);add(apps,row);}n++;
                    LinearLayout tile=col();tile.setGravity(Gravity.CENTER);ImageView icon=new ImageView(c);icon.setImageDrawable(info.loadIcon(c.getPackageManager()));tile.addView(icon,new LinearLayout.LayoutParams(dp(38),dp(38)));
                    TextView title=text(label,11);title.setGravity(Gravity.CENTER);title.setMaxLines(2);tile.addView(title,new LinearLayout.LayoutParams(-1,dp(38)));
                    tile.setOnClickListener(v->{try{c.startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setClassName(info.activityInfo.packageName,info.activityInfo.name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));close.run();}catch(RuntimeException ex){Toast.makeText(c,"Unable to launch app",Toast.LENGTH_SHORT).show();}});
                    row.addView(tile,new LinearLayout.LayoutParams(0,dp(80),1));
                }if(n==0)add(apps,text("No matching installed apps",14));}
        };
        render.run();query.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int co,int a){}public void onTextChanged(CharSequence s,int st,int before,int count){render.run();}public void afterTextChanged(Editable e){}});
    }
}
