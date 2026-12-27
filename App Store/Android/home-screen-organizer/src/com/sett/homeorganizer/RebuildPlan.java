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
    final List<String> anchors=new ArrayList<>();
    int group=0,plannedMoves;
    RebuildPlan(String[] ids,String[] names,int cells,int limit,List<LayoutPlan.Command> commands,int cols){this(ids,names,cells,limit,commands,cols,Collections.emptyMap());}
    RebuildPlan(String[] ids,String[] names,int cells,int limit,List<LayoutPlan.Command> commands,int cols,Map<Integer,? extends Collection<String>> stagedGroups){
        this.cells=cells;this.limit=limit;labels=new HashMap<>();
        int lastWidget=-1;for(int i=0;i<ids.length;i++){
            if(LayoutPlan.blocked(ids[i])){lastWidget=i/cells;}
            else if(ids[i]!=null&&labels.put(ids[i],names[i])!=null)throw new IllegalArgumentException("Identical shortcuts cannot be distinguished: "+names[i]);
        }
        retainedPrefix=lastWidget+1;inventory=new HashSet<>(labels.keySet());
        // The explicit plan defines the front pages. Unassigned workspace items
        // keep their original row/column and relative page grouping in trailing pages.
        Map<LayoutPlan.Command,String> requests=new LinkedHashMap<>();
        Set<String> instructed=new HashSet<>();
        int requestedPages=0;
        for(LayoutPlan.Command c:commands){
            String found=null;for(String id:labels.keySet())if(LayoutPlan.eq(labels.get(id),c.name)){
                if(found!=null)throw new IllegalArgumentException("Ambiguous: "+c.name);found=id;}
            if(found==null)throw new IllegalArgumentException("Shortcut not on workspace yet: "+c.name);
            requests.put(c,found);instructed.add(found);requestedPages=Math.max(requestedPages,c.page+1);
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
        // Never silently fill a requested-page gap with unrelated icons. Pixel
        // cannot maintain an empty page ahead of a later page.
        for(int pg=0;pg<frontPages;pg++)if(empty(desired.get(pg)))throw new IllegalArgumentException("Page "+(pg+1)+" has no requested shortcuts or protected widget. Pixel Launcher cannot keep it empty before later pages.");
        for(int pg=0;pg<ids.length/cells;pg++){
            String[] overflow=new String[cells];
            for(int j=0;j<cells;j++){String id=ids[pg*cells+j];if(movable(id)&&!instructed.contains(id))overflow[j]=id;}
            if(!empty(overflow))desired.add(overflow);
        }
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
        boolean seeded=seedStagingPages(ids,frontPages,stagedGroups);
        try{plannedMoves=preflight(ids);}catch(IllegalStateException mismatch){if(!seeded)throw mismatch;Collections.fill(anchors,null);plannedMoves=preflight(ids);}
    }
    boolean seedStagingPages(String[] ids,int frontPages,Map<Integer,? extends Collection<String>> groups){
        boolean seeded=false;int last=-1;
        for(int pg=0;pg<frontPages;pg++){
            Collection<String> names=groups.get(pg);if(names==null||names.isEmpty())break;
            int candidate=-1;String anchor=null;boolean valid=true;
            for(String n:names){int pos=-1;for(int i=0;i<ids.length;i++)if(movable(ids[i])&&LayoutPlan.eq(labels.get(ids[i]),n)){pos=i;break;}
                if(pos<0||candidate>=0&&pos/cells!=candidate){valid=false;break;}
                candidate=pos/cells;anchor=ids[pos];}
            if(!valid||candidate<retainedPrefix||candidate<=last||anchor==null)break;
            for(int j=0;j<cells;j++){String id=ids[candidate*cells+j];if(id!=null&&(!stageable(id)||!Objects.equals(id,desired.get(pg)[j]))){valid=false;break;}}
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
        }finally{group=0;for(int i=0;i<anchors.size();i++)anchors.set(i,initialAnchors.get(i));}
    }
    static boolean empty(String[] a){for(String s:a)if(s!=null)return false;return true;}
    int find(String[] a,String id){for(int i=0;i<a.length;i++)if(Objects.equals(a[i],id))return i;return -1;}
    boolean movable(String id){return id!=null&&!LayoutPlan.blocked(id);}
    boolean stageable(String id){return movable(id)&&!keepers.contains(id);}
    int count(){return plannedMoves;}
    void reconcileWrongPage(LayoutPlan.Move intended,LayoutPlan.Move actual){if(intended.to/cells==actual.to/cells||group>=anchors.size())return;String anchor=anchors.get(group);if(anchor!=null&&LayoutPlan.eq(labels.get(anchor),intended.name))anchors.set(group,null);}
    void reconcileAfterPageMap(LayoutPlan.Move intended,String[] actual){if(intended==null||group>=anchors.size())return;String anchor=anchors.get(group);if(anchor!=null&&LayoutPlan.eq(labels.get(anchor),intended.name)&&find(actual,anchor)/cells!=intended.to/cells)anchors.set(group,null);}
    LayoutPlan.Move next(String[] actual){
        Set<String> now=new HashSet<>();for(String id:actual)if(movable(id)&&!now.add(id))throw new IllegalStateException("Duplicate identity during rebuild.");
        if(!inventory.equals(now))throw new IllegalStateException("Workspace inventory changed; stopped to protect shortcuts.");
        while(group<desired.size()){
            String[] a=desired.get(group);String anchor=anchors.get(group);
            int dest=anchor==null?actual.length/cells:find(actual,anchor)/cells;
            if(anchor==null){for(int j=0;j<cells;j++)if(stageable(a[j])){
                if(dest>=limit)throw new IllegalStateException("No room for another temporary page.");
                anchors.set(group,a[j]);return new LayoutPlan.Move(find(actual,a[j]),dest*cells+j,labels.get(a[j]),true);
            }group++;continue;}
            for(int j=0;j<cells;j++)if(stageable(a[j])){
                int from=find(actual,a[j]),to=dest*cells+j;
                if(from==to)continue;
                if(actual[to]!=null)throw new IllegalStateException("Replacement cell unexpectedly occupied.");
                return new LayoutPlan.Move(from,to,labels.get(a[j]),true);
            }
            group++;
        }
        for(int pg=0;pg<retainedPrefix;pg++){
            String[] a=desired.get(pg);
            for(int j=0;j<cells;j++)if(stageable(a[j])){
                int from=find(actual,a[j]),to=pg*cells+j;if(from==to)continue;
                if(actual[to]!=null)return correctionMove(actual);
                return new LayoutPlan.Move(from,to,labels.get(a[j]),true);
            }
        }
        return correctionMove(actual);
    }
    // The final map can detect a slipped gesture after replacement staging.
    // Correct the specific remaining mismatch without rebuilding every page.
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
            if(to>=actual.length||actual[to]==null)return new LayoutPlan.Move(from,to,labels.get(wanted),true);
            if(occupied<0)occupied=to;
        }
        if(occupied>=0){
            for(int i=0;i<actual.length;i++)if(actual[i]==null&&(i>=total||desired.get(i/cells)[i%cells]==null))
                return new LayoutPlan.Move(occupied,i,labels.get(actual[occupied]),true);
            if(actual.length/cells<limit)return new LayoutPlan.Move(occupied,actual.length,labels.get(actual[occupied]),true);
            throw new IllegalStateException("No safe space for final correction.");
        }
        if(actual.length!=total)throw new IllegalStateException("Launcher retained an unexpected empty page.");
        for(int i=0;i<total;i++)if(!Objects.equals(actual[i],desired.get(i/cells)[i%cells]))throw new IllegalStateException("Final workspace has an unresolved position.");
        return null;
    }
}
