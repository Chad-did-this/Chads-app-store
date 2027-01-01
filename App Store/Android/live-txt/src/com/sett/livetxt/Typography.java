package com.sett.livetxt;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.text.Spannable;
import android.text.Spanned;
import android.text.style.ReplacementSpan;
import android.util.TypedValue;
import android.widget.FrameLayout;
import android.widget.TextView;

/** One document layout in page pixels. A-/A+ change only the view transform. */
final class Typography extends FrameLayout {
    static final int BASE = 16;
    private final TextView body;
    private int minimum, widest;
    private float scale = 1;

    Typography(Context context, TextView body, int size) {
        super(context);
        this.body = body;
        body.setTypeface(Typeface.MONOSPACE);
        body.setTextSize(TypedValue.COMPLEX_UNIT_SP, BASE);
        body.setLineSpacing(0f, 1.04f);
        body.setHorizontallyScrolling(true);
        body.setMaxWidth(1 << 20);
        body.setPivotX(0); body.setPivotY(0);
        body.setFontFeatureSettings("'liga' 0, 'kern' 0");
        body.setTextDirection(TEXT_DIRECTION_FIRST_STRONG_LTR);
        addView(body, LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        setZoom(size);
    }

    void newPage() { widest = 0; requestLayout(); }
    void viewport(int width) { minimum = width; requestLayout(); }
    void setZoom(int size) {
        scale = size / (float) BASE;
        body.setScaleX(scale);
        body.setScaleY(scale);
        requestLayout();
    }
    int screen(int pagePx) { return Math.round(pagePx * scale); }
    int page(int screenPx) { return Math.round(screenPx / scale); }

    @Override protected void onMeasure(int widthSpec,int heightSpec) {
        int natural = MeasureSpec.makeMeasureSpec(0,MeasureSpec.UNSPECIFIED);
        body.measure(natural,natural);
        // Do not pull a panned page back to the left during a short/truncated save.
        widest = Math.max(widest, Math.max(minimum, body.getMeasuredWidth()));
        setMeasuredDimension(Math.max(minimum,(int)Math.ceil(widest * scale)),
                (int)Math.ceil(body.getMeasuredHeight() * scale));
    }
    @Override protected void onLayout(boolean changed,int l,int t,int r,int b) {
        body.layout(0,0,body.getMeasuredWidth(),body.getMeasuredHeight());
    }

    // A fallback font may make U+2500 wider than ASCII even in MONOSPACE.
    // Draw the box grid ourselves. Leave the underlying selectable text untouched.
    static void borders(String text, Spannable shown) {
        int count=0;
        for(int i=0;i<text.length();) {
            char ch=text.charAt(i);
            if (ch<'\u2500' || ch>'\u257f') { i++; continue; }
            int end=i+1;
            while(end<text.length() && text.charAt(end)>='\u2500' &&
                    text.charAt(end)<='\u257f') end++;
            if (++count > 30000) return;
            int width=TextFile.borderColumns(text,i,end);
            shown.setSpan(new Cells(width),i,end,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            i=end;
        }
    }

    private static final class Cells extends ReplacementSpan {
        final int columns;
        Cells(int columns) { this.columns=columns; }
        @Override public int getSize(Paint p,CharSequence s,int start,int end,Paint.FontMetricsInt fm){
            if(fm!=null) p.getFontMetricsInt(fm);
            return Math.round(columns*p.measureText("0"));
        }
        @Override public void draw(Canvas c,CharSequence s,int start,int end,float x,
                                   int top,int y,int bottom,Paint p) {
            float cw=p.measureText("0"), mid=(top+bottom)*.5f, half=Math.max(.65f,cw*.052f);
            float right=x+cw*columns;
            if(p instanceof android.text.TextPaint) {
                int bg=((android.text.TextPaint)p).bgColor;
                if(bg!=0) {
                    int old=p.getColor(); p.setColor(bg);
                    c.drawRect(x,top,right,bottom,p);p.setColor(old);
                }
            }
            for(int i=start;i<end;i++) {
                char g=s.charAt(i);
                float a=x+cw*(i-start);
                if(i==end-1) a=right-cw;
                float b=a+cw, m=a+cw*.5f;
                if(g=='─') {
                    while(i+1<end && s.charAt(i+1)=='─') i++;
                    b=(i==end-2?right-cw:x+cw*(i+1-start));
                    c.drawRect(a-.3f,mid-half,b+.3f,mid+half,p);
                    continue;
                }
                if("│┌┐└┘├┤┬┴┼".indexOf(g)<0) {
                    float w=p.measureText(s,i,i+1);
                    c.drawText(s,i,i+1,m-w*.5f,y,p);
                    continue;
                }
                if("│└┘├┤┴┼".indexOf(g)>=0)c.drawRect(m-half,top,m+half,mid+half,p);
                if("│┌┐├┤┬┼".indexOf(g)>=0)c.drawRect(m-half,mid-half,m+half,bottom,p);
                if("┐┘┤┬┴┼".indexOf(g)>=0)c.drawRect(a-.3f,mid-half,m+half,mid+half,p);
                if("┌└├┬┴┼".indexOf(g)>=0)c.drawRect(m-half,mid-half,b+.3f,mid+half,p);
            }
        }
    }
}
