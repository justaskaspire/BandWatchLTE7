# BandWatchLTE7

Native Android app for cellular-band change alerts and mobile download-speed alerts.

## Features
- Detects the registered serving cell for LTE, WCDMA/3G, and GSM/2G when Android exposes those cell types.
- Uses the LTE band identifiers reported by Android on Android 11+, with EARFCN mappings for older Android versions. The fallback table includes LTE Band 20 and other common LTE bands.
- Resolves WCDMA bands from UARFCN and GSM bands from ARFCN; where standards reuse channel numbers, it uses MCC when available and otherwise shows the ambiguity rather than claiming certainty.
- Shows the full radio technology and band in the app and persistent notification. The status-bar icon shows a compact band code (for example, `20`, `W1`, or `90`); Android does not let ordinary apps place arbitrary persistent text directly in the system status bar.
- Sends a notification and plays the configured sound when the recognized serving band changes, including transitions across LTE, WCDMA, and GSM.
- Tracks mobile download and upload rates in the foreground service and alerts when download speed crosses an enabled threshold (50, 100, 200, 300, or 500 KB/s).
- Lets the user start/stop monitoring and configure band/speed alert sounds and speed thresholds.

## Build
GitHub Actions runs on pushes to `main`, `android-native-mvp`, `feature/**`, and `fix/**`, on pull requests to `main` or `android-native-mvp`, or manually from the Actions tab. A successful run uploads the `BandWatch-debug-apk` artifact.

## Important limitations
- CI builds and unit tests do not replace physical-device verification on the target phone.
- Android, the carrier, and device firmware control which cell details are exposed. A device or carrier may not provide the serving cell's channel or MCC, and some 2G/3G networks may no longer be available in a region.
- Location Services must be enabled and the app needs Phone and Location permissions to read cell information.
- Android 13+ also asks for notification permission. Notification text shows the complete detected band; the status-bar icon is limited to a compact code.
- Speed alerts are based on mobile `TrafficStats` download rates, sampled about once per second; they are not a controlled speed test.

## Project
- Package: `com.justaskaspire.bandwatch`
- Minimum Android: 8.0 (API 26)
- Target Android: API 35
