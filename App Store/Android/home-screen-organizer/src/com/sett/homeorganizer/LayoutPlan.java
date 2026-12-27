package com.sett.homeorganizer;
import java.util.*;
final class LayoutPlan {
    static final int MAX_PAGES=16;
    static String key(String s){return s.trim().toLowerCase(Locale.ROOT);}
    static boolean eq(String a,String b){return a==null?b==null:b!=null&&key(a).equals(key(b));}
    static boolean blocked(String s){return s!=null&&s.startsWith("[");}
    static Map<Integer,String> parse(String text,int cols,int rows,int pages){
        Map<Integer,String> targets=new LinkedHashMap<>();Set<String> names=new HashSet<>();Set<Integer> seen=new HashSet<>();
        int cells=cols*rows;
        for(String line:text.split("\\r?\\n")){
            if(line.trim().isEmpty())continue;
            String[] pair=line.split(":",2);
            if(pair.length!=2||!pair[0].trim().matches("(?i)Page\\s+\\d+"))throw new IllegalArgumentException("Use Page 1: Phone, Messages");
            int page=Integer.parseInt(pair[0].trim().replaceFirst("(?i)Page\\s+",""));
            if(page<1||page>pages||!seen.add(page))throw new IllegalArgumentException("Invalid/repeated page: "+page);
            String[] slots=pair[1].split(",",-1);if(slots.length>cells)throw new IllegalArgumentException("Too many cells on page "+page);
            for(int i=0;i<slots.length;i++){String name=slots[i].trim();if(name.isEmpty()||name.equals("-"))continue;
                if(!names.add(key(name)))throw new IllegalArgumentException("Repeated app label: "+name);
                targets.put((page-1)*cells+i,name);}
        }
        if(targets.isEmpty())throw new IllegalArgumentException("Add at least one app.");
        return targets;
    }
    // Requested positions are relative to the page's usable cells. Reserved widgets are never touched.
    static Map<Integer,String> fit(Map<Integer,String> raw,String[] grid,int cells){
        Map<Integer,String> out=new TreeMap<>();
        for(Map.Entry<Integer,String> e:raw.entrySet()){
            int start=(e.getKey()/cells)*cells,index=e.getKey()%cells,pos=-1;
            for(int i=start;i<start+cells;i++){if(i<grid.length&&blocked(grid[i]))continue;if(index--==0){pos=i;break;}}
            if(pos<0)throw new IllegalArgumentException("Page "+(start/cells+1)+" does not have enough usable slots.");
            out.put(pos,e.getValue());
        }
        return out;
    }
    static final class Move{
        final int from,to;final String name;final boolean staging;
        Move(int from,int to,String name,boolean staging){this.from=from;this.to=to;this.name=name;this.staging=staging;}
    }
    static final class Result{
        final List<Move> moves;final String[] finalGrid;final int overflow;
        Result(List<Move> m,String[] g,int o){moves=m;finalGrid=g;overflow=o;}
    }
    static Result plan(Map<Integer,String> targets,String[] original,int cells,Set<String> external){
        if(original.length==0||original.length%cells!=0)throw new IllegalArgumentException("Invalid scanned grid.");
        int existingPages=original.length/cells,requiredPages=existingPages;
        for(int target:targets.keySet())requiredPages=Math.max(requiredPages,target/cells+1);
        for(int pg=existingPages;pg<requiredPages;pg++){boolean used=false;for(int i:targets.keySet())if(i/cells==pg)used=true;if(!used)throw new IllegalArgumentException("Pixel Launcher cannot keep empty intermediate pages. Add an app to page "+(pg+1)+".");}
        if(requiredPages>MAX_PAGES)throw new IllegalArgumentException("Too many pages.");
        String[] grid=Arrays.copyOf(original,requiredPages*cells);
        Set<String> wanted=new HashSet<>();for(String n:targets.values()){
            String k=key(n);wanted.add(k);int count=0;for(String s:grid)if(eq(s,n))count++;
            if(count>1)throw new IllegalArgumentException("Duplicate visible shortcut: "+n+". Resolve the duplicate first.");
            if(count==0&&!external.contains(k))throw new IllegalArgumentException("Cannot locate installed app: "+n);
        }
        for(int to:targets.keySet())if(blocked(grid[to]))throw new IllegalArgumentException("Protected widget at target.");
        List<Move> out=new ArrayList<>();int overflow=0;
        // Fill reachable empty targets first. Free occupied targets only into unassigned empty slots.
        for(int tries=0;tries<MAX_PAGES*cells*4;tries++){
            boolean complete=true,progress=false;
            for(Map.Entry<Integer,String> e:targets.entrySet()){
                int to=e.getKey();String name=e.getValue();
                if(eq(grid[to],name))continue;complete=false;
                if(grid[to]==null){
                    int from=find(grid,name);
                    if(from<0&&!external.contains(key(name)))throw new IllegalArgumentException("Missing source "+name);
                    if(to/cells>visiblePages(grid,existingPages,cells))continue;
                    out.add(new Move(from,to,name,false));grid[to]=name;if(from>=0)grid[from]=null;
                    progress=true;
                }
            }
            if(complete){
                // Remove unused trailing staging capacity; the launcher removes real empty pages itself.
                int end=grid.length;while(end>cells&&emptyPage(grid,end-cells,end))end-=cells;
                return new Result(out,Arrays.copyOf(grid,end),overflow);
            }
            if(progress)continue;
            int from=-1;
            // Prefer clearing unrelated icons permanently to overflow; then resolve cycles.
            for(Map.Entry<Integer,String> e:targets.entrySet()){
                String v=grid[e.getKey()];if(v!=null&&!eq(v,e.getValue())&&!wanted.contains(key(v))){from=e.getKey();break;}
            }
            if(from<0)for(Map.Entry<Integer,String> e:targets.entrySet()){
                String v=grid[e.getKey()];if(v!=null&&!eq(v,e.getValue())){from=e.getKey();break;}
            }
            if(from<0)throw new IllegalArgumentException("Cannot create a nonempty intermediate page.");
            int spare=-1;for(int i=0;i<grid.length;i++)if(grid[i]==null&&!targets.containsKey(i)&&i/cells<=visiblePages(grid,existingPages,cells)){spare=i;break;}
            if(spare<0){
                if(grid.length/cells>=MAX_PAGES)throw new IllegalArgumentException("No safe spare space.");
                int next=visiblePages(grid,existingPages,cells);
                if(next<grid.length/cells){for(int i=next*cells;i<(next+1)*cells;i++)if(grid[i]==null&&!targets.containsKey(i)){spare=i;break;}}
                if(spare<0){spare=grid.length;grid=Arrays.copyOf(grid,grid.length+cells);}
            }
            String name=grid[from];boolean staging=wanted.contains(key(name));
            if(!staging)overflow++;
            out.add(new Move(from,spare,name,staging));grid[spare]=name;grid[from]=null;
        }
        throw new IllegalArgumentException("Planner exceeded safe move limit.");
    }
    static int visiblePages(String[] grid,int existing,int cells){int end=grid.length;while(end>existing*cells&&emptyPage(grid,end-cells,end))end-=cells;return end/cells;}
    static boolean emptyPage(String[] g,int start,int end){for(int i=start;i<end;i++)if(g[i]!=null)return false;return true;}
    static int find(String[] a,String n){for(int i=0;i<a.length;i++)if(eq(a[i],n))return i;return -1;}
    static List<Move> moves(Map<Integer,String> targets,String[] original){return plan(targets,original,original.length,Collections.emptySet()).moves;}
}
