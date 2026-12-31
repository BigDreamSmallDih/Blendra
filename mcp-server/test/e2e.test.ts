import { test, after, before } from "node:test";
import assert from "node:assert/strict";
import type { AddressInfo } from "node:net";
import { WebSocket } from "ws";
import { Client } from "@modelcontextprotocol/sdk/client/index.js";
import { StreamableHTTPClientTransport } from "@modelcontextprotocol/sdk/client/streamableHttp.js";
import { createApp, loadConfig } from "../src/server.js";

const MCP_TOKEN = "m".repeat(32);
const DEVICE_TOKEN = "d".repeat(32);
// With E2E_BASE (host:port) the same tests run against an already running server, e.g. `wrangler dev`.
const external = process.env.E2E_BASE;
const app = external ? null : createApp({ mcpToken: MCP_TOKEN, deviceToken: DEVICE_TOKEN });
let base = external ?? "";

before(async () => {
  if (!app) return;
  await new Promise<void>((r) => app.server.listen(0, "127.0.0.1", r));
  base = `127.0.0.1:${(app.server.address() as AddressInfo).port}`;
});
after(() => app?.close());

async function client(token = MCP_TOKEN): Promise<Client> {
  const c = new Client({ name: "test", version: "1" });
  await c.connect(
    new StreamableHTTPClientTransport(new URL(`http://${base}/mcp`), {
      requestInit: { headers: { Authorization: `Bearer ${token}` } },
    }),
  );
  return c;
}

/** A fake Blendra app: answers each command with `reply(tool, args)`. */
async function fakeDevice(reply: (tool: string, args: any) => object | Promise<object>): Promise<WebSocket> {
  const ws = new WebSocket(`ws://${base}/device`, { headers: { Authorization: `Bearer ${DEVICE_TOKEN}` } });
  await new Promise((res, rej) => { ws.once("open", res); ws.once("error", rej); });
  ws.on("message", async (d) => {
    const m = JSON.parse(d.toString());
    const r = await reply(m.tool, m.args);
    ws.send(JSON.stringify({ type: "result", id: m.id, ...r }));
  });
  return ws;
}

const text = (r: any) => r.content.find((c: any) => c.type === "text").text as string;

test("config needs two different long tokens", () => {
  assert.throws(() => loadConfig({}));
  assert.throws(() => loadConfig({ MCP_TOKEN: "a".repeat(30), DEVICE_TOKEN: "a".repeat(30) }));
  assert.doesNotThrow(() => loadConfig({ MCP_TOKEN: "a".repeat(30), DEVICE_TOKEN: "b".repeat(30) }));
});

test("healthz is open, /mcp needs the token", async () => {
  assert.equal((await fetch(`http://${base}/healthz`)).status, 200);
  const r = await fetch(`http://${base}/mcp`, { method: "POST", body: "{}" });
  assert.equal(r.status, 401);
  const wrong = await fetch(`http://${base}/mcp`, { method: "POST", headers: { Authorization: "Bearer nope" }, body: "{}" });
  assert.equal(wrong.status, 401);
});

test("the device socket rejects a wrong token (and the MCP token)", async () => {
  for (const token of ["wrong", MCP_TOKEN]) {
    const ws = new WebSocket(`ws://${base}/device`, { headers: { Authorization: `Bearer ${token}` } });
    await new Promise<void>((res) => { ws.once("error", () => res()); ws.once("open", () => { ws.close(); assert.fail("accepted"); }); });
  }
});

test("lists exactly the allow-listed tools", async () => {
  const c = await client();
  const names = (await c.listTools()).tools.map((t) => t.name).sort();
  assert.deepEqual(names, [
    "apply_material_preset", "array_object", "bevel_mesh", "convert_to_mesh", "create_extrude", "create_lathe", "create_mesh", "create_object", "create_objects", "deform_mesh", "delete_object", "duplicate_object", "export_scene",
    "frame_all", "get_guide", "get_mesh", "inspect_scene", "join_objects", "mirror_object", "redo", "rename_object",
    "screenshot", "select_object", "set_camera", "set_lighting", "set_material", "set_visibility", "smooth_mesh", "subdivide_mesh", "transform_object", "transform_objects", "undo", "update_mesh",
  ]);
  await c.close();
});

test("without the app connected, tools fail with a clear error", async () => {
  const c = await client();
  const r: any = await c.callTool({ name: "inspect_scene", arguments: {} });
  assert.equal(r.isError, true);
  assert.match(text(r), /not connected/);
  await c.close();
});

test("a command goes to the app and its answer comes back", async () => {
  const seen: any[] = [];
  const ws = await fakeDevice((tool, args) => { seen.push({ tool, args }); return { ok: true, result: { created: { id: 1 } } }; });
  const c = await client();
  const r: any = await c.callTool({ name: "create_object", arguments: { kind: "sphere", position: [1, 2, 3] } });
  assert.deepEqual(JSON.parse(text(r)), { created: { id: 1 } });
  assert.deepEqual(seen, [{ tool: "create_object", args: { kind: "sphere", position: [1, 2, 3] } }]);
  await c.close(); ws.close();
});

test("the app can refuse a command", async () => {
  const ws = await fakeDevice(() => ({ ok: false, error: "no object with id 9" }));
  const c = await client();
  const r: any = await c.callTool({ name: "delete_object", arguments: { id: 9 } });
  assert.equal(r.isError, true);
  assert.match(text(r), /no object with id 9/);
  await c.close(); ws.close();
});

test("invalid arguments never reach the app", async () => {
  let calls = 0;
  const ws = await fakeDevice(() => { calls++; return { ok: true, result: {} }; });
  const c = await client();
  for (const [name, args] of [
    ["create_object", { kind: "teapot" }],
    ["create_object", { kind: "cube", position: [5000, 0, 0] }],
    ["transform_object", { id: 0, position: [0, 0, 0] }],
    ["delete_object", { id: "1" }],
  ] as const) {
    let failed = false;
    try { const r: any = await c.callTool({ name, arguments: args as any }); failed = r.isError === true; } catch { failed = true; }
    assert.ok(failed, `${name} ${JSON.stringify(args)} should be rejected`);
  }
  await assert.rejects(c.callTool({ name: "run_shell", arguments: { cmd: "ls" } }).then((r: any) => { if (r.isError) throw new Error("rejected"); }));
  assert.equal(calls, 0);
  await c.close(); ws.close();
});

test("export_scene returns the GLB as a resource", async () => {
  const ws = await fakeDevice(() => ({ ok: true, result: { format: "glb", bytes: 3, base64: "AQID" } }));
  const c = await client();
  const r: any = await c.callTool({ name: "export_scene", arguments: {} });
  const res = r.content.find((x: any) => x.type === "resource").resource;
  assert.equal(res.mimeType, "model/gltf-binary");
  assert.equal(res.blob, "AQID");
  await c.close(); ws.close();
});

test("set_material and screenshot", async () => {
  const seen: any[] = [];
  const ws = await fakeDevice((tool, args) => {
    seen.push({ tool, args });
    return tool === "screenshot"
      ? { ok: true, result: { format: "jpeg", width: 2, height: 1, base64: "AQID" } }
      : { ok: true, result: { updated: { id: 1 } } };
  });
  const c = await client();
  await c.callTool({ name: "set_material", arguments: { id: 1, color: "#FF8800", roughness: 0.3 } });
  const shot: any = await c.callTool({ name: "screenshot", arguments: {} });
  const img = shot.content.find((x: any) => x.type === "image");
  assert.equal(img.mimeType, "image/jpeg");
  assert.equal(img.data, "AQID");
  await c.callTool({ name: "screenshot", arguments: { hide_grid: true, hide_selection: false } });
  assert.deepEqual(seen.pop(), { tool: "screenshot", args: { hide_grid: true, hide_selection: false } });
  assert.deepEqual(seen[0], { tool: "set_material", args: { id: 1, color: "#FF8800", roughness: 0.3 } });
  for (const args of [{ id: 1, color: "red" }, { id: 1, roughness: 2 }]) {
    let failed = false;
    try { const r: any = await c.callTool({ name: "set_material", arguments: args as any }); failed = r.isError === true; } catch { failed = true; }
    assert.ok(failed, JSON.stringify(args));
  }
  assert.equal(seen.length, 2);
  // Unknown fields are stripped by the schema before anything is forwarded to the app.
  await c.callTool({ name: "set_material", arguments: { id: 1, roughness: 0.5, shiny: true } as any });
  assert.deepEqual(seen[2], { tool: "set_material", args: { id: 1, roughness: 0.5 } });
  await c.close(); ws.close();
});

test("a second app connection replaces the first and cancels its pending commands", async () => {
  const first = await fakeDevice(() => new Promise(() => {})); // never answers
  const c = await client();
  const pending: any = c.callTool({ name: "inspect_scene", arguments: {} });
  await new Promise((r) => setTimeout(r, 100));
  const second = await fakeDevice(() => ({ ok: true, result: { objects: [] } }));
  const r1: any = await pending;
  assert.equal(r1.isError, true);
  assert.match(text(r1), /cancelled/);
  const r2: any = await c.callTool({ name: "inspect_scene", arguments: {} });
  assert.deepEqual(JSON.parse(text(r2)), { objects: [] });
  await c.close(); first.close(); second.close();
});

test("mesh tools forward valid input and reject invalid input", async () => {
  const seen: any[] = [];
  const ws = await fakeDevice((tool, args) => { seen.push({ tool, args }); return { ok: true, result: { created: { id: 1 } } }; });
  const c = await client();
  const tri = { vertices: [[0, 0, 0], [1, 0, 0], [0, 1, 0]], faces: [[0, 1, 2]] };
  await c.callTool({ name: "create_mesh", arguments: { ...tri, smooth: true, name: "Tri" } });
  await c.callTool({ name: "create_lathe", arguments: { profile: [[0, 0], [1, 0], [1, 2], [0, 2]], segments: 16 } });
  await c.callTool({ name: "create_extrude", arguments: { outline: [[0, 0], [1, 0], [1, 1]], height: 2 } });
  await c.callTool({ name: "get_mesh", arguments: { id: 1 } });
  assert.deepEqual(seen.map((x) => x.tool), ["create_mesh", "create_lathe", "create_extrude", "get_mesh"]);
  assert.deepEqual(seen[0].args, { ...tri, smooth: true, name: "Tri" });
  const rejected = [
    ["create_mesh", { vertices: [[0, 0, 0], [1, 0, 0], [0, 1000, 0]], faces: [[0, 1, 2]] }],
    ["create_mesh", { vertices: tri.vertices, faces: [[0, 1]] }],
    ["create_mesh", { vertices: tri.vertices, faces: [] }],
    ["create_lathe", { profile: [[0, 0]] }],
    ["create_extrude", { outline: [[0, 0], [1, 0], [1, 1]] }],
  ] as const;
  for (const [name, args] of rejected) {
    let failed = false;
    try { const r: any = await c.callTool({ name, arguments: args as any }); failed = r.isError === true; } catch { failed = true; }
    assert.ok(failed, name + JSON.stringify(args));
  }
  assert.equal(seen.length, 4);
  await c.close(); ws.close();
});

test("the guide is served as a tool, a prompt and server instructions", async () => {
  const c = await client();
  const r: any = await c.callTool({ name: "get_guide", arguments: {} });
  const text: string = r.content[0].text;
  assert.ok(text.includes("DraMesh 1.0") && text.includes("Y is up"));
  for (const name of ["transform_objects", "apply_material_preset", "set_lighting"]) assert.ok(text.includes(name), name);
  assert.ok((c.getInstructions() ?? "").includes("Blendra guide"));
  const prompts = (await c.listPrompts()).prompts.map((p) => p.name);
  assert.deepEqual(prompts, ["blendra_guide"]);
  await c.close();
});

test("mesh engine 1.1 tools forward valid input and reject invalid input", async () => {
  const seen: any[] = [];
  const ws = await fakeDevice((tool, args) => { seen.push({ tool, args }); return { ok: true, result: { created: { id: 9 } } }; });
  const c = await client();
  await c.callTool({ name: "join_objects", arguments: { ids: [1, 2, 3], name: "Hull" } });
  await c.callTool({ name: "mirror_object", arguments: { id: 1, axis: "x", join: true } });
  await c.callTool({ name: "convert_to_mesh", arguments: { id: 1 } });
  await c.callTool({ name: "subdivide_mesh", arguments: { id: 1, levels: 2 } });
  await c.callTool({ name: "smooth_mesh", arguments: { id: 1, iterations: 4 } });
  await c.callTool({ name: "bevel_mesh", arguments: { id: 1, amount: 0.05 } });
  assert.deepEqual(seen.map((x) => x.tool), ["join_objects", "mirror_object", "convert_to_mesh", "subdivide_mesh", "smooth_mesh", "bevel_mesh"]);
  const rejected = [
    ["join_objects", { ids: [1] }],
    ["mirror_object", { id: 1, axis: "w" }],
    ["subdivide_mesh", { id: 1, levels: 5 }],
    ["bevel_mesh", { id: 1 }],
    ["smooth_mesh", { id: 1, strength: 3 }],
  ] as const;
  for (const [name, args] of rejected) {
    let failed = false;
    try { const r: any = await c.callTool({ name, arguments: args as any }); failed = r.isError === true; } catch { failed = true; }
    assert.ok(failed, name + JSON.stringify(args));
  }
  assert.equal(seen.length, 6);
  await c.close(); ws.close();
});

test("array and deform tools forward valid input and reject invalid input", async () => {
  const seen: string[] = [];
  const ws = await fakeDevice((tool) => { seen.push(tool); return { ok: true, result: { created: { id: 9 } } }; });
  const c = await client();
  await c.callTool({ name: "array_object", arguments: { id: 1, count: 4, mode: "radial", axis: "y", center: [0, 0, 2] } });
  await c.callTool({ name: "deform_mesh", arguments: { id: 1, mode: "twist", amount: 90 } });
  assert.deepEqual(seen, ["array_object", "deform_mesh"]);
  for (const [name, args] of [["array_object", { id: 1, count: 1 }], ["array_object", { id: 1, count: 3, offset: [1, 2] }], ["deform_mesh", { id: 1, mode: "bend", amount: 1 }]] as const) {
    let failed = false;
    try { const r: any = await c.callTool({ name, arguments: args as any }); failed = r.isError === true; } catch { failed = true; }
    assert.ok(failed, name + JSON.stringify(args));
  }
  assert.equal(seen.length, 2);
  await c.close(); ws.close();
});

test("batch, preset and lighting tools forward valid input and reject invalid input", async () => {
  const seen: any[] = [];
  const ws = await fakeDevice((tool, args) => { seen.push({ tool, args }); return { ok: true, result: { count: 2 } }; });
  const c = await client();
  await c.callTool({ name: "transform_objects", arguments: { ids: [1, 2], offset: [0, 1, 0], rotation: [0, 90, 0] } });
  await c.callTool({ name: "apply_material_preset", arguments: { ids: [1, 2], preset: "gold" } });
  await c.callTool({ name: "apply_material_preset", arguments: { ids: [3], preset: "plastic", color: "#FF0000" } });
  await c.callTool({ name: "set_lighting", arguments: { sun_intensity: 1.5, shadows: false } });
  assert.deepEqual(seen.map((x) => x.tool), ["transform_objects", "apply_material_preset", "apply_material_preset", "set_lighting"]);
  assert.deepEqual(seen[0].args, { ids: [1, 2], offset: [0, 1, 0], rotation: [0, 90, 0] });
  const rejected = [
    ["transform_objects", { ids: [], offset: [0, 1, 0] }],
    ["transform_objects", { ids: [1], scale_factor: 0 }],
    ["transform_objects", { ids: [1], rotation: [0, 400, 0] }],
    ["transform_objects", { ids: [0], offset: [0, 1, 0] }],
    ["apply_material_preset", { ids: [1], preset: "glass" }],
    ["apply_material_preset", { ids: [1], preset: "gold", color: "red" }],
    ["set_lighting", { sun_intensity: 4 }],
    ["set_lighting", { ambient_intensity: -0.5 }],
    ["set_lighting", { sun_direction: [0, 0] }],
    ["set_lighting", { shadows: "off" }],
  ] as const;
  for (const [name, args] of rejected) {
    let failed = false;
    try { const r: any = await c.callTool({ name, arguments: args as any }); failed = r.isError === true; } catch { failed = true; }
    assert.ok(failed, name + JSON.stringify(args));
  }
  assert.equal(seen.length, 4);
  await c.close(); ws.close();
});
