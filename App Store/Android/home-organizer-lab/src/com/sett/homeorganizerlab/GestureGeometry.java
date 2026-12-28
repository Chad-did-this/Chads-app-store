package com.sett.homeorganizerlab;
/** Find a safe pickup waypoint outside the actual visible folder bounds. */
final class GestureGeometry {
 static float[] folderExit(float ax,float ay,int left,int top,int right,int bottom,int width,int height,float margin){
  if(left>=right||top>=bottom||width<=0||height<=0||margin<=0)throw new IllegalArgumentException("Folder bounds unavailable.");
  float x=Math.min(width*.85f,Math.max(width*.15f,ax)),down=bottom+margin,up=top-margin;
  if(down<=height*.81f)return new float[]{x,down};
  if(up>=height*.19f)return new float[]{x,up};
  float y=Math.max(height*.21f,Math.min(height*.78f,ay)),l=left-margin,r=right+margin;
  if(l>=width*.10f)return new float[]{l,y};
  if(r<=width*.90f)return new float[]{r,y};
  throw new IllegalStateException("No visible safe exit outside the folder.");
 }
}
