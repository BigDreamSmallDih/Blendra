# 0002: Filament dependencies

Status: accepted; version needs confirmation on a machine with network access.

Artifacts (group `com.google.android.filament`), pinned in
`gradle/libs.versions.toml`:

- `filament-android`: renderer.
- `gltfio-android`: glTF/GLB loading, for the future import/export task.
- `filament-utils-android`: Kotlin helpers.

Version `1.79.0` is the latest GitHub release found when this was written
(released 2026-10-26). Maven Central listings seen via a web search showed
`filament-android` 1.82.0, so a newer version may exist. The build sandbox
could not reach Maven Central, so neither version was resolved by Gradle there.
Bump `filament` in the version catalog after checking
<https://github.com/google/filament/releases> and the first CI build.

Native libraries are restricted to `arm64-v8a` and `armeabi-v7a` to keep the
APK small.
