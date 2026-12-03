# Security Camera

Standalone local security camera for Android 10+ (tested build target Android 15). Start recording in the visible app and then turn the screen off. The recording foreground service displays a stop notification. No microphone or network permissions. No hidden recording or automatic start on boot.

## Capture
- Rear camera only. 100p, 144p, 240p or 320p target, 5 FPS target. Only camera-advertised resolutions and AE FPS ranges are used. Up to 480p fallback, up to 30 FPS if low rates are unavailable. The selected native profile is displayed separately from the target. If the exact resolution is unavailable, the closest supported mode at or below the target is preferred; otherwise the smallest higher supported mode is used. No software upscaling or downscaling is performed. Actual frame timing depends on hardware.
- H.264 MP4 through the platform MediaRecorder. A compatible hardware encoder is required by profile selection; MediaRecorder controls actual encoder selection. Low resolution does not guarantee low sensor power.
- Approximately two-minute segments, capped at 16 MiB each. Closing and reopening capture between clips may leave small gaps. If Android rejects the selected mode, recording stops with an error instead of silently recording at HD.
- Private app storage. Rolling limits 250 MiB, 1 GiB, or 4 GiB. Oldest clips are deleted to maintain the cap and 256 MiB of free space. Interrupted clips are discarded at the next start. Save important clips with Export before they roll off. Uninstall removes app-private recordings.
- Battery temperature checked every five seconds. Pause at 40 C or moderate Android thermal stress, release camera; resume at 36 C or less and no Android thermal stress. Stop for severe thermal stress, unhealthy/missing battery information or low charge. These are conservative app policies, not manufacturer ratings; no guarantee against hardware damage. Android can still stop the service.
- No remote viewing, motion detection, sound, preview or automatic reboot startup in this first version. Review a test clip before leaving the phone in position.
- Test on the Galaxy A03: record 10 minutes, verify actual files play with screen off, observe battery temperature, test stop and export, verify rolling storage, test longer only after successful short tests. Do not intentionally overheat the phone. Keep away from direct sun and inspect the used battery.

## Layout
Android App/Application Setup: manifest and permissions.
Android App/Code (Java Classes): camera, health, storage, recording, screens.
Android App/Resources: theme and icon.
Build Configuration: independent Gradle project.
Checks/Code Checks: platform-independent thermal and storage policy assertions.
Documentation: operational limits and test plan.
