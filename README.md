<p align="center"><img src="docs/brand/logo-android.png" alt="Blendra logo" width="144"></p>

# Blendra

[English](README.md) | [Bahasa Indonesia](README.id.md)

**Free, open source 3D modeling for your Android phone, made to be built together with an AI.**

![A cute teal robot with a coral bow and headphones, modeled live in Blendra by an AI over MCP](docs/showcase/mcp-robot.svg)

*Showcase: this robot was modeled live in the Blendra viewport by an AI connected over MCP, then captured with the
`screenshot` tool. It is a viewport capture, not a promotional render.*

| Hosted landing page | Sign-in page |
|---|---|
| ![Blendra hosted landing page with the cube logo and the headline "3D modeling on your phone, built together with an AI"](docs/showcase/website-home.svg) | ![Blendra sign-in page with a Continue with Google button](docs/showcase/website-signin.svg) |

Blendra is an independent, native Android 3D editor (Kotlin, Jetpack Compose, Google Filament). It is inspired by Blender's
layout but is **not** a port of it and is not affiliated with the Blender Foundation. Its special feature: an AI such as Claude can
connect over the Model Context Protocol (MCP) and model with you while you watch on your phone.

> **Status: early and moving fast.** The code is tested by CI (Android unit tests and server tests), but it has had little testing
> on real devices so far. Expect rough edges, and please report them.

## Features

**Editor**
- Landscape editor with a compact, cozy interface: tool bar, 3D viewport, outliner and properties panel, axis gizmo.
- Eight base shapes: cube, sphere, cylinder, cone, torus, capsule, plane, wedge.
- Select, Move, Rotate, Scale with on-screen handles, or type exact numbers. Scene changes can be undone and redone, including what the AI does.
- Colour, roughness and metal per object. Rename, hide, duplicate, delete (with confirmation).
- Save and open projects (JSON), import and export GLB (for Blender, Godot, Unity), automatic save and a start menu with templates.
- Ten interface colour themes (Studio Dark, Studio Light, Dark High Contrast, Catppuccin Mocha and Latte, Rosé Pine, Gruvbox Dark, Nord, Cozy Cocoa, Cozy Cream). The 3D viewport background stays dark in every theme.
- English and Bahasa Indonesia. Blen, the pixel mascot, gives a guided tour of the buttons and shows what the AI is doing.

**DraMesh 1.4 (the mesh engine)**
- Free-form meshes from points and faces, lathe (vases, wheels), extrude from a floor plan.
- Join, mirror (symmetry), convert primitives to meshes, Loop subdivide, smooth, bevel (chamfer), arrays (rows and rings), taper and twist.
- Edit Mode: select vertices, edges and faces, then grab, extrude, inset, merge, delete, subdivide, flip, scale and invert the selection.
- GLB import for triangle geometry and base colours. Textures, skins, morphs and animation are not supported yet.
- Pure, unit-tested geometry code (Kotlin). Limits: 4000 vertices and 8000 triangles per mesh, so it stays light on low-end phones.

**Aero (the render layer, on Filament)**
- Procedural sky lighting and reflections, soft shadows, ground grid, selection outline, screenshots for the AI.

**AI through MCP (33 tools)**
- Tools: `create_object`, `create_objects`, `transform_object`, `transform_objects`, `set_material`, `apply_material_preset`, `set_lighting`, `rename_object`, `set_visibility`, `duplicate_object`, `delete_object` (asks you first), `select_object`, `set_camera`, `frame_all`, `inspect_scene`, `screenshot`, `export_scene`, `undo`, `redo`, `get_guide`, and the DraMesh tools: `create_mesh`, `update_mesh`, `get_mesh`, `create_lathe`, `create_extrude`, `join_objects`, `mirror_object`, `convert_to_mesh`, `subdivide_mesh`, `smooth_mesh`, `bevel_mesh`, `array_object`, `deform_mesh`.
- The AI only gets that fixed list. It cannot read device files or run commands. Every command is validated, deleting asks you first, and every change can be undone.
- Built-in guide for the AI (`get_guide`): coordinates, workflow and DraMesh tips.
- Sign in with Google (optional): every account gets its own private connection. It can run on the Cloudflare Workers free plan, within that plan's limits. The hosted server also serves a small landing page at its root that explains how to connect.

## Privacy and safety

The AI only receives what its tools return: scene structure from `inspect_scene`, a viewport image from `screenshot`,
and a GLB from `export_scene`, sent through the relay to your AI provider when the AI asks for them. There is no tool
for reading device files or running commands. Signing in with Google links that account to its own private relay.

## Try it

1. Download the latest pre-release APK from **GitHub Releases**, or a development build from the **Actions** tab (open the newest green run, then *Artifacts*), or build it yourself (below). Current version: **0.1.4**. Android is currently the only supported platform.
2. Install it on an Android 8.0+ phone with OpenGL ES 3.0. Pick a theme, take the tour with Blen, and start modeling.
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
