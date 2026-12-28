package com.sett.homeorganizer;
import java.util.*;

/** Full-workspace migration, recalculate locations after each verified drag and page collapse. */
final class RebuildPlan {
    final int cells, limit;
    final int retainedPrefix;
    final Set<String> keepers=new HashSet<>();
    final List<String[]> desired=new ArrayList<>();
    final Map<String,String> labels;
    final Set<String> inventory;
    final Map<String,List<String>> copies=new LinkedHashMap<>();
    int extraCopiesBehind;boolean frontPacking;int frontPageCount;int[] quota;String[] protectedLayout;final Set<String> frontIds=new HashSet<>();final Set<String> frontLabels=new HashSet<>();
    final List<String> anchors=new ArrayList<>();
    int group,plannedMoves;boolean directPlacement;
    RebuildPlan(String[] ids,String[] names,int cells,int limit,List<LayoutPlan.Command> commands,int cols){this(ids,names,cells,limit,commands,cols,Collections.emptyMap());}
    RebuildPlan(String[] ids,String[] names,int cells,int limit,List<LayoutPlan.Command> commands,int cols,Map<Integer,? extends Collection<String>> stagedGroups){
        this.cells=cells;this.limit=limit;labels=new HashMap<>();
        int lastWidget=-1;for(int i=0;i<ids.length;i++){
            if(LayoutPlan.blocked(ids[i])){lastWidget=i/cells;}
            else if(ids[i]!=null&&labels.put(ids[i],names[i])!=null)throw new IllegalArgumentException("Identical shortcuts cannot be distinguished: "+names[i]);
        }
        retainedPrefix=lastWidget+1;group=retainedPrefix;inventory=new HashSet<>(labels.keySet());
        for(String id:ids)if(movable(id))copies.computeIfAbsent(LayoutPlan.key(labels.get(id)),k->new ArrayList<>()).add(id);
        if(LayoutPlan.frontGroup(commands)){
            frontPacking=true;directPlacement=true;
            for(LayoutPlan.Command c:commands){String key=LayoutPlan.key(c.name);List<String> matching=copies.get(key);if(matching==null||matching.isEmpty())throw new IllegalArgumentException("Shortcut not on workspace yet: "+c.name);frontLabels.add(key);frontIds.add(matching.get(0));}
            initializeFront(ids);
            group=desired.size();plannedMoves=preflight(ids);buildFlexibleTarget(ids);return;
        }
        // Requested pages are reserved for instructed shortcuts. Unassigned objects
        // are kept intact and packed in original order into the remaining pages.
        Map<LayoutPlan.Command,String> requests=new LinkedHashMap<>();
        Map<LayoutPlan.Command,List<String>> extras=new LinkedHashMap<>();
        Set<String> instructed=new HashSet<>();
        int requestedPages=0;
        for(LayoutPlan.Command c:commands){
            List<String> matches=copies.getOrDefault(LayoutPlan.key(c.name),Collections.emptyList());
            if(matches.isEmpty())throw new IllegalArgumentException("Shortcut not on workspace yet: "+c.name);
            requests.put(c,matches.get(0));instructed.add(matches.get(0));extras.put(c,matches.subList(1,matches.size()));requestedPages=Math.max(requestedPages,c.page+1);
        }
        int frontPages=Math.max(requestedPages,retainedPrefix);
        for(int pg=0;pg<frontPages;pg++){
            String[] front=new String[cells];
            for(int j=0;j<cells;j++){int position=pg*cells+j;if(position<ids.length&&LayoutPlan.blocked(ids[position]))front[j]=ids[position];}
            desired.add(front);
        }
        // Reserve exact positions before flexible page-only commands.
        List<Map.Entry<LayoutPlan.Command,String>> ordered=new ArrayList<>(requests.entrySet());
        ordered.sort(Comparator.comparingInt(e->e.getKey().row>0?0:1));
        for(Map.Entry<LayoutPlan.Command,String> e:ordered){
            LayoutPlan.Command c=e.getKey();String[] a=desired.get(c.page);int pos=-1;
            if(c.row>0)pos=(c.row-1)*cols+c.col-1;
            else for(int j=0;j<cells;j++)if(a[j]==null){pos=j;break;}
            if(pos<0||pos>=cells||a[pos]!=null)throw new IllegalArgumentException("No available target for "+c.name);
            a[pos]=e.getValue();
        }
        // Reserve the complete requested list before allocating copies. A
        // duplicate takes another free cell on its requested page, or the
        // next available requested page. Preserve extras behind the front
        // pages if there is no remaining capacity; never remove a shortcut.
        for(Map.Entry<LayoutPlan.Command,List<String>> e:extras.entrySet())for(String id:e.getValue()){
            int pg=e.getKey().page,slot=firstFree(desired.get(pg));
            if(slot<0)for(int q=0;q<requestedPages;q++){int free=firstFree(desired.get(q));if(free>=0){pg=q;slot=free;break;}}
            if(slot>=0){desired.get(pg)[slot]=id;instructed.add(id);}else extraCopiesBehind++;
        }
        // Pack the remaining items, preserving their relative scan order and
        // whole folders, but not the empty cells from each original page.
        int tailPage=requestedPages,tailSlot=0;
        for(String id:ids)if(movable(id)&&!instructed.contains(id)){
            while(true){
                if(tailPage>=desired.size())desired.add(new String[cells]);
                String[] tail=desired.get(tailPage);
                while(tailSlot<cells&&tail[tailSlot]!=null)tailSlot++;
                if(tailSlot<cells){tail[tailSlot++]=id;break;}
                tailPage++;tailSlot=0;
            }
        }
        // Pixel cannot retain an empty page before a later protected/requested page.
        for(int pg=0;pg<desired.size();pg++)if(empty(desired.get(pg)))throw new IllegalArgumentException("Page "+(pg+1)+" would be empty before a later page. Pixel Launcher cannot retain it.");
        if(desired.size()>limit)throw new IllegalArgumentException("Not enough page capacity.");
        // Widget pages cannot disappear. Keep an unchanged shortcut on any intervening
        // unprotected page so its page number cannot collapse before a widget page.
        for(int pg=0;pg<retainedPrefix;pg++){
            boolean widget=false;for(int j=0;j<cells;j++)if(LayoutPlan.blocked(ids[pg*cells+j]))widget=true;
            if(widget)continue;
            String keeper=null;
            for(int j=0;j<cells;j++)if(movable(ids[pg*cells+j])&&Objects.equals(ids[pg*cells+j],desired.get(pg)[j])){keeper=ids[pg*cells+j];break;}
            if(keeper==null)throw new IllegalArgumentException("Cannot keep the position of page "+(pg+1)+" before a widget page: every existing shortcut is changing position.");
            keepers.add(keeper);
        }
        for(int i=0;i<desired.size();i++)anchors.add(null);
        // Simulate the real page collapse/order before starting a destructive move.
        // Worst-case old-pages + replacement-pages overstates required capacity.
        boolean duplicateNames=false;for(List<String> matching:copies.values())if(matching.size()>1){duplicateNames=true;break;}
        // Identical copies are interchangeable. Do not use either as a page
        // anchor; direct slot matching preserves both without confusing identities.
        if(duplicateNames){directPlacement=true;group=desired.size();plannedMoves=preflight(ids);return;}
        boolean seeded=seedStagingPages(ids,frontPages,stagedGroups);
        try{plannedMoves=preflight(ids);}catch(IllegalStateException mismatch){
            Collections.fill(anchors,null);
            try{if(!seeded)throw mismatch;plannedMoves=preflight(ids);}
            catch(IllegalStateException noStagingRoom){
                // When existing pages already provide enough capacity, use direct
                // corrections instead of allocating more temporary replacement pages.
                directPlacement=true;group=desired.size();plannedMoves=preflight(ids);
            }
        }
    }
    // Group mode fixes only page quotas and widget positions. It does not
    // require a name, order, row, or column for any individual app.
    void initializeFront(String[] ids){
        protectedLayout=new String[retainedPrefix*cells];
        for(int i=0;i<protectedLayout.length;i++)if(LayoutPlan.blocked(ids[i]))protectedLayout[i]=ids[i];
        frontPageCount=LayoutPlan.frontPages(ids,cells,frontIds.size(),limit);
        int pages=Math.max(frontPageCount,retainedPrefix),other=inventory.size()-frontIds.size(),remaining=frontIds.size();
        List<Integer> counts=new ArrayList<>();
        for(int pg=0;pg<pages||other>0;pg++){
            if(pg>=limit)throw new IllegalArgumentException("Not enough capacity to retain all shortcuts.");
            int free=cells;for(int j=0;j<cells;j++){int i=pg*cells+j;if(i<protectedLayout.length&&protectedLayout[i]!=null)free--;}
            int n=pg<frontPageCount?Math.min(free,remaining):Math.min(free,other);
            if(pg<frontPageCount)remaining-=n;else other-=n;
            if(n==0&&free==cells)throw new IllegalArgumentException("Cannot retain an empty page before a widget page.");
            counts.add(n);
        }
        quota=counts.stream().mapToInt(Integer::intValue).toArray();
        for(int i=0;i<quota.length;i++)anchors.add(null);
        buildFlexibleTarget(ids);
    }
    boolean isCorrectCategory(String id,int pg){return movable(id)&&((pg<frontPageCount)==frontIds.contains(id));}
    void buildFlexibleTarget(String[] actual){
        desired.clear();Set<String> used=new HashSet<>();int[] kept=new int[quota.length];
        for(int pg=0;pg<quota.length;pg++){
            String[] target=new String[cells];
            for(int j=0;j<cells;j++){
                int i=pg*cells+j;if(i<protectedLayout.length&&protectedLayout[i]!=null){target[j]=protectedLayout[i];continue;}
                if(i<actual.length&&kept[pg]<quota[pg]&&isCorrectCategory(actual[i],pg)){
                    target[j]=actual[i];used.add(actual[i]);kept[pg]++;
                }
            }
            desired.add(target);
        }
        // Retain the good shortcuts first; only the deficits need a move.
        for(String id:actual)if(movable(id)&&!used.contains(id)){
            for(int pg=0;pg<quota.length;pg++)if(kept[pg]<quota[pg]&&isCorrectCategory(id,pg)){
                int slot=firstFree(desired.get(pg));if(slot<0)throw new IllegalStateException("Front-group capacity changed.");
                desired.get(pg)[slot]=id;kept[pg]++;break;
            }
        }
        for(int pg=0;pg<quota.length;pg++)if(kept[pg]!=quota[pg])throw new IllegalStateException("Front-group shortcut counts changed.");
    }
    int categoryScore(String[] names){
        if(!frontPacking)return 0;int score=0;Set<String> seen=new HashSet<>();
        for(int pg=0;pg<quota.length;pg++){
            int count=0;for(int j=0;j<cells;j++){int i=pg*cells+j;if(i>=names.length)break;String n=names[i];
                if(!movable(n))continue;
                String key=LayoutPlan.key(n);boolean primary=frontLabels.contains(key)&&seen.add(key);
                if((pg<frontPageCount)==primary)count++;
            }score+=Math.min(count,quota[pg]);
        }
        return score;
    }
    boolean flexibleProgress(String[] before,String[] after){return frontPacking&&categoryScore(after)>categoryScore(before);}
    boolean seedStagingPages(String[] ids,int frontPages,Map<Integer,? extends Collection<String>> groups){
        boolean seeded=false;int last=retainedPrefix-1;
        for(int pg=retainedPrefix;pg<frontPages;pg++){
            Collection<String> names=groups.get(pg);if(names==null||names.isEmpty())break;
            int candidate=-1;String anchor=null;boolean valid=true;
            for(String n:names){int pos=-1;for(int i=0;i<ids.length;i++)if(movable(ids[i])&&LayoutPlan.eq(labels.get(ids[i]),n)){pos=i;break;}
                if(pos<0||candidate>=0&&pos/cells!=candidate){valid=false;break;}
                candidate=pos/cells;anchor=ids[pos];}
            if(!valid||candidate<retainedPrefix||candidate<=last||anchor==null)break;
            for(int j=0;j<cells;j++){String id=ids[candidate*cells+j];if(id!=null&&(!stageable(id)||!Arrays.asList(desired.get(pg)).contains(id))){valid=false;break;}}
            if(!valid)break;anchors.set(pg,anchor);last=candidate;seeded=true;
        }
        return seeded;
    }
    int preflight(String[] initial){
        String[] current=initial.clone();List<String> initialAnchors=new ArrayList<>(anchors);
        try{
            for(int n=0;n<=inventory.size()*3+limit*cells;n++){
                LayoutPlan.Move m=next(current);if(m==null)return n;
                if(m.from<0||m.from>=current.length||m.to<0)throw new IllegalStateException("Invalid simulated move");
                if(m.to>=current.length)current=Arrays.copyOf(current,current.length+cells);
                if(current[m.to]!=null)throw new IllegalStateException("Occupied simulated destination");
                current[m.to]=current[m.from];current[m.from]=null;
                List<String> compact=new ArrayList<>();
                for(int i=0;i<current.length;i+=cells){String[] page=Arrays.copyOfRange(current,i,i+cells);if(!empty(page))Collections.addAll(compact,page);}
                current=compact.toArray(new String[0]);
            }
            throw new IllegalStateException("Replacement layout did not converge in preflight.");
        }finally{group=directPlacement?desired.size():retainedPrefix;for(int i=0;i<anchors.size();i++)anchors.set(i,initialAnchors.get(i));}
    }
    static int firstFree(String[] a){for(int i=0;i<a.length;i++)if(a[i]==null)return i;return -1;}
    static boolean empty(String[] a){for(String s:a)if(s!=null)return false;return true;}
    int find(String[] a,String id){for(int i=0;i<a.length;i++)if(Objects.equals(a[i],id))return i;return -1;}
    boolean movable(String id){return id!=null&&!LayoutPlan.blocked(id);}
    boolean stageable(String id){return movable(id)&&!keepers.contains(id);}
    int count(){return plannedMoves;}
    String targetSummary(){StringBuilder s=new StringBuilder("Final pages="+desired.size()+"; protected prefix="+retainedPrefix+"; direct="+directPlacement+(frontPacking?"; flexible front pages="+frontPageCount:"; extra copies behind requested pages="+extraCopiesBehind));for(int pg=0;pg<desired.size();pg++){int icons=0,widgets=0;for(String id:desired.get(pg))if(LayoutPlan.blocked(id))widgets++;else if(id!=null)icons++;s.append("; P").append(pg+1).append("=").append(icons).append(" icons + ").append(widgets).append(" widget cells");}return s.toString();}
    // Replacement pages are temporary: stage group membership first, exact cells later.
    // An anchor follows the real shortcut through native page collapse.
    boolean grouping(){return group<desired.size();}
    boolean pureGroup(String[] actual,int pg){
        if(!grouping()||pg<0||pg>=actual.length/cells)return false;
        List<String> wanted=Arrays.asList(desired.get(group));
        for(int j=0;j<cells;j++){String id=actual[pg*cells+j];if(id!=null&&(!stageable(id)||!wanted.contains(id)))return false;}
        return true;
    }
    boolean groupedDrop(String[] actual,LayoutPlan.Move intended){
        if(!grouping())return false;
        String anchor=anchors.get(group);if(anchor==null)return false;
        int anchorAt=find(actual,anchor),movedAt=-1;
        for(int i=0;i<actual.length;i++)if(movable(actual[i])&&LayoutPlan.eq(labels.get(actual[i]),intended.name)){movedAt=i;break;}
        if(anchorAt<0||movedAt<0||anchorAt/cells!=movedAt/cells||!pureGroup(actual,anchorAt/cells))return false;
        // A newly allocated anchor belongs at the tail; never adopt an old unrelated page.
        return !LayoutPlan.eq(labels.get(anchor),intended.name)||anchorAt/cells==actual.length/cells-1;
    }
    void reconcileAfterPageMap(LayoutPlan.Move intended,String[] actual){
        if(intended==null||!grouping())return;
        String anchor=anchors.get(group);
        if(anchor!=null&&LayoutPlan.eq(labels.get(anchor),intended.name)&&!groupedDrop(actual,intended))anchors.set(group,null);
    }
    // Reassign interchangeable copy IDs to matching target cells first.
    // The actual shortcut label and multiplicity, not its arbitrary ordinal,
    // determines whether it is already in the correct place.
    String[] canonicalCopies(String[] actual){
        String[] map=actual.clone();
        for(List<String> ids:copies.values())if(ids.size()>1){
            Set<String> family=new HashSet<>(ids);List<Integer> positions=new ArrayList<>();Set<String> used=new HashSet<>();
            for(int i=0;i<map.length;i++)if(family.contains(map[i])){
                String wanted=i/cells<desired.size()?desired.get(i/cells)[i%cells]:null;
                if(family.contains(wanted)&&used.add(wanted))map[i]=wanted;else positions.add(i);
            }
            Iterator<String> remaining=ids.stream().filter(id->!used.contains(id)).iterator();
            for(int position:positions){if(!remaining.hasNext())throw new IllegalStateException("Shortcut count changed.");map[position]=remaining.next();}
        }
        return map;
    }
    LayoutPlan.Move next(String[] actual){
        Set<String> now=new HashSet<>();for(String id:actual)if(movable(id)&&!now.add(id))throw new IllegalStateException("Duplicate identity during rebuild.");
        if(!inventory.equals(now))throw new IllegalStateException("Workspace inventory changed; stopped to protect shortcuts.");
        if(frontPacking)buildFlexibleTarget(actual);else actual=canonicalCopies(actual);
        while(group<desired.size()){
            String[] a=desired.get(group);String anchor=anchors.get(group);
            int dest=anchor==null?actual.length/cells:find(actual,anchor)/cells;
            if(anchor==null){for(int j=0;j<cells;j++)if(stageable(a[j])){
                int from=find(actual,a[j]);
                // The current last page already belongs to this group if it is pure.
                if(from/cells==dest-1&&pureGroup(actual,dest-1)){
                    anchors.set(group,a[j]);break;
                }
                if(dest>=limit)throw new IllegalStateException("No room for another temporary page.");
                anchors.set(group,a[j]);return new LayoutPlan.Move(from,dest*cells,labels.get(a[j]),true);
            }
            if(anchors.get(group)==null){group++;continue;}
            dest=find(actual,anchors.get(group))/cells;
            }
            for(int j=0;j<cells;j++)if(stageable(a[j])){
                int from=find(actual,a[j]);if(from/cells==dest)continue;
                int free=-1;for(int k=0;k<cells;k++)if(actual[dest*cells+k]==null){free=dest*cells+k;break;}
                if(free<0)throw new IllegalStateException("Replacement page unexpectedly full.");
                return new LayoutPlan.Move(from,free,labels.get(a[j]),true);
            }
            group++;
        }
        for(int pg=0;pg<retainedPrefix;pg++){
            String[] a=desired.get(pg);
            for(int j=0;j<cells;j++)if(stageable(a[j])){
                int from=find(actual,a[j]),to=pg*cells+j;if(from==to)continue;
                if(actual[to]!=null||!safeSource(actual,from,to))return correctionMove(actual);
                return new LayoutPlan.Move(from,to,labels.get(a[j]),true);
            }
        }
        return correctionMove(actual);
    }
    // The final map can detect a slipped gesture after replacement staging.
    // Correct the specific remaining mismatch without rebuilding every page.
    boolean safeSource(String[] actual,int from,int to){
        int pg=from/cells;if(!frontPacking||pg==to/cells||pg>=retainedPrefix)return true;
        for(int j=0;j<cells;j++)if(pg*cells+j!=from&&actual[pg*cells+j]!=null)return true;
        return false;
    }
    LayoutPlan.Move correctionMove(String[] actual){
        int total=desired.size()*cells;
        for(int i=0;i<Math.max(total,actual.length);i++){
            String wanted=i<total?desired.get(i/cells)[i%cells]:null;
            String present=i<actual.length?actual[i]:null;
            if(LayoutPlan.blocked(wanted)||LayoutPlan.blocked(present)){
                if(!Objects.equals(wanted,present))throw new IllegalStateException("Protected widget layout changed.");
            }
        }
        int occupied=-1;
        for(int to=0;to<total;to++){
            String wanted=desired.get(to/cells)[to%cells];if(!movable(wanted))continue;
            int from=find(actual,wanted);if(from<0)throw new IllegalStateException("Missing shortcut for final correction.");
            if(from==to)continue;
            if(to/cells>actual.length/cells)continue;
            if(to>=actual.length||actual[to]==null){if(safeSource(actual,from,to))return new LayoutPlan.Move(from,to,labels.get(wanted),true);continue;}
            if(occupied<0)occupied=to;
        }
        if(occupied>=0){
            for(int i=0;i<actual.length;i++)if(actual[i]==null&&(i>=total||desired.get(i/cells)[i%cells]==null)&&safeSource(actual,occupied,i))
                return new LayoutPlan.Move(occupied,i,labels.get(actual[occupied]),true);
            if(actual.length/cells<limit&&safeSource(actual,occupied,actual.length))return new LayoutPlan.Move(occupied,actual.length,labels.get(actual[occupied]),true);
            throw new IllegalStateException("No safe space for final correction.");
        }
        if(actual.length!=total)throw new IllegalStateException("Launcher retained an unexpected empty page.");
        for(int i=0;i<total;i++)if(!Objects.equals(actual[i],desired.get(i/cells)[i%cells]))throw new IllegalStateException("Final workspace has an unresolved position.");
        return null;
    }
}
