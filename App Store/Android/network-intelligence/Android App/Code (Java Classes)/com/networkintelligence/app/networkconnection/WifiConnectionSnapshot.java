package com.networkintelligence.app.networkconnection;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.RouteInfo;
import android.net.wifi.ScanResult;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Build;

import com.networkintelligence.app.devicediscovery.Ipv4ScanScope;

import java.io.IOException;
import java.net.Inet4Address;
import java.net.Socket;
import java.net.URL;
import java.util.HashSet;
import java.util.Objects;
import javax.net.ssl.HttpsURLConnection;

public final class WifiConnectionSnapshot implements NetworkConnection {
    private final ConnectivityManager connectivityManager;
    private final Network network;
    private final LinkProperties linkProperties;
    private final NetworkCapabilities capabilities;
    private final WifiInfo wifiInfo;
    private final long ownAddress;
    private final int addressPrefixLength;
    private final String gateway;
    private final String security;


    public WifiConnectionSnapshot(Context context) {
        connectivityManager = context.getSystemService(ConnectivityManager.class);

        if (connectivityManager == null) {
            throw new IllegalStateException("Android network service is unavailable.");
        }

        network = connectivityManager.getActiveNetwork();
        capabilities = network == null ? null : connectivityManager.getNetworkCapabilities(network);

        if (!isDirectWifi(capabilities)) {
            throw new IllegalStateException("Connect directly to Wi-Fi. VPN and mobile-only connections are excluded.");
        }

        linkProperties = connectivityManager.getLinkProperties(network);

        if (linkProperties == null) {
            throw new IllegalStateException("Wi-Fi configuration is unavailable.");
        }

        WifiManager wifiManager = context.getApplicationContext().getSystemService(WifiManager.class);
        wifiInfo = readWifiInfo(wifiManager, capabilities);
        security = readSecurity(wifiManager, wifiInfo);

        long foundAddress = -1;
        int foundPrefixLength = 0;

        for (LinkAddress linkAddress : linkProperties.getLinkAddresses()) {
            if (linkAddress.getAddress() instanceof Inet4Address) {
                foundAddress = Ipv4ScanScope.toNumber(linkAddress.getAddress().getAddress());
                foundPrefixLength = linkAddress.getPrefixLength();
                break;
            }
        }

        ownAddress = foundAddress;
        addressPrefixLength = foundPrefixLength;
        gateway = readGateway(linkProperties);

        if (!isCurrent()) {
            throw new IllegalStateException("Wi-Fi changed while reading its configuration. Refresh to continue.");
        }
    }


    @Override
    public long ipv4Address() {
        return ownAddress;
    }


    @Override
    public int prefixLength() {
        return addressPrefixLength;
    }


    @Override
    public String gatewayAddress() {
        return gateway;
    }


    public String security() {
        return security;
    }


    @Override
    public boolean isCurrent() {
        try {
            if (!network.equals(connectivityManager.getActiveNetwork())
                || !isDirectWifi(connectivityManager.getNetworkCapabilities(network))) {
                return false;
            }

            LinkProperties current = connectivityManager.getLinkProperties(network);

            return current != null
                && Objects.equals(linkProperties.getInterfaceName(), current.getInterfaceName())
                && new HashSet<>(linkProperties.getLinkAddresses()).equals(new HashSet<>(current.getLinkAddresses()))
                && new HashSet<>(linkProperties.getRoutes()).equals(new HashSet<>(current.getRoutes()))
                && new HashSet<>(linkProperties.getDnsServers()).equals(new HashSet<>(current.getDnsServers()));
        } catch (SecurityException unavailable) {
            return false;
        }
    }


    @Override
    public Socket createSocket() throws IOException {
        return network.getSocketFactory().createSocket();
    }


    @Override
    public HttpsURLConnection openHttpsConnection(URL address) throws IOException {
        if (!"https".equalsIgnoreCase(address.getProtocol())) {
            throw new IOException("Internet diagnostics require HTTPS.");
        }

        return (HttpsURLConnection) network.openConnection(address);
    }


    public String describe() {
        StringBuilder details = new StringBuilder();

        if (wifiInfo == null) {
            details.append("Wi-Fi name, signal and radio details are unavailable.\n");
        } else {
            appendRadioDetails(details);
        }

        details.append("Security: ").append(security);
        details.append("\n\nIPv4: ").append(ownAddress < 0
            ? "Unavailable"
            : Ipv4ScanScope.format(ownAddress) + "/" + addressPrefixLength);
        details.append("\nGateway: ").append(gateway);
        details.append("\nInterface: ").append(linkProperties.getInterfaceName());
        details.append("\nMTU: ").append(Build.VERSION.SDK_INT >= 29
            ? Integer.toString(linkProperties.getMtu())
            : "Unavailable on this Android version");
        details.append("\nDNS: ").append(linkProperties.getDnsServers());
        details.append("\nAddresses: ").append(linkProperties.getLinkAddresses());
        details.append("\nRoutes: ").append(linkProperties.getRoutes());
        details.append("\nPrivate DNS: ").append(Build.VERSION.SDK_INT >= 28
            && linkProperties.isPrivateDnsActive() ? "Active" : "Not reported active");
        details.append("\nInternet validated by Android: ").append(
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) ? "Yes" : "No"
        );
        details.append("\nCaptive portal detected: ").append(
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL) ? "Yes" : "No"
        );

        return details.toString();
    }


    private void appendRadioDetails(StringBuilder details) {
        details.append("SSID: ").append(WifiDetailsFormatter.visibleSsid(wifiInfo.getSSID()));
        details.append("\nBSSID: ").append(WifiDetailsFormatter.visibleBssid(wifiInfo.getBSSID()));
        details.append("\nSignal: ").append(wifiInfo.getRssi()).append(" dBm");
        details.append("\nFrequency: ").append(wifiInfo.getFrequency()).append(" MHz");
        details.append("\nLink speed: ").append(wifiInfo.getLinkSpeed()).append(" Mbps (not internet speed)");

        int channel = WifiDetailsFormatter.channelForFrequency(wifiInfo.getFrequency());
        details.append("\nChannel: ").append(channel < 0 ? "Unavailable" : Integer.toString(channel));

        if (Build.VERSION.SDK_INT >= 30) {
            details.append("\nWi-Fi standard: ").append(WifiDetailsFormatter.wifiStandard(wifiInfo.getWifiStandard()));
        }

        details.append('\n');
    }


    private static boolean isDirectWifi(NetworkCapabilities capabilities) {
        return capabilities != null
            && capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
            && !capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN);
    }


    @SuppressWarnings("deprecation")
    private static WifiInfo readWifiInfo(WifiManager wifiManager, NetworkCapabilities capabilities) {
        if (wifiManager != null) {
            try {
                WifiInfo info = wifiManager.getConnectionInfo();

                if (info != null) {
                    return info;
                }
            } catch (SecurityException unavailable) {
            }
        }

        if (Build.VERSION.SDK_INT >= 29 && capabilities.getTransportInfo() instanceof WifiInfo) {
            return (WifiInfo) capabilities.getTransportInfo();
        }

        return null;
    }


    private static String readSecurity(WifiManager wifiManager, WifiInfo info) {
        if (info != null && Build.VERSION.SDK_INT >= 31) {
            String security = securityName(info.getCurrentSecurityType());

            if (security != null) {
                return security;
            }
        }

        if (wifiManager != null && info != null) {
            try {
                for (ScanResult result : wifiManager.getScanResults()) {
                    if (result.BSSID != null && result.BSSID.equals(info.getBSSID())
                        && result.capabilities != null && !result.capabilities.isEmpty()) {
                        return result.capabilities;
                    }
                }
            } catch (SecurityException unavailable) {
            }
        }

        return "Unavailable (Android permission or scan data needed)";
    }


    private static String securityName(int securityType) {
        switch (securityType) {
            case WifiInfo.SECURITY_TYPE_OPEN:
                return "Open";
            case WifiInfo.SECURITY_TYPE_WEP:
                return "WEP";
            case WifiInfo.SECURITY_TYPE_PSK:
                return "WPA/WPA2 personal (PSK)";
            case WifiInfo.SECURITY_TYPE_EAP:
                return "Enterprise (EAP)";
            case WifiInfo.SECURITY_TYPE_SAE:
                return "WPA3 personal (SAE)";
            case WifiInfo.SECURITY_TYPE_EAP_WPA3_ENTERPRISE:
                return "WPA3 enterprise";
            case WifiInfo.SECURITY_TYPE_EAP_WPA3_ENTERPRISE_192_BIT:
                return "WPA3 enterprise 192-bit";
            case WifiInfo.SECURITY_TYPE_OWE:
                return "Enhanced Open (OWE)";
            case WifiInfo.SECURITY_TYPE_WAPI_PSK:
                return "WAPI personal (PSK)";
            case WifiInfo.SECURITY_TYPE_WAPI_CERT:
                return "WAPI certificate";
            case WifiInfo.SECURITY_TYPE_PASSPOINT_R1_R2:
                return "Passpoint R1/R2 (Enterprise EAP)";
            case WifiInfo.SECURITY_TYPE_PASSPOINT_R3:
                return "Passpoint R3 (WPA3 enterprise)";
            case WifiInfo.SECURITY_TYPE_DPP:
                return "Wi-Fi Easy Connect (DPP)";
            default:
                return null;
        }
    }


    private static String readGateway(LinkProperties properties) {
        for (RouteInfo route : properties.getRoutes()) {
            if (route.isDefaultRoute() && route.getGateway() instanceof Inet4Address) {
                return route.getGateway().getHostAddress();
            }
        }

        return "Unavailable";
    }
}
