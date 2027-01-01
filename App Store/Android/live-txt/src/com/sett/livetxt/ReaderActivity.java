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
    private static final int INK = 0xff0c161c, PANEL = 0xff111f27, LINE = 0xff25353e;
    private static final int WHITE = 0xffeef6f6, SOFT = 0xffa9bec8, MINT = 0xff8af2d0;
    private static final String KEY = "last";
    private SharedPreferences settings;
    private DocumentWatch watch;
    private Uri uri;
    private String text;
    private boolean visible, wrap, follow, canRestore;
    private int size, jump = -1, savedPosition, savedLeft, sequence, layoutWidth;
    private long lastEdit;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Runnable clearMark = this::clearHighlight;
    private BackgroundColorSpan mark;

    private LinearLayout root, controls;
    private TextView title, status, body, hint, followButton, wrapButton, latest;
    private HorizontalScrollView wide;
    private ScrollView scroller;
    private View welcome, reader, header;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        settings = getSharedPreferences("reading", MODE_PRIVATE);
        size = settings.getInt("size", 16);
        // The old Fit switch could shrink every line. Never migrate it to the new reader.
        wrap = settings.getBoolean("wrap", false);
        follow = settings.getBoolean("follow", true);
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
        ui.removeCallbacks(clearMark);
        mark = null;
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
        latest.setVisibility(View.GONE);
        updateButtons();
        if (visible) beginWatch();
        return true;
    }

    @Override protected void onStart() {
        super.onStart();
        visible = true;
        if (uri != null) beginWatch();
    }

    @Override protected void onStop() {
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
                latest.setVisibility(follow || fresh.isEmpty() ? View.GONE : View.VISIBLE);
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
        int y = Math.max(0,scroller.getScrollY()-body.getTotalPaddingTop());
        return l.getLineStart(l.getLineForVertical(y));
    }

    private int offsetInLine() {
        Layout l = body.getLayout();
        if (l == null) return 0;
        int y = scroller.getScrollY()-body.getTotalPaddingTop();
        return y - l.getLineTop(l.getLineForVertical(Math.max(0,y)));
    }

    private void render(int position, int offset, int left, TextFile.Edit edit) {
        if (text == null || wide.getWidth()==0) return;
        int token = ++sequence;
        layoutWidth = wide.getWidth();
        clearHighlight();
        Typography.apply(body,layoutWidth,size,wrap);
        SpannableString shown = new SpannableString(text);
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
                ui.postDelayed(clearMark,3200);
            }
        }
        body.setText(shown, TextView.BufferType.SPANNABLE);
        final boolean chase = edit != null && follow;
        body.postOnAnimation(() -> restore(token,position,offset,left,chase));
    }

    private void restore(int token, int pos, int offset, int left, boolean chase) {
        if (token != sequence || isDestroyed()) return;
        if (body.getLayout() == null || body.isLayoutRequested()) {
            body.postOnAnimation(() -> restore(token,pos,offset,left,chase));
            return;
        }
        if (chase && follow) goToEdit();
        else {
            wide.scrollTo(wrap ? 0 : left,0);
            scroller.scrollTo(0, pos == 0 && offset<=0 ? 0 : topOf(pos) + offset);
        }
    }

    private int topOf(int pos) {
        Layout l = body.getLayout();
        return body.getTotalPaddingTop() +
            l.getLineTop(l.getLineForOffset(Math.min(pos,l.getText().length())));
    }

    private void clearHighlight() {
        ui.removeCallbacks(clearMark);
        if (mark != null && body.getText() instanceof Spannable)
            ((Spannable)body.getText()).removeSpan(mark);
        mark = null;
    }

    private void goToEdit() {
        if (text == null || body.getLayout() == null) return;
        int p = jump;
        if (p<0) {
            p=text.length();
            while (p>0 && Character.isWhitespace(text.charAt(p-1))) p--;
        }
        int y = topOf(p), from = scroller.getScrollY(), height = scroller.getHeight();
        if (y < from || y+body.getLineHeight()+dp(24) > from+height)
            scroller.scrollTo(0,Math.max(0,y-height*2/3));
        if (!wrap && wide.getWidth() > 0) {
            Layout lines = body.getLayout();
            int x = body.getTotalPaddingLeft() + Math.round(
                    lines.getPrimaryHorizontal(Math.min(p,lines.getText().length())));
            int margin = dp(25), width = wide.getWidth(), left = wide.getScrollX();
            if (x < left+margin || x > left+width-margin)
                wide.scrollTo(Math.max(0,x-width*2/3),0);
        }
        latest.setVisibility(View.GONE);
    }

    private void setFollow(boolean enabled) {
        follow = enabled;
        settings.edit().putBoolean("follow",follow).apply();
        updateButtons();
        if (follow) goToEdit();
    }

    private void changeType(int delta) {
        int pos = anchor();
        int oldSize = size;
        if (delta == 0) wrap = !wrap;
        else size = Math.max(8,Math.min(32,size+delta));
        int left = delta == 0 ? 0 : Math.round(wide.getScrollX()*(float)size/oldSize);
        settings.edit().putInt("size",size).putBoolean("wrap",wrap).apply();
        updateButtons();
        render(pos,0,left,null);
    }

    private void updateButtons() {
        toggle(followButton,follow);
        toggle(wrapButton,wrap);
    }

    private void toggle(TextView v, boolean on) {
        v.setSelected(on);
        v.setBackground(surface(on ? MINT : LINE,15));
        v.setTextColor(on ? INK : WHITE);
        v.setContentDescription(v.getText() + (on ? ", on" : ", off"));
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
        body = label("",size,WHITE,false);
        body.setBreakStrategy(Layout.BREAK_STRATEGY_SIMPLE);
        body.setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE);
        body.setPadding(dp(12),dp(14),dp(12),dp(72));
        body.setTextIsSelectable(true);
        body.setSaveEnabled(false);
        scroller.addView(body,WRAP_CONTENT,WRAP_CONTENT);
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
        latest = button("Go to latest edit",MINT,INK,v->goToEdit());
        latest.setPadding(dp(20),0,dp(20),0);
        FrameLayout.LayoutParams bubble =
                new FrameLayout.LayoutParams(WRAP_CONTENT,dp(48),Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);
        bubble.bottomMargin=dp(10);
        page.addView(latest,bubble);
        root.addView(page,new LinearLayout.LayoutParams(MATCH_PARENT,0,1));

        controls=bar();
        TextView minus=button("A−",PANEL,WHITE,v->changeType(-1));
        minus.setContentDescription("Smaller text");
        TextView plus=button("A+",PANEL,WHITE,v->changeType(1));
        plus.setContentDescription("Larger text");
        controls.addView(minus,dp(48),dp(48));
        controls.addView(plus,dp(48),dp(48));
        wrapButton=button("Wrap",LINE,WHITE,v->changeType(0));
        followButton=button("Follow edits",LINE,WHITE,v->setFollow(!follow));
        for (TextView v : new TextView[]{wrapButton,followButton}) {
            LinearLayout.LayoutParams slot=new LinearLayout.LayoutParams(0,dp(48), v==wrapButton?1:1.85f);
            slot.leftMargin=dp(6);
            controls.addView(v,slot);
        }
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
                downX=e.getX(); downY=e.getY();
                locked=sideways=false;
            } else if (e.getActionMasked()==MotionEvent.ACTION_MOVE && !locked) {
                float dx=Math.abs(e.getX()-downX), dy=Math.abs(e.getY()-downY);
                if (Math.max(dx,dy)>slop) {
                    boolean canPan=!wrap && (canScrollHorizontally(1)||canScrollHorizontally(-1));
                    boolean canRead=scroller.canScrollVertically(1)||scroller.canScrollVertically(-1);
                    locked=true;
                    sideways=dx>dy && canPan;
                    if (follow && (sideways || (dy>slop && canRead))) setFollow(false);
                }
            }
            return super.dispatchTouchEvent(e);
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
