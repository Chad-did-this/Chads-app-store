package com.sett.homeorganizerlab;

import java.util.*;

/** Batches define page membership, never a prescribed row or column. */
final class BatchPlanner {
    static final class Page {
        final int batch, capacity; final List<String> apps;
        Page(int b,int c,List<String> a){batch=b;capacity=c;apps=new ArrayList<>(a);}
    }
    static List<Page> plan(List<List<String>> batches,int cells,int[] reserved){
        if(cells<1)throw new IllegalArgumentException("Invalid grid.");
        List<Page> result=new ArrayList<>();Set<String> seen=new HashSet<>();
        for(int b=0;b<batches.size();b++){
            List<String> batch=batches.get(b);
            if(batch.isEmpty())throw new IllegalArgumentException("Pixel removes empty pages. Use a one-app batch instead.");
            for(String id:batch)if(!seen.add(id))throw new IllegalArgumentException("App already assigned to a batch: "+id);
            int at=0;
            while(at<batch.size()){
                int i=result.size();if(i>=64)throw new IllegalArgumentException("Plan is too large.");
                int capacity=cells-(i<reserved.length?reserved[i]:0);
                if(capacity<0||capacity>cells)throw new IllegalArgumentException("Invalid widget reservation.");
                int n=Math.min(capacity,batch.size()-at);
                result.add(new Page(b,capacity,batch.subList(at,at+n)));at+=n;
            }
        }
        return result;
    }
}
