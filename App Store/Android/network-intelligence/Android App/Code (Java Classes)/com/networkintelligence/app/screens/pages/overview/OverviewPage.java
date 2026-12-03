package com.networkintelligence.app.screens.pages.overview;

import com.networkintelligence.app.screens.components.AppViews;
import com.networkintelligence.app.screens.navigation.PageActions;
import com.networkintelligence.app.screens.state.DiagnosticsState;

public final class OverviewPage {
    private OverviewPage() {
    }


    public static void render(AppViews views, DiagnosticsState state, PageActions actions) {
        views.addSection("Current connection", state.connection.describe());
        views.addButton("Refresh connection", true, actions::refreshConnection);
        views.addButton("Allow Wi-Fi location details", true, actions::requestLocationPermission);
        views.addScanControl(state, actions);
    }
}
