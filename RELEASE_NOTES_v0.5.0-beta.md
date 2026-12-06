# Explorash 0.5.0-beta

This debug beta adds the planned UI, Shizuku/Termux, localization, icon-workshop and companion-app improvements. It builds with `compileSdk 35`, `targetSdk 35`, `minSdk 30`, and JDK 17.

## Highlights

- Standardized workspace and settings screen scaffolds and preserved the user's existing stable Android/Compose dependency stack.
- Kept Shizuku as an ADB/shell backend independent of Root and retained the UserService Binder connection across commands. Improved Termux permission diagnostics and callback handling.
- Added English (default), Russian and Ukrainian resources, plus LangWorkshop language selection with live locale changes and bundled fallback choices.
- Added VektorWorkshop with five local vector launcher icons (Classic, Aqua, Premium, Owl with an E mark, and Green Folder). Remote catalog icons can be pinned to the launcher as shortcuts.
- Added an optional Settings action for the installed `com.explorash.adb` companion app, using the resolved activity with an explicit component and package.
- Updated the app to `versionName 0.5.0-beta` and `versionCode 6`, so it can upgrade the published `0.4.0-beta` (`versionCode 5`).

## Catalog availability

The configured language and vector catalog repositories did not provide `index.yaml` when checked for this build. LangWorkshop continues to offer bundled English, Russian and Ukrainian choices; VektorWorkshop keeps all five built-in icons available and reports the remote catalog error. The companion ADB repository did not publish a README or launch-action contract at the time of checking, so the integration opens its Android-resolved launcher activity explicitly.

## Validation

`./gradlew :app:compileDebugKotlin` completed successfully for the feature commits. The final debug APK is built with `./gradlew assembleDebug`. This is a debug-signed beta and has not been tested on physical hardware.
