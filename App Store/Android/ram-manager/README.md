# RAM Manager V2

Ordinary Android permissions only. No manifest permissions, Shizuku, ADB, root, service or network. Launcher query lists apps with launcher activities, not every installed package.

Live available and total usable RAM, estimated unavailable RAM, Android low-memory status and threshold, battery saver, battery level and battery temperature, thermal severity, and the monitor's own background restriction status.

Records local observations every 30 seconds while the activity is resumed, plus low-memory transitions detected during polling and user-reported closure markers. Gaps are explicit. Retains at most 2880 observations. Reports are manually copied. No background history is implied.

App settings and battery optimization screens are manual. No automatic retention policy, exact per-app memory or verified cross-app exit history. Prior V1 system overrides are not changed by an update; a warning appears if its saved restore data exists.

Same package and permanent store signing key. Source is organized by feature.
