# Blendra

An independent native Android 3D modeling editor (Kotlin, Jetpack Compose,
Google Filament). Not a Blender port. AI-assisted modeling through the Model
Context Protocol (MCP) is planned but **not implemented yet**.

## Status

Landscape-only editor with a Blender-style layout:

- **Header** with View / Select / Add / Object menus, **tool bar** (Select, Move, Rotate, Scale) on the left,
  **outliner** and **properties** on the right (toggle from the header), a **navigation gizmo** top right
  (tap an axis to look along it) and "User Perspective / Collection | name" text like Blender.
- **Viewport:** procedurally generated Cube, Sphere and Cylinder with a PBR material, key + fill light plus
  ambient, ground grid with X (red) and Z (blue) axes.
- **Camera:** one finger orbits, two fingers pinch-zoom and pan together; pitch/distance clamped, motion smoothed.
- **Editing:** tap or outliner row to select (orange outline); Move/Rotate/Scale tools show a handle gizmo you drag
  directly in the viewport; every value can also be stepped with ‹ › or typed; rename, hide/show, duplicate, delete
  (with confirmation).
- **Startup:** materials are compiled on a background thread and cached on disk, with a real progress percentage.
  Only the first launch (or one after a shader change) compiles.

CI builds the APK and runs the JVM unit tests. Undo/redo covers add, delete, move/rotate/scale, rename and visibility. File menu: save/open a project (JSON) and export the visible objects as GLB, always through the system file picker. An AI can connect through the MCP relay (MCP menu; Modo, the mascot, shows what it is doing; Settings has English / Bahasa Indonesia; see `mcp-server/README.md`). Objects have a colour, roughness and metallic (Properties panel, saved in projects and GLB). Not implemented yet: image textures, GLB import/export,
save/load, multi-selection, MCP.

Axes: Y is up (as in glTF), unlike Blender's Z-up.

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

1. ~~Viewport, primitives, selection, transform tools, Blender-style UI~~ (done).
2. ~~Undo/redo~~ (done), hierarchy, materials editor.
3. ~~Project save/load, GLB export~~ (done), GLB import.
4. MCP server and command bridge (authenticated outbound WebSocket,
   allow-listed tools, validated commands, confirmation for destructive actions).
