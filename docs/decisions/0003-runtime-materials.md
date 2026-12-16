# 0003: Materials are compiled at runtime

Status: accepted.

Filament materials normally are precompiled to `.filamat` with the `matc` tool.
That needs a desktop binary in the build. Instead `MaterialLibrary` compiles
two small materials (lit PBR, unlit colour) on device with
`MaterialBuilder` from `filamat-android`, using `TargetApi.OPENGL` and
`Platform.MOBILE`.

Consequences:

- No extra build tooling; the shader source is plain Kotlin strings.
- Compilation happens once per viewport start. Its cost on low-end devices has
  **not been measured**.
- APK grows by the native `filamat` library.
- Later, if startup time matters, switch to `matc` in Gradle and ship
  `.filamat` files; only `MaterialLibrary` changes.

The engine is created with the OpenGL backend explicitly so the materials'
target API always matches.
