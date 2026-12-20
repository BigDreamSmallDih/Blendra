# Roadmap / Peta jalan

Status is honest: **Done** means it is in a release and covered by tests; **Next** is planned work; **Later** is an idea with no design yet.
Status ditulis apa adanya: **Selesai** = sudah rilis dan ada tes; **Berikutnya** = direncanakan; **Nanti** = baru ide.

| Area | Status |
|---|---|
| DraMesh 1.0-1.2 (lathe, extrude, join, mirror, subdivide, smooth, bevel, array, taper, twist) | Done / Selesai |
| MCP over OAuth, Google sign-in, per-account relay | Done / Selesai |
| Export GLB | Done / Selesai |
| **Import GLB** (DraMesh 1.3) | In this build / Di build ini. Triangles only; no textures, skins or animation. Big models are simplified to the mesh limits. |
| **Models panel** with Sketchfab (CC-licensed, user-triggered download, personal API token kept on the phone) | Next / Berikutnya (needs GLB import) |
| Better texturing + auto UV (Aero 1.1) | Next / Berikutnya |
| Keyframe animation (position, rotation, scale, GLB animation export) | Next / Berikutnya |
| Export presets for Unity and other engines (OBJ, FBX) | Next / Berikutnya |
| MatCap library, turntable GIF/video, AR preview (ARCore) | Later / Nanti |
| Rigging, physics, grease pencil, UV editor, geometry nodes, sculpting, motion tracking | Later / Nanti, each is a large project |
| More UI languages (25+) | Later / Nanti, every language needs a reviewed translation |
| iOS and Linux | Planned for next year / Direncanakan tahun depan |
| Other AI clients (Qwen, DeepSeek, ChatGPT) | The server is standard remote MCP with OAuth, so any client that supports it should work. Untested. / Belum diuji |

Release rhythm: aiming for a bigger update about every 25 days and a bug-fix release about every 20 days. This is a goal, not a promise; this is a solo hobby project.
Ritme rilis: target update besar tiap ±25 hari dan perbaikan bug tiap ±20 hari. Ini target, bukan janji.
