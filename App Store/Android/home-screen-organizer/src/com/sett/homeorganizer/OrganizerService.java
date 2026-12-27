package com.sett.homeorganizer;
import android.accessibilityservice.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.view.*;
import android.view.accessibility.*;
import android.widget.*;
import java.util.*;
public class OrganizerService extends AccessibilityService {
 static OrganizerService instance;
 Handler h=new Handler(Looper.getMainLooper());String home;boolean armed,busy;int token;
 WindowManager wm;LinearLayout overlay;TextView message;Button go,stopButton;
 SharedPreferences p;int cols,rows,pages,cells,w,hh,page;float l,r,t,b;
 String[] grid;Map<Integer,String> targets;List<LayoutPlan.Move> moves;
 final int UNKNOWN_COLOR=0xff1d2838;
 public void onServiceConnected(){instance=this;wm=(WindowManager)getSystemService(WINDOW_SERVICE);}
 public void onAccessibilityEvent(AccessibilityEvent e){if(!armed)return;String pkg=e.getPackageName()==null?"":e.getPackageName().toString();if(home.equals(pkg)){if(overlay==null)show();}else if(e.getEventType()==AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED&&!getPackageName().equals(pkg)){if(busy)stop("Launcher left. Stopped.");else hide();}}
 public void onInterrupt(){stop("Interrupted.");}
 public void onDestroy(){stop("Service stopped.");instance=null;super.onDestroy();}
 void arm(String pkg){stop("");home=pkg;armed=true;p=getSharedPreferences(MainActivity.PREF,0);h.postDelayed(()->{if(armed&&homeRoot()!=null)show();},600);}
 void show(){if(overlay!=null||!armed)return;overlay=new LinearLayout(this);overlay.setOrientation(1);overlay.setPadding(dp(10),dp(6),dp(10),dp(6));GradientDrawable bg=new GradientDrawable();bg.setColor(0xf01d2838);bg.setCornerRadius(dp(12));overlay.setBackground(bg);
 message=new TextView(this);message.setTextColor(0xffe8effa);message.setTextSize(13);message.setText("Navigate to page 1, then scan.");overlay.addView(message);
 LinearLayout bar=new LinearLayout(this);overlay.addView(bar);go=new Button(this);go.setAllCaps(false);go.setText("Scan");go.setOnClickListener(v->scan());bar.addView(go,new LinearLayout.LayoutParams(0,dp(43),1));stopButton=new Button(this);stopButton.setAllCaps(false);stopButton.setText("Stop");stopButton.setOnClickListener(v->stop("Stopped by you."));bar.addView(stopButton,new LinearLayout.LayoutParams(0,dp(43),1));
 WindowManager.LayoutParams lp=new WindowManager.LayoutParams(Math.min(dp(340),getResources().getDisplayMetrics().widthPixels),-2,WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,PixelFormat.TRANSLUCENT);lp.gravity=Gravity.TOP|Gravity.CENTER_HORIZONTAL;try{wm.addView(overlay,lp);}catch(Exception ex){overlay=null;Toast.makeText(this,"Cannot open organizer overlay.",Toast.LENGTH_LONG).show();}}
 int dp(int d){return (int)(d*getResources().getDisplayMetrics().density+.5f);}
 void hide(){if(overlay!=null){try{wm.removeView(overlay);}catch(Exception ignored){}overlay=null;}}
 public void stop(String why){token++;armed=false;busy=false;h.removeCallbacksAndMessages(null);hide();if(!why.isEmpty())Toast.makeText(this,why,Toast.LENGTH_LONG).show();}
 void fail(String text){token++;busy=false;if(overlay!=null){message.setText(text);go.setText("Rescan from page 1");go.setEnabled(true);go.setOnClickListener(v->scan());}else stop(text);}
 AccessibilityNodeInfo homeRoot(){for(AccessibilityWindowInfo win:getWindows()){if(win.getType()!=AccessibilityWindowInfo.TYPE_APPLICATION)continue;AccessibilityNodeInfo root=win.getRoot();if(root!=null&&home!=null&&home.contentEquals(root.getPackageName()))return root;if(root!=null)root.recycle();}AccessibilityNodeInfo root=getRootInActiveWindow();if(root!=null&&home!=null&&home.contentEquals(root.getPackageName()))return root;if(root!=null)root.recycle();return null;}
 void scan(){try{if(busy||!armed)return;cols=p.getInt("cols",4);rows=p.getInt("rows",5);pages=p.getInt("pages",2);cells=cols*rows;targets=LayoutPlan.parse(p.getString("plan",""),cols,rows,pages);android.util.DisplayMetrics dm=new android.util.DisplayMetrics();wm.getDefaultDisplay().getRealMetrics(dm);w=dm.widthPixels;hh=dm.heightPixels;l=w*p.getInt("left",13)/100f;r=w*p.getInt("right",87)/100f;t=hh*p.getInt("top",20)/100f;b=hh*p.getInt("bottom",75)/100f;grid=new String[cells*pages];page=0;busy=true;go.setEnabled(false);message.setText("Scanning page 1…");scanPage(0,null);}catch(Exception ex){fail(ex.getMessage());}}
 float x(int cell){return l+(r-l)*(cell%cols)/(cols-1);}
 float y(int cell){return t+(b-t)*(cell/cols)/(rows-1);}
 int cellAt(float cx,float cy){float dx=(r-l)/(cols-1),dy=(b-t)/(rows-1);int col=Math.round((cx-l)/dx),row=Math.round((cy-t)/dy);if(col<0||col>=cols||row<0||row>=rows||Math.abs(cx-x(row*cols+col))>dx*.48f||Math.abs(cy-y(row*cols+col))>dy*.48f)return -1;return row*cols+col;}
 static class Icon {String name;float x,y;boolean block;Icon(String s,float x,float y,boolean block){name=s;this.x=x;this.y=y;this.block=block;}}
 Icon[] readPage(){AccessibilityNodeInfo root=homeRoot();if(root==null)throw new IllegalStateException("Cannot read launcher accessibility labels.");Icon[] icons=new Icon[cells];try{collect(root,icons);}finally{root.recycle();}return icons;}
 void collect(AccessibilityNodeInfo a,Icon[] icons){if(!a.isVisibleToUser())return;Rect rect=new Rect();a.getBoundsInScreen(rect);
 CharSequence tx=a.getText(),desc=a.getContentDescription();String label=tx!=null?tx.toString().trim():desc!=null?desc.toString().trim():"";float dx=(r-l)/(cols-1),dy=(b-t)/(rows-1);
 boolean widget=(a.getClassName()!=null&&a.getClassName().toString().contains("AppWidgetHostView"));
 if(widget){for(int j=0;j<cells;j++)if(rect.contains((int)x(j),(int)y(j)))icons[j]=new Icon("[widget]",x(j),y(j),true);return;}
 if(!label.isEmpty()&&label.length()<=100&&rect.width()<=dx*1.4&&rect.height()<=dy*1.4){int idx=cellAt(rect.exactCenterX(),rect.exactCenterY());if(idx>=0){
 Icon existing=icons[idx];if(existing==null)icons[idx]=new Icon(label,rect.exactCenterX(),rect.exactCenterY(),false);
 else if(!existing.block&&!LayoutPlan.key(existing.name).equals(LayoutPlan.key(label)))icons[idx]=new Icon("[ambiguous cell]",x(idx),y(idx),true);
 }}
 for(int i=0;i<a.getChildCount();i++){AccessibilityNodeInfo c=a.getChild(i);if(c!=null){collect(c,icons);c.recycle();}}
 }
 String[] names(Icon[] icons){String[] a=new String[icons.length];for(int i=0;i<icons.length;i++)if(icons[i]!=null)a[i]=icons[i].name;return a;}
 String fingerprint(String[] a){return Arrays.toString(a);}
 void later(long ms,Runnable task){int old=token;h.postDelayed(()->{if(armed&&old==token){try{task.run();}catch(Exception e){fail(e.getMessage()==null?"Automation interrupted.":e.getMessage());}}},ms);}
 void scanPage(int index,String prior){later(500,()->{String[] here=names(readPage());String sig=fingerprint(here);if(prior!=null&&sig.equals(prior)){fail("Page did not change or labels are identical. Check page count and launcher.");return;}
 System.arraycopy(here,0,grid,index*cells,cells);page=index;message.setText("Scanned page "+(index+1)+" / "+pages);if(index+1<pages){swipe(1,()->scanPage(index+1,sig));}
 else {int count=0;for(String n:grid)if(n!=null&&!n.startsWith("["))count++;if(count==0){fail("No accessible home icons found. Adjust grid or launcher.");return;}try{moves=LayoutPlan.moves(targets,grid);StringBuilder summary=new StringBuilder("Found "+count+" labels; "+moves.size()+" moves.\n");for(int j=0;j<Math.min(moves.size(),4);j++){LayoutPlan.Move m=moves.get(j);summary.append(m.name).append(" → page ").append(m.to/cells+1).append(", cell ").append(m.to%cells+1).append("\n");}if(moves.size()>4)summary.append("… plus ").append(moves.size()-4).append(" more. ");summary.append("Only empty cells will be used.");message.setText(summary.toString());busy=false;go.setText(moves.isEmpty()?"Done":"Apply layout");go.setEnabled(true);go.setOnClickListener(v->{if(moves.isEmpty()){stop("Already arranged.");return;}go.setEnabled(false);busy=true;execute(0);});}catch(Exception e){fail(e.getMessage());}}});}
 void swipe(int dir,Runnable done){float sy=hh*.53f;Path path=new Path();path.moveTo(w*(dir>0?.83f:.17f),sy);path.lineTo(w*(dir>0?.17f:.83f),sy);dispatch(new GestureDescription.StrokeDescription(path,0,380),done);}
 void dispatch(GestureDescription.StrokeDescription s,Runnable done){if(homeRoot()==null){fail("Launcher no longer active.");return;}int old=token;boolean sent=dispatchGesture(new GestureDescription.Builder().addStroke(s).build(),new GestureResultCallback(){public void onCompleted(GestureDescription g){if(old==token&&armed)later(20,done);}public void onCancelled(GestureDescription g){if(old==token&&armed)fail("Gesture cancelled. Rescan before retrying.");}},h);if(!sent)fail("Android rejected gesture.");}
 boolean same(String[] a,String[] z){if(a.length!=z.length)return false;for(int i=0;i<a.length;i++){if(a[i]==null||z[i]==null){if(a[i]!=z[i])return false;}else if(!LayoutPlan.key(a[i]).equals(LayoutPlan.key(z[i])))return false;}return true;}
 String[] expected(int pg){return Arrays.copyOfRange(grid,pg*cells,(pg+1)*cells);}
 void navigate(int dest,Runnable done){if(page==dest){done.run();return;}int dir=dest>page?1:-1;swipe(dir,()->later(500,()->{int next=page+dir;if(!same(names(readPage()),expected(next))){fail("Unexpected page or layout changed. No further moves made.");return;}page=next;navigate(dest,done);}));}
 void execute(int index){if(index==moves.size()){busy=false;message.setText("All "+moves.size()+" moves verified at their destinations. Review your pages.");go.setText("Done");go.setEnabled(true);go.setOnClickListener(v->stop("Layout applied."));return;}
 LayoutPlan.Move m=moves.get(index);message.setText("Moving "+m.name+" ("+(index+1)+"/"+moves.size()+")");navigate(m.from/cells,()->{
 Icon[] actual=readPage();if(!same(names(actual),expected(page))){fail("Home screen differs from scanned layout. Rescan.");return;}Icon source=actual[m.from%cells];if(source==null||source.block||!LayoutPlan.key(m.name).equals(LayoutPlan.key(source.name))){fail("Source icon not found: "+m.name);return;}
 if(grid[m.to]!=null){fail("Destination is not empty.");return;}
 dragStart(source,m,()->later(700,()->{String name=grid[m.from];grid[m.from]=null;grid[m.to]=name;page=m.to/cells;if(!same(names(readPage()),expected(page))){fail("Move could not be verified. The launcher may not support this drag. Review before retrying.");return;}execute(index+1);}));
 });}
 GestureDescription.StrokeDescription segment(GestureDescription.StrokeDescription prev,float ax,float ay,float bx,float by,long ms,boolean keep){Path path=new Path();path.moveTo(ax,ay);if(ax!=bx||ay!=by)path.lineTo(bx,by);return prev==null?new GestureDescription.StrokeDescription(path,0,ms,keep):prev.continueStroke(path,0,ms,keep);}
 void dragStart(Icon src,LayoutPlan.Move m,Runnable done){GestureDescription.StrokeDescription hold=segment(null,src.x,src.y,src.x,src.y,650,true);dispatch(hold,()->dragAcross(hold,src.x,src.y,m.from/cells,m,done));}
 void dragAcross(GestureDescription.StrokeDescription prev,float ax,float ay,int pg,LayoutPlan.Move m,Runnable done){int dest=m.to/cells;float ty=y(m.to%cells),tx=x(m.to%cells);
 if(pg==dest){GestureDescription.StrokeDescription drop=segment(prev,ax,ay,tx,ty,450,false);dispatch(drop,done);return;}
 int dir=dest>pg?1:-1;float edge=dir>0?w*.98f:w*.02f;float center=hh*.5f;
 GestureDescription.StrokeDescription slide=segment(prev,ax,ay,edge,center,500,true);dispatch(slide,()->{GestureDescription.StrokeDescription wait=segment(slide,edge,center,edge,center,1100,true);dispatch(wait,()->{int next=pg+dir;float mid=w*.5f;GestureDescription.StrokeDescription enter=segment(wait,edge,center,mid,center,350,true);dispatch(enter,()->dragAcross(enter,mid,center,next,m,done));});});}
}
