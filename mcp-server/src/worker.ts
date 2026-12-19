/// <reference types="@cloudflare/workers-types" />
import { DurableObject } from "cloudflare:workers";
import { McpServer } from "@modelcontextprotocol/sdk/server/mcp.js";
import { WebStandardStreamableHTTPServerTransport } from "@modelcontextprotocol/sdk/server/webStandardStreamableHttp.js";
import { hasBearerWeb } from "./authWeb.js";
import { DeviceError, type DeviceCaller } from "./device.js";
import { GUIDE, registerTools } from "./tools.js";

/**
 * Cloudflare Workers entry (free plan, no card). Same behaviour as the Node server:
 *   /mcp     Streamable HTTP for Claude (Bearer MCP_TOKEN)
 *   /device  WebSocket for the Blendra app (Bearer DEVICE_TOKEN)
 *   /healthz open
 * A Durable Object holds the app's WebSocket so every request reaches the same connection.
 */
interface Env {
  MCP_TOKEN: string;
  DEVICE_TOKEN: string;
  RELAY: DurableObjectNamespace<DeviceRelay>;
}

const MAX_BODY_BYTES = 512 * 1024;
const MAX_RESULT_CHARS = 4 * 1024 * 1024;

const json = (status: number, body: unknown, headers: HeadersInit = {}) =>
  new Response(JSON.stringify(body), { status, headers: { "Content-Type": "application/json", ...headers } });

export default {
  async fetch(request: Request, env: Env): Promise<Response> {
    if (env.MCP_TOKEN?.length < 24 || env.DEVICE_TOKEN?.length < 24 || env.MCP_TOKEN === env.DEVICE_TOKEN) {
      return json(500, { error: "server is not configured: MCP_TOKEN and DEVICE_TOKEN need two different secrets of 24+ characters" });
    }
    const url = new URL(request.url);
    const relay = env.RELAY.get(env.RELAY.idFromName("relay"));

    if (url.pathname === "/healthz") return json(200, { ok: true });

    if (url.pathname === "/device") {
      if (request.headers.get("Upgrade") !== "websocket") return json(426, { error: "websocket required" });
      if (!(await hasBearerWeb(request, env.DEVICE_TOKEN))) return json(401, { error: "unauthorized" });
      return relay.fetch(new Request("https://relay/connect", request));
    }

    if (url.pathname === "/mcp") {
      if (!(await hasBearerWeb(request, env.MCP_TOKEN))) {
        return json(401, { error: "unauthorized" }, { "WWW-Authenticate": "Bearer" });
      }
      if (request.method !== "POST") {
        return json(405, { jsonrpc: "2.0", error: { code: -32000, message: "Method not allowed." }, id: null });
      }
      const text = await request.text();
      if (text.length > MAX_BODY_BYTES) return json(400, { error: "invalid or too large JSON body" });
      let body: unknown;
      try { body = JSON.parse(text); } catch { return json(400, { error: "invalid or too large JSON body" }); }

      const caller: DeviceCaller = {
        async call(tool, args, timeoutMs) {
          const res = await relay.fetch("https://relay/call", {
            method: "POST",
            body: JSON.stringify({ tool, args, timeoutMs }),
          });
          const out = (await res.json()) as { ok: boolean; result?: unknown; error?: string };
          if (!out.ok) throw new DeviceError(out.error ?? "The app rejected the command.");
          return out.result;
        },
      };
      const mcp = new McpServer({ name: "blendra", version: "0.2.0" }, { instructions: GUIDE });
      registerTools(mcp, caller);
      const transport = new WebStandardStreamableHTTPServerTransport({ sessionIdGenerator: undefined, enableJsonResponse: true });
      await mcp.connect(transport);
      return transport.handleRequest(request, { parsedBody: body });
    }

    return json(404, { error: "not found" });
  },
} satisfies ExportedHandler<Env>;

interface Pending {
  resolve: (r: { ok: boolean; result?: unknown; error?: string }) => void;
  timer: ReturnType<typeof setTimeout>;
}

/** Holds the one WebSocket to the app (hibernation API) and matches commands with results. */
export class DeviceRelay extends DurableObject<Env> {
  private pending = new Map<string, Pending>();

  constructor(ctx: DurableObjectState, env: Env) {
    super(ctx, env);
    // The app sends the text "ping" to keep the link alive without waking this object.
    ctx.setWebSocketAutoResponse(new WebSocketRequestResponsePair("ping", "pong"));
  }

  async fetch(request: Request): Promise<Response> {
    const path = new URL(request.url).pathname;

    if (path === "/connect") {
      const pair = new WebSocketPair();
      const client = pair[0];
      const server = pair[1];
      // Only one app at a time: a new connection replaces the old one and cancels pending commands.
      for (const old of this.ctx.getWebSockets()) old.close(4000, "replaced");
      this.failAll("the app connected again from somewhere else");
      this.ctx.acceptWebSocket(server);
      return new Response(null, { status: 101, webSocket: client });
    }

    if (path === "/call" && request.method === "POST") {
      const { tool, args, timeoutMs } = (await request.json()) as { tool: string; args: unknown; timeoutMs: number };
      const ws = this.ctx.getWebSockets()[0];
      if (!ws) {
        return json(200, { ok: false, error: "The Blendra app is not connected. Open the app and turn on the connection." });
      }
      const id = crypto.randomUUID();
      const answer = new Promise<{ ok: boolean; result?: unknown; error?: string }>((resolve) => {
        const timer = setTimeout(() => {
          this.pending.delete(id);
          resolve({ ok: false, error: "The Blendra app did not answer in time." });
        }, Math.min(Math.max(timeoutMs, 1000), 60_000));
        this.pending.set(id, { resolve, timer });
      });
      try {
        ws.send(JSON.stringify({ type: "command", id, tool, args }));
      } catch {
        this.settle(id)?.resolve({ ok: false, error: "Could not send the command to the app." });
      }
      return json(200, await answer);
    }

    return json(404, { error: "not found" });
  }

  webSocketMessage(_ws: WebSocket, message: string | ArrayBuffer): void {
    if (typeof message !== "string" || message.length > MAX_RESULT_CHARS) return;
    let m: Record<string, unknown>;
    try { m = JSON.parse(message); } catch { return; }
    if (typeof m !== "object" || m === null || m.type !== "result" || typeof m.id !== "string") return;
    const p = this.settle(m.id);
    if (!p) return;
    if (m.ok === true) p.resolve({ ok: true, result: m.result });
    else p.resolve({ ok: false, error: typeof m.error === "string" ? m.error.slice(0, 500) : "The app rejected the command." });
  }

  webSocketClose(ws: WebSocket): void {
    if (this.ctx.getWebSockets().filter((s) => s !== ws).length === 0) this.failAll("the app disconnected");
  }

  webSocketError(ws: WebSocket): void {
    ws.close();
  }

  private settle(id: string): Pending | undefined {
    const p = this.pending.get(id);
    if (!p) return undefined;
    clearTimeout(p.timer);
    this.pending.delete(id);
    return p;
  }

  private failAll(reason: string): void {
    for (const id of [...this.pending.keys()]) this.settle(id)?.resolve({ ok: false, error: `Command cancelled: ${reason}.` });
  }
}
