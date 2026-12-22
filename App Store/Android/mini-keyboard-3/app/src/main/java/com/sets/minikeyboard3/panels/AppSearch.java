package com.sets.minikeyboard3.panels;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

public final class AppSearch {
    private static final int MAX_RESULTS=4;
    private AppSearch(){}
    public static <T> List<T> matches(List<T> entries,String query,Function<T,String> label){
        String q=query.trim().toLowerCase(Locale.ROOT);
        List<T> result=new ArrayList<>();
        if(q.isEmpty())return result;
        for(T entry:entries)
            if(label.apply(entry).toLowerCase(Locale.ROOT).contains(q))result.add(entry);
        result.sort(Comparator.comparingInt((T entry)->label.apply(entry).toLowerCase(Locale.ROOT).indexOf(q))
            .thenComparing(entry->label.apply(entry).toLowerCase(Locale.ROOT)));
        if(result.size()>MAX_RESULTS)result.subList(MAX_RESULTS,result.size()).clear();
        return result;
    }
}
