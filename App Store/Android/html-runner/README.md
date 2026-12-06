# HTML Runner

Android 8+ local website runner. Android's Storage Access Framework imports a selected HTML file or folder into private app cache. Each session gets a unique synthetic HTTPS origin, served entirely by WebView request interception (no server socket, DNS lookup, certificate or public hosting required).

Camera, microphone and geolocation requests require per-request confirmation and Android permissions. Only the selected local origin can request native media permissions. File inputs use Android's picker. Data, blob and local downloads up to 20 MB use a save dialog. HTTPS external assets are allowed, mixed HTTP and external top-level navigation are blocked. No JavaScript native bridge or SSL-error bypass.

For a split website, choose **Open website folder** and select the folder containing `index.html` and its scripts, styles and other files. The importer preserves subfolders and filenames, waits for cloud providers to finish listing each directory, and reports provider errors or a 45-second listing timeout instead of accepting a partial folder. Back cancels an import. **Open HTML file** imports only the selected file.

Missing local files, failed resource loads and JavaScript errors appear in a **Website problems** banner. Tap it to read or copy the details. Linked scripts and styles are also checked after the page finishes loading.

Only import trusted websites: scripts execute and may access the network. Websites requiring backend services or unsupported WebView APIs may not work. Imported projects are temporary, max 250 MB and 5,000 folder entries. Storage origin resets when reopening a project.

Code checks: with a Java 17 JDK, run `python3 Checks/run_checks.py` from this folder. These execute the production importer with simulated Android providers, covering partial listings, provider errors, timeouts, cancellation and filename preservation, plus bounded error reporting. Add `--project /path/to/website` to check every file in a real project through a simulated partial cloud listing. These checks also run in the APK workflow.

Device checks: open Checks/Device Checks/Secure Context Test.html and try camera, mic, GPS, file selection and save. Android device tests are required; an APK build is not a hardware test.
