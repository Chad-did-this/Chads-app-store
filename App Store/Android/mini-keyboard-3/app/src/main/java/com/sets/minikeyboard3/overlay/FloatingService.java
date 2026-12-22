package com.sets.minikeyboard3.overlay;
import android.app.*;
import android.content.*;
import android.content.res.Configuration;
import android.graphics.*;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import com.sets.minikeyboard3.SetupActivity;
import com.sets.minikeyboard3.art.ShadowArt;
import com.sets.minikeyboard3.gesture.Gestures;
import com.sets.minikeyboard3.panels.Panels;

public class FloatingService extends Service {
    private WindowManager wm; private WindowManager.LayoutParams lp;
    private LinearLayout root; private FrameLayout header; private LinearLayout panel;
    private Art art; private Panels panels; private SharedPreferences prefs;
    private Handler h=new Handler(Looper.getMainLooper());
    private boolean opened,right,dragging,moved,held,focus,attached,modeOnly;
    private int swordX,swordY, startX,startY, taps, screenW,screenH;
    private float downX,downY; private long downAt, animAt;
    private String selected="";
    private Runnable resolve=()->{int n=taps;taps=0;if(Gestures.taps(n)==Gestures.Action.BAR)toggle();};
    @Override public IBinder onBind(Intent i){return null;}
    @Override public void onCreate(){
        super.onCreate();prefs=getSharedPreferences("settings",0);wm=getSystemService(WindowManager.class);
        NotificationManager nm=getSystemService(NotificationManager.class);nm.createNotificationChannel(new NotificationChannel("sword","Floating sword",NotificationManager.IMPORTANCE_LOW));
        PendingIntent pi=PendingIntent.getActivity(this,0,new Intent(this,SetupActivity.class),PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stop=PendingIntent.getService(this,1,new Intent(this,FloatingService.class).setAction("stop"),PendingIntent.FLAG_IMMUTABLE);
        Notification n=new Notification.Builder(this,"sword").setSmallIcon(com.sets.minikeyboard3.R.drawable.sword).setContentTitle("Mini Keyboard 3.0").setContentText("Floating sword is active").setOngoing(true).setContentIntent(pi).addAction(new Notification.Action.Builder(null,"Stop",stop).build()).build();
        startForeground(3,n);
        if(!Settings.canDrawOverlays(this)){stopSelf();return;}
        measure();swordX=prefs.getInt("x",screenW-dp(64));swordY=prefs.getInt("y",screenH/3);panels=new Panels(this,prefs,this::showPanel,this::closePanel);
        root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);
        header=new FrameLayout(this);art=new Art();header.addView(art,new FrameLayout.LayoutParams(-1,-1));
        root.addView(header,new LinearLayout.LayoutParams(-1,dp(140)));
        panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setVisibility(View.GONE);root.addView(panel,new LinearLayout.LayoutParams(-1,-2));
        lp=new WindowManager.LayoutParams(dp(64),-2,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,PixelFormat.TRANSLUCENT);
        lp.gravity=Gravity.TOP|Gravity.LEFT;lp.softInputMode=WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE;
        place();art.setOnTouchListener(this::touch);try{wm.addView(root,lp);attached=true;}catch(RuntimeException e){stopSelf();}
    }
    @Override public int onStartCommand(Intent i,int flags,int id){if(i!=null&&"stop".equals(i.getAction())){prefs.edit().putBoolean("running",false).apply();stopSelf();return START_NOT_STICKY;}prefs.edit().putBoolean("running",true).apply();return prefs.getBoolean("stay",true)?START_STICKY:START_NOT_STICKY;}
    private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private int swordWidth(){return dp(prefs.getInt("size",64));}
    private int swordHeight(){return dp(prefs.getInt("size",64)*2.18f);}
    private void measure(){android.util.DisplayMetrics m=new android.util.DisplayMetrics();wm.getDefaultDisplay().getRealMetrics(m);screenW=m.widthPixels;screenH=m.heightPixels-dp(44);}
    private void place(){
        swordX=Math.max(0,Math.min(screenW-swordWidth(),swordX));swordY=Math.max(0,Math.min(screenH-swordHeight(),swordY));
        right=swordX+swordWidth()/2>screenW/2;int width=opened?Math.min(screenW,dp(430)):swordWidth();
        lp.width=width;lp.x=opened?Math.max(0,Math.min(screenW-width,right?swordX+swordWidth()-width:swordX)):swordX;
        lp.y=selected.isEmpty()?swordY:Math.min(swordY,Math.max(0,screenH-swordHeight()-dp(350)));
        lp.flags=WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL|(focus?0:WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
        header.getLayoutParams().height=opened?Math.max(dp(112),swordHeight()):swordHeight();
        if(attached)try{wm.updateViewLayout(root,lp);}catch(RuntimeException ignored){}
        root.requestLayout();art.invalidate();
    }
    private boolean touch(View v,MotionEvent e){
        float x=e.getRawX(),y=e.getRawY(); float d;
        switch(e.getActionMasked()){
            case MotionEvent.ACTION_DOWN:
                downX=x;downY=y;startX=swordX;startY=swordY;downAt=SystemClock.uptimeMillis();dragging=false;moved=false;held=false;h.removeCallbacks(resolve);return true;
            case MotionEvent.ACTION_MOVE:
                d=(float)Math.hypot(x-downX,y-downY);moved|=d>dp(8);
                if(Gestures.canDrag(SystemClock.uptimeMillis()-downAt,d,dp(8))){
                    if(!dragging){dragging=true;taps=0;closeAll();}
                    swordX=startX+Math.round(x-downX);swordY=startY+Math.round(y-downY);place();
                }return true;
            case MotionEvent.ACTION_UP:
                d=(float)Math.hypot(x-downX,y-downY);
                if(dragging){prefs.edit().putInt("x",swordX).putInt("y",swordY).apply();}
                else if(!moved&&Gestures.release(SystemClock.uptimeMillis()-downAt,d,dp(8))==Gestures.Action.MODES){taps=0;showPanel("Modes");}
                else if(!moved){taps++;h.postDelayed(resolve,Gestures.MULTI);}
                else taps=0;return true;
            case MotionEvent.ACTION_CANCEL:taps=0;h.removeCallbacks(resolve);return true;
        }return true;
    }
    private void toggle(){if(opened)closeAll();else {modeOnly=false;opened=true;animAt=SystemClock.uptimeMillis();buildButtons();place();}}
    private void buildButtons(){
        while(header.getChildCount()>1)header.removeViewAt(1);
        if(!opened||modeOnly)return;
        LinearLayout buttons=new LinearLayout(this);buttons.setGravity(Gravity.CENTER);
        FrameLayout.LayoutParams bp=new FrameLayout.LayoutParams(-1,dp(54),Gravity.CENTER);
        int s=swordWidth(),claw=dp(70);bp.leftMargin=right?claw:s;bp.rightMargin=right?s:claw;
        for(String name:new String[]{"Settings","Search","Tools"}){
            TextView b=new TextView(this);b.setText(name);b.setTextColor(Color.WHITE);b.setTextSize(13);b.setGravity(Gravity.CENTER);b.setBackgroundColor(name.equals(selected)?0x606c1b9c:0x00000000);
            b.setOnClickListener(v->{if(name.equals(selected))closePanel();else showPanel(name);});
            buttons.addView(b,new LinearLayout.LayoutParams(0,-1,1));
        }
        header.addView(buttons,bp);
        if(prefs.getBoolean("motion",true)&&SystemClock.uptimeMillis()-animAt<520){buttons.setAlpha(0);buttons.animate().alpha(1).setStartDelay(360).setDuration(150).start();}
    }
    public void showPanel(String name){
        selected=name;boolean mode="Modes".equals(name); modeOnly=mode;
        if(!opened&&!mode){opened=true;animAt=SystemClock.uptimeMillis();}
        if(mode&&!opened){opened=true;animAt=SystemClock.uptimeMillis();}
        focus="Search".equals(name)||"Clipboard".equals(name)||"Notes".equals(name)||"Barcode".equals(name)||"Calculator".equals(name)||"Timer".equals(name);
        panel.removeAllViews();panel.addView(panels.make(name),new LinearLayout.LayoutParams(-1,-2));panel.setVisibility(View.VISIBLE);buildButtons();place();
        if(prefs.getBoolean("motion",true)){panel.setPivotY(0);panel.setScaleY(.15f);panel.setAlpha(0);panel.animate().scaleY(1).alpha(1).setDuration(200).start();}
    }
    public void closePanel(){if(modeOnly){closeAll();return;}selected="";focus=false;panel.setVisibility(View.GONE);panel.removeAllViews();buildButtons();place();}
    private void closeAll(){modeOnly=false;opened=false;selected="";focus=false;panel.setVisibility(View.GONE);panel.removeAllViews();buildButtons();place();}
    @Override public void onConfigurationChanged(Configuration c){super.onConfigurationChanged(c);measure();place();}
    @Override public void onDestroy(){h.removeCallbacksAndMessages(null);if(attached){try{wm.removeView(root);}catch(RuntimeException ignored){}}super.onDestroy();}
    private class Art extends View {
        final ShadowArt draw=new ShadowArt();
        Art(){super(FloatingService.this);setLayerType(View.LAYER_TYPE_SOFTWARE,null);setContentDescription("Floating sword, double tap for action bar, hold for modes");}
        @Override protected void onDraw(Canvas c){
            float t=SystemClock.uptimeMillis()/1000f;boolean motion=prefs.getBoolean("motion",true);
            float w=getWidth(),height=getHeight(),s=swordWidth(),sw=right?w-s:0;
            if(opened&&!modeOnly){
                float f=motion?Math.min(1,(SystemClock.uptimeMillis()-animAt)/520f):1;
                float travel=Math.min(1,f/.72f), close=Math.max(0,(f-.72f)/.28f);
                float end=right?dp(3):w-dp(83);
                float origin=right?w-s:0, hx=origin+(end-origin)*travel;
                float start=right?hx+dp(40):s*.65f, stop=right?w-s*.65f:hx+dp(40);
                if(stop-start>dp(2))draw.rift(c,new RectF(start,height/2-dp(27),stop,height/2+dp(27)),motion?t:0);
                draw.hand(c,hx,height/2-dp(46),dp(83),dp(92),close,right,motion?t:0);
            }else if(!opened) sw=0;
            draw.sword(c,sw,0,s,height,t,motion);
            if(motion)postInvalidateDelayed(33);
        }
    }
}
