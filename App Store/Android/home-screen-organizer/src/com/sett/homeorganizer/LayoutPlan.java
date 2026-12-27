package com.sett.homeorganizer;
import java.util.*;
final class LayoutPlan {
    static String key(String s) {return s.trim().toLowerCase(Locale.ROOT);}
    static Map<Integer,String> parse(String text,int cols,int rows,int pages) {
        Map<Integer,String> targets=new LinkedHashMap<>(); Set<String> names=new HashSet<>();Set<Integer> seen=new HashSet<>();
        int cells=cols*rows;
        for(String line:text.split("\\r?\\n")) {
            if(line.trim().isEmpty())continue;
            String[] pair=line.split(":",2);
            if(pair.length!=2 || !pair[0].trim().matches("(?i)Page\\s+\\d+"))throw new IllegalArgumentException("Use one line per page: Page 1: Phone, Messages");
            int page=Integer.parseInt(pair[0].trim().replaceFirst("(?i)Page\\s+",""));
            if(page<1||page>pages||!seen.add(page))throw new IllegalArgumentException("Invalid or repeated page: "+page);
            String[] slots=pair[1].split(",",-1);if(slots.length>cells)throw new IllegalArgumentException("Too many cells on page "+page);
            for(int slot=0;slot<slots.length;slot++){String name=slots[slot].trim();if(name.isEmpty()||name.equals("-"))continue;
            if(!names.add(key(name)))throw new IllegalArgumentException("Repeated app label: "+name);
            targets.put((page-1)*cells+slot,name);}
        }
        if(targets.isEmpty())throw new IllegalArgumentException("Add at least one app.");
        return targets;
    }
    static class Move {final int from,to;final String name;Move(int f,int t,String n){from=f;to=t;name=n;}}
    static List<Move> moves(Map<Integer,String> targets,String[] original) {
        String[] grid=original.clone();List<Move> out=new ArrayList<>();
        Set<String> planned=new HashSet<>();for(String n:targets.values())planned.add(key(n));
        for(String name:targets.values()){int count=0;for(String v:grid)if(v!=null&&key(v).equals(key(name)))count++;if(count!=1)throw new IllegalArgumentException(name+": "+(count==0?"not found on scanned pages; add it to the home screen first":"duplicate visible label; rename or remove one shortcut"));}
        for(Map.Entry<Integer,String> e:targets.entrySet()){String v=grid[e.getKey()];if(v!=null&&!planned.contains(key(v)))throw new IllegalArgumentException("Target cell contains "+v+". Move it manually or include it in the plan.");}
        for(int tries=0;tries<grid.length*3;tries++){
            boolean complete=true,progress=false;
            for(Map.Entry<Integer,String> e:targets.entrySet()){
                int to=e.getKey();String name=e.getValue();if(grid[to]!=null&&key(grid[to]).equals(key(name)))continue;complete=false;
                if(grid[to]==null){int from=find(grid,name);move(grid,out,from,to);progress=true;}
            }
            if(complete)return out;
            if(!progress){int spare=-1,from=-1;for(int i=0;i<grid.length;i++)if(grid[i]==null&&!targets.containsKey(i)){spare=i;break;}
                for(Map.Entry<Integer,String> e:targets.entrySet()){if(grid[e.getKey()]!=null&&!key(grid[e.getKey()]).equals(key(e.getValue()))){from=e.getKey();break;}}
                if(spare<0||from<0)throw new IllegalArgumentException("A swap needs an empty unassigned cell. Free one cell and rescan.");
                move(grid,out,from,spare);
            }
        }
        throw new IllegalArgumentException("Layout cannot be resolved safely.");
    }
    static int find(String[] a,String n){for(int i=0;i<a.length;i++)if(a[i]!=null&&key(a[i]).equals(key(n)))return i;throw new IllegalArgumentException("App not found: "+n);}
    static void move(String[] a,List<Move> m,int f,int t){m.add(new Move(f,t,a[f]));a[t]=a[f];a[f]=null;}
}
