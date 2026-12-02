package com.chad.phoneserver.ui;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.*;
import android.view.WindowInsets;
import android.widget.*;
import com.chad.phoneserver.background.ServerService;
import com.chad.phoneserver.network.Addresses;
import com.chad.phoneserver.network.HttpServer;
import java.security.SecureRandom;
import java.util.*;

public final class MainActivity extends Activity {
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Map<String,Panel> panels=new LinkedHashMap<>();
    private LinearLayout content;
    private TextView summary;
    private boolean active;
    private static final int PICK_WEB=20,PICK_FILES=21;
    private static final int MUTED=0xffa9bcc6,ACCENT=0xff69e0b0;

    private final Runnable tick=new Runnable() {
        public void run() { if(active) { update(); handler.postDelayed(this,1000); } }
    };

    private final class Panel {
        String mode,folder="";
        TextView status,details,folderLabel;
        Spinner host;
        EditText port;
        Button start,stop,choose,refresh,clear;
        boolean api() { return mode.equals("api")||mode.equals("data"); }
    }

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        ScrollView scroll=new ScrollView(this);
        content=new LinearLayout(this); content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(20),dp(18),dp(20),dp(30)); scroll.addView(content);
        scroll.setOnApplyWindowInsetsListener((v,insets)-> {
            android.graphics.Insets i=insets.getInsets(WindowInsets.Type.systemBars());
            v.setPadding(i.left,i.top,i.right,i.bottom); return insets;
        });
        setContentView(scroll);
        text(content,"Phone Server",32,Color.WHITE);
        text(content,"Service control center • Run multiple services at once",16,MUTED);
        summary=text(content,"",22,ACCENT);
        button(content,"Stop all services",()->stopService(new Intent(this,ServerService.class)));
        button(content,"Allow notifications (optional)",()-> {
            if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED) requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},42);
            else toast("Notifications already available");
        });
        addPanel("web","Web server",8080,"Host HTML, CSS, JavaScript and other static website assets.");
        addPanel("files","File server",8081,"Browse a separate selected folder and download files. Read-only.");
        addPanel("api","API server",8082,"JSON status and echo endpoints. Send a Bearer token in Authorization.");
        addPanel("data","Data server",8083,"Persistent SQLite-backed JSON key/value API. No direct SQL access. 256 keys, up to 16 KiB per request.");
        text(content,"Network and background",23,Color.WHITE);
        text(content,"127.0.0.1 is phone-only. Select a private Wi-Fi/hotspot address to share on a trusted network. HTTP is not encrypted. API and data require an independent token even on this phone; LAN web/files use a generated password. No public tunnel. No wake lock or automatic restart. Android may stop services during sleep or battery restrictions.",14,MUTED);
        update();
    }

    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}

    private TextView text(LinearLayout parent,String value,int size,int color) {
        TextView view=new TextView(this); view.setText(value); view.setTextSize(size); view.setTextColor(color);
        view.setPadding(0,dp(6),0,dp(6)); parent.addView(view); return view;
    }

    private Button button(LinearLayout parent,String label,Runnable action) {
        Button b=new Button(this); b.setText(label); b.setAllCaps(false); b.setOnClickListener(v->action.run()); parent.addView(b,new LinearLayout.LayoutParams(-1,-2)); return b;
    }

    private void addPanel(String mode,String title,int defaultPort,String description) {
        Panel p=new Panel(); p.mode=mode; panels.put(mode,p);
        LinearLayout box=new LinearLayout(this); box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(14),dp(12),dp(14),dp(14)); box.setBackgroundColor(0xff1b2933);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2); lp.topMargin=dp(14); content.addView(box,lp);
        text(box,title,24,Color.WHITE); text(box,description,14,MUTED);
        p.status=text(box,"Stopped",18,ACCENT); p.details=text(box,"",15,Color.WHITE); p.details.setTextIsSelectable(true);
        if(!p.api()) {
            p.folder=getPreferences(MODE_PRIVATE).getString("folder_"+mode,mode.equals("web")?getPreferences(MODE_PRIVATE).getString("folder",""):"");
            p.folderLabel=text(box,"",14,MUTED); showFolder(p);
            p.choose=button(box,"Choose folder",()->pick(p));
            p.clear=button(box,"Clear folder selection",()->setFolder(p,""));
        }
        text(box,"Bind address",14,MUTED);
        p.host=new Spinner(this); box.addView(p.host); addresses(p);
        p.refresh=button(box,"Refresh addresses",()->addresses(p));
        text(box,"Port",14,MUTED); p.port=new EditText(this); p.port.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        p.port.setText(Integer.toString(getPreferences(MODE_PRIVATE).getInt("port_"+mode,defaultPort))); box.addView(p.port);
        p.start=button(box,"Start "+title,thisStart(p)); p.stop=button(box,"Stop "+title,()->sendStop(p));
        button(box,"Copy address",()->copy("Server address",ServerService.slots.get(mode).url));
        if(!p.api()) button(box,"Open in browser",()->open(ServerService.slots.get(mode).url));
        button(box,p.api()?"Copy API token":"Copy LAN login",()-> {
            String secret=ServerService.slots.get(mode).secret;
            if(secret.isEmpty()) {toast("No active credential");return;}
            copy("Server credentials",p.api()?secret:"Username: phone\nPassword: "+secret);
        });
        if(p.api()) button(box,"Show API instructions",()->instructions(p));
    }

    private Runnable thisStart(Panel p) { return ()->start(p); }
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    private void copy(String label,String value) {
        if(value.isEmpty()){toast("Start the service first");return;}
        getSystemService(android.content.ClipboardManager.class).setPrimaryClip(ClipData.newPlainText(label,value)); toast("Copied");
    }
    private void open(String url) {
        if(url.isEmpty()){toast("Start the service first");return;}
        try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)));}catch(ActivityNotFoundException e){toast("No browser available");}
    }
    private void addresses(Panel p) {
        ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,Addresses.choices());
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item); p.host.setAdapter(adapter); p.host.setSelection(0);
    }
    private void pick(Panel p) {
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try{startActivityForResult(i,p.mode.equals("web")?PICK_WEB:PICK_FILES);}catch(ActivityNotFoundException e){toast("Folder picker unavailable");}
    }
    @Override protected void onActivityResult(int code,int result,Intent data) {
        super.onActivityResult(code,result,data);
        if((code!=PICK_WEB&&code!=PICK_FILES)||result!=RESULT_OK||data==null||data.getData()==null)return;
        Panel p=panels.get(code==PICK_WEB?"web":"files");
        if(ServerService.slots.get(p.mode).busy())return;
        Uri uri=data.getData();
        try{getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);setFolder(p,uri.toString());}
        catch(SecurityException e){toast("Folder read permission not granted");}
    }
    private void setFolder(Panel p,String value) {
        String old=p.folder; p.folder=value;
        getPreferences(MODE_PRIVATE).edit().putString("folder_"+p.mode,value).remove("folder").apply();
        if(!old.isEmpty()&&!old.equals(value)&&panels.values().stream().noneMatch(x->old.equals(x.folder))) {
            try{getContentResolver().releasePersistableUriPermission(Uri.parse(old),Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(Exception ignored){}
        }
        showFolder(p);
    }
    private void showFolder(Panel p) {
        p.folderLabel.setText(p.folder.isEmpty()?(p.mode.equals("web")?"Built-in test page":"No folder selected"):Uri.parse(p.folder).getLastPathSegment());
    }
    private void start(Panel p) {
        if(ServerService.slots.get(p.mode).busy())return;
        int port;
        try{port=Integer.parseInt(p.port.getText().toString());}catch(Exception e){toast("Enter a port from 1024 to 65535");return;}
        if(port<1024||port>65535){toast("Enter a port from 1024 to 65535");return;}
        if(p.mode.equals("files")&&p.folder.isEmpty()){toast("Choose a folder first");return;}
        String host=String.valueOf(p.host.getSelectedItem());
        if(!Addresses.choices().contains(host)){toast("Address changed; refresh addresses");return;}
        if(!host.equals("127.0.0.1")) new AlertDialog.Builder(this).setTitle("Enable LAN access?").setMessage("This service will be reachable on the selected network. HTTP does not encrypt credentials or content. Only use trusted networks and non-sensitive data.").setNegativeButton("Cancel",null).setPositiveButton("Start",(d,w)->launch(p,host,port)).show();
        else launch(p,host,port);
    }
    private void launch(Panel p,String host,int port) {
        String secret="";
        if(p.api()||!host.equals("127.0.0.1")){byte[] random=new byte[24];new SecureRandom().nextBytes(random);secret=Base64.getUrlEncoder().withoutPadding().encodeToString(random);}
        Intent i=new Intent(this,ServerService.class).setAction(ServerService.START).putExtra("mode",p.mode).putExtra("host",host).putExtra("port",port).putExtra("folder",p.folder).putExtra("secret",secret);
        try{startForegroundService(i);p.start.setEnabled(false);getPreferences(MODE_PRIVATE).edit().putInt("port_"+p.mode,port).apply();}
        catch(RuntimeException e){toast("Could not start: "+e.getMessage());}
    }
    private void sendStop(Panel p) {
        try{startService(new Intent(this,ServerService.class).setAction(ServerService.STOP).putExtra("mode",p.mode));}catch(RuntimeException e){toast("Could not stop service");}
    }
    private void instructions(Panel p) {
        String endpoints=p.mode.equals("api")?"GET /status\nPOST /echo with a JSON object":"GET /status\nGET /data/mykey\nPUT /data/mykey with a JSON object\nDELETE /data/mykey";
        new AlertDialog.Builder(this).setTitle("HTTP API").setMessage("Authorization: Bearer <your copied token>\nContent-Type: application/json for POST or PUT\n\n"+endpoints+"\n\nNo browser cross-origin access. Use an HTTP client.").setPositiveButton("Close",null).show();
    }
    private void update() {
        int count=0;
        for(Panel p:panels.values()) {
            ServerService.Slot slot=ServerService.slots.get(p.mode);
            boolean busy=slot.busy(); if(busy)count++;
            p.status.setText(slot.status);
            HttpServer server=slot.server;
            String value=server==null?"":slot.url+"\nRequests: "+server.requests.get()+" • Payload: "+server.bytes.get()+" bytes";
            if(!slot.secret.isEmpty())value+="\n"+(p.api()?"Token: ":"Username: phone\nPassword: ")+slot.secret;
            p.details.setText(value);
            p.start.setEnabled(!busy);p.stop.setEnabled(busy);p.host.setEnabled(!busy);p.port.setEnabled(!busy);p.refresh.setEnabled(!busy);
            if(p.choose!=null){p.choose.setEnabled(!busy);p.clear.setEnabled(!busy);}
        }
        summary.setText(count+" / 4 services active or starting");
    }
    @Override protected void onResume(){super.onResume();active=true;handler.removeCallbacks(tick);handler.post(tick);}
    @Override protected void onPause(){active=false;handler.removeCallbacks(tick);super.onPause();}
}
