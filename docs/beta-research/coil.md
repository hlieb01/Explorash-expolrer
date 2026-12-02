# Coil Compose dependency compatibility

**Recommendation:** use `io.coil-kt.coil3:coil-compose:3.1.0` for this app's Kotlin 2.2.x and Compose BOM `2024.09.00` baseline. This exact stable release was built with Kotlin 2.1.10 and Compose 1.7.3; Kotlin 2.2.x can consume the earlier Kotlin metadata, and Compose 1.7.3 is the same Compose 1.7 API line as the BOM's Compose 1.7.0. The official changelog makes no claim that arbitrary version overrides are a tested matrix, so validate by compiling the app with the BOM enforced. The SDK levels (compile/target 35, min 30) do not introduce an apparent blocker for this Android-only use.

```kotlin
implementation("io.coil-kt.coil3:coil-compose:3.1.0")
// Required separately if loading remote/network images:
implementation("io.coil-kt.coil3:coil-network-okhttp:3.1.0")
```

Coil's current latest stable release is **3.6.3**, confirmed by the project's release page and Maven metadata. It is not the safe choice for a Kotlin 2.2.x compiler: the 3.5.0 changelog says it updates the Kotlin language version to 2.2 and compiler to Kotlin 2.4.0. Therefore 3.1.0 is the later stable candidate whose documented Kotlin/Compose build baseline matches the requested compatibility window, rather than simply taking latest. Maven Central lists 3.1.0 and publishes the `coil-compose` artifact; the same version must be used for Coil modules.

## Gestures and API notes

Coil provides image loading/rendering (`AsyncImage`, `SubcomposeAsyncImage`, `rememberAsyncImagePainter`), not an image-viewer interaction layer. Add your own Compose gesture/state/transform implementation, or use a dedicated zoomable Compose library, for pinch-to-zoom, panning and double-tap zoom. Compose supplies primitives such as `transformable` / `detectTransformGestures` and `detectTapGestures`; correctly applying scale and bounded translation to the image remains app/library behavior. [4]

Coil 3 Compose calls are mostly source-familiar from Coil 2, but it changes Maven coordinates and packages (`io.coil-kt.coil3`, `coil3.*` instead of `io.coil-kt`, `coil.*`). Coil 3 no longer includes network loading in core by default; add a network adapter such as `coil-network-okhttp` for remote URLs. `AsyncImagePainter.state` is now a `StateFlow` (collect with `collectAsState()`), and model-equality configuration moved to `LocalAsyncImageModelEqualityDelegate`. [3]

## Security and integration caveats

- Use HTTPS for remote image sources and avoid logging signed URLs, authorization headers, or other sensitive request data. Configure the networking adapter/client deliberately for the app's trust and cache requirements.
- Coil 3 does not load network images without a network artifact; adding `coil-compose` alone is sufficient only for local/static sources. [3]
- Keep Coil artifacts on one identical version and inspect Gradle's resolved Compose graph after BOM alignment; do not force a newer Coil Compose implementation while retaining an older Kotlin compiler without checking its metadata requirements.
- No claim is made here that `3.1.0` is the newest secure version in general; it is recommended specifically for the stated Kotlin 2.2.x / Compose BOM baseline. Reassess when upgrading either baseline.

## References

[1]: https://coil-kt.github.io/coil/changelog/ "Coil changelog"
[2]: https://repo1.maven.org/maven2/io/coil-kt/coil3/coil-compose/maven-metadata.xml "Maven Central coil-compose metadata"
[3]: https://coil-kt.github.io/coil/upgrading_to_coil3/ "Coil 3 upgrade guide"
[4]: https://developer.android.com/develop/ui/compose/touch-input/pointer-input/understand-gestures "Android Compose gesture documentation"
[5]: https://developer.android.com/develop/ui/compose/bom/bom-mapping "Compose BOM mapping"
