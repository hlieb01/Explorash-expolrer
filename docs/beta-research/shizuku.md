# Shizuku API integration (Android/Kotlin)

**Recommended dependency:** `dev.rikka.shizuku:api:13.1.5`; add `dev.rikka.shizuku:provider:13.1.5` when supporting the Shizuku app/provider flow. Maven Central metadata lists **13.1.5** as the latest published version, and Sonatype identifies it as the API of Shizuku and Sui. Keep both artifacts on the same version. [1] [2]

```kotlin
dependencies {
    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5") // Shizuku provider integration
}
```

The official guide requires Shizuku or Sui on the device; Shizuku works with root or an ADB-started shell backend. On non-root devices, the user must start/restart Shizuku (on Android 11+, wireless debugging can start it on-device). The API artifact itself does not start or grant Shizuku. [1]

## Integration shape

Use the remote Binder wrapper for relatively simple operations that can be expressed as Binder calls. Use a **Shizuku UserService** when app-owned Java/JNI code must execute as a separate shell- or root-identity process; it is not an ordinary Android app process, and its `Context` has limitations. The official API guide documents `bindUserService(UserServiceArgs, ServiceConnection)` and requires the service class to implement `IBinder` (commonly an AIDL `Stub`). These are alternative integration patterns, not blanket filesystem access APIs. [1]

For the Shizuku route, include the provider entry documented by Rikka (the provider library is intended to supply this integration):

```xml
<provider
    android:name="rikka.shizuku.ShizukuProvider"
    android:authorities="${applicationId}.shizuku"
    android:multiprocess="false"
    android:enabled="true"
    android:exported="true"
    android:permission="android.permission.INTERACT_ACROSS_USERS_FULL" />
```

Register a `Shizuku.OnRequestPermissionResultListener` while the UI component is alive, check `Shizuku.isPreV11()` and `Shizuku.checkSelfPermission()`, and call `Shizuku.requestPermission(requestCode)` when not granted. Handle the callback result and remove the listener on teardown. This is Shizuku's own authorization to use its API; it is not an Android runtime storage permission, `MANAGE_EXTERNAL_STORAGE`, or a promise that any requested operation will succeed. The official guide also says Shizuku's privileges differ by backend (ADB shell UID 2000 versus root UID 0). [1]

## Android 30–35 and scoped storage

The requested `minSdk 30`, `targetSdk 35` app runs under scoped-storage rules. Android documentation says apps targeting API 30+ have no read/write access to other apps' external app-data directories, and Android 11+ SAF cannot select files or directories under `Android/data` or `Android/obb`. [3] [4]

Shizuku changes the identity of a Binder call or UserService to shell/root; it does **not** change the app's own scoped-storage entitlement or guarantee access to `/Android/data` or `/Android/obb`. The official Shizuku guide explicitly warns that ADB-shell capabilities differ from root and that shell cannot access other apps' internal `/data/user/0/<package>` files. Accordingly, do not represent Shizuku integration as a universal bypass for scoped-storage restrictions. Any privileged operation is conditional on actual backend identity, Android/OEM behavior, SELinux and the target operation's permission checks. [1] [3]

## Safe implementation boundary

Treat Shizuku as an optional, user-initiated capability for narrowly scoped operations that the app can verify at runtime. Keep ordinary file access within app-owned storage, MediaStore, and supported user-selected SAF locations. For a feature involving another app's `Android/data` or `Android/obb`, disclose that support is not guaranteed, attempt no operation without explicit user initiation and Shizuku authorization, and handle denial or I/O failure as normal outcomes. Do not promise arbitrary browsing, reading, writing, or deletion there; do not use root-only behavior as the default or imply that Shizuku permission equals filesystem permission. [1] [3] [4]

## References

[1]: https://github.com/RikkaApps/Shizuku-API "RikkaApps Shizuku API and developer guide"
[2]: https://repo.maven.apache.org/maven2/dev/rikka/shizuku/api/maven-metadata.xml "Maven Central metadata for Shizuku API"
[3]: https://source.android.com/docs/core/storage/scoped "Android scoped storage documentation"
[4]: https://developer.android.com/about/versions/11/privacy/storage "Android 11 storage privacy and restrictions"
