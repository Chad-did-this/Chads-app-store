package com.sett.homeorganizer;
import java.util.*;
public class RebuildPlanTest {
 static void check(boolean b){if(!b)throw new AssertionError();}
 static void test(String[] input,String command,int expectedPage){
  int cells=4;List<LayoutPlan.Command> commands=LayoutPlan.parseCommands(command,2,2,16);
  RebuildPlan p=new RebuildPlan(input,input,cells,16,commands,2);
  String[] current=input.clone();int count=0;
  while(true){LayoutPlan.Move m=p.next(current);if(m==null)break;
   check(++count<100);check(current[m.from].equals(m.name));
   if(m.to>=current.length)current=Arrays.copyOf(current,current.length+cells);
   check(current[m.to]==null);current[m.to]=current[m.from];current[m.from]=null;
   // Native launcher removes emptied, unprotected pages; page indices are unstable.
   List<String> list=new ArrayList<>();for(int i=0;i<current.length;i+=cells){
    String[] page=Arrays.copyOfRange(current,i,i+cells);if(!RebuildPlan.empty(page))Collections.addAll(list,page);
   }current=list.toArray(new String[0]);
  }
  check(Arrays.equals(current,p.desired.stream().flatMap(Arrays::stream).toArray(String[]::new)));int index=Arrays.asList(current).indexOf("Chrome");check(index/cells==expectedPage-1);
 }
 public static void main(String[] args){
  check(LayoutPlan.commands("Chrome, page 1"));check(LayoutPlan.parseCommands("Chrome, page 2, row 2, column 1",2,2,16).get(0).row==2);
  test(new String[]{"[protected widget]","A","B",null,"Chrome","C",null,null,"D","Tools",null,null},"Chrome, page 1",1);
  test(new String[]{"A","B","C","D","Chrome","E",null,null},"Chrome, page 1",1);
  test(new String[]{"[protected widget]","A",null,null,"Chrome","B",null,null},"Chrome, page 2",2);
  try{new RebuildPlan(new String[]{"A","B",null,null,"Chrome","C",null,null},new String[]{"A","B",null,null,"Chrome","C",null,null},4,16,LayoutPlan.parseCommands("Chrome, page 3",2,2,16),2);throw new AssertionError("Empty leading pages must be rejected");}catch(IllegalArgumentException expected){}
  // Real Pixel shape: four widget-bearing pages, one ordinary page, then extracted Chrome.
  test(new String[]{"[protected widget]","A","B",null,"C","[protected widget]","D",null,"[protected widget]","[protected widget]","E","F","G",null,"[protected widget]",null,"Social",null,null,null,"Chrome",null,null,null},"Chrome, page 1",1);
  // An ordinary intervening page is anchored by an unchanged shortcut.
  test(new String[]{"[protected widget]","A","B",null,"C","D",null,null,"[protected widget]","E","F",null,"Chrome",null,null,null},"Chrome, page 1\nC, page 2, row 1, column 1",1);
  RebuildPlan exactFirst=new RebuildPlan(new String[]{"A","Chrome","B",null},new String[]{"A","Chrome","B",null},4,16,LayoutPlan.parseCommands("Chrome, page 1\nA, page 1, row 1, column 1",2,2,16),2);
  check(exactFirst.desired.get(0)[0].equals("A"));check(exactFirst.desired.get(0)[1].equals("Chrome"));
  // Requested pages stay clean; unassigned apps pack into trailing pages.
  String[] original={"A","Chrome","B",null,"C","Drive","D",null};
  RebuildPlan segregated=new RebuildPlan(original,original,4,16,LayoutPlan.parseCommands("Chrome, page 1, row 1, column 2\nDrive, page 2, row 2, column 2",2,2,16),2);
  check(Arrays.equals(segregated.desired.get(0),new String[]{null,"Chrome",null,null}));
  check(Arrays.equals(segregated.desired.get(1),new String[]{null,null,null,"Drive"}));
  check(segregated.desired.size()==3);
  check(Arrays.equals(segregated.desired.get(2),new String[]{"A","B","C","D"}));
  String[] current=original.clone();int iterations=0;
  for(LayoutPlan.Move m;(m=segregated.next(current))!=null;){
    check(++iterations<30);if(m.to>=current.length)current=Arrays.copyOf(current,current.length+4);
    current[m.to]=current[m.from];current[m.from]=null;
    List<String> compact=new ArrayList<>();for(int i=0;i<current.length;i+=4){String[] p=Arrays.copyOfRange(current,i,i+4);if(!RebuildPlan.empty(p))Collections.addAll(compact,p);}current=compact.toArray(new String[0]);
  }
  check(Arrays.equals(current,new String[]{null,"Chrome",null,null,null,null,null,"Drive","A","B","C","D"}));
  String[] previouslyStaged={"A",null,"B",null,null,"Chrome",null,null};
  Map<Integer,List<String>> staging=new HashMap<>();staging.put(0,Arrays.asList("Chrome"));
  RebuildPlan reused=new RebuildPlan(previouslyStaged,previouslyStaged,4,16,LayoutPlan.parseCommands("Chrome, page 1, row 1, column 2",2,2,16),2,staging);
  check("Chrome".equals(reused.anchors.get(0)));check(reused.count()>=2);check(!reused.next(previouslyStaged).name.equals("Chrome"));
  String[] wrongFinal={null,"Chrome",null,null,null,null,null,"Drive","A",null,"C","D","B",null,null,null};
  LayoutPlan.Move finalFix=segregated.correctionMove(wrongFinal);
  check(finalFix!=null&&finalFix.name.equals("B")&&finalFix.from==12&&finalFix.to==9);
  LayoutPlan.CachedMove c=LayoutPlan.cachedMove(new String[]{"A",null,"B",null},2,new LayoutPlan.Move(0,4,"A",true));
  check(c.removedPage==0&&c.destinationPage==1&&Arrays.equals(c.grid,new String[]{"B",null,"A",null}));
  LayoutPlan.CachedMove folder=LayoutPlan.cachedMove(new String[]{"Folder: Tools","A",null,null},2,new LayoutPlan.Move(0,3,"Folder: Tools",true));
  check(folder.removedPage==-1&&folder.destinationPage==1&&folder.grid[3].equals("Folder: Tools"));
  // Protected page 1 is retained, not moved to a temporary page. Its
  // target apps return to its actual free cells; trailing apps are packed.
  String[] drive={"[protected widget]",null,"A","Gmail","Drive",null,null,null};
  RebuildPlan compactStage=new RebuildPlan(drive,drive,4,16,LayoutPlan.parseCommands("Drive, page 1, row 2, column 1\nGmail, page 1, row 2, column 2",2,2,16),2);
  check(compactStage.retainedPrefix==1&&compactStage.desired.size()==2);
  String[] landed=drive;int count=0;
  for(LayoutPlan.Move m;(m=compactStage.next(landed))!=null;){check(++count<30);landed=LayoutPlan.cachedMove(landed,4,m).grid;}
  check(Arrays.equals(landed,new String[]{"[protected widget]",null,"Drive","Gmail","A",null,null,null}));
  // A previously sparse workspace should collapse to the real capacity,
  // never preserve one trailing page per original sparse page.
  String[] sparse={"[protected widget]",null,"A",null,"G1",null,null,null,"B",null,null,null,"G2",null,null,null,"C",null,null,null,"D",null,null,null,"E",null,null,null};
  RebuildPlan packed=new RebuildPlan(sparse,sparse,4,16,LayoutPlan.parseCommands("G1, page 1\nG2, page 1",2,2,16),2);
  check(packed.desired.size()==3&&packed.targetSummary().contains("Final pages=3"));
  String[] state=sparse;count=0;
  for(LayoutPlan.Move m;(m=packed.next(state))!=null;){
   check(++count<50);state=LayoutPlan.cachedMove(state,4,m).grid;
  }
  check(Arrays.equals(state,new String[]{"[protected widget]","G1","G2",null,"A","B","C","D","E",null,null,null}));
  // Pixel-sized regression: 12 existing pages with four protected widget
  // pages, 49 requested shortcuts, and 61 unassigned. End count is six.
  String[] pixel=new String[12*24];for(int i=0;i<4;i++)pixel[i]="[protected widget]";
  pixel[24+5]=pixel[24+6]="[protected widget]";
  for(int i=0;i<8;i++){pixel[48+i]="[protected widget]";pixel[48+12+i]="[protected widget]";}
  for(int i=19;i<24;i++)pixel[72+i]="[protected widget]";
  List<Integer> free=new ArrayList<>();for(int i=0;i<pixel.length;i++)if(pixel[i]==null)free.add(i);
  // Guarantee that every original page contains an item, then spread the rest.
  List<Integer> positions=new ArrayList<>();
  for(int pg=0;pg<12;pg++)for(int i=0;i<free.size();i++)if(free.get(i)/24==pg){positions.add(free.remove(i));break;}
  Collections.shuffle(free,new Random(17));positions.addAll(free);
  StringBuilder plan=new StringBuilder();for(int i=0;i<49;i++){pixel[positions.get(i)]="G"+i;plan.append("G").append(i).append(", page ").append(i<20?1:i<42?2:3).append("\n");}
  for(int i=0;i<61;i++)pixel[positions.get(49+i)]="X"+i;
  RebuildPlan large=new RebuildPlan(pixel,pixel,24,16,LayoutPlan.parseCommands(plan.toString(),4,6,16),4);
  check(large.desired.size()==6&&large.retainedPrefix==4);
  String[] live=pixel;count=0;String fixedTarget=large.targetSummary();
  for(LayoutPlan.Move m;(m=large.next(live))!=null;){check(++count<1000);live=LayoutPlan.cachedMove(live,24,m).grid;check(live.length<=16*24);check(fixedTarget.equals(large.targetSummary()));}
  check(live.length==6*24&&Arrays.equals(live,large.desired.stream().flatMap(Arrays::stream).toArray(String[]::new)));
  // Two visible shortcuts for the exact same installed app are
  // interchangeable. Keep both and target both on the requested page.
  String[] copyIds={"A","music#1",null,null,"music#2","B",null,null};
  String[] copyNames={"A","YT Music",null,null,"YT Music","B",null,null};
  RebuildPlan multiple=new RebuildPlan(copyIds,copyNames,4,16,LayoutPlan.parseCommands("YT Music, page 1",2,2,16),2);
  check(multiple.directPlacement&&multiple.desired.get(0)[0].equals("music#1")&&multiple.desired.get(0)[1].equals("music#2"));
  String[] copyMap=copyIds;count=0;
  for(LayoutPlan.Move m;(m=multiple.next(copyMap))!=null;){
   check(++count<40);String[] mapped=multiple.canonicalCopies(copyMap);
   if(m.to>=mapped.length)mapped=Arrays.copyOf(mapped,mapped.length+4);
   check(mapped[m.to]==null);mapped[m.to]=mapped[m.from];mapped[m.from]=null;
   List<String> compacted=new ArrayList<>();for(int i=0;i<mapped.length;i+=4){String[] pg=Arrays.copyOfRange(mapped,i,i+4);if(!RebuildPlan.empty(pg))Collections.addAll(compacted,pg);}copyMap=compacted.toArray(new String[0]);
  }
  check(Arrays.equals(multiple.canonicalCopies(copyMap),multiple.desired.stream().flatMap(Arrays::stream).toArray(String[]::new)));
  check(copyMap.length==8);
  // Front mode accepts every already-correct app regardless of its order.
  String[] correctGroup={"B","A",null,null,"C","X",null,null};
  RebuildPlan unordered=new RebuildPlan(correctGroup,correctGroup,4,16,LayoutPlan.parseCommands("A, front\nB, front",2,2,16),2);
  check(unordered.frontPacking&&unordered.frontPageCount==1&&unordered.next(correctGroup)==null);
  String[] alternate={"A",null,"B",null,null,"X",null,"C"};
  check(unordered.next(alternate)==null);
  // Group expands across enough pages including widgets and every copy.
  String[] mixed={"[protected widget]","B","X","A","C","D","E",null};
  RebuildPlan front=new RebuildPlan(mixed,mixed,4,16,LayoutPlan.parseCommands("A, front\nB, front\nC, front\nD, front",2,2,16),2);
  check(front.frontPageCount==2&&front.desired.size()==3);
  String[] groupMap=mixed;count=0;
  for(LayoutPlan.Move m;(m=front.next(groupMap))!=null;){check(++count<40);groupMap=LayoutPlan.cachedMove(groupMap,4,m).grid;}
  check(front.categoryScore(groupMap)==6);
  check(groupMap[0].equals("[protected widget]"));
  check(front.next(groupMap)==null);
  // Realistic 12-page Pixel with no app-specific positions.
  StringBuilder unorderedPlan=new StringBuilder();for(int i=0;i<49;i++)unorderedPlan.append("G").append(i).append(", front\n");
  RebuildPlan flexibleLarge=new RebuildPlan(pixel,pixel,24,16,LayoutPlan.parseCommands(unorderedPlan.toString(),4,6,16),4);
  check(flexibleLarge.frontPageCount==3&&flexibleLarge.desired.size()==6);
  String[] flexibleMap=pixel;count=0;
  for(LayoutPlan.Move m;(m=flexibleLarge.next(flexibleMap))!=null;){check(++count<1000);flexibleMap=LayoutPlan.cachedMove(flexibleMap,24,m).grid;}
  check(flexibleMap.length==6*24&&flexibleLarge.categoryScore(flexibleMap)==110);
  // Regression: two unreadable unnamed folders at different positions must
  // not stop the planner. Re-derive occurrence IDs after every verified move,
  // just like the real launcher scan after compacting empty pages.
  String unnamed="Folder: Unnamed folder";
  String[] twoFolders={unnamed,"X",null,null,"A","B",null,null,unnamed,"Y",null,null};
  for(String groupPlan:Arrays.asList("A, front\nB, front","A, page 1\nB, page 1")){
   RebuildPlan folderPlan=new RebuildPlan(LayoutPlan.stableIdentities(twoFolders),twoFolders,4,16,LayoutPlan.parseCommands(groupPlan,2,2,16),2);
   String[] actual=twoFolders.clone();int steps=0;
   for(LayoutPlan.Move m;(m=folderPlan.next(LayoutPlan.stableIdentities(actual)))!=null;){
    check(++steps<60);check(LayoutPlan.eq(actual[m.from],m.name));
    actual=LayoutPlan.cachedMove(actual,4,m).grid;
    check(Collections.frequency(Arrays.asList(actual),unnamed)==2);
   }
   check(steps>0&&actual.length==8);
   List<String> first=Arrays.asList(Arrays.copyOfRange(actual,0,4));
   check(first.contains("A")&&first.contains("B")&&!first.contains(unnamed));
   check(Collections.frequency(Arrays.asList(Arrays.copyOfRange(actual,4,8)),unnamed)==2);
  }
  // A retained duplicate should not increase the number of front pages.
  String[] extraNames={"A","A","B","C","D","X",null,null};
  RebuildPlan oneEach=new RebuildPlan(LayoutPlan.stableIdentities(extraNames),extraNames,4,16,LayoutPlan.parseCommands("A, front\nB, front\nC, front\nD, front",2,2,16),2);
  check(oneEach.frontPageCount==1&&oneEach.desired.size()==2);
  String[] oneEachMap=extraNames.clone();int oneEachMoves=0;
  for(LayoutPlan.Move m;(m=oneEach.next(LayoutPlan.stableIdentities(oneEachMap)))!=null;){
   check(++oneEachMoves<30);oneEachMap=LayoutPlan.cachedMove(oneEachMap,4,m).grid;
  }
  check(new HashSet<>(Arrays.asList(Arrays.copyOfRange(oneEachMap,0,4))).equals(new HashSet<>(Arrays.asList("A","B","C","D"))));
  check(Collections.frequency(Arrays.asList(oneEachMap),"A")==2);
  System.out.println("Rebuild and cached movement simulations passed.");
 }
}
