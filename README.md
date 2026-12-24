# BandWatchLTE7

Native Android app for cellular-band change alerts and mobile download-speed alerts.

## Features
- Detects the registered serving cell for LTE, WCDMA/3G, and GSM/2G when Android exposes those cell types.
- Uses the LTE band identifiers reported by Android on Android 11+, with EARFCN mappings for older Android versions. The fallback table includes LTE Band 20 and other common LTE bands.
- Resolves WCDMA bands from UARFCN and GSM bands from ARFCN; where standards reuse channel numbers, it uses MCC when available and otherwise shows the ambiguity rather than claiming certainty.
- Shows the full radio technology and band in the app and persistent notification. The status-bar icon shows a compact band code (for example, `20`, `W1`, or `90`); Android does not let ordinary apps place arbitrary persistent text directly in the system status bar.
- Sends a notification and plays a distinct synthesized sound signature for each recognized serving band. LTE Band 7 has a dedicated priority sound; LTE, WCDMA, and GSM bands use separate signatures.
- Tracks mobile download and upload rates in the foreground service and plays a different sound for each enabled download-speed threshold (100, 200, 300, or 500 KB/s).
- Adds a 4G LTE-only settings shortcut that opens Android network settings so the user can choose LTE/4G only for the active SIM; the app does not claim to change this protected system setting itself.\n- Lets the user start/stop monitoring, enable or mute band/speed alert categories, configure speed thresholds, and preview representative band and speed sounds in the app.

## Build
GitHub Actions runs on pushes to `main`, `android-native-mvp`, `feature/**`, and `fix/**`, on pull requests to `main` or `android-native-mvp`, or manually from the Actions tab. A successful run uploads the `BandWatch-debug-apk` artifact.

## Important limitations
- CI builds and unit tests do not replace physical-device verification on the target phone.
- A normal third-party app cannot directly force LTE-only mode: Android's network-type control API requires privileged `MODIFY_PHONE_STATE` permission or carrier privileges. The in-app shortcut opens system network settings; the user must select the LTE-only option if the device/carrier exposes it.\n- Android, the carrier, and device firmware control which cell details are exposed. A device or carrier may not provide the serving cell's channel or MCC, and some 2G/3G networks may no longer be available in a region.
- Location Services must be enabled and the app needs Phone and Location permissions to read cell information.
- Android 13+ also asks for notification permission. Notification text shows the complete detected band; the status-bar icon is limited to a compact code.
- Speed alerts are based on mobile `TrafficStats` download rates, sampled about once per second; they are not a controlled speed test.

## Project
- Package: `com.justaskaspire.bandwatch`
- Minimum Android: 8.0 (API 26)
- Target Android: API 35
