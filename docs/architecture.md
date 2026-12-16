# BLENDRA architecture

BLENDRA is an independent native Android 3D editor (not a Blender port).

## Android app (`app/`)

Single Gradle module, package `com.blendra.editor`, split into packages that
map one-to-one to the planned components. Packages marked *placeholder* hold
only a `package-info.kt`; nothing there is implemented.

| Package     | Component                  | Status |
|-------------|----------------------------|--------|
| `ui`        | UI layer (Compose)         | editor screen, selection label, controls hint |
| `viewport`  | Viewport layer             | `FilamentViewport` (Compose host), `ViewportSession` (composition root), `ViewportTouchHandler` (gestures) |
| `render`    | Filament engine owner      | `RenderEngine` (engine, renderer, scene, view, camera, frame loop), `EditorLighting`, `GroundGrid`, `LineMesh`, `SelectionHighlight` |
| `scene`     | Scene manager              | `SceneManager` (ids, names, transforms, selection; no Filament types), `SceneObject`, `SceneListener` |
| `objects`   | Object manager             | `ObjectManager` (creates/removes renderables, owns their Filament resources), `CubeGeometry` (procedural mesh) |
| `transform` | Transform system           | `Transform` (position, Euler rotation, scale -> column-major matrix), `Vec3`; gizmos not started |
| `material`  | Material system            | `MaterialLibrary` (runtime-compiled lit PBR + unlit materials); material editor not started |
| `camera`    | Camera                     | `OrbitCameraState` (pure math), `CameraController` (applies it to the Filament camera) |
| `picking`   | Object picking             | `ObjectPicker` (Filament GPU picking, `View.pick`) |
| `storage`   | Project storage / GLB      | placeholder |
| `mcp`       | MCP command bridge         | placeholder, reserved |

## Runtime flow

`ViewportSession` creates the `RenderEngine` and every system living in it and
destroys them in reverse dependency order (selection highlight, objects, grid,
lights, materials, then the Engine). `RenderEngine` runs a Choreographer loop
only between `resume()` and `pause()`; a `running` flag guarantees one queued
callback. Each frame: `CameraController.update(dt)` then `Renderer.render`.

Input: `ViewportTouchHandler` -> `CameraController` (orbit, pinch) or
`ObjectPicker` (tap) -> `SceneManager.select` -> `SceneListener`s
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
- [0003 Runtime material compilation](decisions/0003-runtime-materials.md)
