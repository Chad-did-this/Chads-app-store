package com.sett.sandboxserver;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.nio.charset.StandardCharsets;
import java.text.DateFormat;
import java.util.*;

public final class MainActivity extends Activity {
    private static final int BG=0xff0f1520, PANEL=0xff1b2635, PANEL2=0xff222f40,
            TEXT=0xffedf3f8, MUTED=0xffaab9c9, TEAL=0xff72ead0, DARK=0xff102a26, RED=0xffff9f9b;
    private static final String[] TABS={"Server","Files","Activity","Details"};
    private Store store;
    private FrameLayout body;
    private TextView headerState, ribbonTitle, ribbonLast;
    private final Button[] navigation = new Button[TABS.length];
    private int tab;
    private TextView serverStatus, tunnelStatus, publicAddress, activityCounts, connectionCounts;
    private Button copyLink, stopAll, stopPublic, startPublic, startLocal, startDirect;
    private LinearLayout eventList;
    private long eventRevision = -1;
    private RequestLog renderedLog;
    private EditText filenameInput, contentInput;
    private boolean editing, existingFile, isShared;
    private String editorName="", editorText="", originalText="", originalName="";
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        @Override public void run() { refreshLive(); handler.postDelayed(this, 1000); }
    };

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        try { store=new Store(getFilesDir().toPath()); }
        catch (Exception e) { toast("Could not open the app's private files."); finish(); return; }
        if (saved!=null) {
            tab=Math.max(0,Math.min(3,saved.getInt("tab")));
            editing=saved.getBoolean("editing");
            existingFile=saved.getBoolean("existingFile");
            isShared=saved.getBoolean("isShared");
            editorName=saved.getString("editorName","");
            editorText=saved.getString("editorText","");
            originalName=saved.getString("originalName","");
            originalText=saved.getString("originalText","");
        }
        LinearLayout root=vertical();
        root.setBackgroundColor(BG);
        root.setPadding(dp(14),dp(12),dp(14),dp(8));
        setContentView(root);
        if(Build.VERSION.SDK_INT>=30) {
            root.setOnApplyWindowInsetsListener((v,insets)->{
                android.graphics.Insets bars=insets.getInsets(WindowInsets.Type.systemBars());
                root.setPadding(bars.left+dp(14),bars.top+dp(12),bars.right+dp(14),bars.bottom+dp(8));
                return insets;
            });
            root.requestApplyInsets();
        }

        LinearLayout header=horizontal();
        TextView app=text("Sandbox Server",23,TEXT,true);
        header.addView(app,new LinearLayout.LayoutParams(0,-2,1));
        headerState=text("Offline",13,MUTED,true);
        headerState.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
        header.addView(headerState,new LinearLayout.LayoutParams(-2,-1));
        root.addView(header,full(-2));
        space(root,10);

        LinearLayout activityRibbon=vertical();
        activityRibbon.setBackground(rounded(PANEL2,14));
        activityRibbon.setPadding(dp(13),dp(10),dp(13),dp(10));
        ribbonTitle=text("Activity · 0 requests",14,TEAL,true);
        ribbonLast=text("No requests yet",13,MUTED,false);
        activityRibbon.addView(ribbonTitle,full(-2)); space(activityRibbon,3);
        activityRibbon.addView(ribbonLast,full(-2));
        activityRibbon.setContentDescription("Server request activity. Tap for history.");
        activityRibbon.setClickable(true); activityRibbon.setFocusable(true);
        activityRibbon.setOnClickListener(v->switchTab(2));
        root.addView(activityRibbon,full(-2));
        space(root,10);

        body=new FrameLayout(this);
        root.addView(body,new LinearLayout.LayoutParams(-1,0,1));
        space(root,7);
        LinearLayout nav=horizontal();
        nav.setBackground(rounded(PANEL,14));
        nav.setPadding(dp(4),dp(4),dp(4),dp(4));
        for(int i=0;i<TABS.length;i++) {
            final int index=i;
            Button b=button(TABS[i],false,v->switchTab(index));
            b.setTextSize(12); b.setMinHeight(dp(44));
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(48),1);
            p.setMargins(dp(2),0,dp(2),0);
            nav.addView(b,p); navigation[i]=b;
        }
        root.addView(nav,full(-2));
        renderTab();
    }

    private void switchTab(int next) {
        if(tab==next) return;
        captureEditor();
        tab=next;
        renderTab();
    }

    private void renderTab() {
        body.removeAllViews();
        serverStatus=tunnelStatus=publicAddress=activityCounts=connectionCounts=null;
        copyLink=stopAll=stopPublic=startPublic=startLocal=startDirect=null; eventList=null; filenameInput=contentInput=null;
        renderedLog=null; eventRevision=-1;
        for(int i=0;i<navigation.length;i++) {
            navigation[i].setBackground(rounded(i==tab?TEAL:PANEL,10));
            navigation[i].setTextColor(i==tab?DARK:MUTED);
            navigation[i].setSelected(i==tab);
        }
        switch(tab) {
            case 0 -> renderServer();
            case 1 -> { if(editing) renderEditor(); else renderFiles(); }
            case 2 -> renderActivity();
            case 3 -> renderDetails();
        }
        refreshLive();
    }

    private LinearLayout page() {
        ScrollView sc=new ScrollView(this);
        sc.setFillViewport(false); sc.setClipToPadding(false);
        LinearLayout content=vertical(); content.setPadding(0,0,0,dp(8));
        sc.addView(content,new ScrollView.LayoutParams(-1,-2));
        body.addView(sc,new FrameLayout.LayoutParams(-1,-1));
        return content;
    }

    private void renderServer() {
        LinearLayout p=page();
        LinearLayout card=card(p);
        textInto(card,"Server status",14,MUTED,true);
        serverStatus=text("Offline",26,TEXT,true); card.addView(serverStatus,full(-2)); space(card,12);
        startDirect=addButton(card,"Start direct hosting",true,v->startDirectServer());
        textInto(card,"No tunnel. Requires a public IP and inbound access from your internet provider.",12,MUTED,false);
        startPublic=addButton(card,"Start Cloudflare tunnel (optional)",false,v->startServer(true));
        LinearLayout localActions=horizontal();
        startLocal=button("Start local",false,v->startServer(false));
        stopAll=button("Stop all",false,v->stopEverything());
        localActions.addView(startLocal,weighted());localActions.addView(stopAll,weighted());
        card.addView(localActions,full(-2));
        LinearLayout linkCard=card(p);
        textInto(linkCard,"Public address",16,TEXT,true);
        tunnelStatus=text("Public access off",13,MUTED,false);
        linkCard.addView(tunnelStatus,full(-2)); space(linkCard,7);
        publicAddress=text("No public link yet",17,TEAL,true);
        publicAddress.setTextIsSelectable(true); linkCard.addView(publicAddress,full(-2)); space(linkCard,10);
        LinearLayout controls=horizontal();
        copyLink=button("Copy link",true,v->{
            String direct=ServerService.directUrl();
            if(!direct.isEmpty()) {
                ClipboardManager clipboard=(ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
                clipboard.setPrimaryClip(ClipData.newPlainText("Direct server address",direct)); toast("Direct address copied");
                return;
            }
            String verified=ServerService.tunnel.verifiedUrl();
            String url=verified.isEmpty()?ServerService.tunnel.assignedUrl():verified;
            if(url.isEmpty()) { toast("Cloudflare has not assigned a public address yet."); return; }
            ClipboardManager clipboard=(ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
            clipboard.setPrimaryClip(ClipData.newPlainText("Public server link",url)); toast(verified.isEmpty()?"Pending link copied (not verified)":"Public link copied");
        });
        stopPublic=button("Stop tunnel",false,v->{ServerService.tunnel.stop();refreshLive();});
        controls.addView(copyLink,weighted()); controls.addView(stopPublic,weighted());
        linkCard.addView(controls,full(-2));
        LinearLayout info=card(p);
        textInto(info,"Local address",13,MUTED,true);
        textInto(info,"HTTP port 8787",18,TEXT,true);
        textInto(info,"Test the direct link from a different internet connection. If no public IP is available or the link cannot be reached, your internet provider may block inbound access. Direct traffic is unencrypted HTTP.",13,MUTED,false);
    }

    private void renderFiles() {
        LinearLayout p=page();
        LinearLayout titleRow=horizontal();
        TextView title=text("My files",22,TEXT,true);
        titleRow.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        Button create=button("+ New file",true,v->openNewFile());
        titleRow.addView(create,new LinearLayout.LayoutParams(-2,dp(44))); p.addView(titleRow,full(-2));
        textInto(p,"Only files marked Public can be read or downloaded by visitors.",13,MUTED,false); space(p,10);
        try {
            Set<String> shared=new HashSet<>(store.publicNames());
            SortedSet<String> names=new TreeSet<>(store.draftNames()); names.addAll(shared);
            if(names.isEmpty()) {
                LinearLayout empty=card(p);
                textInto(empty,"No files yet",18,TEXT,true);
                textInto(empty,"Create a file here. It stays private until you make it public.",14,MUTED,false);
            }
            for(String name:names) {
                LinearLayout item=card(p);
                LinearLayout row=horizontal();
                TextView label=text(name,17,TEXT,true);
                row.addView(label,new LinearLayout.LayoutParams(0,-2,1));
                TextView visibility=text(shared.contains(name)?"Public":"Only me",12,shared.contains(name)?TEAL:MUTED,true);
                row.addView(visibility,new LinearLayout.LayoutParams(-2,-2));
                item.addView(row,full(-2));
                Button open=button("Open file",false,v->openFile(name));
                item.addView(open,full(dp(42)));
            }
        } catch(Exception e) { textInto(p,"Couldn't load files.",14,RED,false); }
    }

    private void openNewFile() {
        editing=true; existingFile=false; isShared=false; editorName=""; editorText="";
        originalName=""; originalText=""; renderTab();
    }
    private void openFile(String name) {
        try {
            isShared=store.publicNames().contains(name);
            byte[] bytes=store.draftNames().contains(name)?store.draft(name):store.publicFile(name);
            editorName=name; editorText=new String(bytes,StandardCharsets.UTF_8);
            originalText=editorText; originalName=name; editing=true; existingFile=true; renderTab();
        } catch(Exception e) { toast("Couldn't open that file."); }
    }
    private void renderEditor() {
        LinearLayout p=vertical();
        body.addView(p,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout heading=horizontal();
        Button back=button("‹ Files",false,v->leaveEditor());
        heading.addView(back,new LinearLayout.LayoutParams(-2,dp(42)));
        TextView visibility=text(isShared?"Public file":"Private file",14,isShared?TEAL:MUTED,true);
        visibility.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
        heading.addView(visibility,new LinearLayout.LayoutParams(0,dp(42),1)); p.addView(heading,full(-2));
        space(p,7);
        filenameInput=new EditText(this);
        filenameInput.setSingleLine(true); filenameInput.setTextColor(TEXT); filenameInput.setHintTextColor(MUTED);
        filenameInput.setTextSize(16); filenameInput.setHint("Filename (example: welcome.txt)");
        filenameInput.setText(editorName); filenameInput.setPadding(dp(12),dp(6),dp(12),dp(6));
        filenameInput.setBackground(rounded(PANEL,11)); filenameInput.setEnabled(!existingFile);
        p.addView(filenameInput,full(dp(46))); space(p,6);
        contentInput=new EditText(this);
        contentInput.setTextColor(TEXT); contentInput.setHintTextColor(MUTED);
        contentInput.setTextSize(15); contentInput.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        contentInput.setGravity(Gravity.TOP|Gravity.START); contentInput.setHint("Write your file contents"); contentInput.setText(editorText);
        contentInput.setPadding(dp(12),dp(10),dp(12),dp(10)); contentInput.setBackground(rounded(PANEL,11));
        p.addView(contentInput,new LinearLayout.LayoutParams(-1,0,1)); space(p,6);
        addButton(p,isShared?"Save & update public file":"Save file",true,v->saveFile(isShared,false));
        if(isShared) {
            twoButtons(p,"Make private",v->makePrivate(),"Delete",v->deleteFile());
        } else {
            twoButtons(p,"Make public",v->new AlertDialog.Builder(this).setTitle("Make this file public?")
                    .setMessage("Anyone with your public link can read or download this file.").setNegativeButton("Cancel",null)
                    .setPositiveButton("Make public",(d,w)->saveFile(true,true)).show(),
                    existingFile?"Delete":"Cancel",v->{if(existingFile)deleteFile();else leaveEditor();});
        }
    }
    private void captureEditor() {
        if(filenameInput!=null && contentInput!=null) {
            editorName=filenameInput.getText().toString().trim(); editorText=contentInput.getText().toString();
        }
    }
    private void leaveEditor() {
        captureEditor();
        if(!editorName.equals(originalName)||!editorText.equals(originalText)) {
            new AlertDialog.Builder(this).setTitle("Discard unsaved changes?").setNegativeButton("Keep editing",null)
                    .setPositiveButton("Discard",(d,w)->closeEditor()).show();
        } else closeEditor();
    }
    private void closeEditor() { editing=false; editorText="";editorName=""; renderTab(); }
    private void saveFile(boolean publish,boolean leave) {
        captureEditor();
        if(!Store.validName(editorName)) { toast("Use letters, numbers, dots, underscores or hyphens in the filename."); return; }
        try {
            if(!existingFile && (store.draftNames().contains(editorName)||store.publicNames().contains(editorName))) {
                toast("That filename already exists. Open it from My files."); return;
            }
            store.saveDraft(editorName,editorText.getBytes(StandardCharsets.UTF_8));
            if(publish) store.publish(editorName);
            existingFile=true; isShared=publish; originalName=editorName; originalText=editorText;
            toast(publish?"Public file saved":"File saved privately");
            if(leave) closeEditor(); else renderTab();
        } catch(Exception e) { toast("Couldn't save. Check the 1 MB file size and file limit."); }
    }
    private void makePrivate() {
        captureEditor();
        try {
            store.saveDraft(editorName,editorText.getBytes(StandardCharsets.UTF_8));
            store.unpublish(editorName); isShared=false; originalText=editorText; originalName=editorName;
            toast("File is now private"); renderTab();
        } catch(Exception e) { toast("Couldn't make the file private."); }
    }
    private void deleteFile() {
        captureEditor();
        new AlertDialog.Builder(this).setTitle("Delete "+editorName+"?")
                .setMessage("This removes your file and its public copy, if any.")
                .setNegativeButton("Cancel",null).setPositiveButton("Delete",(d,w)->{
                    try { store.unpublish(editorName); store.deleteDraft(editorName); toast("File deleted"); closeEditor(); }
                    catch(Exception e) { toast("Couldn't delete the file."); }
                }).show();
    }

    private void renderActivity() {
        LinearLayout p=page();
        textInto(p,"Server activity",22,TEXT,true);
        LinearLayout summary=card(p);
        activityCounts=text("",18,TEXT,true); summary.addView(activityCounts,full(-2)); space(summary,5);
        connectionCounts=text("",13,MUTED,false); summary.addView(connectionCounts,full(-2));
        textInto(p,"Recent requests",17,TEXT,true);
        textInto(p,"Latest 100 this session. Automatic link checks are counted separately.",12,MUTED,false);
        space(p,8);
        eventList=vertical(); p.addView(eventList,full(-2));
    }
    private void updateEvents(RequestLog log,RequestLog.Snapshot s) {
        if(eventList==null || (renderedLog==log && eventRevision==s.revision())) return;
        renderedLog=log;eventRevision=s.revision(); eventList.removeAllViews();
        if(s.events().isEmpty()) {
            LinearLayout empty=card(eventList); textInto(empty,"No requests yet",15,TEXT,true);
            textInto(empty,"Requests will appear here when they reach the server.",13,MUTED,false);return;
        }
        DateFormat formatter=DateFormat.getTimeInstance(DateFormat.MEDIUM);
        for(RequestLog.Event e:s.events()) {
            LinearLayout item=card(eventList);
            LinearLayout row=horizontal();
            row.addView(text(e.operation(),15,TEXT,true),new LinearLayout.LayoutParams(0,-2,1));
            row.addView(text(e.outcome(),13,e.status()==200?TEAL:RED,true),new LinearLayout.LayoutParams(-2,-2));
            item.addView(row,full(-2));space(item,5);
            textInto(item,formatter.format(new Date(e.atMillis()))+"  ·  "+e.source()+"  ·  HTTP "+e.status(),12,MUTED,false);
        }
    }

    private void renderDetails() {
        LinearLayout p=page();
        textInto(p,"Server details",22,TEXT,true);
        LinearLayout network=card(p); textInto(network,"HTTP · Port 8787",16,TEXT,true);
        textInto(network,"Direct mode binds to an eligible upstream IP. Local and tunnel modes bind to 127.0.0.1.",13,MUTED,false);
        textInto(network,"Direct hosting requires inbound access from the internet provider. IPv6 addresses require IPv6 on the visitor's connection. Direct HTTP is not encrypted; addresses may change.",13,MUTED,false);
        LinearLayout commands=card(p); textInto(commands,"Allowed public operations",17,TEXT,true);
        textInto(commands,"Check status   GET /status\nList files   GET /files\nRead file   GET /read?name=FILE\nDownload file   GET /download?name=FILE",14,TEXT,false);
        textInto(commands,"All other commands are rejected. No public upload, editing, deletion or server control.",13,MUTED,false);
        LinearLayout limits=card(p); textInto(limits,"Limits",17,TEXT,true);
        textInto(limits,"60 requests/minute · 10 client connections\n1 MB/file · 50 private and 50 published files\nAbout 1 Mbps maximum response payload",14,TEXT,false);
        textInto(limits,"Traffic uses your internet data. Direct IPs may change when your connection changes; a tunnel URL can change when the tunnel restarts.",13,MUTED,false);
        LinearLayout privacy=card(p); textInto(privacy,"Storage and privacy",17,TEXT,true);
        textInto(privacy,"Files are stored inside this app. No shared phone storage, hotspot controls or public shell. Visitor IPs and filenames are not stored in the activity log.",13,MUTED,false);
        textInto(privacy,"Activity is session history, not a count of unique people. Tunnel labels use forwarded request headers.",12,MUTED,false);
    }

    private void startDirectServer() {
        if (ServerService.server != null) { toast("Stop the current server first."); return; }
        List<String> addresses=DirectNetwork.candidates(this);
        String ipv4="",ipv6="";
        for(String address:addresses) {
            if(address.contains(":")) { if(ipv6.isEmpty()) ipv6=address; }
            else if(ipv4.isEmpty()) ipv4=address;
        }
        if(!ipv4.isEmpty()&&!ipv6.isEmpty()) {
            final String[] choices={ipv4,ipv6};
            new AlertDialog.Builder(this).setTitle("Direct address")
                    .setItems(new String[]{"IPv4 · "+ipv4,"IPv6 · "+ipv6},(d,i)->launchDirect(choices[i])).show();
        } else launchDirect(addresses.isEmpty()?"":addresses.get(0));
    }
    private void launchDirect(String host) {
        if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},1);
        try { startForegroundService(new Intent(this,ServerService.class).setAction(ServerService.START_DIRECT).putExtra("directHost",host)); }
        catch(RuntimeException e) { toast("Android refused to start direct hosting."); }
        refreshLive();
    }
    private void startServer(boolean publicAccess) {
        if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},1);
        try { Intent intent=new Intent(this,ServerService.class); if(publicAccess)intent.setAction(ServerService.START_PUBLIC);
            startForegroundService(intent); }
        catch(RuntimeException e) { toast("Android refused to start the server."); }
        refreshLive();
    }
    private void stopEverything() { stopService(new Intent(this,ServerService.class)); refreshLive(); }
    private void refreshLive() {
        if(ribbonTitle==null) return;
        RequestLog log=ServerService.activity;
        RequestLog.Snapshot s=log.snapshot();
        boolean running=ServerService.server!=null;
        String url=ServerService.tunnel.verifiedUrl();
        String direct=ServerService.directUrl();
        String publicState=ServerService.publicStatus();
        headerState.setText(!direct.isEmpty()?"Direct listening":!url.isEmpty()?"Public online":running?"Local online":"Offline");
        headerState.setTextColor(running?TEAL:MUTED);
        RequestLog.Event latest=s.latest();
        long age=latest==null?Long.MAX_VALUE:Math.max(0,System.currentTimeMillis()-latest.atMillis());
        ribbonTitle.setText((running&&age<10000?"●  ":"")+"Activity  ·  "+s.requests()+" requests  ·  "+s.rejected()+" rejected");
        ribbonTitle.setTextColor(running&&age<10000?TEAL:TEXT);
        ribbonLast.setText(latest==null?(running?"Waiting for requests":"No requests yet")
                :latest.operation()+" · "+latest.outcome()+" · "+ago(age));
        if(serverStatus!=null) {
            serverStatus.setText(!url.isEmpty()?"Public online":ServerService.state);
            serverStatus.setTextColor(running?TEAL:TEXT);
            tunnelStatus.setText(publicState);
            String pending=ServerService.tunnel.assignedUrl();
            publicAddress.setText(!direct.isEmpty()?direct:!url.isEmpty()?url:pending.isEmpty()?"No public address yet":"Pending verification:\n"+pending);
            copyLink.setText(direct.isEmpty()&&url.isEmpty()&&!pending.isEmpty()?"Copy pending link":"Copy link");
            boolean tunnelRunning=ServerService.tunnel.isRunning();
            startDirect.setText(direct.isEmpty()?"Start direct hosting":"Direct hosting running");
            startPublic.setText(!url.isEmpty()?"Tunnel running":tunnelRunning?"Connecting…":"Start Cloudflare tunnel (optional)");
            available(startDirect,!running);
            available(startPublic,direct.isEmpty()&&!tunnelRunning);
            available(startLocal,!running);
            available(copyLink,!direct.isEmpty()||!url.isEmpty()||!pending.isEmpty()); available(stopAll,running);
            available(stopPublic,direct.isEmpty()&&running&&!publicState.equals("Public access off"));
        }
        if(activityCounts!=null) {
            activityCounts.setText(s.requests()+" requests  ·  "+s.allowed()+" allowed  ·  "+s.rejected()+" rejected");
            connectionCounts.setText(s.activeSockets()+" active connections · "+s.connections()+" opened\n"
                    +s.checks()+" automatic checks · "+s.refusedSockets()+" connections refused");
            updateEvents(log,s);
        }
    }
    private String ago(long ms) {
        long seconds=ms/1000;
        if(seconds<5)return "just now";if(seconds<60)return seconds+"s ago";
        if(seconds<3600)return (seconds/60)+"m ago";return (seconds/3600)+"h ago";
    }
    @Override protected void onStart() { super.onStart(); handler.post(tick); }
    @Override protected void onStop() { captureEditor();handler.removeCallbacks(tick);super.onStop(); }
    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);captureEditor();out.putInt("tab",tab);out.putBoolean("editing",editing);
        out.putBoolean("existingFile",existingFile);out.putBoolean("isShared",isShared);out.putString("editorName",editorName);
        // File contents may approach 1 MiB; avoid a large Android saved-state transaction.
        if(editorText.length()<64000){out.putString("editorText",editorText);out.putString("originalText",originalText);}
        else {out.putBoolean("editing",false);}
        out.putString("originalName",originalName);
    }
    private void available(Button button,boolean enabled) { button.setEnabled(enabled);button.setAlpha(enabled?1f:0.55f); }
    private LinearLayout vertical() { LinearLayout x=new LinearLayout(this);x.setOrientation(LinearLayout.VERTICAL);return x; }
    private LinearLayout horizontal() { LinearLayout x=new LinearLayout(this);x.setOrientation(LinearLayout.HORIZONTAL);x.setGravity(Gravity.CENTER_VERTICAL);return x; }
    private GradientDrawable rounded(int color,int radius) { GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d; }
    private TextView text(String value,int size,int color,boolean bold) {
        TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setTextColor(color);
        if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);t.setIncludeFontPadding(true);return t;
    }
    private void textInto(LinearLayout parent,String value,int size,int color,boolean bold) { parent.addView(text(value,size,color,bold),full(-2));space(parent,5); }
    private LinearLayout card(LinearLayout parent) {
        LinearLayout c=vertical();c.setBackground(rounded(PANEL,15));c.setPadding(dp(13),dp(12),dp(13),dp(10));
        LinearLayout.LayoutParams params=full(-2);params.bottomMargin=dp(10);parent.addView(c,params);return c;
    }
    private Button button(String label,boolean primary,View.OnClickListener click) {
        Button b=new Button(this);b.setText(label);b.setAllCaps(false);b.setTextSize(14);b.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        b.setMinHeight(dp(42));b.setMinimumHeight(dp(42));b.setMinWidth(0);b.setPadding(dp(7),0,dp(7),0);
        b.setBackground(rounded(primary?TEAL:PANEL2,10));b.setTextColor(primary?DARK:TEXT);b.setOnClickListener(click);
        return b;
    }
    private Button addButton(LinearLayout p,String label,boolean primary,View.OnClickListener click) {
        Button b=button(label,primary,click);p.addView(b,full(dp(46)));space(p,6);return b;
    }
    private void twoButtons(LinearLayout p,String a,View.OnClickListener ca,String b,View.OnClickListener cb) {
        LinearLayout row=horizontal();row.addView(button(a,false,ca),weighted());row.addView(button(b,false,cb),weighted());p.addView(row,full(-2));
    }
    private LinearLayout.LayoutParams full(int height) { return new LinearLayout.LayoutParams(-1,height); }
    private LinearLayout.LayoutParams weighted() { LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(44),1);p.setMargins(dp(2),0,dp(2),0);return p; }
    private void space(LinearLayout p,int h) { p.addView(new View(this),full(dp(h))); }
    private int dp(int value){return Math.round(value*getResources().getDisplayMetrics().density);}
    private void toast(String value){Toast.makeText(this,value,Toast.LENGTH_SHORT).show();}
}
