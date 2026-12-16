# 0002: Filament dependencies

Status: accepted.

Artifacts (group `com.google.android.filament`), pinned in
`gradle/libs.versions.toml`:

- `filament-android`: renderer.
- `gltfio-android`: glTF/GLB loading, for the future import/export task.
- `filament-utils-android`: Kotlin helpers.

## Version: 1.68.5

Maven Central lists `filament-android` up to 1.82.0. We pin **1.68.5** because:

- 1.79.0 declares in its AAR metadata that consumers must compile against
  Android API 37, which AGP 8.9.3 does not support (max 36). The first CI build
  failed on exactly this.
- 1.58.0 is not published (the 1.5x line on Maven Central has only
  1.51.x, 1.52.0, 1.53.x, 1.54.5, 1.56.0, 1.57.1).
- 1.68.5 resolves and `:app:assembleDebug` succeeds in CI with `compileSdk = 35`.

To move to a newer Filament, raise AGP and `compileSdk` together, then bump
`filament` in the version catalog and confirm CI.

Native libraries are restricted to `arm64-v8a` and `armeabi-v7a` to keep the
APK small.
