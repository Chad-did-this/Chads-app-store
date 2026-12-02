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
    private LinearLayout content;
    private TextView state, address, statistics, folderLabel, secretLabel;
    private EditText port;
    private Spinner host;
    private Button start, stop, choose, clear, refresh;
    private String folder="";
    private String requestedPassword="";
    private boolean active;
    private static final int PICK=20;

    private final Runnable tick=new Runnable() {
        public void run() { if(active) { update(); handler.postDelayed(this,1000); } }
    };

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        folder=getPreferences(MODE_PRIVATE).getString("folder","");
        ScrollView scroll=new ScrollView(this);
        content=new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(22),dp(18),dp(22),dp(30));
        scroll.addView(content);
        scroll.setOnApplyWindowInsetsListener((v,insets)-> {
            android.graphics.Insets i=insets.getInsets(WindowInsets.Type.systemBars());
            v.setPadding(i.left,i.top,i.right,i.bottom); return insets;
        });
        setContentView(scroll);
        text("Phone Server",32,Color.WHITE);
        text("Host files and static websites directly from Android.",16,0xffa9bcc6);
        state=text("Stopped",24,0xff69e0b0);
        address=text("",20,Color.WHITE);
        address.setTextIsSelectable(true);
        statistics=text("",15,0xffa9bcc6);
        button("Copy server address",()->copy("Server address",ServerService.url));
        button("Open server in browser",()-> {
            if(ServerService.url.isEmpty()) return;
            try { startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(ServerService.url))); } catch(ActivityNotFoundException e) { toast("No browser available"); }
        });
        text("Hosted folder",22,Color.WHITE);
        folderLabel=text("",15,0xffa9bcc6);
        showFolder();
        choose=button("Choose website or file folder",this::pick);
        clear=button("Use built-in test page",()->setFolder(""));
        text("Network",22,Color.WHITE);
        host=new Spinner(this);
        content.addView(host);
        populateAddresses();
        refresh=button("Refresh local addresses",this::populateAddresses);
        text("Port",15,Color.WHITE);
        port=new EditText(this);
        port.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        port.setText("8080");
        content.addView(port);
        text("127.0.0.1 = this phone only. Other listed addresses allow nearby network devices. LAN mode uses a fresh password but plain HTTP is not encrypted. Use only a trusted network. No internet exposure or port forwarding is configured.",14,0xffa9bcc6);
        secretLabel=text("",15,0xffffd58a);
        secretLabel.setTextIsSelectable(true);
        start=button("Start server",this::start);
        stop=button("Stop server",()->stopService(new Intent(this,ServerService.class)));
        button("Copy LAN login",()-> {
            if(!ServerService.password.isEmpty()) copy("LAN login","Username: phone\nPassword: "+ServerService.password);
        });
        button("Allow notification (optional)",()-> {
            if(Build.VERSION.SDK_INT>=33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED) requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},42);
            else toast("Notifications already available");
        });
        text("Background operation",22,Color.WHITE);
        text("The server uses a foreground service with a stop notification. It can continue when you switch apps. Android may stop it under battery restrictions, force-stop or reboot. No wake lock is held, so sleep can interrupt access. Selected files are served read-only; dotfiles are excluded.",14,0xffa9bcc6);
        update();
    }

    private int dp(int x){return Math.round(x*getResources().getDisplayMetrics().density);}

    private TextView text(String value,int size,int color) {
        TextView view=new TextView(this);
        view.setText(value); view.setTextSize(size); view.setTextColor(color);
        view.setPadding(0,dp(8),0,dp(8)); content.addView(view); return view;
    }

    private Button button(String label,Runnable action) {
        Button b=new Button(this);
        b.setText(label); b.setAllCaps(false); b.setOnClickListener(v->action.run()); content.addView(b,new LinearLayout.LayoutParams(-1,-2)); return b;
    }

    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}

    private void copy(String label,String value) {
        if(value.isEmpty()) { toast("Start the server first"); return; }
        getSystemService(android.content.ClipboardManager.class).setPrimaryClip(ClipData.newPlainText(label,value)); toast("Copied");
    }

    private void populateAddresses() {
        List<String> choices=Addresses.choices();
        ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,choices);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        host.setAdapter(adapter);
        host.setSelection(0);
    }

    private void pick() {
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try { startActivityForResult(i,PICK); } catch(ActivityNotFoundException e){toast("Folder picker unavailable");}
    }

    @Override protected void onActivityResult(int code,int result,Intent data) {
        super.onActivityResult(code,result,data);
        if(code!=PICK || result!=RESULT_OK || data==null || data.getData()==null) return;
        Uri uri=data.getData();
        try {
            getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);
            setFolder(uri.toString());
        } catch(SecurityException e) { toast("Folder read permission was not granted"); }
    }

    private void setFolder(String value) {
        if(!folder.isEmpty()&&!folder.equals(value)) {
            try { getContentResolver().releasePersistableUriPermission(Uri.parse(folder),Intent.FLAG_GRANT_READ_URI_PERMISSION); } catch(Exception ignored){}
        }
        folder=value;
        getPreferences(MODE_PRIVATE).edit().putString("folder",folder).apply();
        showFolder();
    }

    private void showFolder() {
        folderLabel.setText(folder.isEmpty()?"Built-in test page":Uri.parse(folder).getLastPathSegment());
    }

    private void start() {
        int number;
        try { number=Integer.parseInt(port.getText().toString()); } catch(Exception e) { toast("Enter a port from 1024 to 65535"); return; }
        if(number<1024||number>65535) { toast("Enter a port from 1024 to 65535"); return; }
        String ip=String.valueOf(host.getSelectedItem());
        if(!Addresses.choices().contains(ip)) { toast("Address changed; refresh the list"); return; }
        if(!ip.equals("127.0.0.1")) {
            new AlertDialog.Builder(this).setTitle("Allow local network access?").setMessage("The chosen folder and its subfolders will be readable by authenticated devices on this network. HTTP does not encrypt the password or files. Do not use on public Wi-Fi or host confidential files.").setNegativeButton("Cancel",null).setPositiveButton("Start LAN server",(d,w)->launch(ip,number)).show();
        } else launch(ip,number);
    }

    private void launch(String ip,int number) {
        if(ip.equals("127.0.0.1")) requestedPassword="";
        else {
            byte[] random=new byte[18]; new SecureRandom().nextBytes(random);
            requestedPassword=Base64.getUrlEncoder().withoutPadding().encodeToString(random);
        }
        Intent i=new Intent(this,ServerService.class).setAction(ServerService.START).putExtra("host",ip).putExtra("port",number).putExtra("folder",folder).putExtra("password",requestedPassword);
        try { startForegroundService(i); start.setEnabled(false); }
        catch(RuntimeException e) { toast("Could not start: "+e.getMessage()); }
    }

    private void update() {
        String status=ServerService.status;
        boolean running=status.equals("Running"), busy=running||status.equals("Starting");
        state.setText(status);
        address.setText(running?ServerService.url:"No active address");
        HttpServer server=ServerService.server;
        statistics.setText(server==null?"":"Requests: "+server.requests.get()+"  •  Payload sent: "+server.bytes.get()+" bytes");
        secretLabel.setText(running&&!ServerService.password.isEmpty()?"LAN username: phone\nPassword: "+ServerService.password:"");
        start.setEnabled(!busy); stop.setEnabled(busy);
        choose.setEnabled(!busy); clear.setEnabled(!busy); host.setEnabled(!busy); port.setEnabled(!busy); refresh.setEnabled(!busy);
    }

    @Override protected void onResume() { super.onResume(); active=true; handler.removeCallbacks(tick); handler.post(tick); }
    @Override protected void onPause() { active=false; handler.removeCallbacks(tick); super.onPause(); }
}
