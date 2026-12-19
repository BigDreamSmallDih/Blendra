// Smoke test for the Cloudflare Worker (run by `npm run test:worker` against `wrangler dev`).
// The Worker protects /mcp with OAuth, so the full tool tests run on the Node server instead (e2e.test.ts).
import assert from "node:assert/strict";
import test from "node:test";
import { WebSocket } from "ws";

const base = process.env.WORKER_BASE;
const DEVICE_TOKEN = "d".repeat(32);
const opts = { skip: base ? false : "set WORKER_BASE to run against wrangler dev" };

test("healthz is open", opts, async () => {
  assert.equal((await fetch(`http://${base}/healthz`)).status, 200);
});

test("/mcp refuses requests without a valid OAuth token", opts, async () => {
  assert.equal((await fetch(`http://${base}/mcp`, { method: "POST", body: "{}" })).status, 401);
  const r = await fetch(`http://${base}/mcp`, { method: "POST", headers: { Authorization: "Bearer nope" }, body: "{}" });
  assert.equal(r.status, 401);
});

test("the device socket needs the device token", opts, async () => {
  assert.equal((await fetch(`http://${base}/device`)).status, 426);
  const bad = new WebSocket(`ws://${base}/device`, { headers: { Authorization: "Bearer wrong" } });
  await new Promise<void>((res) => { bad.once("error", () => res()); bad.once("open", () => { bad.close(); assert.fail("accepted"); }); });
  const good = new WebSocket(`ws://${base}/device`, { headers: { Authorization: `Bearer ${DEVICE_TOKEN}` } });
  await new Promise<void>((res, rej) => { good.once("open", () => res()); good.once("error", rej); });
  good.close();
});
