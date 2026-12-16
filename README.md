# BLENDRA

An independent native Android 3D modeling editor (Kotlin, Jetpack Compose,
Google Filament). Not a Blender port. AI-assisted modeling through the Model
Context Protocol (MCP) is planned but **not implemented yet**.

## Status

The editor opens a Filament viewport with a procedurally generated cube
(physically based material), two directional lights plus ambient light, a
ground grid with X (red) and Z (blue) axes and a dark background.

- One-finger drag orbits the camera around the origin, pinch zooms; pitch and
  distance are clamped and movement is smoothed.
- Tapping an object selects it (Filament GPU picking): it is tinted orange and
  outlined by a wireframe box. Tapping empty space clears the selection.

CI builds the APK and runs the JVM unit tests. **Nothing has been run on a
device or emulator yet**; see the task report for what is untested.
Not implemented: creating primitives from the UI, transform gizmos, materials
editor, GLB, save/load, undo/redo, MCP.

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
Filament 1.68.5 (`filament-android`, `filamat-android`, `gltfio-android`, `filament-utils-android`),
minSdk 26, targetSdk 35. Versions live in `gradle/libs.versions.toml`.

## Roadmap

1. ~~Filament scene, orbit camera, basic selection~~ (done, untested on device).
2. Primitives, transforms, hierarchy, materials, undo/redo.
3. Project save/load, GLB import/export.
4. MCP server and command bridge (authenticated outbound WebSocket,
   allow-listed tools, validated commands, confirmation for destructive actions).
