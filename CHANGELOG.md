# Changelog

## 0.4.0-beta

- Reworked File Browser, Termux, Settings, Privileged Access and Syntax Highlight Store layouts with dedicated Material 3 `Scaffold`/`TopAppBar` and content insets.
- Moved File Browser breadcrumbs below its app bar and gave Syntax Highlight Store an adaptive card grid with refresh in its app bar.
- Corrected Termux callback `PendingIntent` flags (`FLAG_UPDATE_CURRENT` and `FLAG_MUTABLE` where required). The active Console tab requests `termux-wake-lock` and runs the existing `ls /sdcard` smoke test; leaving the tab sends `termux-wake-unlock` without replacing the visible result.
- Kept Shizuku as an ADB/shell backend independent of Root. Root fallback remains explicit opt-in; `SUP_SYS_APP` is represented as a reserved future privilege level, not an active backend.
- Added launcher aliases and a Settings control for the classic blue E and modern folder/terminal icons.
- Bumped the app to `0.4.0-beta` / `versionCode 5`; `compileSdk` and `targetSdk` remain 35.

## 0.3.1-beta

- Added the Syntax Highlight Store and in-app video playback, with viewer tabs for code and media.
