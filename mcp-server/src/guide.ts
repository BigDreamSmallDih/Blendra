/**
 * The Modo guide: what an AI needs to know to build well in Blendra. It is sent as the MCP server's
 * `instructions`, offered as the `blendra_guide` prompt and returned by the `get_guide` tool, so every
 * client sees it whichever of those it supports. Keep it factual: it must match what the app really does.
 */
export const GUIDE = `# Blendra guide (written by Modo, the app's mascot)

Blendra is a 3D modeling editor running on the user's Android phone. You edit the live scene through these tools; the
user watches it change on their screen, and Modo (a small white blob) walks to whatever you are working on.

## Space and units
- Right-handed, Y is up. The ground is the XZ plane at y = 0. 1 unit is about 1 metre.
- Rotation is Euler degrees (the matrix is Rz*Ry*Rx, so X turns first). Scale is per axis, 0.1 to 200.
- Every primitive fits a 1x1x1 box centred on its position, so a default cube spans y -0.5 to 0.5. To make something
  rest on the ground, set position.y to half its height (scale.y / 2).
- Primitives: cube, sphere, cylinder, cone, torus, plane, capsule, wedge. Torus and capsule are thin inside their box
  (torus lies flat; capsule is 0.5 wide and 1 tall at scale 1). A plane is a flat 1x1 sheet visible from both sides.

## Good working loop
1. Call inspect_scene first so you do not duplicate or overwrite what is there.
2. Plan the model as a list of parts with sizes, then create them with create_objects (up to 50 per call).
3. Give every part a clear name and a colour. Name parts by role ("Wheel front left"), not "Cube.004".
4. After each group of parts call screenshot (it hides the selection box by default) and look at it. Use set_camera
   from front (yaw 0), side (yaw 90) and a three-quarter view (yaw -35, pitch 25) to check proportions. frame_all is
   a safe way to see everything.
5. Fix mistakes with transform_object, set_material or undo. delete_object asks the user to confirm on the phone, so
   prefer moving or hiding things and delete only when you must.
- Everything you do can be undone by the user (Edit > Undo). The scene holds at most 500 objects; keep it lean for
  low-end phones: reuse a few well-made parts rather than hundreds of tiny ones.

## Materials
- Colour is sRGB hex (#RRGGBB). roughness 0 is mirror-smooth, 1 is matte. metallic 0 or 1 (avoid in-between except for
  worn metal). Metals reflect a built-in studio sky; start metallic parts at roughness 0.2 to 0.5 and check with a screenshot.
- Glass, emissive lights and image textures are not available yet. Fake glass with a pale blue colour at roughness 0.05.
- Use a small palette (3 to 5 colours) so the model looks designed.

## Mesh Engine 1.0 (for shapes the primitives cannot make)
- create_lathe: spin a profile around Y. profile is [radius, y] from bottom to top. Start and end at radius 0 to close the
  solid. Example vase: [[0,0],[0.5,0],[0.6,0.3],[0.4,0.9],[0.25,1.2],[0.3,1.4],[0,1.4]]. Wheels, bottles, cups, lamps, columns.
- create_extrude: pull a flat outline up. outline is [x, z] points on the ground; concave is fine. Walls, floors, signs, letters.
- create_mesh: full control with vertices and faces. List each face counter-clockwise as seen from OUTSIDE the solid.
  If the model looks dark or missing, the winding is probably reversed; flip the index order, or set double_sided true.
  Faces may have 3 to 8 vertices but must be convex and flat. Use smooth true for organic shapes, false for crisp
  edges. Flat sheets (leaves, flags) need double_sided true.
- get_mesh returns the vertices in world space, update_mesh replaces them: read, change, write back. Limits: 4000
  vertices, 8000 triangles, coordinates within +-100.
- Mesh Engine 1.1: join_objects merges parts into one mesh (it keeps the FIRST part's material, so join same-colour parts);
  mirror_object builds the other half of a symmetric model; convert_to_mesh turns a primitive into an editable mesh;
  subdivide_mesh rounds a mesh (1 to 3 levels); smooth_mesh relaxes bumps; bevel_mesh chamfers the sharp edges of a
  closed solid (keep amount small, for example 0.02 to 0.1 on parts about 1 unit big). Bevel, subdivide and smooth need a mesh object,
  so call convert_to_mesh on primitives first. A source that was joined is hidden, not deleted.
- Mesh Engine 1.2: array_object repeats a part into one mesh (linear rows or radial rings: wheels, bolts, fences, stairs);
  deform_mesh tapers or twists a mesh along an axis (subdivide first so there are enough vertices to bend smoothly).
- Combine meshes and primitives: a car body from create_extrude, wheels from create_lathe, lights from spheres.

## Style tips that make models look good
- Avoid perfect symmetry of colour: add small accent parts (trim, bolts, windows).
- Bevel the feel: use capsules and cylinders in place of boxes for rounded edges.
- Build big shapes first, then medium, then small details.
- Keep related parts at believable sizes; check scale against a person (about 1.8 units tall).

## Safety
You can only change the scene. You cannot read files, run commands or reach anything else on the phone. Deleting
needs the user's approval.`;
