package com.sett.livetxt;

import android.graphics.Paint;
import android.graphics.Typeface;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.AbsoluteSizeSpan;

/** Scale neighboring lines of ASCII lettering as one unit. Never edit the underlying text. */
final class Typography {
    static float format(SpannableString output, int width, float normal, boolean fit) {
        String s = output.toString();
        Paint mono = new Paint(Paint.ANTI_ALIAS_FLAG);
        mono.setTypeface(Typeface.MONOSPACE);
        mono.setTextSize(normal);
        float advance = mono.measureText("M");
        int firstArt = -1, longestArt = 0, longest = 1;
        int start = 0;
        while (start <= s.length()) {
            int end = s.indexOf('\n',start);
            if (end == -1) end = s.length();
            int columns = 0, strokes = 0, words = 0;
            for (int p=start; p<end; p++) {
                char ch = s.charAt(p);
                columns += ch=='\t' ? 4 : 1;
                if ("_-|\\/+=<>".indexOf(ch)>=0) strokes++;
                if (Character.isLetterOrDigit(ch)) words++;
            }
            longest = Math.max(longest,columns);
            if (!fit && strokes>=3 && (words==0 || strokes>words*2)) {
                if (firstArt == -1) firstArt = start;
                longestArt = Math.max(columns,longestArt);
            } else if (firstArt>=0) {
                shrink(output,firstArt,start,longestArt,width,advance,normal);
                firstArt=-1;
                longestArt=0;
            }
            start = end+1;
        }
        if (firstArt>=0) shrink(output,firstArt,s.length(),longestArt,width,advance,normal);
        if (!fit) return normal;
        return Math.min(normal,Math.max(5f, (float)Math.floor(normal*width/(advance*Math.min(160,longest)))));
    }

    private static void shrink(SpannableString output,int start,int end,int columns,
                               int width,float advance,float normal) {
        if (advance*columns<=width) return;
        int px=Math.max(5,(int)Math.floor(normal*width/(advance*Math.min(160,columns))));
        output.setSpan(new AbsoluteSizeSpan(px),start,end,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }
}
