import { createServer, type IncomingMessage, type Server, type ServerResponse } from "node:http";
import { McpServer } from "@modelcontextprotocol/sdk/server/mcp.js";
import { StreamableHTTPServerTransport } from "@modelcontextprotocol/sdk/server/streamableHttp.js";
import { WebSocketServer } from "ws";
import { hasBearer } from "./auth.js";
import { DeviceHub } from "./device.js";
import { GUIDE, registerTools } from "./tools.js";

export interface Config {
  /** Secret the MCP client (Claude) sends as a Bearer token. */
  mcpToken: string;
  /** Secret the Blendra app sends when it opens the WebSocket. */
  deviceToken: string;
}

const MAX_BODY_BYTES = 512 * 1024;
const MAX_FRAME_BYTES = 4 * 1024 * 1024; // a 2 MB export is ~2.7 MB as base64
const PING_INTERVAL_MS = 20_000;

export function loadConfig(env: NodeJS.ProcessEnv): Config {
  const mcpToken = env.MCP_TOKEN ?? "";
  const deviceToken = env.DEVICE_TOKEN ?? "";
  if (mcpToken.length < 24 || deviceToken.length < 24) {
    throw new Error("MCP_TOKEN and DEVICE_TOKEN must be set to random strings of at least 24 characters.");
  }
  if (mcpToken === deviceToken) throw new Error("MCP_TOKEN and DEVICE_TOKEN must be different.");
  return { mcpToken, deviceToken };
}

export function createApp(config: Config): { server: Server; hub: DeviceHub; close: () => void } {
  const hub = new DeviceHub();
  const wss = new WebSocketServer({ noServer: true, maxPayload: MAX_FRAME_BYTES });

  const server = createServer((req, res) => {
    handle(req, res, config, hub).catch(() => {
      if (!res.headersSent) send(res, 500, { error: "internal error" });
      else res.end();
    });
  });

  server.on("upgrade", (req, socket, head) => {
    const path = new URL(req.url ?? "/", "http://x").pathname;
    if (path !== "/device" || !hasBearer(req, config.deviceToken)) {
      socket.write("HTTP/1.1 401 Unauthorized\r\nConnection: close\r\n\r\n");
      socket.destroy();
      return;
    }
    wss.handleUpgrade(req, socket, head, (ws) => hub.attach(ws));
  });

  // Keep the connection alive through proxies and notice dead phones.
  const alive = new WeakMap<object, boolean>();
  wss.on("connection", (ws) => {
    alive.set(ws, true);
    ws.on("pong", () => alive.set(ws, true));
  });
  const ping = setInterval(() => {
    for (const ws of wss.clients) {
      if (alive.get(ws) === false) {
        ws.terminate();
        continue;
      }
      alive.set(ws, false);
      ws.ping();
    }
  }, PING_INTERVAL_MS);
  ping.unref();

  return {
    server,
    hub,
    close: () => {
      clearInterval(ping);
      for (const ws of wss.clients) ws.terminate();
      wss.close();
      server.close();
    },
  };
}

async function handle(req: IncomingMessage, res: ServerResponse, config: Config, hub: DeviceHub): Promise<void> {
  const path = new URL(req.url ?? "/", "http://x").pathname;

  if (path === "/healthz") return send(res, 200, { ok: true });

  if (path === "/mcp") {
    if (!hasBearer(req, config.mcpToken)) {
      res.setHeader("WWW-Authenticate", "Bearer");
      return send(res, 401, { error: "unauthorized" });
    }
    // Stateless: a fresh server and transport per request, so any request can hit any instance.
    if (req.method !== "POST") {
      return send(res, 405, { jsonrpc: "2.0", error: { code: -32000, message: "Method not allowed." }, id: null });
    }
    const body = await readJson(req);
    if (body === undefined) return send(res, 400, { error: "invalid or too large JSON body" });

    const mcp = new McpServer({ name: "blendra", version: "0.2.0" }, { instructions: GUIDE });
    registerTools(mcp, hub);
    const transport = new StreamableHTTPServerTransport({ sessionIdGenerator: undefined });
    res.on("close", () => {
      void transport.close();
      void mcp.close();
    });
    await mcp.connect(transport);
    await transport.handleRequest(req, res, body);
    return;
  }

  send(res, 404, { error: "not found" });
}

function send(res: ServerResponse, status: number, body: unknown): void {
  res.statusCode = status;
  res.setHeader("Content-Type", "application/json");
  res.end(JSON.stringify(body));
}

function readJson(req: IncomingMessage): Promise<unknown> {
  return new Promise((resolve) => {
    const chunks: Buffer[] = [];
    let size = 0;
    req.on("data", (c: Buffer) => {
      size += c.length;
      if (size > MAX_BODY_BYTES) {
        resolve(undefined);
        req.destroy();
        return;
      }
      chunks.push(c);
    });
    req.on("end", () => {
      try {
        resolve(JSON.parse(Buffer.concat(chunks).toString("utf8")));
      } catch {
        resolve(undefined);
      }
    });
    req.on("error", () => resolve(undefined));
  });
}
