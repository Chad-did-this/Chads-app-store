# HTML Runner

Android 8+ local website runner. Android's Storage Access Framework imports a selected HTML file or folder into private app cache. Each session gets a unique synthetic HTTPS origin, served entirely by WebView request interception (no server socket, DNS lookup, certificate or public hosting required).

Camera, microphone and geolocation requests require per-request confirmation and Android permissions. Only the selected local origin can request native media permissions. File inputs use Android's picker. Data, blob and local downloads up to 20 MB use a save dialog. HTTPS external assets are allowed, mixed HTTP and external top-level navigation are blocked. No JavaScript native bridge or SSL-error bypass.

Only import trusted websites: scripts execute and may access the network. Cloud folder selection depends on the provider; select a single file from Drive or download a multi-file folder locally. Websites requiring backend services or unsupported WebView APIs may not work. Imported projects are temporary, max 250 MB and 5,000 folder entries. Storage origin resets when reopening a project.

Device checks: open Checks/Device Checks/Secure Context Test.html and try camera, mic, GPS, file selection and save. Android device tests are required; an APK build is not a hardware test.
