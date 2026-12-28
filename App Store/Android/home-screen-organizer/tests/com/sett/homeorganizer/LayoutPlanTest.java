package com.sett.homeorganizer;
import java.util.*;
class LayoutPlanTest {
 static void check(boolean b){if(!b)throw new AssertionError();}
 static String[] simulate(String[] grid,LayoutPlan.Result r,int cells){String[] a=Arrays.copyOf(grid,Math.max(grid.length,r.finalGrid.length+cells));for(LayoutPlan.Move m:r.moves){if(m.to>=a.length)a=Arrays.copyOf(a,m.to+cells);check(a[m.to]==null);if(m.from>=0){check(LayoutPlan.eq(a[m.from],m.name));a[m.from]=null;}a[m.to]=m.name;}return a;}
 static void verify(Map<Integer,String> t,String[] g){for(Map.Entry<Integer,String> e:t.entrySet())check(LayoutPlan.eq(g[e.getKey()],e.getValue()));}
 public static void main(String[] args){
 // Unique front membership precedes cleanup and is independent of command order.
 List<LayoutPlan.Command> membership=LayoutPlan.parseCommands("A, front\nB, front\nC, front",2,2,16);
 String[] membershipGrid={"A","A","X","B","C","Y",null,null};
 LayoutPlan.Move blocker=LayoutPlan.frontMembershipMove(membershipGrid,4,16,membership);
 check(blocker!=null&&blocker.name.equals("X")&&blocker.from==2&&blocker.to==6);
 String[] cleared=LayoutPlan.cachedMove(membershipGrid,4,blocker).grid;
 check(LayoutPlan.frontMembershipScore(cleared,4,16,membership)>LayoutPlan.frontMembershipScore(membershipGrid,4,16,membership));
 LayoutPlan.Move bring=LayoutPlan.frontMembershipMove(cleared,4,16,membership);
 check(bring!=null&&bring.name.equals("C")&&bring.to==2);
 String[] grouped=LayoutPlan.cachedMove(cleared,4,bring).grid;
 check(LayoutPlan.frontMembershipMove(grouped,4,16,membership)==null);
 // If a duplicate blocks a missing member, free a single cell without reordering.
 String[] crowded={"A","B","A","B","C",null,null,null};
 LayoutPlan.Move surplus=LayoutPlan.frontMembershipMove(crowded,4,16,membership);
 check(surplus!=null&&surplus.from==2&&surplus.to==5);

 Map<Integer,String> t=LayoutPlan.parse("Page 1: B, A\nPage 2: -, C",2,2,16);
 String[] original={"A","B",null,null,"C",null,null,null};
 verify(t,simulate(original,LayoutPlan.plan(t,original,4,Collections.emptySet()),4));
 // Completely full cycle creates one transient page, then empties it.
 Map<Integer,String> cycle=LayoutPlan.parse("Page 1: B,A,D,C",2,2,16);String[] full={"A","B","C","D"};
 LayoutPlan.Result r=LayoutPlan.plan(cycle,full,4,Collections.emptySet());verify(cycle,simulate(full,r,4));check(r.finalGrid.length==4);check(r.moves.stream().anyMatch(m->m.staging&&m.to>=4));
 // Unrequested occupant is relocated, never dropped. Drawer / folder source uses external move.
 Map<Integer,String> add=LayoutPlan.parse("Page 1: New",2,2,16);r=LayoutPlan.plan(add,full,4,new HashSet<>(Arrays.asList("new")));String[] added=simulate(full,r,4);verify(add,added);for(String n:full)check(LayoutPlan.find(added,n)>=0);check(r.finalGrid.length==8&&r.overflow==1);
 // New page and reserved widget mapping.
 Map<Integer,String> newPage=LayoutPlan.parse("Page 2: A",2,2,16);r=LayoutPlan.plan(newPage,full,4,Collections.emptySet());verify(newPage,simulate(full,r,4));
 Map<Integer,String> fitted=LayoutPlan.fit(LayoutPlan.parse("Page 1: A,B",2,2,16),new String[]{"[widget]","[widget]","A","B"},4);check(fitted.get(2).equals("A")&&fitted.get(3).equals("B"));
 try{LayoutPlan.plan(LayoutPlan.parse("Page 3: A",2,2,16),full,4,Collections.emptySet());throw new AssertionError();}catch(IllegalArgumentException expected){}
 try{LayoutPlan.plan(add,full,4,Collections.emptySet());throw new AssertionError();}catch(IllegalArgumentException expected){}
 try{LayoutPlan.parse("Page 1: A,A",2,2,16);throw new AssertionError();}catch(IllegalArgumentException expected){}
 List<LayoutPlan.Command> cmd=LayoutPlan.parseCommands("put Chrome on page 1\nmove GitHub to page 2 row 2 column 1",2,2,16);
 check(cmd.get(0).page==0&&cmd.get(1).page==1&&cmd.get(1).row==2&&cmd.get(1).col==1);
 check(LayoutPlan.modeDescription("Chrome, front\nYouTube, front",4,6,16).startsWith("Flexible front group"));
 check(LayoutPlan.modeDescription("Chrome, page 1",4,6,16).startsWith("Page-specific layout"));
 check(LayoutPlan.modeDescription("Chrome, front\nYouTube, page 1",4,6,16).startsWith("Check commands"));
 check(LayoutPlan.modeDescription("get_layout",4,6,16).startsWith("Scan only"));
 // Stage on a truly new page; never fill an existing unrelated page.
 String[] stage=new String[48];Arrays.fill(stage,"occupied");stage[24+3*4+2]=null;
 check(LayoutPlan.stagingExtractionSlot(stage,4,6,Collections.emptyList(),16)==48);
 String[] staged=Arrays.copyOf(stage,72);staged[48+5]="Google";
 check(LayoutPlan.stagingExtractionSlot(staged,4,6,Arrays.asList("Google"),16)==48);
 staged[48+6]="Unrelated";
 check(LayoutPlan.stagingExtractionSlot(staged,4,6,Arrays.asList("Google"),16)==72);
 check(LayoutPlan.stagingExtractionSlot(stage,4,6,Collections.emptyList(),2)==-1);
 // Preserve the requested Docs location, deduplicate standalone apps only.
 String[] duplicates={"Docs","Other","Docs","Folder: Docs",null,"Other",null,null};
 Set<String> known=new HashSet<>(Arrays.asList("docs","other"));
 List<LayoutPlan.Command> preferred=LayoutPlan.parseCommands("Docs, page 1, row 2, column 1",2,2,16);
 check(LayoutPlan.duplicateRemovals(duplicates,preferred,2,2,known,Collections.emptySet()).equals(Arrays.asList(0,5)));
 check(LayoutPlan.duplicateRemovals(duplicates,Collections.emptyList(),2,2,known,Collections.emptySet()).equals(Arrays.asList(2,5)));
 check(LayoutPlan.duplicateRemovals(duplicates,preferred,2,2,known,Collections.singleton("docs")).equals(Arrays.asList(5)));
 String[] after=LayoutPlan.afterRemoval(duplicates,0);check(after[0]==null&&after[2].equals("Docs")&&after[3].equals("Folder: Docs"));
 check(LayoutPlan.safeRemoveTarget("Remove",120,300,410,450,1080,2400));
 check(!LayoutPlan.safeRemoveTarget("Uninstall",650,300,980,450,1080,2400));
 check(!LayoutPlan.safeRemoveTarget("Remove",650,300,980,450,1080,2400));
 check(LayoutPlan.unavailableReason("YouTube",new String[]{"Docs","Drive"},0)!=null);
 check(LayoutPlan.unavailableReason("Drive",new String[]{"Docs","Drive"},0)==null);
 check(LayoutPlan.unavailableReason("Docs",new String[]{"Drive"},1)==null);
 check(LayoutPlan.unavailableReason("Docs",new String[]{"Drive"},2)!=null);
 String[] workspace={"A",null,"B",null};LayoutPlan.Move externalMove=new LayoutPlan.Move(-1,3,"Docs",true);
 check(Arrays.equals(LayoutPlan.cachedExternalMove(workspace,2,externalMove,1,new String[]{"B","Docs"}),new String[]{"A",null,"B","Docs"}));
 check(LayoutPlan.cachedExternalMove(workspace,2,externalMove,1,new String[]{"C","Docs"})==null);
 check(LayoutPlan.cachedExternalMove(workspace,2,externalMove,0,new String[]{"Docs",null})==null);
 LayoutPlan.Move newPageMove=new LayoutPlan.Move(-1,5,"Drive",true);
 check(Arrays.equals(LayoutPlan.cachedExternalMove(workspace,2,newPageMove,1,new String[]{null,"Drive"}),new String[]{"A",null,"B",null,null,"Drive"}));
 String[] cached={"Drive",null,"A",null,"B",null};
 LayoutPlan.Move intended=new LayoutPlan.Move(0,3,"Drive",true);
 LayoutPlan.Move actualWrongPage=LayoutPlan.locateWorkspaceDrop(cached,2,intended,new String[]{"B","Drive"});
 check(actualWrongPage!=null&&actualWrongPage.to==5);
 check(LayoutPlan.locateWorkspaceDrop(cached,2,intended,new String[]{"A","Drive"}).to==3);
 check(LayoutPlan.locateWorkspaceDrop(cached,2,intended,new String[]{"Unknown","Drive"})==null);
 // A lone icon may land on the new page as its old page collapses. Both
 // pre-drop indices represent the same real resulting layout.
 String[] lone={"A",null,"Drive",null};
 LayoutPlan.Move within=new LayoutPlan.Move(2,3,"Drive",true);
 LayoutPlan.Move equivalent=LayoutPlan.locateWorkspaceDrop(lone,2,within,new String[]{null,"Drive"});
 check(equivalent!=null&&equivalent.to==3);
 check(Arrays.equals(LayoutPlan.cachedMove(lone,2,equivalent).grid,new String[]{"A",null,null,"Drive"}));
 LayoutPlan.Move unchanged=LayoutPlan.locateWorkspaceDrop(lone,2,within,new String[]{"Drive",null});
 check(unchanged!=null&&Arrays.equals(LayoutPlan.cachedMove(lone,2,unchanged).grid,lone));
 Map<Integer,Integer> folderMap=LayoutPlan.remapUnchangedFolders(new String[]{"A",null,"Folder: Google",null},new String[]{"Folder: Google",null},2);
 check(folderMap!=null&&folderMap.get(2)==0);
 check(LayoutPlan.remapUnchangedFolders(new String[]{"Folder: Google",null},new String[]{null,"Folder: Google"},2).get(0)==1);
 // One unread/new folder must not invalidate the other cached folder identities.
 Map<Integer,Integer> partial=LayoutPlan.remapKnownFolders(new String[]{"Folder: Google",null,"Folder: Unnamed folder",null},new String[]{null,"Folder: Google","Folder: New",null},2);
 check(partial.size()==1&&partial.get(0)==1);
 String[] unnamed={"Folder: Unnamed folder",null,"Folder: Unnamed folder","Folder: Tools"};
 String[] unnamedIds=LayoutPlan.stableIdentities(unnamed);
 check(unnamedIds[0].equals("folder:folder: unnamed folder#1"));
 check(unnamedIds[2].equals("folder:folder: unnamed folder#2"));
 check(!unnamedIds[0].equals(unnamedIds[2]));
 check(LayoutPlan.stableIdentities(new String[]{null,unnamed[0],unnamed[2],unnamed[3]})[1].equals(unnamedIds[0]));
 check(LayoutPlan.duplicateRemovals(unnamed,Collections.emptyList(),2,1,Collections.singleton(LayoutPlan.key("Folder: Unnamed folder")),Collections.emptySet()).isEmpty());
 check(LayoutPlan.onStagingPage(new String[]{"A",null,"Drive",null},2,"Drive",Collections.emptyList()));
 check(LayoutPlan.onStagingPage(new String[]{"Unrelated",null,"Drive","Chrome"},2,"Chrome",Arrays.asList("Drive")));
 check(!LayoutPlan.onStagingPage(new String[]{"Unrelated","Drive","Chrome",null},2,"Drive",Arrays.asList("Chrome")));
 // Adding a second YT Music shortcut must not be mistaken for the
 // already-present copy; the complete observed cell delta identifies it.
 String[] twoSource={"YT Music",null,"Other",null};
 LayoutPlan.Move addCopy=new LayoutPlan.Move(-1,1,"YT Music",true);
 check(LayoutPlan.locateExternalDrop(twoSource,2,addCopy,new String[]{"YT Music","YT Music"})==1);
 check(Arrays.equals(LayoutPlan.cachedExternalMove(twoSource,2,addCopy,1,new String[]{"YT Music","YT Music"}),new String[]{"YT Music","YT Music","Other",null}));
 String[] twoWorkspace={"YT Music",null,"YT Music","Other"};
 LayoutPlan.Move moveCopy=new LayoutPlan.Move(2,1,"YT Music",true);
 LayoutPlan.Move observedCopy=LayoutPlan.locateWorkspaceDrop(twoWorkspace,2,moveCopy,new String[]{"YT Music","YT Music"});
 check(observedCopy!=null&&observedCopy.to==1);
 check(LayoutPlan.commands("Chrome, front"));
 check(LayoutPlan.frontGroup(LayoutPlan.parseCommands("Chrome, front\nYT Music, front",4,6,16)));
 try{LayoutPlan.parseCommands("Chrome, front\nMusic, page 2",4,6,16);throw new AssertionError("Mixed modes must be rejected");}catch(IllegalArgumentException expected){}
 check(LayoutPlan.frontPages(new String[]{"[protected widget]",null,null,null},4,5,16)==2);
 // Front-group cleanup after a successful second extraction: keep the
 // first real shortcut, remove the later copy, leave folders untouched.
 String[] extractedCopies={"YT Music",null,"YT Music","Folder: Music"};
 List<LayoutPlan.Command> musicFront=LayoutPlan.parseCommands("YT Music, front",2,2,16);
 List<Integer> extra=LayoutPlan.duplicateRemovals(extractedCopies,musicFront,2,2,Collections.singleton("yt music"),Collections.emptySet());
 check(extra.equals(Arrays.asList(2)));
 check(Arrays.equals(LayoutPlan.afterRemoval(extractedCopies,extra.get(0)),new String[]{"YT Music",null,null,"Folder: Music"}));
 check(LayoutPlan.duplicateRemovals(extractedCopies,musicFront,2,2,Collections.singleton("yt music"),Collections.singleton("yt music")).isEmpty());
 System.out.println("Passed: safe drawer extraction, cross-page, full-grid swap, staging cleanup, overflow preservation, external apps, new pages, widgets, invalid gaps, missing/duplicate labels.");
 }
}
