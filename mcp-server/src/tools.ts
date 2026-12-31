import type { McpServer } from "@modelcontextprotocol/sdk/server/mcp.js";
import { z } from "zod";
import { DeviceError, type DeviceCaller } from "./device.js";
import { GUIDE } from "./guide.js";

export { GUIDE };

// These limits mirror app/.../mcp/CommandLimits.kt. The app enforces them again.
const pos = z.number().min(-1000).max(1000);
const rot = z.number().min(-36000).max(36000);
const scl = z.number().min(0.1).max(200);
const vec = <T extends z.ZodNumber>(n: T) => z.tuple([n, n, n]);
const id = z.number().int().min(1);

const READ_TIMEOUT_MS = 15_000;
const SCREENSHOT_TIMEOUT_MS = 20_000;
const DELETE_TIMEOUT_MS = 60_000; // the user has to confirm on the phone

const hexColor = z.string().regex(/^#?[0-9a-fA-F]{6}$/).describe("sRGB colour as #RRGGBB");
const unit = z.number().min(0).max(1);

type ToolResult = {
  content: Array<
    | { type: "text"; text: string }
    | { type: "image"; data: string; mimeType: string }
    | { type: "resource"; resource: { uri: string; mimeType: string; blob: string } }
  >;
  isError?: boolean;
};

const fail = (message: string): ToolResult => ({ content: [{ type: "text", text: message }], isError: true });
const ok = (value: unknown): ToolResult => ({ content: [{ type: "text", text: JSON.stringify(value) }] });

async function run(hub: DeviceCaller, tool: string, args: unknown, timeoutMs: number): Promise<ToolResult> {
  try {
    return ok(await hub.call(tool, args, timeoutMs));
  } catch (e) {
    return fail(e instanceof DeviceError ? e.message : "Unexpected error while talking to the app.");
  }
}

/** Registers the closed set of Blendra tools. There is deliberately no tool for files or commands. */
export function registerTools(server: McpServer, hub: DeviceCaller): void {
  server.tool(
    "get_guide",
    "Read the Blendra guide first: coordinates, units, a good working loop, material and DraMesh tips. It needs no connection to the app.",
    {},
    async (): Promise<ToolResult> => ({ content: [{ type: "text", text: GUIDE }] }),
  );

  server.prompt("blendra_guide", "How to build well in Blendra (coordinates, workflow, DraMesh tips)", () => ({
    messages: [{ role: "user", content: { type: "text", text: GUIDE } }],
  }));
  const createShape = {
    kind: z.enum(["cube", "sphere", "cylinder", "cone", "torus", "plane", "capsule", "wedge"]),
    name: z.string().min(1).max(100).optional(),
    position: vec(pos).optional(),
    rotation: vec(rot).optional().describe("Euler angles in degrees (X, Y, Z)"),
    scale: vec(scl).optional(),
    color: hexColor.optional(),
    roughness: unit.optional().describe("0 = mirror-like, 1 = matte"),
    metallic: unit.optional().describe("0 = plastic/paint, 1 = metal"),
  };

  server.tool(
    "create_object",
    "Add a primitive (cube, sphere, cylinder, cone, torus, plane, capsule or wedge) to the scene. Y is up. A unit primitive is 1 unit across; position is in scene units.",
    createShape,
    (args) => run(hub, "create_object", args, READ_TIMEOUT_MS),
  );

  server.tool(
    "create_objects",
    "Add up to 50 primitives in one call (same fields as create_object for each entry). All or nothing. Prefer this over many create_object calls.",
    { objects: z.array(z.object(createShape)).min(1).max(50) },
    (args) => run(hub, "create_objects", args, READ_TIMEOUT_MS),
  );

  server.tool(
    "set_material",
    "Change an object's colour, roughness and/or metallic. Only the given fields change.",
    {
      id,
      color: hexColor.optional(),
      roughness: unit.optional(),
      metallic: unit.optional(),
    },
    (args) => run(hub, "set_material", args, READ_TIMEOUT_MS),
  );

  server.tool(
    "transform_objects",
    "Move, rotate and/or scale several objects as ONE group in a single call (all or nothing, one undo step). " +
      "offset shifts every object by [x, y, z]; rotation turns the group by Euler degrees about pivot " +
      "(default: the centre of the listed objects) and turns each object with it; scale_factor multiplies " +
      "each object's size and its distance from the pivot. Use it to move a whole assembly (a robot arm, a car) " +
      "instead of many transform_object calls.",
    {
      ids: z.array(id).min(1).max(50),
      offset: vec(z.number().min(-2000).max(2000)).optional().describe("Shift applied to every object [x, y, z]"),
      rotation: vec(z.number().min(-360).max(360)).optional().describe("Group rotation in Euler degrees (X, Y, Z) about the pivot"),
      scale_factor: z.number().min(0.01).max(100).optional().describe("Uniform scale multiplier (2 = twice as big, 0.5 = half)"),
      pivot: vec(pos).optional().describe("Centre the group rotates/scales about (default: centre of the objects)"),
    },
    (args) => run(hub, "transform_objects", args, READ_TIMEOUT_MS),
  );

  server.tool(
    "apply_material_preset",
    "Apply a named material look to one or more objects in a single call (one undo step): " +
      "plastic, rubber, wood, skin, ceramic, matte_paint, chrome, steel, gold or copper. " +
      "Each preset sets colour, roughness and metallic; pass color to keep the finish but change the colour " +
      "(e.g. red plastic). Prefer this over guessing roughness/metallic per object.",
    {
      ids: z.array(id).min(1).max(50),
      preset: z.enum(["plastic", "rubber", "wood", "skin", "ceramic", "matte_paint", "chrome", "steel", "gold", "copper"]),
      color: hexColor.optional().describe("Overrides the preset colour, keeping its roughness and metallic"),
    },
    (args) => run(hub, "apply_material_preset", args, READ_TIMEOUT_MS),
  );

  server.tool(
    "set_lighting",
    "Change the editor lighting before a screenshot: sun_intensity and ambient_intensity are multipliers of the " +
      "default look (1 = default, 0 = off, up to 3); sun_direction is the direction the sunlight travels " +
      "(default about [-0.36, -0.8, -0.48], so point it downwards); shadows toggles the soft shadows. " +
      "Only the given fields change. Lighting is view state like the camera, so it is not undoable and is not saved in the project. " +
      "inspect_scene reports the current lighting.",
    {
      sun_intensity: z.number().min(0).max(3).optional(),
      sun_direction: vec(z.number().min(-10).max(10)).optional().describe("Direction the sunlight travels [x, y, z], normalised by the app"),
      ambient_intensity: z.number().min(0).max(3).optional(),
      shadows: z.boolean().optional(),
    },
    (args) => run(hub, "set_lighting", args, READ_TIMEOUT_MS),
  );

  server.tool(
    "rename_object",
    "Rename an object.",
    { id, name: z.string().min(1).max(100) },
    (args) => run(hub, "rename_object", args, READ_TIMEOUT_MS),
  );

  server.tool(
    "set_visibility",
    "Show or hide an object.",
    { id, visible: z.boolean() },
    (args) => run(hub, "set_visibility", args, READ_TIMEOUT_MS),
  );

  server.tool(
    "duplicate_object",
    "Copy an object (with its material), placed slightly to the side. Returns the copy.",
    { id },
    (args) => run(hub, "duplicate_object", args, READ_TIMEOUT_MS),
  );

  server.tool(
    "select_object",
    "Select an object (shown highlighted in the app), or clear the selection when id is omitted.",
    { id: id.optional() },
    (args) => run(hub, "select_object", args, READ_TIMEOUT_MS),
  );

  server.tool(
    "set_camera",
    "Move the viewport camera. yaw/pitch are degrees (pitch -85..85). Optionally centre on an object. " +
      "Use before `screenshot` to look at the model from a chosen side.",
    {
      yaw: z.number().min(-360).max(360),
      pitch: z.number().min(-85).max(85),
      focus_id: id.optional(),
      distance: z.number().min(1.5).max(40).optional().describe("How far the camera is from its target (zoom)"),
    },
    (args) => run(hub, "set_camera", args, READ_TIMEOUT_MS),
  );

  server.tool(
    "frame_all",
    "Centre the camera on everything visible and zoom out until it all fits. Handy before `screenshot`.",
    {},
    () => run(hub, "frame_all", {}, READ_TIMEOUT_MS),
  );

  server.tool("undo", "Undo the last edit in the app (works for the user's edits too).", {}, () =>
    run(hub, "undo", {}, READ_TIMEOUT_MS),
  );

  server.tool("redo", "Redo the last undone edit.", {}, () => run(hub, "redo", {}, READ_TIMEOUT_MS));

  server.tool(
    "screenshot",
    "Take a picture of the 3D viewport exactly as the user sees it (JPEG, up to 1024 px wide). " +
      "The app must be open in the foreground. By default the selection box and orange tint are hidden " +
      "so the picture shows the model itself; set hide_grid to also remove the ground grid.",
    {
      hide_grid: z.boolean().optional().describe("Hide the ground grid in the picture (default false)"),
      hide_selection: z.boolean().optional().describe("Hide the selection box and tint (default true)"),
    },
    async (args): Promise<ToolResult> => {
      try {
        const r = (await hub.call("screenshot", args, SCREENSHOT_TIMEOUT_MS)) as {
          base64?: unknown;
          width?: unknown;
          height?: unknown;
        };
        if (typeof r?.base64 !== "string") return fail("The app returned an invalid screenshot.");
        return {
          content: [
            { type: "text", text: `Viewport screenshot (${String(r.width)}x${String(r.height)}).` },
            { type: "image", data: r.base64, mimeType: "image/jpeg" },
          ],
        };
      } catch (e) {
        return fail(e instanceof DeviceError ? e.message : "Unexpected error while talking to the app.");
      }
    },
  );

  server.tool(
    "transform_object",
    "Change the position, rotation (Euler degrees) and/or scale of an object. Only the given fields change.",
    {
      id,
      position: vec(pos).optional(),
      rotation: vec(rot).optional(),
      scale: vec(scl).optional(),
    },
    (args) => run(hub, "transform_object", args, READ_TIMEOUT_MS),
  );

  server.tool(
    "delete_object",
    "Delete an object. The user must confirm on their device, so this can take a while and can be refused.",
    { id },
    (args) => run(hub, "delete_object", args, DELETE_TIMEOUT_MS),
  );

  // ---- DraMesh 1.0 ---------------------------------------------------------------------------
  const coord = z.number().min(-100).max(100);
  const meshMaterial = {
    name: z.string().min(1).max(100).optional(),
    color: hexColor.optional(),
    roughness: unit.optional(),
    metallic: unit.optional(),
  };
  const meshGeometry = {
    vertices: z.array(z.tuple([coord, coord, coord])).min(3).max(4000)
      .describe("Vertex positions [x, y, z] in world units (y is up), each within +-100."),
    faces: z.array(z.array(z.number().int().min(0)).min(3).max(8)).min(1).max(8000)
      .describe("Faces as lists of vertex indices (3 to 8 per face, convex), counter-clockwise seen from OUTSIDE. Quads and polygons are split into triangles."),
    smooth: z.boolean().optional().describe("Smooth shading with averaged normals (default false = flat facets)"),
    double_sided: z.boolean().optional().describe("Also render the back of every face (use for flat sheets such as leaves, cloth, glass panes)"),
  };

  server.tool(
    "create_mesh",
    "Create a free-form mesh from vertices and faces (DraMesh 1.0). Use it for any shape the primitives cannot make. " +
      "Coordinates are in world space; the object's pivot is the centre of the mesh's bounding box. Up to 4000 vertices and 8000 triangles. " +
      "Check the result with `screenshot`; if it looks inside-out, reverse the vertex order of the faces.",
    { ...meshMaterial, ...meshGeometry },
    (args) => run(hub, "create_mesh", args, READ_TIMEOUT_MS),
  );

  server.tool(
    "update_mesh",
    "Replace the geometry of an existing mesh object (made by create_mesh, create_lathe or create_extrude). Same vertex/face format as create_mesh, in world space. Name and material are kept; the object's rotation is reset.",
    { id, ...meshGeometry },
    (args) => run(hub, "update_mesh", args, READ_TIMEOUT_MS),
  );

  server.tool(
    "get_mesh",
    "Read back a mesh object's vertices (world space) and triangle faces, so it can be edited and sent to update_mesh.",
    { id },
    (args) => run(hub, "get_mesh", args, READ_TIMEOUT_MS),
  );

  // ---- DraMesh 1.1 -------------------------------------------------------------------------------
  const meshId = id;
  server.tool(
    "join_objects",
    "Merge several objects (primitives or meshes) into ONE new mesh object (DraMesh 1.1). Lowers the object count and makes a model easy to move as a whole. " +
      "The new mesh uses the FIRST object's material, so join parts of the same colour together. The sources are hidden, not deleted (set hide_sources false to keep them visible).",
    {
      ids: z.array(z.number().int().min(1)).min(2).max(50),
      name: z.string().min(1).max(100).optional(),
      hide_sources: z.boolean().optional(),
    },
    (args) => run(hub, "join_objects", args, READ_TIMEOUT_MS),
  );

  server.tool(
    "mirror_object",
    "Mirror an object across a plane into a NEW mesh (DraMesh 1.1): build one side of a car, tank or character, then mirror it. " +
      "axis x|y|z is the axis to flip, about is where the mirror plane sits on that axis (default 0). join true merges the original and the mirror into one symmetric mesh.",
    {
      id: meshId,
      axis: z.enum(["x", "y", "z"]),
      about: z.number().min(-1000).max(1000).optional(),
      join: z.boolean().optional(),
      name: z.string().min(1).max(100).optional(),
    },
    (args) => run(hub, "mirror_object", args, READ_TIMEOUT_MS),
  );

  server.tool(
    "convert_to_mesh",
    "Turn a primitive (cube, sphere, ...) into an editable mesh object so it can be subdivided, smoothed or bevelled. The original is hidden unless hide_source is false.",
    { id: meshId, hide_source: z.boolean().optional() },
    (args) => run(hub, "convert_to_mesh", args, READ_TIMEOUT_MS),
  );

  server.tool(
    "subdivide_mesh",
    "Loop-subdivide a mesh object 1 to 3 times: every triangle becomes 4 and the surface gets rounder and smoother. Needs a mesh object (use convert_to_mesh first for primitives). Stays within 8000 triangles.",
    { id: meshId, levels: z.number().int().min(1).max(3).optional() },
    (args) => run(hub, "subdivide_mesh", args, READ_TIMEOUT_MS),
  );

  server.tool(
    "smooth_mesh",
    "Relax a mesh object's surface (Laplacian smoothing): bumps and noise soften, the shape shrinks slightly. shading true also turns on smooth shading.",
    {
      id: meshId,
      iterations: z.number().int().min(1).max(20).optional(),
      strength: z.number().min(0.05).max(1).optional(),
      shading: z.boolean().optional(),
    },
    (args) => run(hub, "smooth_mesh", args, READ_TIMEOUT_MS),
  );

  server.tool(
    "array_object",
    "Repeat an object into ONE new mesh of count copies (DraMesh 1.2): fence posts, stairs, wheels, bolts, columns. " +
      "mode linear shifts each copy by offset [x,y,z] (default [2,0,0]); mode radial spreads the copies around the axis x|y|z (default y) through center [x,y,z]. " +
      "The copies share the source's material. The source stays untouched. Stays within 8000 triangles in total.",
    {
      id: meshId,
      mode: z.enum(["linear", "radial"]).optional(),
      count: z.number().int().min(2).max(50),
      offset: z.tuple([z.number().min(-1000).max(1000), z.number().min(-1000).max(1000), z.number().min(-1000).max(1000)]).optional(),
      axis: z.enum(["x", "y", "z"]).optional(),
      center: z.tuple([z.number().min(-1000).max(1000), z.number().min(-1000).max(1000), z.number().min(-1000).max(1000)]).optional(),
      name: z.string().min(1).max(100).optional(),
    },
    (args) => run(hub, "array_object", args, READ_TIMEOUT_MS),
  );

  server.tool(
    "deform_mesh",
    "Bend the shape of a mesh object along an axis (DraMesh 1.2). mode taper makes one end narrower (amount -0.95 to 0.95; 0.5 halves the far end, negative flares it); " +
      "mode twist turns the far end by amount degrees (-360 to 360), like a screw or a spiral tower. axis x|y|z is the direction of the length (default y). " +
      "Works best after subdivide_mesh, because only existing vertices move. Needs a mesh object.",
    { id: meshId, mode: z.enum(["taper", "twist"]), axis: z.enum(["x", "y", "z"]).optional(), amount: z.number().min(-360).max(360) },
    (args) => run(hub, "deform_mesh", args, READ_TIMEOUT_MS),
  );

  server.tool(
    "bevel_mesh",
    "Chamfer the sharp edges of a closed mesh object so hard corners catch light like real objects. amount is the chamfer width in units " +
      "(must be small compared with the shortest sharp edge). angle (default 30) is the smallest corner angle in degrees that counts as sharp. " +
      "Works on closed solids (convert_to_mesh, create_extrude, create_lathe results); open sheets are refused.",
    { id: meshId, amount: z.number().min(0.001).max(50), angle: z.number().min(5).max(120).optional() },
    (args) => run(hub, "bevel_mesh", args, READ_TIMEOUT_MS),
  );

  server.tool(
    "create_lathe",
    "Make a round object by spinning a profile around the vertical (Y) axis: vases, bottles, wheels, columns, cups, bowls, lamps. " +
      "profile is a list of [radius, y] points from bottom to top. Start and end with radius 0 to close the shape, e.g. a cylinder: [[0,0],[1,0],[1,2],[0,2]].",
    {
      ...meshMaterial,
      profile: z.array(z.tuple([z.number().min(0).max(100), coord])).min(2).max(64),
      segments: z.number().int().min(3).max(64).optional().describe("Number of sides around the axis (default 24)"),
      smooth: z.boolean().optional().describe("Smooth shading (default true)"),
    },
    (args) => run(hub, "create_lathe", args, READ_TIMEOUT_MS),
  );

  server.tool(
    "create_extrude",
    "Make a solid by pulling a flat outline straight up: walls, floor plans, letters, gears, signs, any prism. " +
      "outline is a list of [x, z] points on the ground plane (concave is fine, must not cross itself), height is how tall, base_y where it starts.",
    {
      ...meshMaterial,
      outline: z.array(z.tuple([coord, coord])).min(3).max(64),
      height: z.number().min(0.01).max(100),
      base_y: coord.optional(),
      smooth: z.boolean().optional().describe("Smooth shading (default false)"),
    },
    (args) => run(hub, "create_extrude", args, READ_TIMEOUT_MS),
  );

  server.tool(
    "inspect_scene",
    "List every object in the scene with its id, name, kind, transform, material and visibility, plus which one is selected.",
    {},
    () => run(hub, "inspect_scene", {}, READ_TIMEOUT_MS),
  );

  server.tool(
    "export_scene",
    "Export the visible objects as a binary glTF (.glb) file.",
    {},
    async (): Promise<ToolResult> => {
      try {
        const r = (await hub.call("export_scene", {}, READ_TIMEOUT_MS)) as { base64?: unknown; bytes?: unknown };
        if (typeof r?.base64 !== "string") return fail("The app returned an invalid export.");
        return {
          content: [
            { type: "text", text: `Exported scene (${String(r.bytes)} bytes, model/gltf-binary).` },
            { type: "resource", resource: { uri: "blendra://scene.glb", mimeType: "model/gltf-binary", blob: r.base64 } },
          ],
        };
      } catch (e) {
        return fail(e instanceof DeviceError ? e.message : "Unexpected error while talking to the app.");
      }
    },
  );
}
