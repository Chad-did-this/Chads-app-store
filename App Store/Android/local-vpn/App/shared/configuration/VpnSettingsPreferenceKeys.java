package com.chads.localvpn.data;

final class VpnSettingsPreferenceKeys {

    private VpnSettingsPreferenceKeys() {}

    static final String STORE = "settings";
    static final String MODE = "mode";
    static final String DOMAINS = "domains";
    static final String DESTINATIONS = "destinations";
    static final String RESOLVER = "resolver";
    static final String APPS = "apps";

    static final String DEFAULT_MODE = "full";
    static final String DEFAULT_RULES = "";
    static final String DEFAULT_RESOLVER = "1.1.1.1";
}
