# BLENDRA

An independent native Android 3D modeling editor (Kotlin, Jetpack Compose,
Google Filament). Not a Blender port. AI-assisted modeling through the Model
Context Protocol (MCP) is planned but **not implemented yet**.

## Status

Foundation only. The app launches into a Compose editor screen hosting a
Filament viewport that renders a cleared background. There is no cube, grid,
lighting, camera control or selection yet. See [Roadmap](#roadmap).

The Android build has not been verified locally; see
[docs/decisions/0002-filament.md](docs/decisions/0002-filament.md). The first
GitHub Actions run is the first real build check.

## Requirements

- JDK 17+
- Android SDK with platform 35 (Android Studio Ladybug or newer, or the command-line tools)
- A device or emulator with OpenGL ES 3.0 (API 26+)
- Node 20+ for `mcp-server/`

## Build and run

```bash
./gradlew :app:assembleDebug     # APK in app/build/outputs/apk/debug/
./gradlew :app:installDebug      # install on a connected device
```

Or open the folder in Android Studio and run the `app` configuration.

## Layout

```
app/          Android application (Compose + Filament)
mcp-server/   TypeScript MCP server (skeleton only)
docs/         Architecture and decision records
.github/      CI (GitHub Actions)
```

Architecture: [docs/architecture.md](docs/architecture.md).

## Stack

Kotlin 2.1.21, AGP 8.9.3, Gradle 8.14.3, Compose BOM 2025.06.01,
Filament 1.58.0 (`filament-android`, `gltfio-android`, `filament-utils-android`),
minSdk 26, targetSdk 35. Versions live in `gradle/libs.versions.toml`.

## Roadmap

1. Filament scene: default cube, lighting, grid floor.
2. Orbit camera with touch, basic object selection.
3. Primitives, transforms, hierarchy, materials, undo/redo.
4. Project save/load, GLB import/export.
5. MCP server and command bridge (authenticated outbound WebSocket,
   allow-listed tools, validated commands, confirmation for destructive actions).
