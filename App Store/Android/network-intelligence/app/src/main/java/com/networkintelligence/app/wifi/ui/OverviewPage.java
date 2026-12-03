package com.networkintelligence.app.wifi.ui;

import com.networkintelligence.app.shared.ui.PageView;
import com.networkintelligence.app.networkconfiguration.connection.WifiSnapshot;

public final class OverviewPage {
    public static void render(PageView view, WifiSnapshot snapshot, Runnable refresh, Runnable scanButton) {
        view.section("Current connection", snapshot.details());
        view.add(view.button("Refresh connection", refresh));
        scanButton.run();
    }
}
