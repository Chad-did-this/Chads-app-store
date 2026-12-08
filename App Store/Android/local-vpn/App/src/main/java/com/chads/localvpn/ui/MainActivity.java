package com.chads.localvpn.ui;

import android.app.*;
import android.content.*;
import android.content.pm.ResolveInfo;
import android.net.VpnService;
import android.os.*;
import android.view.View;
import android.widget.*;
import com.chads.localvpn.data.*;
import com.chads.localvpn.vpn.LocalVpnService;
import java.util.*;

public final class MainActivity extends Activity {
    private Settings settings;
    private Set<String> selected;
    private EditText domains,resolver,destinations;
    private RadioButton firewall,full;
    private TextView status,log,appCount;
    private final Handler timer=new Handler(Looper.getMainLooper());
    private final Runnable refresh=new Runnable(){public void run(){render();timer.postDelayed(this,1000);}};
    @Override public void onCreate(Bundle state){super.onCreate(state);settings=new Settings(this);selected=settings.apps();
        ScrollView scroll=new ScrollView(this);LinearLayout root=new LinearLayout(this);root.setOrientation(1);root.setPadding(24,28,24,28);scroll.addView(root);setContentView(scroll);
        label(root,"Local VPN",28); status=label(root,"Stopped",18);
        label(root,"Choose one operating mode",18);
        RadioGroup group=new RadioGroup(this);full=new RadioButton(this);full.setId(View.generateViewId());full.setText("Full traffic: TCP / UDP + DNS + IP / port rules (experimental)");group.addView(full);RadioButton dns=new RadioButton(this);dns.setId(View.generateViewId());dns.setText("DNS monitor + domain blocking");group.addView(dns);
        firewall=new RadioButton(this);firewall.setId(View.generateViewId());firewall.setText("Block all traffic from selected apps");group.addView(firewall);root.addView(group);group.check(settings.mode().equals("firewall")?firewall.getId():settings.mode().equals("dns")?dns.getId():full.getId());
        label(root,"DNS resolver IPv4 (unencrypted UDP)",14);resolver=new EditText(this);resolver.setSingleLine(true);resolver.setText(settings.resolver());root.addView(resolver);
        label(root,"Blocked domains (one per line; includes subdomains)",14);domains=new EditText(this);domains.setHint("example.com");domains.setMinLines(3);domains.setText(settings.domains());root.addView(domains);
        button(root,"Add sample ad / tracker rules",()->{String old=domains.getText().toString();domains.setText(old+(old.isBlank()?"":"\n")+"doubleclick.net\ngooglesyndication.com\ngoogleadservices.com\napp-measurement.com");});
        label(root,"Blocked destination IPs or ports (e.g. port:443)",14);destinations=new EditText(this);destinations.setText(settings.destinations());root.addView(destinations);
        appCount=label(root,"",14);button(root,"Choose apps to block",this::chooseApps);updateApps();
        button(root,"Start VPN",this::start);button(root,"Stop VPN",()->{startService(new Intent(this,LocalVpnService.class).setAction("stop"));});
        button(root,"Save settings",this::save);button(root,"Android VPN settings",()->startActivity(new Intent(android.provider.Settings.ACTION_VPN_SETTINGS)));
        label(root,"Activity (latest 500 events; RAM only)",18);button(root,"Share activity log",()->{Intent send=new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,ActivityLog.snapshot());startActivity(Intent.createChooser(send,"Export activity"));});
        button(root,"Clear activity",ActivityLog::clear);log=label(root,"",13);
        label(root,"Full mode uses an on-device authenticated TCP/UDP proxy; app blocking is a separate mode. DNS encryption and HTTPS payloads are not decrypted. UDP forwarding is experimental. Stop and restart to apply settings. Logs may reveal browsing activity.",14);
    }
    private TextView label(LinearLayout root,String text,int size){TextView v=new TextView(this);v.setText(text);v.setTextSize(size);v.setPadding(0,12,0,8);root.addView(v);return v;}
    private void button(LinearLayout root,String title,Runnable action){Button b=new Button(this);b.setText(title);b.setOnClickListener(v->action.run());root.addView(b);}
    private void updateApps(){appCount.setText(selected.size()+" apps selected");}
    private void chooseApps(){Intent launcher=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);List<ResolveInfo> matches=getPackageManager().queryIntentActivities(launcher,0);Map<String,String> names=new TreeMap<>();for(ResolveInfo item:matches){String p=item.activityInfo.packageName;if(!p.equals(getPackageName()))names.put(p,item.loadLabel(getPackageManager())+" ("+p+")");}
        List<String> keys=new ArrayList<>(names.keySet());keys.sort(Comparator.comparing(names::get,String.CASE_INSENSITIVE_ORDER));String[] labels=new String[keys.size()];boolean[] checked=new boolean[keys.size()];Set<String> draft=new HashSet<>(selected);
        for(int i=0;i<keys.size();i++){labels[i]=names.get(keys.get(i));checked[i]=draft.contains(keys.get(i));}
        new AlertDialog.Builder(this).setTitle("Block network access").setMultiChoiceItems(labels,checked,(d,i,on)->{if(on)draft.add(keys.get(i));else draft.remove(keys.get(i));}).setPositiveButton("Apply",(d,i)->{selected=draft;updateApps();}).setNegativeButton("Cancel",null).show();}
    private void save(){settings.saveDestinations(destinations.getText().toString());settings.save(firewall.isChecked()?"firewall":full.isChecked()?"full":"dns",domains.getText().toString(),resolver.getText().toString().trim(),selected);Toast.makeText(this,"Saved; restart VPN to apply",Toast.LENGTH_SHORT).show();}
    private void start(){if(!ActivityLog.status.equals("Stopped")){Toast.makeText(this,"Stop VPN before restarting",Toast.LENGTH_SHORT).show();return;}if(firewall.isChecked()&&selected.isEmpty()){Toast.makeText(this,"Choose apps first",Toast.LENGTH_SHORT).show();return;}save();Intent request=VpnService.prepare(this);if(request!=null)startActivityForResult(request,10);else launch();}
    private void launch(){startForegroundService(new Intent(this,LocalVpnService.class).setAction("start"));}
    @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(request==10&&result==RESULT_OK)launch();}
    private void render(){status.setText(ActivityLog.status+"\nAllowed DNS: "+ActivityLog.allowed.get()+" | Blocked DNS: "+ActivityLog.blocked.get()+"\nDNS errors: "+ActivityLog.errors.get()+" | Dropped packets: "+ActivityLog.dropped.get()+"\nForwarded bytes: "+ActivityLog.sentBytes+" sent / "+ActivityLog.receivedBytes+" received");log.setText(ActivityLog.snapshot());}
    @Override protected void onResume(){super.onResume();timer.post(refresh);}
    @Override protected void onPause(){timer.removeCallbacks(refresh);super.onPause();}
}
