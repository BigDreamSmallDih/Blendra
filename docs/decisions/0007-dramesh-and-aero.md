# 0007: Names DraMesh and Aero

- **DraMesh** is the name of Blendra's own mesh engine (formerly "Mesh Engine"): custom meshes, lathe, extrude, join, mirror, subdivide, smooth, bevel, array, deform. It is written in Kotlin, with unit tests in CI.
- **Aero** is the name of the render layer (sky lighting, shadows, grid, selection, screenshots). It runs on Google Filament as the GPU backend. It is not a from-scratch renderer.
- Decided with the owner: rename only for now. A half-edge core (n-gons, face extrude, loop cut), possibly in C++ via the NDK, is a later option. It would be tried in Kotlin first and moved to C++ only if measurements show it is needed. Current limits (8000 triangles per mesh) are small enough that Kotlin is not a bottleneck.

# Mascot name

The mascot was called Modo; the owner renamed it **Blen** (2026-12-20). Code, strings, README and the AI guide use Blen. Only the stored
setting key `show_modo` keeps its old name, so nobody loses their "show the mascot" choice. Older decision records may still say Modo.
Reference art for the new look (four forms: cube, sphere, cylinder, cone) was supplied by the owner.
