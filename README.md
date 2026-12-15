# BandWatchLTE7

Native Android LTE monitor — early MVP.

## Current features
- Reads the registered LTE cell using Android Telephony APIs.
- Detects LTE Band 3 and Band 7 from the EARFCN.
- Displays EARFCN, RSRP, RSRQ and SINR when Android provides them.
- Runs a user-started foreground service and keeps a notification visible.
- Tracks mobile download and upload rates separately.
- Configurable download-speed threshold alerts.
- Debounced Band 3 / Band 7 change alerts and local history.
- Offline B3/B7 radio-quality comparison using RSRP, RSRQ and SINR.
- Local RSRP signal history graph.
- Minute-aggregated mobile performance history: average and peak download/upload rates, plus validated cellular-internet sample percentage.
- Last-60-minute throughput graph and last-24-hour summary.
- Keeps up to 24 hours of minute summaries locally (maximum 1,440 records); no location history is collected for this feature.
- GitHub Actions runs unit tests, builds a signed debug APK and uploads it as an artifact.

## Build
GitHub Actions runs on pushes to `android-native-mvp` and `main`, or manually from the Actions tab. Download the `BandWatch-debug-apk` artifact from a successful run.

## Important limitations
- CI builds and unit tests do not replace physical-device verification on the target Samsung phone.
- Android, the carrier, and device firmware control which cell details are exposed. LTE readings may be unavailable even after permissions are granted.
- Location Services must be enabled and the app needs Location and Phone permissions.
- Android 13+ also asks for notification permission.
- LTE signal availability and cellular internet validation are separate: a validated cellular network does not guarantee a particular throughput.
- RSSI is intentionally not shown: Android's public LTE signal API exposes RSRP, RSRQ and RSSNR/SINR, but does not provide a reliable separate LTE RSSI reading here.

## Project
- Package: `com.justaskaspire.bandwatch`
- Minimum Android: 8.0 (API 26)
- Target Android: API 35
- Working branch: `android-native-mvp`

This project is not yet a release-ready APK. The first priority is to get a successful CI build, then test the app on the target phone and refine compatibility.
