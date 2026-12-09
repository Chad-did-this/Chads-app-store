# Local VPN page architecture

Home is the entry point for starting/stopping the VPN, selecting the operating mode, and opening individual feature pages. Navigation does not start, stop, or switch the VPN. Rules are explicitly saved and take effect on VPN restart.

The Java source root is App. Feature and engine folders are directly inside App; the package identity remains com.chads.localvpn. The manifest is App/AndroidManifest.xml. Gradle sourceSets and the host check runner use this shallow layout:

- ui/MainActivity.java: Android activity and page navigation.
- home/HomePage.java: home controls and feature entry points.
- features/domainblocking, ipblocking, portblocking, appfirewall, dnsmanager, datausage, activitylog, fulltraffic: separate pages.
- core/control/VpnController.java: VPN permission and lifecycle requests.
- shared/pages: common page widgets and save messages.
- shared/rules: editing IP and port settings independently.
- vpn, forward, dns, data: existing VPN engine, protocol implementation and storage; preserved to avoid changing network behavior during the UI refactor.

Three existing modes are preserved. Full Traffic combines domain, IP and port rules, forwarding, counters, and logs. DNS Filter handles ordinary IPv4 DNS. App Firewall blocks selected apps separately. Feature pages do not imply independent VPN instances.

Future pages (not implemented): live connections, historical persistent logs, packet capture, per-app usage, speed limiter, scheduling, external proxy settings, split tunneling, kill switch, latency, packet loss, outage, jitter and security monitoring. Add them only when their engine support and tests exist. No fake controls.

Device acceptance: open each page, save settings, navigate home and reopen; verify IP and port edits preserve each other; verify mode persists, consent and start/stop work, counters/log update, and page changes do not interrupt routing. Repeat the existing networking acceptance tests. Build and physical device verification are separate.

Current shared DNS, connection ownership, TCP progress and UDP component contracts are in Networking-Repair-Contract.txt. Those subsequent networking repairs preserve the feature-page structure described here.
