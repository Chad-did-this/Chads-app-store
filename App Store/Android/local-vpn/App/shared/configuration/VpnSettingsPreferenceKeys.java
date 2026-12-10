package com.chads.localvpn.data;

final class VpnSettingsPreferenceKeys {

    private VpnSettingsPreferenceKeys() {}

    static final String PREFERENCE_STORE_NAME = "settings";
    static final String OPERATING_MODE_KEY = "mode";
    static final String DOMAIN_BLOCKING_RULES_KEY = "domains";
    static final String IP_AND_PORT_BLOCKING_RULES_KEY = "destinations";
    static final String DNS_RESOLVER_ADDRESS_KEY = "resolver";
    static final String BLOCKED_APPLICATION_PACKAGES_KEY = "apps";

    static final String DEFAULT_VPN_OPERATING_MODE = "full";
    static final String DEFAULT_BLOCKING_RULES_TEXT = "";
    static final String DEFAULT_DNS_RESOLVER_ADDRESS = "1.1.1.1";
}
