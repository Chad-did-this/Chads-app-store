package com.networkintelligence.app.screens.pages.internet;

import com.networkintelligence.app.screens.components.AppViews;
import com.networkintelligence.app.screens.navigation.PageActions;
import com.networkintelligence.app.screens.state.DiagnosticsState;

public final class InternetPage {
    private InternetPage() {
    }


    public static void render(AppViews views, DiagnosticsState state, PageActions actions) {
        views.addSection("Internet diagnostics", state.internetResult);

        if (state.testingInternet) {
            views.addButton("Cancel internet test", true, actions::cancelDiagnostics);
        } else {
            views.addButton("Run optional internet test", !state.scanning, actions::requestInternetTest);
        }

        views.addSection(
            "Measurement limits",
            "HTTPS latency includes connection setup. The 1 MB download gives a short estimate. "
                + "Upload speed and packet loss are not measured."
        );
    }
}
