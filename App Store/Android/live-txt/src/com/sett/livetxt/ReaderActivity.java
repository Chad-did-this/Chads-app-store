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
import android.util.TypedValue;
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
    private boolean visible, fit, follow, canRestore;
    private int size, jump = -1, savedPosition, sequence, layoutWidth;
    private long lastEdit;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Runnable clearMark = this::clearHighlight;
    private BackgroundColorSpan mark;

    private LinearLayout root, controls;
    private TextView title, status, body, hint, followButton, fitButton, latest;
    private ScrollView scroller;
    private View welcome, reader, header;
    private int touchY;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        settings = getSharedPreferences("reading", MODE_PRIVATE);
        size = settings.getInt("size", 16);
        fit = settings.getBoolean("fit", false);
        follow = settings.getBoolean("follow", true);
        buildScreen();
        if (state != null && state.containsKey("file")) {
            choose(Uri.parse(state.getString("file")), false, state.getInt("position"));
        } else if (!fromFiles(getIntent())) {
            String last = settings.getString(KEY, null);
            if (last != null) choose(Uri.parse(last), false, settings.getInt("position",0));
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
                settings.edit().putString(KEY, requested.toString()).putInt("position",0).apply();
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
        if (canRestore && text != null) settings.edit().putInt("position",anchor()).apply();
        super.onStop();
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        if (uri != null) {
            out.putString("file",uri.toString());
            out.putInt("position",text == null ? savedPosition : anchor());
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
            render(position,offset,edit);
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

    private void render(int position, int offset, TextFile.Edit edit) {
        if (text == null || scroller.getWidth()==0) return;
        int token = ++sequence;
        layoutWidth = scroller.getWidth();
        clearHighlight();
        float pixels = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP,size,
                getResources().getDisplayMetrics());
        int room = Math.max(1,layoutWidth-body.getPaddingLeft()-body.getPaddingRight()-dp(3));
        SpannableString shown = new SpannableString(text);
        float font = Typography.format(shown, room, pixels, fit);
        body.setTextSize(TypedValue.COMPLEX_UNIT_PX,font);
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
        body.postOnAnimation(() -> restore(token,position,offset,chase));
    }

    private void restore(int token, int pos, int offset, boolean chase) {
        if (token != sequence || isDestroyed()) return;
        if (body.getLayout() == null || body.isLayoutRequested()) {
            body.postOnAnimation(() -> restore(token,pos,offset,chase));
            return;
        }
        if (chase && follow) goToEdit();
        else scroller.scrollTo(0, pos == 0 && offset<=0 ? 0 : topOf(pos) + offset);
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
        if (delta == 0) fit = !fit;
        else {
            fit = false;
            size = Math.max(10,Math.min(28,size+delta));
        }
        settings.edit().putInt("size",size).putBoolean("fit",fit).apply();
        updateButtons();
        render(pos,0,null);
    }

    private void updateButtons() {
        toggle(followButton,follow);
        toggle(fitButton,fit);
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
        scroller = new ScrollView(this);
        scroller.setVerticalScrollBarEnabled(true);
        scroller.setSaveEnabled(false);
        scroller.setOnTouchListener((v,e) -> {
            if (e.getActionMasked()==MotionEvent.ACTION_DOWN) touchY=(int)e.getY();
            if (e.getActionMasked()==MotionEvent.ACTION_MOVE && follow &&
                    Math.abs(touchY-e.getY())>ViewConfiguration.get(this).getScaledTouchSlop()
                    && (scroller.canScrollVertically(-1)||scroller.canScrollVertically(1)))
                setFollow(false);
            return false;
        });
        body = label("",size,WHITE,false);
        body.setTypeface(Typeface.MONOSPACE);
        body.setBreakStrategy(Layout.BREAK_STRATEGY_SIMPLE);
        body.setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE);
        body.setLineSpacing(0f,1.19f);
        body.setPadding(dp(17),dp(17),dp(17),dp(72));
        body.setTextIsSelectable(true);
        body.setSaveEnabled(false);
        scroller.addView(body,MATCH_PARENT,WRAP_CONTENT);
        scroller.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob) -> {
            if (r-l>0 && layoutWidth!=r-l && text!=null) {
                int pos = layoutWidth==0 ? savedPosition : anchor();
                scroller.post(() -> { if (layoutWidth!=scroller.getWidth()) render(pos,0,null); });
            }
        });
        page.addView(scroller,MATCH_PARENT,MATCH_PARENT);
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
        fitButton=button("Fit",LINE,WHITE,v->changeType(0));
        followButton=button("Follow edits",LINE,WHITE,v->setFollow(!follow));
        for (TextView v : new TextView[]{fitButton,followButton}) {
            LinearLayout.LayoutParams slot=new LinearLayout.LayoutParams(0,dp(48), v==fitButton?1:1.85f);
            slot.leftMargin=dp(6);
            controls.addView(v,slot);
        }
        root.addView(controls,MATCH_PARENT,WRAP_CONTENT);
        reader.setVisibility(View.GONE);
        header.setVisibility(View.GONE);
        controls.setVisibility(View.GONE);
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
