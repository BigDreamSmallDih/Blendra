# Blendra architecture

Blendra is an independent native Android 3D editor (not a Blender port).

## Android app (`app/`)

Single Gradle module, package `com.blendra.app`, split into packages that
map one-to-one to the planned components. Packages marked *placeholder* hold
only a `package-info.kt`; nothing there is implemented.

| Package     | Component                  | Status |
|-------------|----------------------------|--------|
| `ui`        | UI layer (Compose)         | `BlendraApp` (startup), `EditorScreen`, `Header` (menus), `ToolBar`, `SidePanel` (outliner + properties), `ViewportOverlays` (navigation gizmo, transform gizmo), `LoadingScreen`, theme, icons |
| `viewport`  | Viewport layer             | `FilamentViewport` (Compose host), `ViewportSession` (composition root and command API), `ViewportTouchHandler` (gestures), `ViewportModels` |
| `render`    | Filament engine owner      | `RenderEngine`, `EditorLighting`, `GroundGrid`, `LineMesh`, `SelectionHighlight` |
| `scene`     | Scene manager              | `SceneManager` (ids, names, transforms, visibility, selection; no Filament types), `SceneObject`, `SceneListener` |
| `objects`   | Object manager             | `ObjectManager`, `Primitives` + `CubeGeometry` / `SphereGeometry` / `CylinderGeometry`, `NameGenerator`, `SpawnPlacement` |
| `transform` | Transform system           | `Transform`, `Vec3`, `RotationMath`, `TransformEditor` |
| `edit`      | Undo/redo                  | `EditHistory` (stacks, merging of rapid edits, limit), `EditCommand` (add, delete, transform, rename, visibility), `EditOps` (scene operations a command uses; implemented by `ViewportSession`). Objects keep their ids when restored, so older steps stay valid. |
| `gizmo`     | Direct manipulation        | `GizmoLayout` (screen geometry, hit tests, drag maths), `GizmoController`, `EditorTool` |
| `material`  | Material system            | `MaterialSources`, `MaterialCompiler` (background compile + disk cache), `MaterialLibrary` |
| `camera`    | Camera                     | `OrbitCameraState` (orbit, zoom, pan, snap), `ScreenProjection`, `CameraController` |
| `picking`   | Object picking             | `ObjectPicker` (Filament GPU picking, `View.pick`) |
| `storage`   | Files                      | `ProjectFile` (strict JSON project format, size/count limits), `GlbExporter` (binary glTF 2.0), `Json` (small parser/writer, JVM-testable) |
| `mcp`       | MCP command bridge         | placeholder, reserved |

## Runtime flow

`BlendraApp` first prepares materials off the main thread (`MaterialCompiler`), then `ViewportSession` creates the `RenderEngine` and every system living in it and
destroys them in reverse dependency order (selection highlight, objects, grid,
lights, materials, then the Engine). `RenderEngine` runs a Choreographer loop
only between `resume()` and `pause()`; a `running` flag guarantees one queued
callback. Each frame: `CameraController.update(dt)` then `Renderer.render`.

Input: `ViewportTouchHandler` -> `GizmoController` (touch on a handle), else `CameraController`
(orbit, pinch, pan) or `ObjectPicker` (tap) -> `SceneManager.select` -> `SceneListener`s
(`SelectionHighlight`, the UI). `SceneManager.remove` releases Filament
resources through `ObjectManager.onObjectRemoved`.

Dependency direction: `ui -> viewport -> {render, objects, scene, camera, picking}`;
`scene`, `transform` and the maths in `camera`/`objects` have no Android or Filament
dependency and are unit tested; `mcp` will talk only to the same domain APIs the UI
uses, never to Filament or the filesystem directly.

## MCP server (`mcp-server/`)

TypeScript skeleton only. Planned: protocol handler, tool registry
(`create_object`, `delete_object`, `transform_object`, `set_material`,
`inspect_scene`, `export_scene`), authentication, device connection manager,
WebSocket communication, command validation.

Security constraints to honour when it is built: the app opens an
authenticated **outbound** WebSocket; tools are a closed allow-list; no file
or shell access; every command schema-validated; destructive operations need
user confirmation on the device.

## Decisions

- [0001 Single module first](decisions/0001-single-module.md)
- [0002 Filament dependencies](decisions/0002-filament.md)
- [0003 Material compilation and caching](decisions/0003-runtime-materials.md)
- [0004 Landscape-only, Y-up, package name](decisions/0004-ui-orientation-axes.md)
