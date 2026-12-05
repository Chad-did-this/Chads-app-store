package com.chad.laptopreplacement.screen;

import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.inputmethod.BaseInputConnection;
import android.widget.EditText;
import android.widget.Switch;
import android.widget.TextView;

final class AutomaticTypingController {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final AutomaticTypingState state = new AutomaticTypingState();
    private final Runnable sendWhenIdle = this::checkIdle;
    private EditText input;
    private Switch toggle;
    private TextView status;
    private Runnable send;
    private boolean clearing;





    void attach(EditText input,Switch toggle,TextView status,Runnable send) {
        detach();
        this.input = input;
        this.toggle = toggle;
        this.status = status;
        this.send = send;

        state.setActive(true);
        toggle.setChecked(state.enabled());
        toggle.setOnCheckedChangeListener((view,checked) -> {
            state.setEnabled(checked,SystemClock.uptimeMillis());
            updateStatus();
            schedule();
        });

        updateStatus();
    }





    void toggle() {
        if (toggle != null && input != null && input.isAttachedToWindow()) toggle.setChecked(!state.enabled());
    }





    boolean enabled() { return state.enabled(); }





    void edited() {
        if (clearing) return;
        state.edited(SystemClock.uptimeMillis());
        schedule();
    }





    void cancelPending() {
        state.cancelPending();
        handler.removeCallbacks(sendWhenIdle);
    }





    void clearInput() {
        cancelPending();
        if (input == null) return;

        clearing = true;
        try {
            input.setText("");
        } finally {
            clearing = false;
        }
    }





    private void schedule() {
        handler.removeCallbacks(sendWhenIdle);
        if (!state.pending() || input == null || input.getText().toString().trim().isEmpty()) return;

        handler.postDelayed(sendWhenIdle,state.remaining(SystemClock.uptimeMillis()));
    }





    private void checkIdle() {
        if (!state.pending() || input == null || !input.isAttachedToWindow()) return;

        if (!state.ready(SystemClock.uptimeMillis())) {
            schedule();
            return;
        }

        if (BaseInputConnection.getComposingSpanStart(input.getText()) >= 0
                || BaseInputConnection.getComposingSpanEnd(input.getText()) >= 0) {
            handler.postDelayed(sendWhenIdle,250);
            return;
        }

        cancelPending();
        if (!input.getText().toString().trim().isEmpty() && send != null) send.run();
    }





    private void updateStatus() {
        if (status != null) status.setText(state.enabled()
                ? "Automatic typing ON • sends after 2 seconds without edits"
                : "Automatic typing OFF • hold Type for 3 seconds to enable");
    }





    void suspend() {
        cancelPending();
        state.setActive(false);
    }





    void resume() {
        if (input != null) state.setActive(true);
    }





    void detach() {
        suspend();
        if (toggle != null) toggle.setOnCheckedChangeListener(null);

        input = null;
        toggle = null;
        status = null;
        send = null;
    }
}
