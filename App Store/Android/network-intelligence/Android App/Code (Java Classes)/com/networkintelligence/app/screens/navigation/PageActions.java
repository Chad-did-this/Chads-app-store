package com.networkintelligence.app.screens.navigation;

public interface PageActions {
    void refreshConnection();

    void requestDeviceScan();

    void cancelDiagnostics();

    void requestInternetTest();

    void requestNearbyScan();

    void requestLocationPermission();
}
