package com.sett.homeorganizer;
import java.util.*;

/** Full-workspace migration, recalculate locations after each verified drag and page collapse. */
final class RebuildPlan {
    final int cells, limit;
    final boolean fixedFirst;
    final List<String[]> desired=new ArrayList<>();
    final Map<String,String> labels;
    final Set<String> inventory;
    final List<String> anchors=new ArrayList<>();
    int group=0;
    boolean restoring=false;
    RebuildPlan(String[] ids,String[] names,int cells,int limit,List<LayoutPlan.Command> commands,int cols){
        this.cells=cells;this.limit=limit;labels=new HashMap<>();
        boolean fixed=false;for(int i=0;i<ids.length;i++){
            if(LayoutPlan.blocked(ids[i])){if(i>=cells)throw new IllegalArgumentException("A widget on page "+(i/cells+1)+" prevents safe page replacement.");fixed=true;}
            else if(ids[i]!=null&&labels.put(ids[i],names[i])!=null)throw new IllegalArgumentException("Identical shortcuts cannot be distinguished: "+names[i]);
        }
        fixedFirst=fixed;inventory=new HashSet<>(labels.keySet());
        for(int i=0;i<ids.length;i+=cells)desired.add(Arrays.copyOfRange(ids,i,i+cells));
        // Clear all requested sources before fitting them, so cyclic changes need no extra space.
        Map<LayoutPlan.Command,String> requests=new LinkedHashMap<>();
        for(LayoutPlan.Command c:commands){
            String found=null;for(String id:labels.keySet())if(LayoutPlan.eq(labels.get(id),c.name)){if(found!=null)throw new IllegalArgumentException("Ambiguous: "+c.name);found=id;}
            if(found==null)throw new IllegalArgumentException("Shortcut not on workspace yet: "+c.name);
            requests.put(c,found);for(String[] a:desired)for(int j=0;j<cells;j++)if(found.equals(a[j]))a[j]=null;
            while(desired.size()<=c.page)desired.add(new String[cells]);
        }
        List<String> displaced=new ArrayList<>();
        Set<Integer> reserved=new HashSet<>();
        for(Map.Entry<LayoutPlan.Command,String> e:requests.entrySet()){
            LayoutPlan.Command c=e.getKey();String[] a=desired.get(c.page);int pos=-1;
            if(c.row>0)pos=(c.row-1)*cols+c.col-1;
            else for(int j=0;j<cells;j++)if(a[j]==null&&!reserved.contains(c.page*cells+j)){pos=j;break;}
            if(pos<0)for(int j=cells-1;j>=0;j--)if(!LayoutPlan.blocked(a[j])&&!reserved.contains(c.page*cells+j)){pos=j;break;}
            if(pos<0||LayoutPlan.blocked(a[pos])||!reserved.add(c.page*cells+pos))throw new IllegalArgumentException("No available target for "+c.name);
            if(a[pos]!=null)displaced.add(a[pos]);a[pos]=e.getValue();
        }
        for(String id:displaced){boolean placed=false;for(int i=0;i<desired.size()&&!placed;i++)for(int j=0;j<cells;j++)if(desired.get(i)[j]==null){desired.get(i)[j]=id;placed=true;break;}
            if(!placed){String[] a=new String[cells];a[0]=id;desired.add(a);}
        }
        // An empty page cannot survive in Pixel Launcher. Keep page numbers by filling
        // intermediate holes with an unrelated shortcut from a later page, when possible.
        for(int i=0;i<desired.size();i++)if(empty(desired.get(i))){
            if(i==desired.size()-1){desired.remove(i--);continue;}
            boolean filled=false;
            for(int j=desired.size()-1;j>i&&!filled;j--)for(int k=cells-1;k>=0;k--)if(desired.get(j)[k]!=null&&!LayoutPlan.blocked(desired.get(j)[k])&&!reserved.contains(j*cells+k)){
                desired.get(i)[0]=desired.get(j)[k];desired.get(j)[k]=null;filled=true;break;}
            if(!filled)throw new IllegalArgumentException("Pixel Launcher cannot retain an empty intermediate page "+(i+1));
        }
        if(desired.size()>limit)throw new IllegalArgumentException("Not enough page capacity.");
        for(int i=0;i<desired.size();i++)anchors.add(null);
    }
    static boolean empty(String[] a){for(String s:a)if(s!=null)return false;return true;}
    int find(String[] a,String id){for(int i=0;i<a.length;i++)if(Objects.equals(a[i],id))return i;return -1;}
    boolean movable(String id){return id!=null&&!LayoutPlan.blocked(id);}
    int count(){int n=inventory.size();if(fixedFirst)for(String id:desired.get(0))if(movable(id))n++;return n;}
    LayoutPlan.Move next(String[] actual){
        Set<String> now=new HashSet<>();for(String id:actual)if(movable(id)&&!now.add(id))throw new IllegalStateException("Duplicate identity during rebuild.");
        if(!inventory.equals(now))throw new IllegalStateException("Workspace inventory changed; stopped to protect shortcuts.");
        while(group<desired.size()){
            String[] a=desired.get(group);String anchor=anchors.get(group);
            int dest=anchor==null?actual.length/cells:find(actual,anchor)/cells;
            if(anchor==null){for(int j=0;j<cells;j++)if(movable(a[j])){
                if(dest>=limit)throw new IllegalStateException("No room for another temporary page.");
                anchors.set(group,a[j]);return new LayoutPlan.Move(find(actual,a[j]),dest*cells+j,labels.get(a[j]),true);
            }group++;continue;}
            for(int j=0;j<cells;j++)if(movable(a[j])){
                int from=find(actual,a[j]),to=dest*cells+j;
                if(from==to)continue;
                if(actual[to]!=null)throw new IllegalStateException("Replacement cell unexpectedly occupied.");
                return new LayoutPlan.Move(from,to,labels.get(a[j]),true);
            }
            group++;
        }
        if(fixedFirst){String[] a=desired.get(0);for(int j=0;j<cells;j++)if(movable(a[j])){
            int from=find(actual,a[j]);if(from==j)continue;
            if(actual[j]!=null)throw new IllegalStateException("Original protected page did not empty.");
            return new LayoutPlan.Move(from,j,labels.get(a[j]),true);
        }}
        if(actual.length!=desired.size()*cells)throw new IllegalStateException("Launcher retained an unexpected page; inspect before cleanup.");
        for(int i=0;i<actual.length;i++)if(!Objects.equals(actual[i],desired.get(i/cells)[i%cells]))throw new IllegalStateException("Final workspace differs from requested rebuild.");
        return null;
    }
}
