import type { McpServer } from "@modelcontextprotocol/sdk/server/mcp.js";
import { z } from "zod";
import { DeviceError, type DeviceCaller } from "./device.js";

// These limits mirror app/.../mcp/CommandLimits.kt. The app enforces them again.
const pos = z.number().min(-1000).max(1000);
const rot = z.number().min(-36000).max(36000);
const scl = z.number().min(0.1).max(20);
const vec = <T extends z.ZodNumber>(n: T) => z.tuple([n, n, n]);
const id = z.number().int().min(1);

const READ_TIMEOUT_MS = 15_000;
const DELETE_TIMEOUT_MS = 60_000; // the user has to confirm on the phone

type ToolResult = {
  content: Array<
    | { type: "text"; text: string }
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
    "create_object",
    "Add a primitive (cube, sphere or cylinder) to the scene. Y is up. A unit primitive is 1 unit across; position is in scene units.",
    {
      kind: z.enum(["cube", "sphere", "cylinder"]),
      name: z.string().min(1).max(100).optional(),
      position: vec(pos).optional(),
      rotation: vec(rot).optional().describe("Euler angles in degrees (X, Y, Z)"),
      scale: vec(scl).optional(),
    },
    (args) => run(hub, "create_object", args, READ_TIMEOUT_MS),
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
    "List every object in the scene with its id, name, kind, transform and visibility.",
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
