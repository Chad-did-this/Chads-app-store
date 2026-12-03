package com.networkintelligence.app.screens.navigation;

public enum AppPage {
    OVERVIEW("Overview"),
    DEVICES("Devices"),
    MAP("Map"),
    SECURITY("Security"),
    NEARBY_WIFI("Nearby Wi-Fi"),
    INTERNET("Internet");

    public final String title;


    AppPage(String title) {
        this.title = title;
    }
}
