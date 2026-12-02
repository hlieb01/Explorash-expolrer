# Explorash Beta scope

This repository contains the Explorash Android file manager Beta (`0.2.0-beta.1`, version code 2), implemented in Kotlin with Jetpack Compose.

Included:
- Live storage information and filesystem browser backed by `java.io.File` where Android permits access.
- File and folder creation, open, rename, move, copy, delete, properties, and breadcrumbs.
- Classic Cyan, AMOLED Dark, and Material You theme options.
- Text editing, image viewing, and Media3 audio playback; chooser handoff for other file types.
- APK metadata display and Android package-installer handoff.
- Optional Shizuku UserService and libsu Root filesystem backends.
- Explicitly started LAN FTP sharing with generated credentials and stop notification.
- Stateless Termux `RUN_COMMAND` wrapper and updater driven by `update.json`.
- Adaptive launcher icon assets, Android build configuration, documentation, and dependency/platform research.

The debug APK builds successfully, but this release has not been exercised on a physical Android device. System-version-specific filesystem access, Shizuku/Root behavior, FTP interoperability, audio/background behavior, and APK installation should be tested on target devices before production use. The distributed APK is debug-signed and is not a production release build.
