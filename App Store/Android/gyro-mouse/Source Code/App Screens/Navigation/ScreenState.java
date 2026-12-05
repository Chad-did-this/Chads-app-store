package com.chad.gyromouse.screen;

final class ScreenState {
    enum Page { HOME, CONNECTION, MOUSE, SETTINGS }

    Page page = Page.HOME;
    boolean foreground;
    boolean clutch;
    boolean activeSession;
    boolean connectionPending;
}
