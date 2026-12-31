// Smoke test for the Cloudflare Worker (run by `npm run test:worker` against `wrangler dev`).
// The Worker protects /mcp with OAuth, so the full tool tests run on the Node server instead (e2e.test.ts).
import assert from "node:assert/strict";
import test from "node:test";
import { WebSocket } from "ws";
import { userDeviceToken } from "../src/googleAuth.js";

const base = process.env.WORKER_BASE;
const DEVICE_TOKEN = "d".repeat(32);
const opts = { skip: base ? false : "set WORKER_BASE to run against wrangler dev" };

test("healthz is open", opts, async () => {
  assert.equal((await fetch(`http://${base}/healthz`)).status, 200);
});

test("the root serves the landing page", opts, async () => {
  const r = await fetch(`http://${base}/`);
  assert.equal(r.status, 200);
  assert.match(r.headers.get("content-type") ?? "", /text\/html/);
  assert.ok((await r.text()).includes("3D modeling on your phone"));
});

test("/mcp refuses requests without a valid OAuth token", opts, async () => {
  assert.equal((await fetch(`http://${base}/mcp`, { method: "POST", body: "{}" })).status, 401);
  const r = await fetch(`http://${base}/mcp`, { method: "POST", headers: { Authorization: "Bearer nope" }, body: "{}" });
  assert.equal(r.status, 401);
});

test("Google endpoints refuse bad requests", opts, async () => {
  const r = await fetch(`http://${base}/auth/google`, { method: "POST", body: JSON.stringify({ idToken: "nope" }) });
  assert.equal(r.status, 401);
  assert.equal((await fetch(`http://${base}/auth/google`, { method: "POST", body: "not json" })).status, 400);
  assert.equal((await fetch(`http://${base}/google/callback`, { method: "POST", body: "{}" })).status, 400);
  const page = await fetch(`http://${base}/google/callback`);
  assert.equal(page.status, 200);
  assert.ok((await page.text()).includes("id_token"));
});

test("the device socket needs the device token", opts, async () => {
  assert.equal((await fetch(`http://${base}/device`)).status, 426);
  const bad = new WebSocket(`ws://${base}/device`, { headers: { Authorization: "Bearer wrong" } });
  await new Promise<void>((res) => { bad.once("error", () => res()); bad.once("open", () => { bad.close(); assert.fail("accepted"); }); });
  const good = new WebSocket(`ws://${base}/device`, { headers: { Authorization: `Bearer ${DEVICE_TOKEN}` } });
  await new Promise<void>((res, rej) => { good.once("open", () => res()); good.once("error", rej); });
  good.close();
});

test("a Google account token opens the device socket, a forged one does not", opts, async () => {
  const good = await userDeviceToken("a".repeat(32), "1234567890");
  const ok = new WebSocket(`ws://${base}/device`, { headers: { Authorization: `Bearer ${good}` } });
  await new Promise<void>((res, rej) => { ok.once("open", () => res()); ok.once("error", rej); });
  ok.close();
  const forged = await userDeviceToken("b".repeat(32), "1234567890");
  const bad = new WebSocket(`ws://${base}/device`, { headers: { Authorization: `Bearer ${forged}` } });
  await new Promise<void>((res) => { bad.once("error", () => res()); bad.once("open", () => { bad.close(); assert.fail("accepted a forged token"); }); });
});
