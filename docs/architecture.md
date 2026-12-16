# BLENDRA architecture

BLENDRA is an independent native Android 3D editor (not a Blender port).

## Android app (`app/`)

Single Gradle module, package `com.blendra.editor`, split into packages that
map one-to-one to the planned components. Packages marked *placeholder* hold
only a `package-info.kt`; nothing there is implemented.

| Package     | Component              | Status       |
|-------------|------------------------|--------------|
| `ui`        | UI layer (Compose)     | minimal      |
| `viewport`  | Viewport layer         | minimal (Compose host of a `SurfaceView`) |
| `render`    | Filament engine owner  | minimal (engine, renderer, scene, view, camera, clear-color frame loop) |
| `scene`     | Scene manager          | placeholder  |
| `objects`   | Object manager         | placeholder  |
| `transform` | Transform system       | placeholder  |
| `material`  | Material system        | placeholder  |
| `storage`   | Project storage / GLB  | placeholder  |
| `mcp`       | MCP command bridge     | placeholder, reserved |

Dependency direction: `ui -> viewport -> render`; `scene/objects/transform/material`
will depend on `render`; `mcp` will talk only to the same domain APIs the UI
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
