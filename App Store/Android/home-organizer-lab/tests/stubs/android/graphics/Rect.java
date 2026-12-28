package android.graphics;
/** Minimal geometry for host-JVM CSV round-trip tests only; not in APK. */
public class Rect {
 public int left,top,right,bottom;
 public Rect(){}
 public Rect(int l,int t,int r,int b){left=l;top=t;right=r;bottom=b;}
 public Rect(Rect r){this(r.left,r.top,r.right,r.bottom);}
 public int width(){return right-left;} public int height(){return bottom-top;}
 public float exactCenterX(){return (left+right)*.5f;} public float exactCenterY(){return (top+bottom)*.5f;}
 public boolean contains(int x,int y){return x>=left&&x<right&&y>=top&&y<bottom;}
 public boolean isEmpty(){return left>=right||top>=bottom;}
 public String toShortString(){return "["+left+","+top+"]["+right+","+bottom+"]";}
 @Override public String toString(){return toShortString();}
}
