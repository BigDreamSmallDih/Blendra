# Blendra

[English](README.md) | [Bahasa Indonesia](README.id.md)

**Free, open source 3D modeling for your Android phone, made to be built together with an AI.**

Blendra is an independent, native Android 3D editor (Kotlin, Jetpack Compose, Google Filament). It is inspired by Blender's
layout but is **not** a port of it and is not affiliated with the Blender Foundation. Its special feature: an AI such as Claude can
connect over the Model Context Protocol (MCP) and model with you while you watch on your phone.

> **Status: early and moving fast.** The code is tested by CI (Android unit tests and server tests), but it has had little testing
> on real devices so far. Expect rough edges, and please report them.

## Features

**Editor**
- Landscape editor with a compact, cozy interface: tool bar, 3D viewport, outliner and properties panel, axis gizmo.
- Eight base shapes: cube, sphere, cylinder, cone, torus, capsule, plane, wedge.
- Select, Move, Rotate, Scale with on-screen handles, or type exact numbers. Undo and redo for everything, including what the AI does.
- Colour, roughness and metal per object. Rename, hide, duplicate, delete (with confirmation).
- Save and open projects (JSON), export the scene as GLB (for Blender, Godot, Unity), automatic save and a start menu with templates.
- Ten colour themes (Studio Dark, Studio Light, Dark High Contrast, Catppuccin Mocha and Latte, Rose Pine, Gruvbox, Nord, Cozy Cocoa, Cozy Cream).
- English and Bahasa Indonesia. Modo, the pixel mascot, gives a guided tour of the buttons and shows what the AI is doing.

**DraMesh (the mesh engine)**
- Free-form meshes from points and faces, lathe (vases, wheels), extrude from a floor plan.
- Join, mirror (symmetry), convert primitives to meshes, Loop subdivide, smooth, bevel (chamfer), arrays (rows and rings), taper and twist.
- Pure, unit-tested geometry code (Kotlin). Limits: 4000 vertices and 8000 triangles per mesh, so it stays light on low-end phones.

**Aero (the render layer, on Filament)**
- Procedural sky lighting and reflections, soft shadows, ground grid, selection outline, screenshots for the AI.

**AI through MCP**
- Tools: `create_object`, `create_objects`, `transform_object`, `set_material`, `rename_object`, `set_visibility`, `duplicate_object`, `delete_object` (asks you first), `select_object`, `set_camera`, `frame_all`, `inspect_scene`, `screenshot`, `export_scene`, `undo`, `redo`, `get_guide`, and the DraMesh tools: `create_mesh`, `update_mesh`, `get_mesh`, `create_lathe`, `create_extrude`, `join_objects`, `mirror_object`, `convert_to_mesh`, `subdivide_mesh`, `smooth_mesh`, `bevel_mesh`, `array_object`, `deform_mesh`.
- The AI only gets that fixed list. It cannot read device files or run commands. Every command is validated, deleting asks you first, and every change can be undone.
- Built-in guide for the AI (`get_guide`): coordinates, workflow and DraMesh tips.
- Sign in with Google (optional): every account gets its own private connection. The server runs free on Cloudflare Workers.

## Try it

1. Download the latest APK from the **Actions** tab (open the newest green run, then *Artifacts*), or build it yourself (below).
2. Install it on an Android 8.0+ phone with OpenGL ES 3.0. Pick a theme, take the tour with Modo, and start modeling.
3. To model with an AI: tap **MCP** in the app, then follow [`mcp-server/README.md`](mcp-server/README.md) to run your own free server and add it as a connector.
   Sign-in with Google needs a Google Cloud OAuth client: [`docs/google-sign-in-setup.md`](docs/google-sign-in-setup.md).

## Build

Requirements: JDK 17+, Android SDK platform 35, Node 20+ (for `mcp-server/`).

```bash
./gradlew :app:testDebugUnitTest   # unit tests
./gradlew :app:assembleDebug       # APK in app/build/outputs/apk/debug/
cd mcp-server && npm install && npm test
```

Axes: Y is up (as in glTF), unlike Blender's Z-up.

## Project layout

```
app/          Android application (Compose + Filament, DraMesh, Aero, MCP relay client)
mcp-server/   TypeScript MCP server (Cloudflare Worker + Node), tests
docs/         Architecture, decision records, setup guides, licences
.github/      CI (GitHub Actions)
```

See [`docs/architecture.md`](docs/architecture.md) and [`docs/decisions/`](docs/decisions/).

## Contributing and licence

Contributions are welcome: see [`CONTRIBUTING.md`](CONTRIBUTING.md). Blendra is released under the [MIT licence](LICENSE).
Third-party components are listed in [`docs/licenses/THIRD-PARTY.md`](docs/licenses/THIRD-PARTY.md).

Made by **Langit** (BigDreamSmallDih) together with **Claude**.
