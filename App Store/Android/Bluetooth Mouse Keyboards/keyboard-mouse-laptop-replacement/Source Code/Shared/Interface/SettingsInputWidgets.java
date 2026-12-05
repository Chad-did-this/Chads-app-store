package com.chad.laptopreplacement.screen;

import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;

final class SettingsInputWidgets {
    interface Choice { void changed(int value); }
    interface Toggle { void changed(boolean value); }
    private final ApplicationPageWidgets widgets;

    SettingsInputWidgets(ApplicationPageWidgets widgets) { this.widgets=widgets; }



    void choose(LinearLayout root, String[] labels, int[] values, int current, Choice choice) {
        Spinner spinner = new Spinner(widgets.activity());
        spinner.setAdapter(new ArrayAdapter<>(widgets.activity(), android.R.layout.simple_spinner_dropdown_item, labels));
        for (int i = 0; i < values.length; i++) {
            if (values[i] == current) spinner.setSelection(i);
        }

        spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onItemSelected(AdapterView<?> parent, android.view.View view, int position, long id) {
                choice.changed(values[position]);
            }

            public void onNothingSelected(AdapterView<?> parent) {}
        });

        root.addView(spinner);
    }




    void slider(LinearLayout root, String title, int max, int progress, Choice choice) {
        TextView label = widgets.label(title, 16);
        root.addView(label);

        SeekBar bar = new SeekBar(widgets.activity());
        bar.setMax(max);
        bar.setProgress(progress);

        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar view, int value, boolean user) {
                if (user) choice.changed(value);
            }

            public void onStartTrackingTouch(SeekBar view) {}
            public void onStopTrackingTouch(SeekBar view) {}
        });

        root.addView(bar);
    }




    void toggle(LinearLayout root, String title, boolean current, Toggle toggle) {
        Switch button = new Switch(widgets.activity());
        button.setText(title);
        button.setChecked(current);
        button.setOnCheckedChangeListener((view, value) -> toggle.changed(value));
        root.addView(button);
    }
}
