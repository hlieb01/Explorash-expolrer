# AndroidX Media3 / ExoPlayer recommendation

**Recommended stable version for this project: 1.9.1.** Use one aligned version for both modules:

```kotlin
implementation("androidx.media3:media3-exoplayer:1.9.1")
implementation("androidx.media3:media3-session:1.9.1")
```

AndroidX Media3 1.9.1 is a published stable release. Google Maven AAR metadata was checked for candidate releases: 1.9.1 requires `minCompileSdk=35`, whereas 1.10.0 and 1.11.1 require API 36. Because this project deliberately stays at compileSdk/targetSdk 35, use 1.9.1 rather than increasing the SDK. Keep ExoPlayer and Session on the same version. [1] [2] [3]

### Verification record (2026-12-02)

The compatibility check used Google's published `media3-common` AARs, including the `META-INF/com/android/build/gradle/aar-metadata.properties` entry:

- Media3 1.9.1: https://dl.google.com/dl/android/maven2/androidx/media3/media3-common/1.9.1/media3-common-1.9.1.aar — `minCompileSdk=35`.
- Media3 1.10.0: https://dl.google.com/dl/android/maven2/androidx/media3/media3-common/1.10.0/media3-common-1.10.0.aar — `minCompileSdk=36`.
- Media3 1.11.1: https://dl.google.com/dl/android/maven2/androidx/media3/media3-common/1.11.1/media3-common-1.11.1.aar — `minCompileSdk=36`.

The corresponding module/version listings are Google's Maven metadata at [2] and [3]; the release-note history is [1].

## SDK compatibility

Media3's required Android API level is lower than the app's `minSdk 30`; the relevant AAR metadata for 1.9.1 permits compileSdk 35. The app keeps the user's requested minSdk 30 and compileSdk/targetSdk 35. [1] [4]

## Background playback architecture and manifest

For playback that must continue when Compose UI is backgrounded, put the **single ExoPlayer and MediaSession in a `MediaSessionService`**, not in a composable or activity. Build them in service `onCreate()`, return the session from `onGetSession()`, and release both player and session in `onDestroy()`. The UI connects asynchronously using a `SessionToken` and `MediaController`; the controller implements `Player`, so Compose controls and observes it without owning the playback engine. Use a `MediaLibraryService` only if the app needs to expose a browsable content library. [5] [6]

Declare the service and permissions (replace the class name/package as needed):

```xml
<uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
<uses-permission android:name="android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK" />
<!-- Needed when streaming network media. -->
<uses-permission android:name="android.permission.INTERNET" />

<application ...>
    <service
        android:name=".PlaybackService"
        android:exported="true"
        android:foregroundServiceType="mediaPlayback">
        <intent-filter>
            <action android:name="androidx.media3.session.MediaSessionService" />
            <action android:name="android.media.browse.MediaBrowserService" />
        </intent-filter>
    </service>
</application>
```

Media3's service guide specifies both foreground-service permissions, the `mediaPlayback` type, and the session-service action (with the legacy browser action in its example). Android's type guidance specifies `FOREGROUND_SERVICE_MEDIA_PLAYBACK` and no runtime prerequisite for the media-playback type. Do not add unrelated foreground-service types/permissions. [5] [7]

## Permission and security caveats

- On Android 13+, `POST_NOTIFICATIONS` is **not required to launch** an FGS. An FGS must still supply its notification; Media3 session notifications are exempt from the notification-permission behavior change. Request `POST_NOTIFICATIONS` only if the app needs ordinary non-exempt notifications, and handle denied notification visibility appropriately. [8]
- The service should be exported if system/external controllers (for example, system media controls or Android Auto) need to discover it, as in the official example. Because export exposes a session endpoint, constrain which controllers may connect or what commands they may issue when appropriate; do not assume exported means trusted. [5] [6]
- If the app's own UI connects to its own service, no package-visibility `<queries>` entry is needed for that self-connection. The docs' `<queries>` note concerns connecting to a **different app's** service when targeting API 30+. [6]
- Keep all Media3 modules on the same version. Add optional playback-format modules (such as HLS or DASH) only when those formats are required. [1] [2]

## References

[1]: https://developer.android.com/jetpack/androidx/releases/media3 "AndroidX Media3 release notes and dependency coordinates"
[2]: https://maven.google.com/androidx/media3/media3-exoplayer/maven-metadata.xml "Google Maven metadata for media3-exoplayer"
[3]: https://maven.google.com/androidx/media3/media3-session/maven-metadata.xml "Google Maven metadata for media3-session"
[4]: https://developer.android.com/media/media3/exoplayer/hello-world "Media3 ExoPlayer getting started"
[5]: https://developer.android.com/media/media3/session/background-playback "Background playback with a MediaSessionService"
[6]: https://developer.android.com/media/media3/session/connect-to-media-app "Connect to a media app"
[7]: https://developer.android.com/develop/background-work/services/fgs/service-types#media "Foreground service types: media playback"
[8]: https://developer.android.com/develop/ui/views/notifications/notification-permission "Android notification runtime permission"
