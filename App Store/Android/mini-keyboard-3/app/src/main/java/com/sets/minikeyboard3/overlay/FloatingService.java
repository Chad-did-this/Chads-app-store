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
    private boolean opened,right,dragging,moved,focus,attached,modeOnly,dragFrameQueued;
    private int swordX,swordY, startX,startY, taps, screenW,screenH,pendingDragX,pendingDragY;
    private float downX,downY; private long downAt, animAt,dragStartedAt;
    private String selected="";
    private final Runnable dragFrame=()->{dragFrameQueued=false;if(dragging)applyDragPosition();};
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
    private int swordHeight(){return dp(prefs.getInt("size",64)*1.85f);}
    private void measure(){android.util.DisplayMetrics m=new android.util.DisplayMetrics();wm.getDefaultDisplay().getRealMetrics(m);screenW=m.widthPixels;screenH=m.heightPixels-dp(44);}
    private int barWidth(){
        int available=right?swordX+swordWidth():screenW-swordX;
        return Math.min(Math.min(screenW,dp(430)),Math.max(dp(280),available));
    }
    private void place(){
        swordX=Math.max(0,Math.min(screenW-swordWidth(),swordX));swordY=Math.max(0,Math.min(screenH-swordHeight(),swordY));
        right=swordX+swordWidth()/2>screenW/2;int width=opened?barWidth():swordWidth();
        lp.width=width;lp.x=opened?Math.max(0,Math.min(screenW-width,right?swordX+swordWidth()-width:swordX)):swordX;
        int headerHeight=opened?Math.max(dp(128),Math.round(lp.width*290f/712f)):swordHeight();
        lp.y=selected.isEmpty()?swordY:Math.min(swordY,Math.max(0,screenH-headerHeight-dp(405)));
        lp.flags=WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL|(focus?0:WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
        header.getLayoutParams().height=headerHeight;
        if(attached)try{wm.updateViewLayout(root,lp);}catch(RuntimeException ignored){}
        root.requestLayout();art.invalidate();
    }
    // Moving the collapsed overlay only requires new window coordinates.
    // Coalesce raw touch events to one position update per display frame.
    private void queueDragPosition(float x,float y){
        pendingDragX=startX+Math.round(x-downX);pendingDragY=startY+Math.round(y-downY);
        if(!dragFrameQueued){
            dragFrameQueued=true;root.postOnAnimation(dragFrame);
        }
    }
    private void applyDragPosition(){
        swordX=Math.max(0,Math.min(screenW-swordWidth(),pendingDragX));
        swordY=Math.max(0,Math.min(screenH-swordHeight(),pendingDragY));
        right=swordX+swordWidth()/2>screenW/2;
        if(lp.x==swordX&&lp.y==swordY)return;
        lp.x=swordX;lp.y=swordY;
        if(attached)try{wm.updateViewLayout(root,lp);}catch(RuntimeException ignored){}
    }
    private void finishDrag(){
        root.removeCallbacks(dragFrame);dragFrameQueued=false;
        applyDragPosition();dragging=false;
        prefs.edit().putInt("x",swordX).putInt("y",swordY).apply();
        art.invalidate();
    }
    private boolean touch(View v,MotionEvent e){
        float x=e.getRawX(),y=e.getRawY(); float d;
        switch(e.getActionMasked()){
            case MotionEvent.ACTION_DOWN:
                downX=x;downY=y;startX=swordX;startY=swordY;downAt=SystemClock.uptimeMillis();dragging=false;moved=false;h.removeCallbacks(resolve);return true;
            case MotionEvent.ACTION_MOVE:
                d=(float)Math.hypot(x-downX,y-downY);moved|=d>dp(8);
                if(dragging||Gestures.canDrag(SystemClock.uptimeMillis()-downAt,d,dp(8))){
                    if(!dragging){
                        dragging=true;taps=0;dragStartedAt=SystemClock.uptimeMillis();
                        if(opened||!selected.isEmpty())closeAll();
                        else art.invalidate();
                    }
                    queueDragPosition(x,y);
                }return true;
            case MotionEvent.ACTION_UP:
                d=(float)Math.hypot(x-downX,y-downY);moved|=d>dp(8);
                if(dragging){queueDragPosition(x,y);finishDrag();}
                else if(!moved&&Gestures.release(SystemClock.uptimeMillis()-downAt,d,dp(8))==Gestures.Action.MODES){taps=0;showPanel("Modes");}
                else if(!moved){taps++;h.postDelayed(resolve,Gestures.MULTI);}
                else taps=0;return true;
            case MotionEvent.ACTION_CANCEL:if(dragging)finishDrag();taps=0;h.removeCallbacks(resolve);return true;
        }return true;
    }
    private void toggle(){if(opened)closeAll();else {modeOnly=false;opened=true;animAt=SystemClock.uptimeMillis();place();buildButtons();}}
    private void buildButtons(){
        while(header.getChildCount()>1)header.removeViewAt(1);
        if(!opened||modeOnly)return;
        LinearLayout buttons=new LinearLayout(this);buttons.setGravity(Gravity.CENTER);
        FrameLayout.LayoutParams bp=new FrameLayout.LayoutParams(-1,dp(54),Gravity.CENTER);
        int barW=barWidth();bp.leftMargin=Math.round(barW*(right?.36f:.13f));bp.rightMargin=Math.round(barW*(right?.13f:.36f));bp.gravity=Gravity.TOP;bp.topMargin=(int)(Math.max(dp(128),Math.round(barW*290f/712f))*.56f)-dp(27);
        for(String name:new String[]{"Settings","Search","Tools"}){
            TextView b=new TextView(this);b.setText(name);b.setTextColor(Color.WHITE);b.setTextSize(barW<dp(320)?10:12);b.setGravity(Gravity.CENTER);b.setTextColor(name.equals(selected)?0xffe8b5ff:Color.WHITE);
            int icon=name.equals("Settings")?com.sets.minikeyboard3.R.drawable.ic_settings:name.equals("Search")?com.sets.minikeyboard3.R.drawable.ic_search:com.sets.minikeyboard3.R.drawable.ic_tools;
            android.graphics.drawable.Drawable symbol=getDrawable(icon);symbol.setBounds(0,0,dp(13),dp(13));
            b.setCompoundDrawables(symbol,null,null,null);b.setCompoundDrawablePadding(dp(2));
            b.setOnClickListener(v->{if(name.equals(selected))closePanel();else showPanel(name);});
            buttons.addView(b,new LinearLayout.LayoutParams(0,-1,1));
        }
        header.addView(buttons,bp);
        if(prefs.getBoolean("motion",true)&&SystemClock.uptimeMillis()-animAt<520){buttons.setAlpha(0);buttons.animate().alpha(1).setStartDelay(680).setDuration(170).start();}
    }
    public void showPanel(String name){
        selected=name;boolean mode="Modes".equals(name); modeOnly=mode;
        if(!opened&&!mode){opened=true;animAt=SystemClock.uptimeMillis();}
        if(mode&&!opened){opened=true;animAt=SystemClock.uptimeMillis();}
        focus="Search".equals(name)||"Clipboard".equals(name)||"Barcode".equals(name);
        panel.removeAllViews();panel.addView(panels.make(name),new LinearLayout.LayoutParams(-1,-2));panel.setVisibility(View.VISIBLE);place();buildButtons();
        if(prefs.getBoolean("motion",true)){panel.setPivotY(0);panel.setScaleY(.15f);panel.setAlpha(0);panel.animate().scaleY(1).alpha(1).setDuration(200).start();}
    }
    public void closePanel(){if(modeOnly){closeAll();return;}selected="";focus=false;panel.setVisibility(View.GONE);panel.removeAllViews();place();buildButtons();}
    private void closeAll(){modeOnly=false;opened=false;selected="";focus=false;panel.setVisibility(View.GONE);panel.removeAllViews();place();buildButtons();}
    @Override public void onConfigurationChanged(Configuration c){super.onConfigurationChanged(c);measure();place();buildButtons();}
    @Override public void onDestroy(){h.removeCallbacksAndMessages(null);if(root!=null)root.removeCallbacks(dragFrame);if(attached){try{wm.removeView(root);}catch(RuntimeException ignored){}}super.onDestroy();}
    private class Art extends View {
        final ShadowArt draw=new ShadowArt(FloatingService.this);
        Art(){super(FloatingService.this);setLayerType(View.LAYER_TYPE_SOFTWARE,null);setContentDescription("Floating sword, double tap for action bar, hold for modes");}
        @Override protected void onDraw(Canvas c){
            float t=((dragging?dragStartedAt:SystemClock.uptimeMillis())%300000L)/1000f;boolean motion=prefs.getBoolean("motion",true);
            float w=getWidth(),height=getHeight(),s=swordWidth();
            if(opened&&!modeOnly){
                float f=motion?Math.min(1,(SystemClock.uptimeMillis()-animAt)/850f):1;
                draw.toolbar(c,w,height,f,right,t,motion);
            }else {
                c.save();
                if(opened&&right)c.translate(w-s,0);
                draw.sword(c,s,height,t,motion);
                c.restore();
            }
            if(motion&&!dragging)postInvalidateDelayed(33);
        }
    }
}
