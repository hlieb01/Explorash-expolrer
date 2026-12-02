# Explorash — Android file manager Beta

**Version:** `0.2.0-beta.1` (`versionCode 2`). This is a source release and debug build for testing. The APK compiles successfully but has not been exercised on a physical Android device.

Explorash is a Kotlin and Jetpack Compose file manager for Android 11+ that uses `MANAGE_EXTERNAL_STORAGE` and direct `java.io.File` access where Android permits it. The project intentionally keeps `compileSdk = 35` and `targetSdk = 35`.

## Beta features

- **Dashboard:** reads shared-storage capacity with `StatFs`; Main storage and Downloads open in the live browser.
- **File browser:** folder-first alphabetical listing, breadcrumbs, create file/folder, open, rename, move, copy, delete, and properties. Symbolic links are not followed by normal file operations.
- **Themes:** Classic Cyan, AMOLED Dark, and Android Material You dynamic colors (Android 12+).
- **Viewers:** editor for `.txt`, `.json`, `.xml`, `.kt`, and `.md` files (8 MiB maximum); Coil image viewer for PNG/JPG/JPEG/WEBP with pinch zoom, pan, and double-tap zoom; Media3 background player for MP3/WAV/OGG. Other file formats, including `.cdr`, are offered to installed apps using Android's chooser.
- **APK handoff:** shows package/version information and then hands the APK to Android's package installer. The user must approve installation; Explorash does not silently install packages.
- **Optional privileged access:** Shizuku UserService and libsu Root backends are available for filesystem operations when ordinary Java file access fails. Shizuku runs as shell or root according to its own backend; shell is not root, and Android/data or Android/obb access is not guaranteed. Root fallback is opt-in from the privileged-access screen and requires a rooted device and the user's grant.
- **FTP sharing:** starts only when the user presses Start. It shares `/storage/emulated/0/` at port `2121` with passive ports `50000–50020`, a one-run random password, no anonymous login, and a persistent stop notification. Plain FTP is unencrypted: use only on a trusted local network, never over a public network or the internet.
- **Updater:** top-bar update check reads `update.json`, compares version codes, displays the changelog, downloads through Android `DownloadManager`, and passes the APK through the app's `FileProvider` to Android's package installer.
- **Termux “Dumb Parrot”:** sends one-shot commands through `com.termux.RUN_COMMAND` and displays the callback; this is intentionally not an interactive PTY/shell.

## Android storage limitations

`MANAGE_EXTERNAL_STORAGE` is special access and must be granted by the user in Settings. Android restricts access to parts of app-specific storage such as `/Android/data` and `/Android/obb`; Shizuku shell access does not guarantee that those locations can be opened. Root access is optional and only available on devices with working `su`. Explorash reports access failures rather than claiming these OS restrictions are bypassed.

## Build

Requirements: Android SDK Platform 35, JDK 17 or newer, and the checked-in Gradle wrapper. The project uses AGP `9.1.0`, Core KTX `1.13.1`, Compose BOM `2024.09.00`, Navigation Compose `2.8.0`, and Media3 `1.9.1` (selected because later checked releases require compileSdk 36).

```bash
./gradlew assembleDebug
```

The debug APK is generated at `app/build/outputs/apk/debug/app-debug.apk`. On this ARM64 cloud build computer, Google AAPT2 is x86_64 and the build was run with a temporary QEMU AAPT2 wrapper; ordinary Android Studio/Gradle environments should not need that override.

## Debug-signing note

The distributed file is a **debug-signed** APK, not a production-signed release. Android only installs an update over an existing app when the signing certificate matches. A debug APK built on a different computer may have a different debug key; users may need to uninstall the old test build before installing this one. For subsequent compatible updates, use a stable release signing key and publish a properly signed release APK.

## Repository layout

```text
app/src/main/java/com/explorash/app/
├── core/fs/                 # storage stats and Java/privileged file operations
├── feature/apps/             # APK metadata and installer handoff
├── feature/ftp/              # foreground FTP server and status UI
├── feature/media/            # text, image, and Media3 audio screens
├── feature/privileged/       # Shizuku UserService and libsu Root backends
├── feature/terminal/         # Termux one-shot command wrapper
├── feature/update/            # update manifest, downloader, changelog prompt
└── ui/                       # dashboard, browser, permissions, themes/settings
docs/beta-research/            # dependency and platform research notes
update.json                    # updater metadata
```

## License

Explorash is distributed under the MIT License; see [`LICENSE`](LICENSE).
