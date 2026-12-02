# Explorash 0.2.0-beta.1

Explorash Beta 1 extends the initial app shell into a Kotlin/Jetpack Compose file manager. It includes a live filesystem browser with create, open, rename, move, copy, delete, and properties actions; Classic Cyan, AMOLED Dark, and Material You themes; text, image, and audio viewers; optional Shizuku and Root backends; user-started LAN FTP sharing; APK installer handoff; and update checking through `update.json`.

## Build and compatibility

- `applicationId`: `com.explorash.app`
- `versionCode`: `2`
- `versionName`: `0.2.0-beta.1`
- `compileSdk` / `targetSdk`: `35` / `35`; `minSdk`: `30`
- Build variant: **debug**, signed with the Android debug key

The APK built successfully with `assembleDebug`, passed archive integrity checking, and its package metadata was inspected. It has **not** been tested on a physical device. Filesystem access and privileged operations vary by Android version and device. Debug-signed builds from different computers may not update one another without uninstalling the previous build. FTP is unencrypted and should only be used on a trusted local network.
