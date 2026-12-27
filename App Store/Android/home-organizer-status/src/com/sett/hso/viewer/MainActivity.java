package com.sett.hso.viewer;

import android.app.*;
import android.content.*;
import android.net.nsd.*;
import android.os.*;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import com.sett.homeorganizer.StatusWire;
import org.json.JSONObject;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;

public final class MainActivity extends Activity {
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private NsdManager nsd;
    private NsdManager.DiscoveryListener discovery;
    private final ArrayDeque<NsdServiceInfo> pending=new ArrayDeque<>();
    private final Set<String> queued=new HashSet<>();
    private boolean resolving,running,polling;
    private final LinkedHashMap<String,Endpoint> endpoints=new LinkedHashMap<>();
    private Endpoint selected;
    private String activeCode="";
    private EditText code,manual;
    private TextView connection,phase,message,counters,journal,lastUpdate;
    private Spinner devices;
    private ArrayAdapter<String> entries;
    private SharedPreferences prefs;
    private static final int INK=0xffe8effa,MUTED=0xffa8b8ce,BG=0xff10151f,BLUE=0xffa8cbff;
    private static final class Endpoint{
        final String name;final InetAddress host;final int port;
        Endpoint(String n,InetAddress h,int p){name=n;host=h;port=p;}
    }
    private int dp(int n){return (int)(getResources().getDisplayMetrics().density*n+.5f);}
    private TextView text(String s,int size,int color){TextView v=new TextView(this);v.setText(s);v.setTextSize(size);v.setTextColor(color);v.setPadding(0,dp(6),0,dp(6));return v;}
    private Button button(String s){Button b=new Button(this);b.setText(s);b.setAllCaps(false);return b;}
    @Override public void onCreate(Bundle state){
        super.onCreate(state);prefs=getSharedPreferences("viewer",0);nsd=(NsdManager)getSystemService(NSD_SERVICE);
        ScrollView scroll=new ScrollView(this);LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(dp(20),dp(16),dp(20),dp(24));root.setBackgroundColor(BG);scroll.addView(root);setContentView(scroll);
        root.addView(text("Home Organizer Status",26,INK));root.addView(text("Live status from another phone on the same Wi-Fi. Read-only.",15,MUTED));
        connection=text("Searching local Wi-Fi…",15,BLUE);root.addView(connection);
        devices=new Spinner(this);entries=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,new ArrayList<>());entries.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        devices.setAdapter(entries);root.addView(devices);devices.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
            public void onItemSelected(AdapterView<?> parent,View v,int position,long id){String name=entries.getItem(position);Endpoint ep=endpoints.get(name);if(ep!=null&&selected!=ep){selected=ep;activeCode="";connection.setText("Found "+ep.name+". Enter its pairing code.");}}
            public void onNothingSelected(AdapterView<?> parent){}
        });
        code=new EditText(this);code.setSingleLine();code.setTextColor(INK);code.setHint("12-character pairing code");code.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD|InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);code.setText(prefs.getString("code",""));root.addView(code);
        Button connect=button("Connect to selected organizer");root.addView(connect);connect.setOnClickListener(v->connect());
        manual=new EditText(this);manual.setSingleLine();manual.setTextColor(INK);manual.setHint("Optional organizer IP address");manual.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI);root.addView(manual);
        Button fallback=button("Connect by IP");root.addView(fallback);fallback.setOnClickListener(v->connectManual());
        root.addView(text("LIVE PROGRESS",14,BLUE));phase=text("Waiting",24,INK);root.addView(phase);
        message=text("Enable Wi-Fi status in the organizer and open its accessibility service.",19,INK);root.addView(message);
        counters=text("",16,MUTED);root.addView(counters);journal=text("",15,MUTED);root.addView(journal);lastUpdate=text("",13,MUTED);root.addView(lastUpdate);
    }
    private boolean validateCode(){
        String c=StatusWire.normalize(code.getText().toString());
        if(c.length()!=12){connection.setText("Enter the 12-character code shown inside Home Screen Organizer.");return false;}
        activeCode=c;prefs.edit().putString("code",c).apply();return true;
    }
    private void connect(){
        if(selected==null){connection.setText("No organizer selected. Wait for discovery or enter its Wi-Fi IP.");return;}
        if(validateCode()){connection.setText("Connecting to "+selected.name+"…");poll();}
    }
    private void connectManual(){
        final String value=manual.getText().toString().trim();
        if(!value.matches("[0-9.]+")){connection.setText("Enter the numeric Wi-Fi IPv4 address shown in the organizer.");return;}
        try{
            String[] pieces=value.split("\\.",-1);if(pieces.length!=4)throw new IllegalArgumentException("IPv4 address");
            byte[] raw=new byte[4];for(int i=0;i<4;i++){int n=Integer.parseInt(pieces[i]);if(n<0||n>255)throw new IllegalArgumentException("IPv4 address");raw[i]=(byte)n;}
            InetAddress ip=InetAddress.getByAddress(raw);if(!ip.isSiteLocalAddress()&&!ip.isLinkLocalAddress()&&!ip.isLoopbackAddress())throw new IllegalArgumentException("Local address only");
            selected=new Endpoint(value,ip,StatusWire.PORT);connect();
        }catch(Exception e){connection.setText("Use the organizer's private Wi-Fi IPv4 address.");}
    }
    private void startDiscovery(){
        if(nsd==null){connection.setText("Discovery unavailable. Enter the organizer IP.");return;}
        discovery=new NsdManager.DiscoveryListener(){
            public void onDiscoveryStarted(String type){}
            public void onStartDiscoveryFailed(String type,int error){ui.post(()->connection.setText("Discovery failed. Enter the organizer's Wi-Fi IP."));}
            public void onStopDiscoveryFailed(String type,int error){}
            public void onDiscoveryStopped(String type){}
            public void onServiceFound(NsdServiceInfo service){ui.post(()->{if(running&&queued.add(service.getServiceName())){pending.add(service);resolveNext();}});}
            public void onServiceLost(NsdServiceInfo service){ui.post(()->{String name=service.getServiceName();queued.remove(name);endpoints.remove(name);entries.remove(name);});}
        };
        try{nsd.discoverServices(StatusWire.TYPE,NsdManager.PROTOCOL_DNS_SD,discovery);}
        catch(Exception e){connection.setText("Discovery unavailable. Enter the organizer's Wi-Fi IP.");}
    }
    private void resolveNext(){
        if(!running||resolving||pending.isEmpty())return;
        NsdServiceInfo service=pending.remove();resolving=true;
        try{nsd.resolveService(service,new NsdManager.ResolveListener(){
            public void onResolveFailed(NsdServiceInfo i,int error){ui.post(()->{queued.remove(i.getServiceName());resolving=false;resolveNext();});}
            public void onServiceResolved(NsdServiceInfo i){ui.post(()->{
                resolving=false;if(!running)return;
                if(i.getHost()!=null&&i.getPort()>0){
                    String name=i.getServiceName();Endpoint ep=new Endpoint(name,i.getHost(),i.getPort());endpoints.put(name,ep);
                    if(entries.getPosition(name)<0)entries.add(name);
                    if(selected==null){selected=ep;connection.setText("Found "+name+". Enter the pairing code.");}
                }resolveNext();
            });}
        });}catch(Exception e){resolving=false;queued.remove(service.getServiceName());resolveNext();}
    }
    private final Runnable refresh=new Runnable(){public void run(){if(!running)return;poll();ui.postDelayed(this,1000);}};
    private void poll(){
        if(!running||polling||selected==null||activeCode.isEmpty())return;
        final Endpoint ep=selected;final String pair=activeCode;polling=true;
        worker.execute(()->{
            try(Socket socket=new Socket()){
                socket.connect(new InetSocketAddress(ep.host,ep.port),1500);socket.setSoTimeout(2500);
                JSONObject status=new JSONObject(StatusWire.read(socket.getInputStream(),socket.getOutputStream(),pair));
                ui.post(()->{polling=false;if(!running||ep!=selected||!pair.equals(activeCode))return;
                    connection.setText("Connected • "+ep.name);phase.setText(status.optString("phase","Ready"));message.setText(status.optString("message",""));
                    counters.setText("Verified moves: "+status.optInt("moves")+"  •  Removed: "+status.optInt("removed")+"\nPages scanned: "+status.optInt("pages")+"  •  Full scans: "+status.optInt("scans"));
                    journal.setText(status.optString("journal",""));lastUpdate.setText("Received "+java.text.DateFormat.getTimeInstance().format(new Date()));
                });
            }catch(Exception e){ui.post(()->{polling=false;if(!running||ep!=selected)return;
                if(e instanceof java.security.GeneralSecurityException){activeCode="";connection.setText("Pairing failed. Check the code in your organizer.");}
                else connection.setText("Connection interrupted. Retrying on the local network…");
            });}
        });
    }
    @Override protected void onResume(){super.onResume();running=true;startDiscovery();ui.post(refresh);}
    @Override protected void onPause(){super.onPause();running=false;ui.removeCallbacks(refresh);if(discovery!=null&&nsd!=null){try{nsd.stopServiceDiscovery(discovery);}catch(Exception ignored){}discovery=null;}pending.clear();queued.clear();}
    @Override protected void onDestroy(){worker.shutdownNow();super.onDestroy();}
}
