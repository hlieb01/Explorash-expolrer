# Проверенные Android источники для filesystem/APK

Проверено 2026-12-01.

- Android all-files access overview: https://developer.android.com/training/data-storage/manage-all-files
  - Declare `android.permission.MANAGE_EXTERNAL_STORAGE`.
  - Query access with `Environment.isExternalStorageManager()`.
  - Official app flow can send user to all-files settings; shared storage broad access is still not equivalent to arbitrary app-private storage. Android/data and another app-specific directories remain restricted.
  - Google Play review is irrelevant to GitHub distribution, but Android system permission gate remains.
- Android FileProvider secure content URIs: https://developer.android.com/training/secure-file-sharing/setup-sharing
  - Share files to other apps with a content URI and `FLAG_GRANT_READ_URI_PERMISSION`; do not pass raw `file://` URI to installer.
- Android special-permission guidance: https://developer.android.com/training/permissions/requesting/special
- PackageManager API: https://developer.android.com/reference/android/content/pm/PackageManager
  - `getPackageArchiveInfo()` parses an APK archive to PackageInfo; apply `ApplicationInfo.sourceDir` and `publicSourceDir` to archive before label/icon loading when needed.
- Settings API: https://developer.android.com/reference/android/provider/Settings
  - `ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION`, fallback `ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION`; unknown-app install settings use `ACTION_MANAGE_UNKNOWN_APP_SOURCES` if needed.
- PackageInstaller API: https://developer.android.com/reference/android/content/pm/PackageInstaller
- Termux RUN_COMMAND API: https://github.com/termux/termux-app/wiki/RUN_COMMAND-Intent
  - Current app code uses explicit service endpoint, `RUN_COMMAND` extras, one-shot mutable PendingIntent; app-shell/background output returns separate stdout/stderr only when command finishes.

## Сборочная среда и версии зависимостей

Во время debug-сборки использованы официальные Android command-line tools. Документация Android помечает `sdkmanager` как устаревающий и направляет к `android sdk`; в текущей ARM64-среде новейший `android` CLI оказался x86_64, поэтому использована Java-based версия sdkmanager 19.0. Пользователь подтвердил принятие Google Android SDK License Agreement для этой сборки. Источники: https://developer.android.com/studio/command-line/sdkmanager ; https://developer.android.com/tools/agents/android-cli/commands/sdk ; https://developer.android.com/tools/agents/android-cli/commands/sdk_install .

Для совместимости с `compileSdk=35` Compose BOM закреплён на 2024.09.00; Compose-зависимости получают версии из BOM. Официальная таблица сопоставления BOM и библиотек: https://developer.android.com/develop/ui/compose/bom/bom-mapping . Core KTX закреплён на 1.13.1, Activity Compose на 1.9.2, Navigation Compose на 2.8.0.
