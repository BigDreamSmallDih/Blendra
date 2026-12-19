import type { McpServer } from "@modelcontextprotocol/sdk/server/mcp.js";
import { z } from "zod";
import { DeviceError, type DeviceCaller } from "./device.js";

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
    "Add a primitive (cube, sphere or cylinder) to the scene. Y is up. A unit primitive is 1 unit across; position is in scene units.",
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
