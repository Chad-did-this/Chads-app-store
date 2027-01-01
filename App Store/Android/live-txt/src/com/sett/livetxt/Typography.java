package com.sett.livetxt;

import android.graphics.Typeface;
import android.util.TypedValue;
import android.widget.TextView;

/** Change the line layout, never the size of individual characters or lines. */
final class Typography {
    static void apply(TextView body, int viewport, int sp, boolean wrap) {
        body.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        body.setTypeface(wrap ? Typeface.DEFAULT : Typeface.MONOSPACE);
        body.setLineSpacing(0f, wrap ? 1.18f : 1.04f);
        body.setMinWidth(viewport);
        // Let Android measure tabs, punctuation, emoji and spaces. Bound pathological
        // single-line files so their layout never requires a multi-million-pixel view.
        body.setMaxWidth(wrap ? viewport : 1 << 20);
    }
}
