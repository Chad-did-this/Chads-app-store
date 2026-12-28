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
    static boolean commands(String text){String a=text.trim().toLowerCase(Locale.ROOT);return a.startsWith("move ")||a.startsWith("put ")||a.equals("scan")||a.matches("(?s).*,\\s*page\\s+\\d+.*")||a.matches("(?s).*,\\s*front(?:\\s|$).*");}
    static String modeDescription(String input,int cols,int rows,int limit){
        String value=input.trim();
        if(value.isEmpty())return "No layout commands entered.";
        if(value.equalsIgnoreCase("scan")||value.equalsIgnoreCase("get_layout"))return "Scan only — no icons moved.";
        try{
            if(commands(value)){
                List<Command> parsed=parseCommands(value,cols,rows,limit);
                return frontGroup(parsed)?"Flexible front group — "+parsed.size()+" apps, no fixed pages or cells.":"Page-specific layout — "+parsed.size()+" apps; fixed placement rules apply.";
            }
            parse(value,cols,rows,limit);return "Explicit layout — fixed positions apply.";
        }catch(IllegalArgumentException e){return "Check commands: "+e.getMessage();}
    }
    static final class Command{
        final String name;final int page,row,col;
        Command(String n,int p,int r,int c){name=n;page=p;row=r;col=c;}
    }
    static boolean frontGroup(List<Command> commands){return commands!=null&&!commands.isEmpty()&&commands.get(0).page<0;}
    static int frontPages(String[] grid,int cells,int requested,int limit){
        int remaining=requested;
        for(int pg=0;pg<limit;pg++){for(int j=0;j<cells;j++){int i=pg*cells+j;if(i>=grid.length||!blocked(grid[i]))remaining--;}if(remaining<=0)return pg+1;}
        throw new IllegalArgumentException("Not enough available cells for the front group.");
    }
    static List<Command> parseCommands(String text,int cols,int rows,int max){
        List<Command> out=new ArrayList<>();Set<String> seen=new HashSet<>();
        java.util.regex.Pattern regex=java.util.regex.Pattern.compile("(?i)^(?:move|put)\\s+(.+?)\\s+(?:to|on)\\s+page\\s+(\\d+)(?:\\s+row\\s+(\\d+)\\s+col(?:umn)?\\s+(\\d+))?$");
        for(String line:text.split("\\r?\\n")){if(line.trim().isEmpty())continue;
            java.util.regex.Matcher front=java.util.regex.Pattern.compile("(?i)^(.+?),\\s*front$").matcher(line.trim());
            if(front.matches()){String name=front.group(1).trim();if(!seen.add(key(name))||(!out.isEmpty()&&!frontGroup(out)))throw new IllegalArgumentException("Do not mix front-group and page-specific commands.");out.add(new Command(name,-1,0,0));continue;}
            if(frontGroup(out))throw new IllegalArgumentException("Do not mix front-group and page-specific commands.");
            String simple=line.trim().replaceFirst("(?i)^(.+?),\\s*page\\s+(\\d+)(?:,\\s*row\\s+(\\d+),\\s*col(?:umn)?\\s+(\\d+))?$","put $1 on page $2"); if(line.trim().matches("(?i).*,\\s*row\\s+.*"))simple=line.trim().replaceFirst("(?i)^(.+?),\\s*page\\s+(\\d+),\\s*row\\s+(\\d+),\\s*col(?:umn)?\\s+(\\d+)$","put $1 on page $2 row $3 column $4"); java.util.regex.Matcher m=regex.matcher(simple);if(!m.matches())throw new IllegalArgumentException("Use: Chrome, page 1");
            String name=m.group(1).trim();int page=Integer.parseInt(m.group(2)),r=m.group(3)==null?0:Integer.parseInt(m.group(3)),c=m.group(4)==null?0:Integer.parseInt(m.group(4));
            if(page<1||page>max||r<0||r>rows||c<0||c>cols||(m.group(3)!=null&&(r==0||c==0))||!seen.add(key(name)))throw new IllegalArgumentException("Invalid or duplicate command for "+name);
            out.add(new Command(name,page-1,r,c));
        }if(out.isEmpty())throw new IllegalArgumentException("Add a move command.");return out;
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
    // Only use a newly created page belonging to this logical requested group.
    // Existing home-screen pages are never borrowed as extraction scratch space.
    static int stagingExtractionSlot(String[] grid,int cols,int rows,Collection<String> staged,int limit){
        int cells=cols*rows,pages=grid.length/cells;
        Set<String> allowed=new HashSet<>();for(String n:staged)allowed.add(key(n));
        List<String> newest=new ArrayList<>(staged);Collections.reverse(newest);
        Set<Integer> checked=new HashSet<>();
        for(String anchor:newest){
            int pos=find(grid,anchor);if(pos<0)continue;int pg=pos/cells;if(!checked.add(pg))continue;
            boolean onlyGroup=true;for(int j=0;j<cells;j++){String n=grid[pg*cells+j];if(n!=null&&!allowed.contains(key(n))){onlyGroup=false;break;}}
            if(!onlyGroup)continue;
            for(int j=0;j<cells;j++)if(grid[pg*cells+j]==null)return pg*cells+j;
        }
        return pages>=limit?-1:grid.length;
    }
    // Once the destination contains only saved group members, any observed
    // free slot is valid during temporary staging. Final exact positions follow.
    static boolean onStagingPage(String[] grid,int cells,String name,Collection<String> staged){
        int pos=find(grid,name);if(pos<0)return false;int pg=pos/cells;
        Set<String> allowed=new HashSet<>();allowed.add(key(name));for(String n:staged)allowed.add(key(n));
        for(int j=0;j<cells;j++){String n=grid[pg*cells+j];if(n!=null&&!allowed.contains(key(n)))return false;}
        if(staged.isEmpty())return pg==grid.length/cells-1;
        for(String anchor:staged){int other=find(grid,anchor);if(other>=0&&other/cells==pg)return true;}
        return false;
    }
    // Only standalone workspace duplicates with one resolvable installed app label
    // are eligible. Folder and dock membership is deliberately not modified.
    // Front membership is based on unique requested labels, not input order.
    // Remove blockers before duplicate cleanup; do not force individual slots.
    static Set<String> requestedLabels(List<Command> commands){
        Set<String> wanted=new HashSet<>();for(Command c:commands)wanted.add(key(c.name));return wanted;
    }
    static boolean canMoveWithoutShiftingWidgets(String[] grid,int cells,int from,int to){
        int last=-1;for(int i=0;i<grid.length;i++)if(blocked(grid[i]))last=i/cells;
        if(from/cells==to/cells||from/cells>last)return true;
        int base=from/cells*cells;for(int i=base;i<base+cells;i++)if(i!=from&&grid[i]!=null)return true;
        return false;
    }
    static int frontMembershipScore(String[] grid,int cells,int limit,List<Command> commands){
        Set<String> wanted=requestedLabels(commands),seen=new HashSet<>();int score=0;
        int end=Math.min(grid.length,frontPages(grid,cells,wanted.size(),limit)*cells);
        for(int i=0;i<end;i++){String n=grid[i];if(n==null||blocked(n))continue;
            if(wanted.contains(key(n))&&seen.add(key(n)))score+=2;else score--;}
        return score;
    }
    static Move frontMembershipMove(String[] grid,int cells,int limit,List<Command> commands){
        Set<String> wanted=requestedLabels(commands),present=new HashSet<>();
        int boundary=frontPages(grid,cells,wanted.size(),limit)*cells,end=Math.min(grid.length,boundary),hole=-1;
        List<Integer> duplicate=new ArrayList<>(),blockers=new ArrayList<>();
        for(int i=0;i<end;i++){String n=grid[i];if(n==null){if(hole<0)hole=i;continue;}if(blocked(n))continue;
            if(!wanted.contains(key(n)))blockers.add(i);else if(!present.add(key(n)))duplicate.add(i);}
        if(hole<0&&grid.length<boundary)hole=grid.length;
        if(hole>=0)for(int i=boundary;i<grid.length;i++){String n=grid[i];if(n!=null&&!blocked(n)&&wanted.contains(key(n))&&!present.contains(key(n))&&canMoveWithoutShiftingWidgets(grid,cells,i,hole))return new Move(i,hole,n,true);}
        int tail=-1;for(int i=boundary;i<grid.length;i++)if(grid[i]==null){tail=i;break;}
        if(tail<0&&grid.length>=boundary&&grid.length/cells<limit)tail=grid.length;
        if(tail<0)return null;
        for(int from:blockers)if(canMoveWithoutShiftingWidgets(grid,cells,from,tail))return new Move(from,tail,grid[from],true);
        // Move a surplus copy only when it blocks a missing requested app.
        if(hole<0&&present.size()<wanted.size())for(int from:duplicate)if(canMoveWithoutShiftingWidgets(grid,cells,from,tail))return new Move(from,tail,grid[from],true);
        return null;
    }
    static List<Integer> duplicateRemovals(String[] grid,List<Command> commands,int cols,int rows,Set<String> installed,Set<String> ambiguous){
        int cells=cols*rows;
        Map<String,List<Integer>> groups=new LinkedHashMap<>();
        for(int i=0;i<grid.length;i++){
            String n=grid[i];if(n!=null&&!blocked(n)&&!n.startsWith("Folder: "))groups.computeIfAbsent(key(n),k->new ArrayList<>()).add(i);
        }
        List<Integer> remove=new ArrayList<>();
        for(Map.Entry<String,List<Integer>> e:groups.entrySet()){
            List<Integer> slots=e.getValue();if(slots.size()<2)continue;
            String name=grid[slots.get(0)];
            // An uncertain label must not block cleanup of other verified copies.
            if(!installed.contains(e.getKey())||ambiguous.contains(e.getKey()))continue;
            int keep=slots.get(0);
            for(Command c:commands)if(eq(name,c.name)){
                int wanted=c.row>0?c.page*cells+(c.row-1)*cols+c.col-1:-1;
                if(slots.contains(wanted))keep=wanted;
                else for(int i:slots)if(i/cells==c.page){keep=i;break;}
                break;
            }
            for(int i:slots)if(i!=keep)remove.add(i);
        }
        return remove;
    }
    static boolean safeRemoveTarget(String label,int left,int top,int right,int bottom,int width,int height){
        return eq(label,"Remove")&&left>=0&&top>=0&&right>left&&bottom>top&&right<=width&&bottom<=height
                &&(left+right)/2f<width*.5f&&(top+bottom)/2f<height*.24f;
    }
    static String[] afterRemoval(String[] original,int from){
        if(from<0||from>=original.length||original[from]==null||blocked(original[from])||original[from].startsWith("Folder: "))throw new IllegalArgumentException("Invalid shortcut removal.");
        String[] expected=original.clone();expected[from]=null;return expected;
    }
    // Installed in the drawer is not the same as an observed workspace shortcut.
    static String unavailableReason(String name,String[] grid,int externalCount){
        for(String n:grid)if(eq(n,name))return null;
        if(externalCount==1)return null;
        return externalCount>1?"multiple scanned sources; not uniquely identifiable":"not found in scanned home-screen pages, folders or dock";
    }
    // External source is not a workspace slot. Verify that the observed destination
    // differs from the saved destination by exactly one newly created shortcut.
    static String[] cachedExternalMove(String[] original,int cells,Move m,int actualSlot,String[] observed){
        if(m.from>=0||m.to<0||actualSlot<0||actualSlot>=cells||observed.length!=cells||m.to/cells>original.length/cells)return null;
        int dest=m.to/cells,at=dest*cells+actualSlot;
        String[] updated=Arrays.copyOf(original,Math.max(original.length,(dest+1)*cells));
        if(updated[at]!=null)return null;
        updated[at]=m.name;
        for(int i=0;i<cells;i++)if(!eq(updated[dest*cells+i],observed[i]))return null;
        return updated;
    }
    // Determine which new cell was added, even if several identical labels
    // were already on the destination page.
    static int locateExternalDrop(String[] original,int cells,Move m,String[] observed){
        int found=-1;
        for(int j=0;j<observed.length;j++)if(eq(observed[j],m.name)&&cachedExternalMove(original,cells,m,j,observed)!=null){
            if(found>=0)return -1;found=j;
        }
        return found;
    }
    static final class Move{
        final int from,to;final String name;final boolean staging;
        Move(int from,int to,String name,boolean staging){this.from=from;this.to=to;this.name=name;this.staging=staging;}
    }
    // Model the expected launcher state after an observed workspace drop.
    static final class CachedMove {
        final String[] grid; final int removedPage,destinationPage; final String[] destination;
        CachedMove(String[] g,int removed,int dest,String[] d){grid=g;removedPage=removed;destinationPage=dest;destination=d;}
    }
    static CachedMove cachedMove(String[] original,int cells,Move m){
        if(m.from<0||m.from>=original.length||m.to<0||m.to/cells>original.length/cells||!eq(original[m.from],m.name))throw new IllegalArgumentException("Invalid cached source");
        String[] updated=Arrays.copyOf(original,Math.max(original.length,(m.to/cells+1)*cells));
        if(m.from==m.to)return new CachedMove(updated,-1,m.from/cells,Arrays.copyOfRange(updated,(m.from/cells)*cells,(m.from/cells+1)*cells));
        if(updated[m.to]!=null)throw new IllegalArgumentException("Destination was not empty");
        updated[m.from]=null;updated[m.to]=m.name;
        int src=m.from/cells,dest=m.to/cells;
        String[] destination=Arrays.copyOfRange(updated,dest*cells,(dest+1)*cells);
        int removed=-1;
        if(src!=dest&&emptyPage(updated,src*cells,(src+1)*cells)){
            removed=src;String[] compact=new String[updated.length-cells];
            System.arraycopy(updated,0,compact,0,src*cells);
            System.arraycopy(updated,(src+1)*cells,compact,src*cells,updated.length-(src+1)*cells);
            updated=compact;if(src<dest)dest--;
        }
        return new CachedMove(updated,removed,dest,destination);
    }
    static boolean samePage(String[] a,String[] b){
        if(a.length!=b.length)return false;for(int i=0;i<a.length;i++)if(!eq(a[i],b[i]))return false;return true;
    }
    static int countApps(String[] page){int n=0;for(String s:page)if(s!=null&&!blocked(s))n++;return n;}
    // Match the real observed page against every possible destination, not just
    // the intended index. A unique signature identifies the actual drop.
    static Move locateWorkspaceDrop(String[] original,int cells,Move requested,String[] observed){
        if(requested.from<0||observed.length!=cells)return null;
        Move match=null;
        for(int slot=0;slot<cells;slot++)if(eq(observed[slot],requested.name)){
            for(int pg=0;pg<=original.length/cells;pg++){
                int to=pg*cells+slot;
                if(to!=requested.from&&to<original.length&&original[to]!=null)continue;
                Move possible=new Move(requested.from,to,requested.name,requested.staging);
                try{CachedMove expected=cachedMove(original,cells,possible);
                    if(countApps(expected.destination)==countApps(observed)&&samePage(expected.destination,observed)){
                        if(match!=null){
                            if(!samePage(cachedMove(original,cells,match).grid,expected.grid))return null;
                            if(to==requested.to)match=possible;
                        }else match=possible;
                    }
                }catch(IllegalArgumentException ignored){}
            }
        }
        return match;
    }
    // Unique folder labels identify a folder even when page collapse or a drag
    // changes its slot. For duplicate labels, reuse only an unchanged exact cell.
    // Unmatched folders alone are candidates for inspection.
    static Map<Integer,Integer> remapKnownFolders(String[] before,String[] after,int cells){
        Map<String,List<Integer>> old=new HashMap<>(),now=new HashMap<>();
        for(int i=0;i<before.length;i++)if(before[i]!=null&&before[i].startsWith("Folder: "))old.computeIfAbsent(key(before[i]),k->new ArrayList<>()).add(i);
        for(int i=0;i<after.length;i++)if(after[i]!=null&&after[i].startsWith("Folder: "))now.computeIfAbsent(key(after[i]),k->new ArrayList<>()).add(i);
        Map<Integer,Integer> result=new HashMap<>();
        for(Map.Entry<String,List<Integer>> e:old.entrySet()){
            List<Integer> a=e.getValue(),b=now.get(e.getKey());if(b==null)continue;
            if(a.size()==1&&b.size()==1)result.put(a.get(0),b.get(0));
            else if(a.equals(b))for(int i:a)result.put(i,i);
        }
        return result;
    }
    static Map<Integer,Integer> remapUnchangedFolders(String[] before,String[] after,int cells){
        Map<Integer,Integer> mapped=remapKnownFolders(before,after,cells);
        int old=0,now=0;for(String n:before)if(n!=null&&n.startsWith("Folder: "))old++;
        for(String n:after)if(n!=null&&n.startsWith("Folder: "))now++;
        return old==now&&mapped.size()==old?mapped:null;
    }
    // Each occupied cell gets an occurrence identity from the current page map.
    // Same-label folders are separate whole shortcuts, even when neither
    // membership can be read. The planner treats their ordinals as interchangeable;
    // verified moves and cached membership remain tied to source/destination cells.
    static String[] stableIdentities(String[] grid){
        String[] ids=grid.clone();Map<String,Integer> occurrences=new HashMap<>();
        for(int at=0;at<ids.length;at++){
            String name=ids[at];if(name==null||blocked(name))continue;
            String family=name.startsWith("Folder: ")?"folder:"+key(name):"app:"+key(name);
            ids[at]=family+"#"+occurrences.merge(family,1,Integer::sum);
        }
        return ids;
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
}
