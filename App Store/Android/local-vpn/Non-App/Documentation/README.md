# Local VPN V2 — experimental Android source

Local-only Android VPN for API 29–35 (target 35). No remote VPN server or account.

## Modes
- Full traffic (experimental): Android IPv4/IPv6 default routes feed the native hev-socks5-tunnel engine; an authenticated SOCKS5 server bound to 127.0.0.1 opens protected direct TCP and UDP sockets. DNS port 53 requests are checked against local domain rules and sent to the configured IPv4 resolver. IP and port deny rules apply to proxy destinations. Connection logs and payload counters are in memory only. No TLS interception.
- DNS filter: captures IPv4 DNS requests addressed to the virtual resolver, other traffic bypasses the VPN. Domain rules apply to ordinary DNS only.
- App firewall: blocks all routed traffic from selected installed launcher apps; other apps bypass the VPN. This remains separate from full traffic mode.

## Build
Install JDK 17, Gradle 8.11.1, Android SDK platform 35 and build tools 35.0.0. From this project's root:

    bash Non-App/Checks/run.sh
    bash Non-App/Build/Dependencies/fetch-engine.sh
    gradle -p Non-App/Build --no-daemon assembleDebug

Output: Non-App/Build/app/build/outputs/apk/debug/app-debug.apk (debug signed). The repository's dedicated Local VPN workflow runs the Java checks, downloads the native engine, compiles and signs an experimental APK, verifies its signature and publishes it for device testing only.

The native engine is an external MIT-licensed dependency, pinned to heiher/hev-socks5-tunnel 2.20.0. Upstream: https://github.com/heiher/hev-socks5-tunnel . It is fetched at build time from the release API with SHA-256 asset digest verification. The AAR is not included in this project; its download and native API have not been tested here. The Java SOCKS proxy is implemented in this project.

## Verified on desktop
Non-App/Checks/run.sh exercises DNS message/rule processing, IPv4 DNS packet parsing, destination IP and port rules, wrong-password rejection, TCP echo, UDP echo, DNS deny response, forwarded byte counters. It uses real loopback TCP/UDP sockets but a no-op substitute for Android socket protection. These tests do not validate Android routing, permissions, IPv6 networking, native interoperability or APK installation.

## Known limitations
- Android device tests have not run. Do not use as a trusted firewall until tested.
- Full mode currently caps proxy sessions at 16, uses bounded workers, and does not forward ICMP or unsupported SOCKS address types. UDP is experimental; an association locks onto the first valid local UDP source port if no source port was supplied. DNS forwarding uses UDP upstream; large/truncated DNS replies do not have complete upstream TCP fallback.
- Encrypted DNS and hard-coded addresses may bypass domain filtering. IP/port rules still apply to captured proxy traffic.
- Per-app blocking works in separate firewall mode only. No simultaneous UID-based blocking, per-app bandwidth, raw PCAP, or fail-closed kill switch.
- Android may resume normal networking after the VPN stops. The app itself is excluded from its VPN route to avoid loops; upstream sockets are explicitly protected.
- Logs can reveal browsing destinations; export only if you intend to share them. They are not automatically uploaded.

## Device acceptance tests still required
Start/stop and repeated reconnect; browser HTTPS; Wi-Fi/mobile switching; IPv4/IPv6 and UDP/QUIC; ordinary DNS allow/deny; encrypted DNS limitation; port/IP deny; app firewall mode; app lifecycle/background use; power and throughput; verify no external SOCKS listener; verify behavior after VPN revocation or native failure.
