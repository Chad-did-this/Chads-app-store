package com.sett.livetxt;

import android.app.Activity;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.os.*;
import android.text.*;
import android.text.style.BackgroundColorSpan;
import android.view.*;
import android.widget.*;
import java.text.DateFormat;
import java.util.Date;
import java.util.Locale;
import static android.view.ViewGroup.LayoutParams.*;

public final class ReaderActivity extends Activity {
    private static final int PICK = 41;
    private static final long HIGHLIGHT_MS = 2000L;
    private static final int INK = 0xff0c161c, PANEL = 0xff111f27, LINE = 0xff25353e;
    private static final int WHITE = 0xffeef6f6, SOFT = 0xffa9bec8, MINT = 0xff8af2d0;
    private static final String KEY = "last";
    private SharedPreferences settings;
    private DocumentWatch watch;
    private Uri uri;
    private String text;
    private boolean visible, canRestore, editPending, touching;
    private int size, jump = -1, savedPosition, savedLeft, sequence, layoutWidth;
    private long lastEdit;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Runnable clearMark = this::clearHighlight;
    private final Runnable finishGesture = () -> {
        if (editPending && !touching && visible && !isDestroyed()) showEdit();
    };
    private BackgroundColorSpan mark;

    private LinearLayout root, controls;
    private TextView title, status, body, hint;
    private Typography plane;
    private HorizontalScrollView wide;
    private ScrollView scroller;
    private View welcome, reader, header;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        settings = getSharedPreferences("reading", MODE_PRIVATE);
        size = settings.getInt("size", 16);
        buildScreen();
        if (state != null && state.containsKey("file")) {
            choose(Uri.parse(state.getString("file")), false, state.getInt("position"));
            savedLeft = state.getInt("left");
        } else if (!fromFiles(getIntent())) {
            String last = settings.getString(KEY, null);
            if (last != null) {
                choose(Uri.parse(last), false, settings.getInt("position",0));
                savedLeft = settings.getInt("left",0);
            }
        }
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (fromFiles(intent)) setIntent(intent);
    }

    private boolean fromFiles(Intent i) {
        if (i == null || !Intent.ACTION_VIEW.equals(i.getAction()) || i.getData() == null) return false;
        if (i.getData().equals(uri) && text != null) {
            if (watch != null) watch.refresh();
            return true;
        }
        return choose(i.getData(), false, 0);
    }

    private void openPicker() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("text/*");
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        if (uri != null && android.provider.DocumentsContract.isDocumentUri(this, uri))
            i.putExtra(android.provider.DocumentsContract.EXTRA_INITIAL_URI, uri);
        try { startActivityForResult(i, PICK); }
        catch (ActivityNotFoundException e) {
            Toast.makeText(this, "No Android file picker available", Toast.LENGTH_LONG).show();
        }
    }

    @Override protected void onActivityResult(int code, int result, Intent i) {
        super.onActivityResult(code, result, i);
        if (code == PICK && result == RESULT_OK && i != null && i.getData() != null)
            choose(i.getData(), true, 0);
    }

    private boolean choose(Uri requested, boolean fromPicker, int position) {
        if (!"content".equals(requested.getScheme()) || requested.getAuthority() == null) return false;
        stopWatch();
        String last = settings.getString(KEY, null);
        if (fromPicker) {
            try {
                getContentResolver().takePersistableUriPermission(requested,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION);
                settings.edit().putString(KEY, requested.toString())
                        .putInt("position",0).putInt("left",0).apply();
                if (last != null && !last.equals(requested.toString())) {
                    try { getContentResolver().releasePersistableUriPermission(Uri.parse(last),
                            Intent.FLAG_GRANT_READ_URI_PERMISSION); }
                    catch (SecurityException ignored) {}
                }
            } catch (SecurityException unsupported) {
                Toast.makeText(this, "This provider only allows temporary access", Toast.LENGTH_SHORT).show();
            }
        }
        uri = requested;
        canRestore = uri.toString().equals(settings.getString(KEY,null));
        savedPosition = position;
        text = null; jump = -1; lastEdit = 0; sequence++;
        editPending = touching = false;
        ui.removeCallbacks(finishGesture);
        ui.removeCallbacks(clearMark);
        mark = null;
        plane.newPage();
        body.setText("");
        savedLeft = 0;
        wide.scrollTo(0,0);
        scroller.scrollTo(0,0);
        title.setText("Live TXT");
        status.setText("Opening…");
        status.setTextColor(SOFT);
        welcome.setVisibility(View.GONE);
        header.setVisibility(View.VISIBLE);
        reader.setVisibility(View.VISIBLE);
        controls.setVisibility(View.VISIBLE);
        hint.setText("Opening file…");
        hint.setVisibility(View.VISIBLE);
        if (visible) beginWatch();
        return true;
    }

    @Override protected void onStart() {
        super.onStart();
        visible = true;
        if (uri != null) beginWatch();
    }

    @Override protected void onResume() {
        super.onResume();
        if (watch != null) watch.refresh();
        if (editPending) wide.postOnAnimation(finishGesture);
    }

    @Override protected void onStop() {
        touching = false;
        ui.removeCallbacks(finishGesture);
        visible = false;
        stopWatch();
        if (canRestore && text != null) settings.edit().putInt("position",anchor())
                .putInt("left",wide.getScrollX()).apply();
        super.onStop();
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        if (uri != null) {
            out.putString("file",uri.toString());
            out.putInt("position",text == null ? savedPosition : anchor());
            out.putInt("left",text == null ? savedLeft : wide.getScrollX());
        }
        super.onSaveInstanceState(out);
    }

    @Override protected void onDestroy() {
        ui.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    private void beginWatch() {
        stopWatch();
        watch = new DocumentWatch(getContentResolver(),uri,text,this::onRead);
        watch.start();
    }

    private void stopWatch() {
        if (watch != null) watch.close();
        watch = null;
    }

    private void onRead(String name, String fresh, String error) {
        title.setText(name);
        if (error != null) {
            status.setTextColor(0xffffbe88);
            status.setText(error);
            hint.setVisibility(text == null || text.isEmpty() ? View.VISIBLE : View.GONE);
            hint.setText(error + "\n\nTap the folder to choose a file.");
            return;
        }
        boolean initial = text == null;
        if (!fresh.equals(text)) {
            int position = initial ? savedPosition : anchor();
            int offset = initial ? 0 : offsetInLine();
            TextFile.Edit edit = initial ? null : new TextFile.Edit(text, fresh);
            text = fresh;
            if (edit != null) {
                lastEdit = System.currentTimeMillis();
                position = edit.move(position);
                jump = edit.target(fresh);
                editPending = !fresh.isEmpty();
            }
            render(position,offset,initial ? savedLeft : wide.getScrollX(),edit);
        }
        hint.setText("This file is empty.\nNew text will appear here.");
        hint.setVisibility(fresh.isEmpty() ? View.VISIBLE : View.GONE);
        status.setTextColor(MINT);
        int lines = fresh.isEmpty() ? 0 : 1;
        for (int i=0; i<fresh.length()-1; i++) if (fresh.charAt(i)=='\n') lines++;
        String info = "●  Live   ·   " + String.format(Locale.getDefault(),"%,d",lines)
                + (lines == 1 ? " line" : " lines");
        if (lastEdit != 0) info += "   ·   " +
            DateFormat.getTimeInstance(DateFormat.MEDIUM).format(new Date(lastEdit));
        status.setText(info);
    }

    private int anchor() {
        Layout l = body.getLayout();
        if (l == null) return 0;
        int y = Math.max(0,plane.page(scroller.getScrollY())-body.getTotalPaddingTop());
        return l.getLineStart(l.getLineForVertical(y));
    }

    private int offsetInLine() {
        Layout l = body.getLayout();
        if (l == null) return 0;
        int y = plane.page(scroller.getScrollY())-body.getTotalPaddingTop();
        return y - l.getLineTop(l.getLineForVertical(Math.max(0,y)));
    }

    private void render(int position, int offset, int left, TextFile.Edit edit) {
        if (text == null || wide.getWidth()==0) return;
        int token = ++sequence;
        layoutWidth = wide.getWidth();
        clearHighlight();
        plane.viewport(layoutWidth);
        SpannableString shown = new SpannableString(text);
        Typography.borders(text,shown);
        if (edit != null && !text.isEmpty()) {
            int start = edit.start, end = edit.after;
            if (start == end) {
                start = text.lastIndexOf('\n', Math.max(-1,start-1))+1;
                end = text.indexOf('\n',edit.start);
                if (end < 0) end = text.length();
            }
            if (end>start) {
                mark = new BackgroundColorSpan(0x6636ab8f);
                shown.setSpan(mark,start,end,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                ui.postDelayed(clearMark,HIGHLIGHT_MS);
            }
        }
        body.setText(shown, TextView.BufferType.SPANNABLE);
        // Restore before the new page is painted. A frame callback can run before
        // layout and a second callback can leave a frame at the top in between.
        body.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override public boolean onPreDraw() {
                if (token != sequence || isDestroyed()) {
                    body.getViewTreeObserver().removeOnPreDrawListener(this);
                    return true;
                }
                if (body.getLayout()==null || body.isLayoutRequested()) {
                    body.postInvalidateOnAnimation();
                    return true;
                }
                body.getViewTreeObserver().removeOnPreDrawListener(this);
                int y = position==0 && offset<=0 ? 0 : topOf(position)+offset;
                wide.scrollTo(left,0);
                scroller.scrollTo(0,Math.max(0,plane.screen(y)));
                if (editPending) showEdit();
                return true;
            }
        });
    }

    private int topOf(int pos) {
        Layout l = body.getLayout();
        return body.getTotalPaddingTop() +
            l.getLineTop(l.getLineForOffset(Math.min(pos,l.getText().length())));
    }

    private void clearHighlight() {
        ui.removeCallbacks(clearMark);
        if (mark == null) return;
        if (body.getText() instanceof Spannable)
            ((Spannable)body.getText()).removeSpan(mark);
        mark = null;
        // Repaint even if no scroll, keypress or touch follows this save.
        body.invalidate();
    }

    // A swipe moves the page; it never disables following. If an edit arrives
    // while a finger is down, show the newest change just after release.
    private void showEdit() {
        if (!editPending || touching || !visible || text == null) return;
        if (body.getLayout() == null || body.isLayoutRequested() || wide.getWidth()==0) return;
        editPending = false;
        int p = Math.max(0,Math.min(jump,text.length()));
        Layout lines = body.getLayout();
        int row = lines.getLineForOffset(p);
        int y = plane.screen(body.getTotalPaddingTop()+lines.getLineTop(row));
        int bottom = plane.screen(body.getTotalPaddingTop()+lines.getLineBottom(row));
        int from = scroller.getScrollY(), height = scroller.getHeight();
        if (y < from) scroller.scrollTo(0,Math.max(0,y-dp(8)));
        else if (bottom > from+height) scroller.scrollTo(0,bottom-height+dp(8));
        if (wide.getWidth() > 0) {
            int x = plane.screen(body.getTotalPaddingLeft() + Math.round(
                    lines.getPrimaryHorizontal(Math.min(p,lines.getText().length()))));
            int advance=plane.screen((int)Math.ceil(body.getTextSize()));
            int width = wide.getWidth(), left = wide.getScrollX();
            if (x < left) wide.scrollTo(Math.max(0,x-dp(12)),0);
            else if (x+advance>left+width)
                wide.scrollTo(x+advance-width+dp(12),0);
        }
    }

    private void changeType(int delta) {
        int next = Math.max(8,Math.min(32,size+delta));
        if (next==size) return;
        // Scale a single canvas. Do not replace the text, selection, or edit highlight.
        int x=plane.page(wide.getScrollX()), y=plane.page(scroller.getScrollY());
        size=next;
        settings.edit().putInt("size",size).apply();
        plane.setZoom(size);
        int current=sequence;
        plane.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener(){
            @Override public boolean onPreDraw(){
                plane.getViewTreeObserver().removeOnPreDrawListener(this);
                if (sequence==current && !isDestroyed()) {
                    wide.scrollTo(plane.screen(x),0);
                    scroller.scrollTo(0,plane.screen(y));
                }
                return true;
            }
        });
    }

    private void buildScreen() {
        root = column(INK);
        root.setOnApplyWindowInsetsListener((v,i)-> {
            int l=i.getSystemWindowInsetLeft(), t=i.getSystemWindowInsetTop();
            int r=i.getSystemWindowInsetRight(), b=i.getSystemWindowInsetBottom();
            if (Build.VERSION.SDK_INT>=28 && i.getDisplayCutout()!=null) {
                DisplayCutout c=i.getDisplayCutout();
                l=Math.max(l,c.getSafeInsetLeft()); t=Math.max(t,c.getSafeInsetTop());
                r=Math.max(r,c.getSafeInsetRight()); b=Math.max(b,c.getSafeInsetBottom());
            }
            v.setPadding(l,t,r,b);
            return i;
        });
        setContentView(root);
        welcome = landing();
        root.addView(welcome,new LinearLayout.LayoutParams(MATCH_PARENT,0,1));
        LinearLayout row = bar();
        header = row;
        row.setPadding(dp(16),dp(8),dp(12),dp(8));
        LinearLayout meta = column(PANEL);
        title = label("Live TXT",18,WHITE,true);
        title.setSingleLine(); title.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        status = label("Watching",12,MINT,false);
        status.setPadding(0,dp(3),0,0);
        meta.addView(title);
        meta.addView(status);
        row.addView(meta,new LinearLayout.LayoutParams(0,WRAP_CONTENT,1));
        ImageButton open = new ImageButton(this);
        open.setImageResource(R.drawable.folder);
        open.setContentDescription("Open another text file");
        open.setBackground(surface(LINE,16));
        open.setOnClickListener(v -> openPicker());
        row.addView(open,dp(48),dp(48));
        root.addView(row,MATCH_PARENT,WRAP_CONTENT);

        FrameLayout page = new FrameLayout(this);
        reader = page;
        wide = new PageScroller();
        wide.setFillViewport(true);
        wide.setHorizontalScrollBarEnabled(true);
        wide.setSaveEnabled(false);
        scroller = new ScrollView(this);
        scroller.setVerticalScrollBarEnabled(true);
        scroller.setSaveEnabled(false);
        body = new TextView(this) {
            // A focused selectable TextView can request the first character
            // after setText(). The reader, not the reset caret, owns the viewport.
            @Override public boolean requestRectangleOnScreen(Rect rect, boolean immediate) {
                if (!hasSelection() && !touching) return false;
                return super.requestRectangleOnScreen(rect,immediate);
            }
        };
        body.setTextColor(WHITE);
        body.setBreakStrategy(Layout.BREAK_STRATEGY_SIMPLE);
        body.setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE);
        body.setPadding(dp(12),dp(14),dp(12),dp(32));
        body.setTextIsSelectable(true);
        body.setSaveEnabled(false);
        plane=new Typography(this,body,size);
        scroller.addView(plane,WRAP_CONTENT,WRAP_CONTENT);
        wide.addView(scroller,WRAP_CONTENT,MATCH_PARENT);
        wide.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob) -> {
            if (r-l>0 && layoutWidth!=r-l && text!=null) {
                int pos = layoutWidth==0 ? savedPosition : anchor();
                int left = layoutWidth==0 ? savedLeft : wide.getScrollX();
                wide.post(() -> { if (layoutWidth!=wide.getWidth()) render(pos,0,left,null); });
            }
        });
        page.addView(wide,MATCH_PARENT,MATCH_PARENT);
        hint = label("",16,SOFT,false);
        hint.setGravity(Gravity.CENTER);
        page.addView(hint,new FrameLayout.LayoutParams(MATCH_PARENT,WRAP_CONTENT,Gravity.CENTER));
        root.addView(page,new LinearLayout.LayoutParams(MATCH_PARENT,0,1));

        controls=bar();
        TextView minus=button("A−",PANEL,WHITE,v->changeType(-1));
        minus.setContentDescription("Smaller text");
        TextView plus=button("A+",PANEL,WHITE,v->changeType(1));
        plus.setContentDescription("Larger text");
        controls.addView(minus,new LinearLayout.LayoutParams(0,dp(48),1));
        controls.addView(plus,new LinearLayout.LayoutParams(0,dp(48),1));
        root.addView(controls,MATCH_PARENT,WRAP_CONTENT);
        reader.setVisibility(View.GONE);
        header.setVisibility(View.GONE);
        controls.setVisibility(View.GONE);
    }

    // Decide direction once per swipe so a slightly diagonal motion doesn't
    // jump sideways while a reader is scrolling down a long document.
    private final class PageScroller extends HorizontalScrollView {
        private final int slop;
        private float downX, downY;
        private boolean locked, sideways;

        PageScroller() {
            super(ReaderActivity.this);
            slop = ViewConfiguration.get(getContext()).getScaledTouchSlop();
        }

        @Override public boolean dispatchTouchEvent(MotionEvent e) {
            if (e.getActionMasked()==MotionEvent.ACTION_DOWN) {
                touching=true;
                ui.removeCallbacks(finishGesture);
                downX=e.getX(); downY=e.getY();
                locked=sideways=false;
            } else if (e.getActionMasked()==MotionEvent.ACTION_MOVE && !locked) {
                float dx=Math.abs(e.getX()-downX), dy=Math.abs(e.getY()-downY);
                if (Math.max(dx,dy)>slop) {
                    boolean canPan=canScrollHorizontally(1)||canScrollHorizontally(-1);
                    locked=true;
                    sideways=dx>dy && canPan;
                }
            }
            boolean handled=super.dispatchTouchEvent(e);
            if (e.getActionMasked()==MotionEvent.ACTION_UP ||
                    e.getActionMasked()==MotionEvent.ACTION_CANCEL || !handled) {
                touching=false;
                if (editPending) ui.postDelayed(finishGesture,120);
            }
            return handled;
        }

        @Override public boolean onInterceptTouchEvent(MotionEvent e) {
            if (e.getActionMasked()==MotionEvent.ACTION_MOVE && !sideways) return false;
            return super.onInterceptTouchEvent(e);
        }
    }

    private View landing() {
        ScrollView canvas = new ScrollView(this);
        canvas.setFillViewport(true);
        LinearLayout page = column(INK);
        page.setGravity(Gravity.CENTER);
        page.setPadding(dp(26),dp(12),dp(26),dp(26));
        canvas.addView(page,MATCH_PARENT,WRAP_CONTENT);
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.page);
        page.addView(logo,dp(146),dp(146));
        TextView brand=label("LIVE TXT",13,MINT,true);
        brand.setLetterSpacing(.16f);
        page.addView(brand,WRAP_CONTENT,WRAP_CONTENT);
        TextView hero=label("Read as it changes.",30,WHITE,true);
        hero.setLetterSpacing(-.035f);
        hero.setGravity(Gravity.CENTER);
        hero.setPadding(0,dp(13),0,dp(10));
        page.addView(hero,WRAP_CONTENT,WRAP_CONTENT);
        TextView sub=label("Open a text file. New edits appear here\nwithout reopening it.",16,SOFT,false);
        sub.setLineSpacing(0,1.22f);
        sub.setGravity(Gravity.CENTER);
        page.addView(sub,WRAP_CONTENT,WRAP_CONTENT);
        TextView start=button("Open TXT file",MINT,INK,v->openPicker());
        start.setTextSize(17);
        LinearLayout.LayoutParams box=new LinearLayout.LayoutParams(MATCH_PARENT,dp(56));
        box.topMargin=dp(34);
        page.addView(start,box);
        TextView foot=label("Read-only    ·    No uploads",13,SOFT,false);
        foot.setPadding(0,dp(17),0,0);
        page.addView(foot,WRAP_CONTENT,WRAP_CONTENT);
        return canvas;
    }

    private LinearLayout column(int color) {
        LinearLayout v=new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL);
        v.setBackgroundColor(color);
        return v;
    }
    private LinearLayout bar() {
        LinearLayout v=column(PANEL);
        v.setOrientation(LinearLayout.HORIZONTAL);
        v.setGravity(Gravity.CENTER_VERTICAL);
        v.setPadding(dp(10),dp(9),dp(12),dp(9));
        return v;
    }
    private int dp(int n) { return Math.round(n*getResources().getDisplayMetrics().density); }
    private TextView label(String s,int sp,int color,boolean bold) {
        TextView v=new TextView(this);
        v.setText(s);
        v.setTextSize(sp);
        v.setTextColor(color);
        v.setTypeface(Typeface.create(bold?"sans-serif-medium":"sans-serif",Typeface.NORMAL));
        return v;
    }
    private TextView button(String s,int background,int fg,View.OnClickListener action) {
        Button v=new Button(this);
        v.setText(s);
        v.setTextSize(15);
        v.setTextColor(fg);
        v.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        v.setAllCaps(false);
        v.setGravity(Gravity.CENTER);
        v.setMinWidth(0); v.setMinimumWidth(0);
        v.setPadding(dp(3),0,dp(3),0);
        v.setBackground(surface(background,15));
        v.setStateListAnimator(null);
        v.setOnClickListener(action);
        return v;
    }
    private Drawable surface(int color,int radius) {
        GradientDrawable bg=new GradientDrawable();
        bg.setCornerRadius(dp(radius));
        bg.setColor(color);
        return new RippleDrawable(ColorStateList.valueOf(0x38ffffff),bg,null);
    }
}
