package com.sett.homeorganizerlab;
import java.util.Set;

/** A missing accessibility icon is never evidence of empty space. */
final class EmptyCellRules {
 static boolean blankMenu(boolean wallpaperContainer,Set<String> labels,boolean resizeFrame){
  return wallpaperContainer&&!resizeFrame&&labels.contains("Wallpaper & style")&&labels.contains("Widgets")&&labels.contains("Home settings");
 }
}
