# BandWatchLTE7

Native Android app for LTE Band 3 / Band 7 monitoring and mobile download-speed alerts.

## Features
- Detects the registered LTE band from the serving cell's EARFCN using Android Telephony APIs.
- Shows the current band in the app and as a compact number in the persistent notification's status-bar icon; the notification shade also names the active band.
- Sends a notification and plays the configured sound when the monitored band changes between Band 3 and Band 7.
- Tracks mobile download and upload rates in the foreground service and alerts when download speed crosses an enabled threshold (50, 100, 200, 300, or 500 KB/s).
- Lets the user start/stop monitoring and configure band/speed alert sounds and speed thresholds.
- Does not keep signal or throughput history in the focused monitor.

## Build
GitHub Actions runs on pushes to `main`, `android-native-mvp`, `feature/**`, and `fix/**`, on pull requests to `main` or `android-native-mvp`, or manually from the Actions tab. A successful run uploads the `BandWatch-debug-apk` artifact.

## Important limitations
- CI builds and unit tests do not replace physical-device verification on the target Samsung phone.
- Android, the carrier, and device firmware control which cell details are exposed. LTE readings may be unavailable even after permissions are granted.
- Location Services must be enabled and the app needs Phone and Location permissions to read LTE cell information.
- Android 13+ also asks for notification permission. The current band is shown in the notification's status-bar icon and notification shade; Android does not let ordinary apps place custom text directly in the system status bar.
- Speed alerts are based on mobile `TrafficStats` download rates, sampled about once per second; they are not a controlled speed test.

## Project
- Package: `com.justaskaspire.bandwatch`
- Minimum Android: 8.0 (API 26)
- Target Android: API 35

The app still needs physical-device testing on the target phone before it should be treated as release-ready.
