# 0006: DraMesh (was "Mesh Engine") 1.0 and the Blen guide

## Mesh Engine 1.0
- Free-form meshes are objects of kind `MESH` carrying a `CustomMesh` (vertices, triangles, smooth, double-sided).
- Vertices are stored normalised into the unit box; the object transform holds the real size (scale) and the
  bounding-box centre (position). Picking, the outline and the gizmo therefore treat meshes like primitives.
- Clients describe meshes in world coordinates (`create_mesh`, `update_mesh`, `get_mesh`). `create_lathe` and
  `create_extrude` generate the geometry in the app so the request stays small.
- Limits: 4000 vertices, 8000 triangles, faces of 3 to 8 corners (fan triangulated, must be convex), |coordinate| <= 100.
  Request size limit raised to 256 KB (Worker body limit 512 KB).
- Project files are version 3 (`mesh` per object); older files still load. GLB export writes one glTF mesh per object.
- Not yet: boolean operations, union, mirror, deformers (planned for Mesh Engine 2.0 once 1.0 is tested on devices).

## Blen guide
- One text (`mcp-server/src/guide.ts`) is served as MCP server instructions, as the `blendra_guide` prompt and by the
  `get_guide` tool, because clients differ in which of the three they surface.

## Interface
- Themes are palettes behind `ThemeState`; `BlenderColors` reads the active palette. Font: Plus Jakarta Sans (4 weights, SIL Open Font License; replaced Google Sans, which is proprietary, before the repository went public).
  The licence text is in docs/licenses.
