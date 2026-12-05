package com.chad.laptopreplacement.screen;

import android.app.AlertDialog;
import android.widget.Button;
import android.widget.LinearLayout;
import org.json.JSONArray;

final class SavedMessagesPage {
    private final ApplicationPageWidgets widgets;
    private final SavedVoiceAndTextMessages saved;
    private final BluetoothTextMessageSender sender;





    SavedMessagesPage(ApplicationPageWidgets widgets,SavedVoiceAndTextMessages saved,BluetoothTextMessageSender sender) {
        this.widgets = widgets;
        this.saved = saved;
        this.sender = sender;
    }





    void show(Runnable backToText,Runnable backToMouse) {
        LinearLayout root = widgets.page(false);
        root.addView(widgets.button("Back to Voice / Text",backToText));
        root.addView(widgets.button("Back to Mouse",backToMouse));

        JSONArray items = saved.history();
        root.addView(widgets.label("Saved messages ("+items.length()+"/"+VoiceMessageHistoryLimit.MAXIMUM_MESSAGES+")",24));

        if (items.length() == 0) root.addView(widgets.label("No saved messages yet.",16));

        for (int index = 0; index < items.length(); index++) {
            String message = items.optString(index);
            int selected = index;
            Button bubble = widgets.button(message,() -> sender.type(message));
            bubble.setOnLongClickListener(view -> {
                new AlertDialog.Builder(widgets.activity())
                        .setMessage("Delete this saved message?")
                        .setPositiveButton("Delete",(dialog,which) -> {
                            saved.delete(selected);
                            show(backToText,backToMouse);
                        })
                        .setNegativeButton("Cancel",null)
                        .show();
                return true;
            });
            root.addView(bubble);
        }
    }
}
