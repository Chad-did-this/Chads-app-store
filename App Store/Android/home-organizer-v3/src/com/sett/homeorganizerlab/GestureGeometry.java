package com.sett.homeorganizerlab;
/** Find a safe pickup waypoint outside the actual visible folder bounds. */
final class GestureGeometry {
 // The native launcher centers Remove when it is the only drop target.
 // Match the exact label, not a fixed left-side coordinate.
 static boolean isRemoveTarget(String text,String description,int left,int top,int right,int bottom,int width,int height){
  boolean exact="Remove".equalsIgnoreCase(text)||"Remove".equalsIgnoreCase(description);
  return exact&&left>=0&&top>=0&&right>left&&bottom>top&&right<=width&&bottom<=height&&(top+bottom)*.5f<height*.24f;
 }
 // Recorded touch demonstrations: approximately 77–146 px sideways and 76–152 px down
 // on a 1080px-wide Pixel. Mirror toward screen center at the right and bottom edges.
 static float[] removalPickup(float ax,float ay,int width,int height,float distance){
  if(width<=0||height<=0||distance<=0)throw new IllegalArgumentException("Invalid pickup geometry.");
  float dx=ax<width*.5f?distance:-distance;
  float dy=ay<height*.65f?distance:-distance;
  float x=Math.max(width*.08f,Math.min(width*.92f,ax+dx));
  float y=Math.max(height*.12f,Math.min(height*.72f,ay+dy));
  return new float[]{x,y};
 }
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
