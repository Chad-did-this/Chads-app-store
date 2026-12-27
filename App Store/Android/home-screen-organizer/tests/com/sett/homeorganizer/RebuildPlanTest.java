package com.sett.homeorganizer;
import java.util.*;
public class RebuildPlanTest {
 static void check(boolean b){if(!b)throw new AssertionError();}
 static void test(String[] input,String command,int expectedPage,int movesMin){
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
  check(count>=movesMin);int index=Arrays.asList(current).indexOf("Chrome");check(index/cells==expectedPage-1);
 }
 public static void main(String[] args){
  check(LayoutPlan.commands("Chrome, page 1"));check(LayoutPlan.parseCommands("Chrome, page 2, row 2, column 1",2,2,16).get(0).row==2);
  test(new String[]{"[protected widget]","A","B",null,"Chrome","C",null,null,"D","Tools",null,null},"Chrome, page 1",1,6);
  test(new String[]{"A","B","C","D","Chrome","E",null,null},"Chrome, page 1",1,6);
  test(new String[]{"[protected widget]","A",null,null,"Chrome","B",null,null},"Chrome, page 2",2,3);
  try{new RebuildPlan(new String[]{"A","B",null,null,"Chrome","C",null,null},new String[]{"A","B",null,null,"Chrome","C",null,null},4,16,LayoutPlan.parseCommands("Chrome, page 3",2,2,16),2);throw new AssertionError("Empty leading pages must be rejected");}catch(IllegalArgumentException expected){}
  // Real Pixel shape: four widget-bearing pages, one ordinary page, then extracted Chrome.
  test(new String[]{"[protected widget]","A","B",null,"C","[protected widget]","D",null,"[protected widget]","[protected widget]","E","F","G",null,"[protected widget]",null,"Social",null,null,null,"Chrome",null,null,null},"Chrome, page 1",1,9);
  // An ordinary intervening page is anchored by an unchanged shortcut.
  test(new String[]{"[protected widget]","A","B",null,"C","D",null,null,"[protected widget]","E","F",null,"Chrome",null,null,null},"Chrome, page 1\nC, page 2, row 1, column 1",1,7);
  RebuildPlan exactFirst=new RebuildPlan(new String[]{"A","Chrome","B",null},new String[]{"A","Chrome","B",null},4,16,LayoutPlan.parseCommands("Chrome, page 1\nA, page 1, row 1, column 1",2,2,16),2);
  check(exactFirst.desired.get(0)[0].equals("A"));check(exactFirst.desired.get(0)[1].equals("Chrome"));
  // Requested pages stay clean; unassigned apps retain their source grouping and slots.
  String[] original={"A","Chrome","B",null,"C","Drive","D",null};
  RebuildPlan segregated=new RebuildPlan(original,original,4,16,LayoutPlan.parseCommands("Chrome, page 1, row 1, column 2\nDrive, page 2, row 2, column 2",2,2,16),2);
  check(Arrays.equals(segregated.desired.get(0),new String[]{null,"Chrome",null,null}));
  check(Arrays.equals(segregated.desired.get(1),new String[]{null,null,null,"Drive"}));
  check(Arrays.equals(segregated.desired.get(2),new String[]{"A",null,"B",null}));
  check(Arrays.equals(segregated.desired.get(3),new String[]{"C",null,"D",null}));
  String[] current=original.clone();int iterations=0;
  for(LayoutPlan.Move m;(m=segregated.next(current))!=null;){
    check(++iterations<30);if(m.to>=current.length)current=Arrays.copyOf(current,current.length+4);
    current[m.to]=current[m.from];current[m.from]=null;
    List<String> compact=new ArrayList<>();for(int i=0;i<current.length;i+=4){String[] p=Arrays.copyOfRange(current,i,i+4);if(!RebuildPlan.empty(p))Collections.addAll(compact,p);}current=compact.toArray(new String[0]);
  }
  check(Arrays.equals(current,new String[]{null,"Chrome",null,null,null,null,null,"Drive","A",null,"B",null,"C",null,"D",null}));
  String[] previouslyStaged={"A",null,"B",null,null,"Chrome",null,null};
  Map<Integer,List<String>> staging=new HashMap<>();staging.put(0,Arrays.asList("Chrome"));
  RebuildPlan reused=new RebuildPlan(previouslyStaged,previouslyStaged,4,16,LayoutPlan.parseCommands("Chrome, page 1, row 1, column 2",2,2,16),2,staging);
  check("Chrome".equals(reused.anchors.get(0)));check(reused.count()>=2);check(!reused.next(previouslyStaged).name.equals("Chrome"));
  String[] wrongFinal={null,"Chrome",null,null,null,null,null,"Drive","A",null,"B",null,"C",null,null,"D"};
  LayoutPlan.Move finalFix=segregated.correctionMove(wrongFinal);
  check(finalFix!=null&&finalFix.name.equals("D")&&finalFix.from==15&&finalFix.to==14);
  LayoutPlan.CachedMove c=LayoutPlan.cachedMove(new String[]{"A",null,"B",null},2,new LayoutPlan.Move(0,4,"A",true));
  check(c.removedPage==0&&c.destinationPage==1&&Arrays.equals(c.grid,new String[]{"B",null,"A",null}));
  LayoutPlan.CachedMove folder=LayoutPlan.cachedMove(new String[]{"Folder: Tools","A",null,null},2,new LayoutPlan.Move(0,3,"Folder: Tools",true));
  check(folder.removedPage==-1&&folder.destinationPage==1&&folder.grid[3].equals("Folder: Tools"));
  // Drive was first staged in row 1 even though its final slot is row 2.
  // A lone staged anchor must not oscillate between page N and N+1.
  String[] drive={"[protected widget]",null,"A","Gmail","Drive",null,null,null};
  RebuildPlan compactStage=new RebuildPlan(drive,drive,4,16,LayoutPlan.parseCommands("Drive, page 1, row 2, column 1\nGmail, page 1, row 2, column 2",2,2,16),2);
  LayoutPlan.Move next=compactStage.next(drive);
  check(next!=null&&next.name.equals("Gmail")&&next.to==5);
  String[] landed={"[protected widget]",null,"A",null,"Drive",null,"Gmail",null};
  check(compactStage.groupedDrop(landed,next));
  // The remaining build must converge to the original exact plan, preserving A.
  int count=0;for(LayoutPlan.Move m;(m=compactStage.next(landed))!=null;){
   check(++count<30);
   LayoutPlan.CachedMove change=LayoutPlan.cachedMove(landed,4,m);landed=change.grid;
  }
  check(Arrays.equals(landed,new String[]{"[protected widget]",null,"Drive","Gmail",null,null,"A",null}));
  System.out.println("Rebuild and cached movement simulations passed.");
 }
}
