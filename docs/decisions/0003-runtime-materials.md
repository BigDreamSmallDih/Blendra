# 0003: Materials are compiled on the device and cached

Status: accepted (revised: first version compiled on the main thread at every start, which made launch slow).

Filament materials normally are precompiled with the `matc` desktop tool. We avoid needing that binary in the
build: `MaterialCompiler` compiles the two small materials (lit PBR, unlit colour) with `MaterialBuilder` from
`filamat-android`, `TargetApi.OPENGL`, `Platform.MOBILE`.

What keeps startup fast:

- `MaterialBuilder.build()` without an Engine is used, so it runs on a **background thread** while the loading
  screen shows real progress.
- `Optimization.PREPROCESSOR` skips the slow SPIR-V optimiser (the GPU driver optimises the GLSL anyway).
- The compiled package is **cached** in the app's files directory under a name derived from a hash of the shader
  source, Filament version and compile options. Later launches only read two small files. Stale cache files are
  deleted.

Consequences:

- First launch (or the first after a shader change) still compiles; how long this takes on a given phone has
  not been measured.
- APK contains the native `filamat` library.
- If startup time still matters, switch to `matc` in Gradle and ship `.filamat` assets; only `MaterialCompiler`
  changes.

When changing a shader, the cache key changes automatically. When changing builder options in
`MaterialCompiler`, bump `MaterialSpec.COMPILE_OPTIONS_VERSION`.
