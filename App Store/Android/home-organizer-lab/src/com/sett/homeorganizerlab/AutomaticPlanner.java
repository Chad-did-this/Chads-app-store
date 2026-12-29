package com.sett.homeorganizerlab;
import java.util.*;

/** Choose one verified move at a time. No app is assigned an individual slot. */
final class AutomaticPlanner {
 static final int MOVE=0,FOLDER=1,EXTRACT=2,DRAWER=3,REMOVE=4;
 static final class Decision {
  final int kind,source,sourceCell,target,targetCell,folderPage; final String label;
  Decision(int k,int s,int c,int t,int d,int f,String l){kind=k;source=s;sourceCell=c;target=t;targetCell=d;folderPage=f;label=l;}
  String key(){return kind+"|"+source+"|"+sourceCell+"|"+target+"|"+targetCell+"|"+label;}
  String describe(){return (kind==REMOVE?"Remove extra shortcut ":kind==EXTRACT?"Extract ":kind==DRAWER?"Find in drawer ":kind==FOLDER?"Move folder ":"Move ")+label+" from P"+(source+1)+(kind==REMOVE?"":" to P"+(target+1)+" cell "+(targetCell+1));}
 }
 static final class Outcome {
  final Decision move;final String message;final boolean complete;
  Outcome(Decision d,String m,boolean c){move=d;message=m;complete=c;}
 }
 static String label(String e){int i=e.lastIndexOf(" [");return i<0?e:e.substring(0,i);}
 static String norm(String s){return s.toLowerCase(Locale.ROOT).trim();}
 static int cell(LauncherMap.Item i){return i.cells.isEmpty()?-1:i.cells.iterator().next();}
 static List<LauncherMap.Item> sorted(LauncherMap.Screen p){List<LauncherMap.Item> a=new ArrayList<>(p.items);a.sort(Comparator.comparingInt(AutomaticPlanner::cell));return a;}
 static int empty(LauncherMap.Screen p){for(int c=0;c<p.grid.columns*p.grid.rows;c++)if(p.free(p.grid.row(c),p.grid.col(c),1,1,null))return c;return -1;}
 static void offer(Decision d,List<Decision> a,Set<String> blocked){if(!blocked.contains(d.key()))a.add(d);}
 static Outcome next(List<List<String>> batches,List<LauncherMap.Screen> pages,Map<String,CsvMap.FolderInfo> folders,Set<String> blocked){
  if(pages.isEmpty())return new Outcome(null,"No current page map.",false);
  int cells=pages.get(0).grid.columns*pages.get(0).grid.rows;
  int[] reserved=new int[pages.size()];for(int i=0;i<pages.size();i++)reserved[i]=pages.get(i).reserved();
  List<BatchPlanner.Page> quotas=BatchPlanner.plan(batches,cells,reserved);int front=quotas.size();
  if(front>20)return new Outcome(null,"Plan exceeds twenty pages.",false);
  List<Set<String>> groups=new ArrayList<>();Set<String> selected=new HashSet<>();
  for(List<String> batch:batches){Set<String> g=new LinkedHashSet<>();for(String e:batch){String n=norm(label(e));if(!selected.add(n))return new Outcome(null,"Ambiguous selected label: "+label(e),false);g.add(n);}groups.add(g);}
  Set<String> kept=new HashSet<>();
  for(int p=0;p<front;p++){
   List<Decision> choices=new ArrayList<>();BatchPlanner.Page quota=quotas.get(p);Set<String> group=groups.get(quota.batch);
   int need=quota.apps.size();if(p>pages.size())return new Outcome(null,"Missing intermediate page.",false);
   LauncherMap.Screen page=p<pages.size()?pages.get(p):null;
   List<LauncherMap.Item> extras=new ArrayList<>();Set<String> here=new HashSet<>();
   if(page!=null)for(LauncherMap.Item i:sorted(page)){
    if(i.type==LauncherMap.WIDGET)continue;
    String n=norm(i.name);if(!(i.type==LauncherMap.APP&&group.contains(n)&&!kept.contains(n)&&here.size()<need&&here.add(n)))extras.add(i);
   }
   int missing=need-here.size(),hole=page==null?0:empty(page);
   if(missing>0&&hole>=0){
    Set<String> wanted=new LinkedHashSet<>(group);wanted.removeAll(kept);wanted.removeAll(here);Set<String> known=new HashSet<>();
    for(int q=0;q<pages.size();q++)if(q!=p)for(LauncherMap.Item i:sorted(pages.get(q)))if(i.type==LauncherMap.APP&&wanted.contains(norm(i.name))){
     known.add(norm(i.name));offer(new Decision(MOVE,q,cell(i),p,hole,0,i.name),choices,blocked);
    }
    for(int q=0;q<pages.size();q++)for(LauncherMap.Item f:sorted(pages.get(q)))if(f.type==LauncherMap.FOLDER){
     CsvMap.FolderInfo info=folders.get(CsvMap.key(q,f));if(info==null)continue;
     for(int fp=0;fp<info.screens.size();fp++)for(LauncherMap.Item m:info.screens.get(fp).items)if(wanted.contains(norm(m.name))){
      known.add(norm(m.name));offer(new Decision(EXTRACT,q,cell(f),p,hole,fp,m.name),choices,blocked);
     }
    }
    for(String n:wanted)if(!known.contains(n)){
     String original=n;for(String e:batches.get(quota.batch))if(norm(label(e)).equals(n)){original=label(e);break;}
     offer(new Decision(DRAWER,page==null?pages.size()-1:p,-1,p,hole,0,original),choices,blocked);
    }
    if(!choices.isEmpty())return new Outcome(choices.get(0),"Fill batch "+(quota.batch+1),false);
   }
   extras.sort(Comparator.comparingInt(i->i.type==LauncherMap.FOLDER?1:0));
   for(LauncherMap.Item i:extras){
    if(page.items.size()==1&&missing>0)continue;
    String n=norm(i.name);
    if(i.type==LauncherMap.APP&&(here.contains(n)||kept.contains(n))){offer(new Decision(REMOVE,p,cell(i),p,-1,0,i.name),choices,blocked);continue;}
    int dest=-1,slot=-1;
    if(i.type==LauncherMap.APP&&selected.contains(n))for(int q=p+1;q<front&&q<pages.size();q++)if(groups.get(quotas.get(q).batch).contains(n)&&(slot=empty(pages.get(q)))>=0){dest=q;break;}
    if(dest<0)for(int q=front;q<pages.size();q++)if((slot=empty(pages.get(q)))>=0){dest=q;break;}
    if(dest<0){dest=pages.size();slot=0;if(dest>=20||dest==p)continue;}
    offer(new Decision(i.type==LauncherMap.FOLDER?FOLDER:MOVE,p,cell(i),dest,slot,0,i.name),choices,blocked);
   }
   if(!choices.isEmpty())return new Outcome(choices.get(0),"Clear unrelated items from page "+(p+1),false);
   if(missing>0||!extras.isEmpty())return new Outcome(null,"Cannot finish page "+(p+1)+"; remaining locations need verification.",false);
   kept.addAll(here);
  }
  for(int q=front;q<pages.size();q++)for(LauncherMap.Item i:sorted(pages.get(q)))if(i.type==LauncherMap.APP&&kept.contains(norm(i.name))){
   Decision d=new Decision(REMOVE,q,cell(i),q,-1,0,i.name);if(!blocked.contains(d.key()))return new Outcome(d,"Remove duplicate home shortcut",false);
  }
  for(int q=front;q<pages.size();q++)for(LauncherMap.Item f:sorted(pages.get(q)))if(f.type==LauncherMap.FOLDER){
   CsvMap.FolderInfo info=folders.get(CsvMap.key(q,f));if(info==null)continue;
   for(int fp=0;fp<info.screens.size();fp++)for(LauncherMap.Item i:info.screens.get(fp).items)if(kept.contains(norm(i.name))){
    int dest=-1,slot=-1;for(int p=front;p<pages.size();p++)if((slot=empty(pages.get(p)))>=0){dest=p;break;}
    if(dest<0){dest=pages.size();slot=0;}
    if(dest<20){Decision d=new Decision(EXTRACT,q,cell(f),dest,slot,fp,i.name);if(!blocked.contains(d.key()))return new Outcome(d,"Extract duplicate before removing extra shortcut",false);}
   }
  }
  // Compact only when the trailing page can actually disappear.
  int last=pages.size()-1;
  if(last>front&&pages.get(last).reserved()==0){
   int holes=0;for(int p=front;p<last;p++)for(int c=0;c<cells;c++)if(pages.get(p).free(pages.get(p).grid.row(c),pages.get(p).grid.col(c),1,1,null))holes++;
   if(holes>=pages.get(last).items.size())for(int p=front;p<last;p++){int hole=empty(pages.get(p));if(hole<0)continue;
    for(LauncherMap.Item i:sorted(pages.get(last)))if(i.type!=LauncherMap.WIDGET){Decision d=new Decision(i.type==LauncherMap.FOLDER?FOLDER:MOVE,last,cell(i),p,hole,0,i.name);if(!blocked.contains(d.key()))return new Outcome(d,"Compact trailing page",false);}
   }
  }
  return new Outcome(null,blocked.isEmpty()?"All batches packed; remaining items follow.":"Some moves need review.",blocked.isEmpty());
 }
}
