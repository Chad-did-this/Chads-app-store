package com.chads.localvpn.ui;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import com.chads.localvpn.core.control.VpnController;
import com.chads.localvpn.data.SavedVpnSettings;
import com.chads.localvpn.home.HomePage;
import com.chads.localvpn.shared.pages.FeaturePage;

public final class MainActivity extends Activity {

    private static final int PAGE_REFRESH_INTERVAL_MILLISECONDS = 1000;

    private static final int PAGE_HORIZONTAL_PADDING = 24;
    private static final int PAGE_VERTICAL_PADDING = 28;

    private SavedVpnSettings savedVpnSettings;
    private VpnController vpnController;
    private FeaturePage currentFeaturePage;

    private final Handler pageRefreshHandler = new Handler(Looper.getMainLooper());

    private final Runnable periodicPageRefresh = new Runnable() {

        @Override
        public void run() {

            if (currentFeaturePage != null) {

                currentFeaturePage.refreshDisplayedPageData();
            }

            pageRefreshHandler.postDelayed(this, PAGE_REFRESH_INTERVAL_MILLISECONDS);
        }
    };

    @Override
    public void onCreate(Bundle savedActivityState) {

        super.onCreate(savedActivityState);

        savedVpnSettings = new SavedVpnSettings(this);

        vpnController = new VpnController(this, savedVpnSettings);
        vpnController.restorePermissionRequestState(savedActivityState);

        displayHomePage();
    }

    public SavedVpnSettings getSavedVpnSettings() {

        return savedVpnSettings;
    }

    public VpnController getVpnController() {

        return vpnController;
    }

    public void displayHomePage() {

        displayFeaturePage(new HomePage(this));
    }

    public void displayFeaturePage(FeaturePage pageToDisplay) {

        currentFeaturePage = pageToDisplay;

        LinearLayout pageContentLayout = createScrollablePageLayout();

        if (!(pageToDisplay instanceof HomePage)) {

            addReturnToHomeButton(pageContentLayout);
        }

        pageToDisplay.attachPageToContentLayout(pageContentLayout);

        pageToDisplay.refreshDisplayedPageData();
    }

    private LinearLayout createScrollablePageLayout() {

        ScrollView pageScrollView = new ScrollView(this);

        LinearLayout pageContentLayout = new LinearLayout(this);
        pageContentLayout.setOrientation(LinearLayout.VERTICAL);
        pageContentLayout.setPadding(PAGE_HORIZONTAL_PADDING, PAGE_VERTICAL_PADDING, PAGE_HORIZONTAL_PADDING, PAGE_VERTICAL_PADDING);

        pageScrollView.addView(pageContentLayout);

        setContentView(pageScrollView);

        return pageContentLayout;
    }

    private void addReturnToHomeButton(LinearLayout pageContentLayout) {

        Button returnToHomeButton = new Button(this);

        returnToHomeButton.setText("Back to Home");

        returnToHomeButton.setOnClickListener(clickedView -> displayHomePage());

        pageContentLayout.addView(returnToHomeButton);
    }

    @Override
    public void onBackPressed() {

        if (currentFeaturePage instanceof HomePage) {

            super.onBackPressed();

        } else {

            displayHomePage();
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle activityState) {

        vpnController.savePermissionRequestState(activityState);

        super.onSaveInstanceState(activityState);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent resultData) {

        super.onActivityResult(requestCode, resultCode, resultData);

        vpnController.handleVpnPermissionResult(requestCode, resultCode);
    }

    @Override
    protected void onResume() {

        super.onResume();

        pageRefreshHandler.removeCallbacks(periodicPageRefresh);

        pageRefreshHandler.post(periodicPageRefresh);
    }

    @Override
    protected void onPause() {

        pageRefreshHandler.removeCallbacks(periodicPageRefresh);

        super.onPause();
    }
}
