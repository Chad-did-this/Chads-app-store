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
 /** Count observed shortcuts across workspace pages and their scanned folders, never drawer entries. */
 static int copies(String name,List<LauncherMap.Screen> pages,Map<String,CsvMap.FolderInfo> folders){
  String n=norm(name);int count=0;
  for(int p=0;p<pages.size();p++)for(LauncherMap.Item i:pages.get(p).items){
   if(i.type==LauncherMap.APP&&norm(i.name).equals(n))count++;
   if(i.type==LauncherMap.FOLDER){
    CsvMap.FolderInfo info=folders.get(CsvMap.key(p,i));
    if(info!=null)for(LauncherMap.Screen panel:info.screens)for(LauncherMap.Item m:panel.items)if(m.type==LauncherMap.APP&&norm(m.name).equals(n))count++;
   }
  }
  return count;
 }
 static final class Layout {
  final List<BatchPlanner.Page> quotas;
  final List<Set<String>> groups=new ArrayList<>();
  final Map<String,Integer> owner=new LinkedHashMap<>();
  final Map<String,String> original=new LinkedHashMap<>();
  final Map<String,Integer> placed=new HashMap<>();
  final int front;
  Layout(List<List<String>> batches,List<LauncherMap.Screen> pages){
   int[] reserved=new int[pages.size()];for(int p=0;p<pages.size();p++)reserved[p]=pages.get(p).reserved();
   quotas=BatchPlanner.plan(batches,pages.get(0).grid.columns*pages.get(0).grid.rows,reserved);front=quotas.size();
   for(int b=0;b<batches.size();b++){
    Set<String> group=new LinkedHashSet<>();
    for(String entry:batches.get(b)){
     String n=norm(label(entry));
     if(owner.put(n,b)!=null)throw new IllegalArgumentException("Ambiguous selected label: "+label(entry));
     original.put(n,label(entry));group.add(n);
    }
    groups.add(group);
   }
   for(int p=0;p<front&&p<pages.size();p++)for(LauncherMap.Item i:pages.get(p).items)
    if(i.type==LauncherMap.APP&&belongs(p,norm(i.name)))placed.merge(norm(i.name),1,Integer::sum);
  }
  boolean belongs(int p,String n){return p>=0&&p<front&&Objects.equals(owner.get(n),quotas.get(p).batch);}
  boolean missing(String n){return owner.containsKey(n)&&placed.getOrDefault(n,0)==0;}
  boolean allPlaced(){for(String n:owner.keySet())if(missing(n))return false;return true;}
 }
 static int[] tailSpace(List<LauncherMap.Screen> pages,int front){
  for(int p=front;p<pages.size();p++){int c=empty(pages.get(p));if(c>=0)return new int[]{p,c};}
  return pages.size()<20&&pages.size()>=front?new int[]{pages.size(),0}:null;
 }
 static Outcome next(List<List<String>> batches,List<LauncherMap.Screen> pages,Map<String,CsvMap.FolderInfo> folders,Set<String> blocked){
  if(pages.isEmpty())return new Outcome(null,"No current page map.",false);
  Layout l;
  try{l=new Layout(batches,pages);}catch(IllegalArgumentException e){return new Outcome(null,e.getMessage(),false);}
  int front=l.front,cells=pages.get(0).grid.columns*pages.get(0).grid.rows;
  if(front>20)return new Outcome(null,"Plan exceeds twenty pages.",false);

  // Stage one: fill any free cell in the correct batch; never remove a shortcut.
  for(int p=0;p<front&&p<=pages.size();p++){
   int hole=p==pages.size()?0:empty(pages.get(p));if(hole<0)continue;
   Set<String> wanted=new LinkedHashSet<>(l.groups.get(l.quotas.get(p).batch));
   wanted.removeIf(n->!l.missing(n));if(wanted.isEmpty())continue;
   List<Decision> choices=new ArrayList<>();Set<String> known=new HashSet<>();
   for(int q=0;q<pages.size();q++)if(q!=p)for(LauncherMap.Item i:sorted(pages.get(q)))if(i.type==LauncherMap.APP&&wanted.contains(norm(i.name))){
    known.add(norm(i.name));offer(new Decision(MOVE,q,cell(i),p,hole,0,i.name),choices,blocked);
   }
   for(int q=0;q<pages.size();q++)for(LauncherMap.Item f:sorted(pages.get(q)))if(f.type==LauncherMap.FOLDER){
    CsvMap.FolderInfo info=folders.get(CsvMap.key(q,f));if(info==null)continue;
    for(int fp=0;fp<info.screens.size();fp++)for(LauncherMap.Item m:info.screens.get(fp).items)if(m.type==LauncherMap.APP&&wanted.contains(norm(m.name))){
     known.add(norm(m.name));offer(new Decision(EXTRACT,q,cell(f),p,hole,fp,m.name),choices,blocked);
    }
   }
   for(String n:wanted)if(!known.contains(n))offer(new Decision(DRAWER,p==pages.size()?pages.size()-1:p,-1,p,hole,0,l.original.get(n)),choices,blocked);
   if(!choices.isEmpty())return new Outcome(choices.get(0),"Organize: fill batch "+(l.quotas.get(p).batch+1),false);
  }

  // Move unrelated objects away; only relocate a correct duplicate if it is blocking a missing app.
  boolean unrelated=false;
  List<Decision> evictions=new ArrayList<>(),duplicatesInWay=new ArrayList<>();
  for(int p=0;p<front&&p<pages.size();p++){
   LauncherMap.Screen page=pages.get(p);
   for(LauncherMap.Item i:sorted(page)){
    if(i.type==LauncherMap.WIDGET)continue;
    String n=norm(i.name);boolean correct=i.type==LauncherMap.APP&&l.belongs(p,n);
    if(correct){
     if(l.placed.getOrDefault(n,0)<2)continue;
     boolean needsRoom=false;
     for(String missing:l.groups.get(l.quotas.get(p).batch))if(l.missing(missing)){needsRoom=true;break;}
     if(!needsRoom||empty(page)>=0)continue;
    }else unrelated=true;
    int dest=-1,slot=-1;
    if(!correct&&i.type==LauncherMap.APP&&l.missing(n))for(int q=0;q<front&&q<pages.size();q++)if(q!=p&&l.belongs(q,n)&&(slot=empty(pages.get(q)))>=0){dest=q;break;}
    if(dest<0){int[] tail=tailSpace(pages,front);if(tail==null)continue;dest=tail[0];slot=tail[1];}
    if(dest==p)continue;
    offer(new Decision(i.type==LauncherMap.FOLDER?FOLDER:MOVE,p,cell(i),dest,slot,0,i.name),correct?duplicatesInWay:evictions,blocked);
   }
  }
  if(!evictions.isEmpty())return new Outcome(evictions.get(0),"Organize: move unrelated item out of batch",false);
  if(!duplicatesInWay.isEmpty())return new Outcome(duplicatesInWay.get(0),"Organize: relocate extra copy to free room",false);
  if(!l.allPlaced()||unrelated)return new Outcome(null,"Organization incomplete; no shortcuts removed. Remaining locations need verification.",false);

  // Stage two: every required app is placed. Clean up independently, preferring copies outside its batch.
  boolean extrasRemain=false;
  for(int pass=0;pass<2;pass++)for(int q=pages.size()-1;q>=0;q--)for(LauncherMap.Item i:sorted(pages.get(q))){
   String n=norm(i.name);if(i.type!=LauncherMap.APP||!l.owner.containsKey(n))continue;
   boolean correct=l.belongs(q,n);
   if((pass==0&&correct)||(pass==1&&!correct))continue;
   if(correct&&l.placed.getOrDefault(n,0)<2)continue;
   int count=copies(n,pages,folders);if(count<2)continue;
   extrasRemain=true;
   Decision d=new Decision(REMOVE,q,cell(i),q,-1,0,i.name);
   if(!blocked.contains(d.key()))return new Outcome(d,"Cleanup: "+count+" copies of "+i.name+"; verify removal",false);
  }
  for(int q=0;q<pages.size();q++)for(LauncherMap.Item f:sorted(pages.get(q)))if(f.type==LauncherMap.FOLDER){
   CsvMap.FolderInfo info=folders.get(CsvMap.key(q,f));if(info==null||info.screens.isEmpty())continue;
   for(int fp=0;fp<info.screens.size();fp++)for(LauncherMap.Item i:info.screens.get(fp).items)if(i.type==LauncherMap.APP&&l.owner.containsKey(norm(i.name))&&copies(i.name,pages,folders)>1){
    extrasRemain=true;int[] tail=tailSpace(pages,front);if(tail==null)continue;
    Decision d=new Decision(EXTRACT,q,cell(f),tail[0],tail[1],fp,i.name);
    if(!blocked.contains(d.key()))return new Outcome(d,"Cleanup: extract duplicate before removing extra shortcut",false);
   }
  }
  if(extrasRemain)return new Outcome(null,"Layout organized; some duplicate removals need verification.",false);

  // Compact only when the trailing page can actually disappear.
  int last=pages.size()-1;
  if(last>front&&pages.get(last).reserved()==0){
   int holes=0;for(int p=front;p<last;p++)for(int c=0;c<cells;c++)if(pages.get(p).free(pages.get(p).grid.row(c),pages.get(p).grid.col(c),1,1,null))holes++;
   if(holes>=pages.get(last).items.size())for(int p=front;p<last;p++){int hole=empty(pages.get(p));if(hole<0)continue;
    for(LauncherMap.Item i:sorted(pages.get(last)))if(i.type!=LauncherMap.WIDGET){Decision d=new Decision(i.type==LauncherMap.FOLDER?FOLDER:MOVE,last,cell(i),p,hole,0,i.name);if(!blocked.contains(d.key()))return new Outcome(d,"Compact trailing page",false);}
   }
  }
  for(int p=0;p<pages.size();p++)for(LauncherMap.Item i:pages.get(p).items)if(i.type==LauncherMap.FOLDER){
   CsvMap.FolderInfo info=folders.get(CsvMap.key(p,i));if(info==null||info.screens.isEmpty())return new Outcome(null,"Folder members still need verification: "+i.name,false);
  }
  for(String n:l.owner.keySet())if(copies(n,pages,folders)!=1)return new Outcome(null,"Copy count still needs verification: "+l.original.get(n),false);
  return new Outcome(null,"All batches packed; one shortcut per selected app; remaining items follow.",true);
 }
}
