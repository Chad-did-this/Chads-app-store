# Sandbox Server

A separate, read-only Android server with private app-owned files, direct IP hosting, and optional bundled Cloudflare Quick Tunnel.
No Termux, Linux distribution, root, shared-storage permission, hotspot changes, or public terminal.

## Run

Install the signed ARM64 Android APK from Chad's App Store. Open Sandbox Server.
Create a file in the **Files** tab. It is private until you choose **Make public**.
Tap **Start direct hosting** to bind the server to one eligible address on Android's active upstream network. Choose IPv4 or IPv6 when both are available. No tunnel is started. If no eligible address is available, the app reports that and does not open a listener. A directly assigned global address is not proof that the carrier/router permits incoming connections; test the displayed HTTP URL from an independent internet connection. IPv6 requires a visitor with IPv6. Direct HTTP is plaintext, and direct addresses may change. The app stops direct hosting if its selected address disappears from the active network.

Tap **Start Cloudflare tunnel (optional)** in the **Server** tab to start the loopback HTTP listener and the bundled Cloudflare client.
The app marks the HTTPS link online only after a successful HTTPS status check. A provisioned link can be copied while explicitly marked pending. The Cloudflare client selects an available transport automatically; connection stages and actionable errors are shown in Server. Startup stops after two minutes without a successful verification, while the local server stays active. Tap **Stop public**
to end the tunnel while retaining the local server, or **Stop all** to terminate both.

A temporary Quick Tunnel URL can change each time you start it and is intended for testing, not guaranteed
24/7 production. The phone must have internet access. Public traffic uses its bandwidth but does not
require visitors to connect to the hotspot or give them the hotspot password.

## Public allowlist

| Operation | URL |
|---|---|
| GET_STATUS | GET /status |
| LIST_PUBLIC_FILES | GET /files (or /) |
| READ_PUBLIC_FILE | GET /read?name=welcome.txt |
| DOWNLOAD_PUBLIC_FILE | GET /download?name=welcome.txt |

Unknown paths, unsafe names, extra query parameters, other methods, and request bodies are denied.
Malformed requests can also be rejected by the HTTP parser before the application receives them.
There is no remote administration, public upload, shell, shutdown, or arbitrary code execution handler.
All file content is served only as plaintext or attachment.

The owner file manager writes to the app's internal storage; published copies are separate from private
files. Making a file private stops future downloads but cannot recall a previously saved copy. Uninstalling may
delete all app data. Local apps may reach loopback but receive the same public read-only interface.

## Activity and navigation

Four tabs: Server, Files, Activity, Details. An always-visible activity ribbon shows cumulative
requests, rejected requests, and the most recent action. The ongoing Android foreground notification
updates when requests arrive. Activity history retains the latest 100 parsed HTTP requests for the
current server session in memory; it contains no raw filenames, visitor IPs, query parameters or
file contents. Automatic HTTPS checks use a random per-session marker and are counted separately.
The total is requests, not unique visitors. Source labels are based on forwarded request headers,
which are not identity authentication. Socket counts include background checks and local traffic.
Requests rejected upstream or before parsing may not appear as individual events.

## Limits and security

1 MiB per file; 50 files per folder; 60 total requests/minute; 10 concurrent connections;
aggregate response payload pacing targets 1 Mbps, excluding HTTP/TLS/tunnel overhead.
Any public visitor could exhaust the shared quota. Cloudflare uses the existing internet connection and
does not expose inbound hotspot ports. In tunnel and local modes the origin binds to 127.0.0.1 only. In direct mode the listener binds to a specific eligible upstream address, not all interfaces or the hotspot's private client network. Direct mode intentionally exposes the same limited read-only HTTP surface to inbound traffic if the network permits it. Android can stop the app even
with a foreground service. No software can guarantee freedom from vulnerabilities or denial of service.
Update the underlying components and test the real APK and tunnel before depending on them.

## Build

The release workflow builds the app with JDK 17, Gradle 8.9, Android SDK 35, and a pinned Cloudflare
cloudflared 2026.12.2 source archive verified by SHA-256. It cross-compiles cloudflared using the Android
NDK and Go, then embeds the ARM64 executable in the APK as an extracted native library. The app starts
it using fixed arguments and never passes a remote-supplied command to a shell.
The APK is signed with the existing permanent developer key in Chad's App Store.

Run `bash tests/run.sh` for the core allowlist and store checks. The Gradle unit test task also
tests the HTTP adapter on loopback. The APK and live tunnel must additionally be checked on a physical
ARM64 device to confirm Android runtime and network compatibility.

Official source: https://github.com/cloudflare/cloudflared/tree/2026.12.2 (Apache-2.0, see bundled notices)
Quick Tunnel documentation: https://developers.cloudflare.com/tunnel/get-started/quick-tunnels/
