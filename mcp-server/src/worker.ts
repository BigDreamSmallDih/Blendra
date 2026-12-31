/// <reference types="@cloudflare/workers-types" />
import { DurableObject } from "cloudflare:workers";
import { OAuthProvider } from "@cloudflare/workers-oauth-provider";
import { McpServer } from "@modelcontextprotocol/sdk/server/mcp.js";
import { WebStandardStreamableHTTPServerTransport } from "@modelcontextprotocol/sdk/server/webStandardStreamableHttp.js";
import { hasBearerWeb } from "./authWeb.js";
import { DeviceError, type DeviceCaller } from "./device.js";
import { handleGitHubOAuth, type OAuthEnv } from "./githubHandler.js";
import { loadGoogleKeys, parseUserDeviceToken, userDeviceToken, verifyGoogleIdToken } from "./googleAuth.js";
import { handleLogin } from "./login.js";
import { homePage } from "./page.js";
import { GUIDE, registerTools } from "./tools.js";

interface Env extends OAuthEnv {
  DEVICE_TOKEN?: string;
  RELAY: DurableObjectNamespace<DeviceRelay>;
}

const MAX_BODY_BYTES = 512 * 1024;
const MAX_RESULT_CHARS = 4 * 1024 * 1024;
const MCP_RESOURCE = "https://blendra.yosiznz4.workers.dev/mcp";

const json = (status: number, body: unknown, headers: HeadersInit = {}) =>
  new Response(JSON.stringify(body), { status, headers: { "Content-Type": "application/json", "Cache-Control": "no-store", "Referrer-Policy": "no-referrer", ...headers } });

const mcpApiHandler = {
  async fetch(request: Request, env: Env, ctx?: unknown): Promise<Response> {
    if (request.method !== "POST") {
      return json(405, { jsonrpc: "2.0", error: { code: -32000, message: "Method not allowed." }, id: null });
    }
    const text = await request.text();
    if (text.length > MAX_BODY_BYTES) return json(400, { error: "invalid or too large JSON body" });
    let body: unknown;
    try {
      body = JSON.parse(text);
    } catch {
      return json(400, { error: "invalid or too large JSON body" });
    }

    // Which app is addressed: the GitHub owner uses the shared relay, each Google account has its own.
    const props = (ctx as { props?: { relay?: unknown; login?: unknown } } | undefined)?.props;
    const relayName = props?.relay;
    const login = typeof props?.login === "string" && typeof relayName === "string" && relayName.startsWith("user:") ? props.login : "";
    const relay = env.RELAY.get(env.RELAY.idFromName(typeof relayName === "string" && relayName ? relayName : "relay"));
    const caller: DeviceCaller = {
      async call(tool, args, timeoutMs) {
        const res = await relay.fetch("https://relay/call", {
          method: "POST",
          body: JSON.stringify({ tool, args, timeoutMs }),
        });
        const out = (await res.json()) as { ok: boolean; result?: unknown; error?: string };
        if (!out.ok) {
          // Name the account, so a mismatch between the app's Google account and the connector's is obvious.
          const notConnected = (out.error ?? "").startsWith("The Blendra app is not connected");
          if (notConnected && !login) {
            throw new DeviceError(
              "The Blendra app is not connected to the shared owner relay. This connector was signed in with GitHub or an older login, " +
                "so it only reaches an app that is connected with the owner device token. To use a Google account instead, remove this connector, " +
                "add it again and choose Continue with Google, then sign in with the same account in the Blendra app.",
            );
          }
          if (notConnected && login) {
            throw new DeviceError(
              `The Blendra app is not connected for ${login}. In Blendra tap MCP, sign in with Google using exactly this account and press Connect. ` +
                "If the app is signed in with a different account, sign out there or reconnect this connector with the other account.",
            );
          }
          throw new DeviceError(out.error ?? "The app rejected the command.");
        }
        return out.result;
      },
    };
    const mcp = new McpServer({ name: "blendra", version: "0.2.0" }, { instructions: GUIDE });
    registerTools(mcp, caller);
    const transport = new WebStandardStreamableHTTPServerTransport({
      sessionIdGenerator: undefined,
      enableJsonResponse: true,
    });
    await mcp.connect(transport);
    return transport.handleRequest(request, { parsedBody: body });
  },
};

const defaultHandler = {
  async fetch(request: Request, env: Env): Promise<Response> {
    const url = new URL(request.url);

    if (url.pathname === "/healthz") return json(200, { ok: true });

    if (url.pathname === "/" && (request.method === "GET" || request.method === "HEAD")) {
      return homePage(url.origin);
    }

    if (url.pathname === "/device") {
      if (request.headers.get("Upgrade") !== "websocket") return json(426, { error: "websocket required" });
      let relayName: string | null = null;
      if (env.DEVICE_TOKEN && env.DEVICE_TOKEN.length >= 24 && (await hasBearerWeb(request, env.DEVICE_TOKEN))) relayName = "relay";
      else if (env.AUTH_SECRET && env.AUTH_SECRET.length >= 24) {
        const header = request.headers.get("Authorization");
        const sub = header?.startsWith("Bearer ") ? await parseUserDeviceToken(env.AUTH_SECRET, header.slice(7)) : null;
        if (sub) relayName = `user:${sub}`;
      }
      if (!relayName) {
        if (!env.DEVICE_TOKEN && !env.AUTH_SECRET) return json(500, { error: "server is not configured: set DEVICE_TOKEN or AUTH_SECRET" });
        return json(401, { error: "unauthorized" });
      }
      const relay = env.RELAY.get(env.RELAY.idFromName(relayName));
      return relay.fetch(new Request("https://relay/connect", request));
    }

    // The app trades a Google ID token for its own device token (stateless: an HMAC of the account id).
    if (url.pathname === "/auth/google" && request.method === "POST") {
      if (!env.GOOGLE_CLIENT_ID || !env.AUTH_SECRET || env.AUTH_SECRET.length < 24) {
        return json(503, { error: "Google sign-in is not set up on this server." });
      }
      const text = await request.text();
      if (text.length > 10_000) return json(400, { error: "request too large" });
      let idToken = "";
      try {
        idToken = String((JSON.parse(text) as { idToken?: unknown }).idToken ?? "");
      } catch {
        return json(400, { error: "bad request" });
      }
      try {
        const user = await verifyGoogleIdToken(idToken, env.GOOGLE_CLIENT_ID, loadGoogleKeys, Math.floor(Date.now() / 1000));
        return json(200, {
          email: user.email,
          name: user.name,
          deviceToken: await userDeviceToken(env.AUTH_SECRET, user.sub),
          deviceUrl: `wss://${url.host}/device`,
          mcpUrl: `${url.origin}/mcp`,
        });
      } catch (err) {
        return json(401, { error: `Google sign-in was refused (${err instanceof Error ? err.message : "invalid token"}).` });
      }
    }

    if (url.pathname === "/authorize" || url.pathname === "/login/google" || url.pathname === "/google/callback") {
      return handleLogin(request, env);
    }
    if (url.pathname === "/login/github" || url.pathname === "/callback") {
      return handleGitHubOAuth(request, env);
    }

    return json(404, { error: "not found" });
  },
};

export default new OAuthProvider<Env>({
  apiRoute: "/mcp",
  apiHandler: mcpApiHandler,
  defaultHandler,
  authorizeEndpoint: "/authorize",
  tokenEndpoint: "/oauth/token",
  clientRegistrationEndpoint: "/register",
  scopesSupported: ["mcp:read", "mcp:write", "offline_access"],
  resourceMetadata: {
    resource: MCP_RESOURCE,
  },
});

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
    try {
      m = JSON.parse(message);
    } catch {
      return;
    }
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
