import assert from "node:assert/strict";
import test from "node:test";
import { escapeHtml, homePage, page } from "../src/page.js";

test("the landing page explains Blendra and how to connect", async () => {
  const res = homePage("https://blendra.example");
  assert.equal(res.status, 200);
  assert.match(res.headers.get("content-type") ?? "", /text\/html/);
  const html = await res.text();
  assert.ok(html.includes("3D modeling on your phone"));
  assert.ok(html.includes("https://blendra.example/mcp"));
  assert.ok(html.includes("33 safe AI tools"));
  assert.ok(html.includes('href="https://github.com/BigDreamSmallDih/Blendra"'));
});

test("pages escape titles and send security headers", async () => {
  const res = page(400, `<script>alert(1)</script>`, "<p>Body</p>");
  const html = await res.text();
  assert.ok(!html.includes("<title><script>"));
  assert.ok(html.includes("&lt;script&gt;"));
  assert.equal(res.headers.get("x-content-type-options"), "nosniff");
  assert.equal(res.headers.get("referrer-policy"), "no-referrer");
  assert.match(res.headers.get("content-security-policy") ?? "", /frame-ancestors 'none'/);
  assert.equal(escapeHtml(`a&<>"'`), "a&amp;&lt;&gt;&quot;&#39;");
});

test("the sign-in page names the client host and access being granted", async () => {
  const { handleLogin } = await import("../src/login.js");
  const env = {
    GOOGLE_CLIENT_ID: "client",
    AUTH_SECRET: "x".repeat(32),
    OAUTH_KV: { put: async () => {}, get: async () => null, delete: async () => {} },
    OAUTH_PROVIDER: {
      parseAuthRequest: async () => ({
        responseType: "code",
        clientId: "abc",
        redirectUri: "https://claude.ai/api/mcp/auth_callback",
        scope: ["mcp:read", "mcp:write"],
        state: "s",
      }),
    },
  };
  const res = await handleLogin(new Request("https://blendra.example/authorize"), env as never);
  const html = await res.text();
  assert.equal(res.status, 200);
  assert.ok(html.includes("claude.ai"));
  assert.ok(html.includes("read and edit"));
  assert.ok(html.includes("mcp:read, mcp:write"));
  assert.ok(html.includes('name="robots" content="noindex,nofollow"'));
  assert.ok(res.headers.get("set-cookie"));
});
