/// <reference types="@cloudflare/workers-types" />
import type { AuthRequest, OAuthHelpers } from "@cloudflare/workers-oauth-provider";
import { escapeHtml, page } from "./page.js";

export const STATE_TTL = 600;
export const stateCookieName = cookieName;

export interface OAuthEnv {
  OAUTH_KV: KVNamespace;
  OAUTH_PROVIDER: OAuthHelpers;
  GITHUB_CLIENT_ID: string;
  GITHUB_CLIENT_SECRET: string;
  GOOGLE_CLIENT_ID?: string;
  AUTH_SECRET?: string;
  ALLOWED_GITHUB_USERNAMES?: string;
}

const STATE_TTL_SECONDS = 600;

function cookieName(isHttps: boolean): string {
  return isHttps ? "__Host-blendra_gh_state" : "blendra_gh_state";
}

function readCookie(request: Request, name: string): string | null {
  const raw = request.headers.get("Cookie");
  if (!raw) return null;
  for (const part of raw.split(";")) {
    const idx = part.indexOf("=");
    if (idx === -1) continue;
    const k = part.slice(0, idx).trim();
    if (k === name) { try { return decodeURIComponent(part.slice(idx + 1).trim()); } catch { return null; } }
  }
  return null;
}

function clearCookie(isHttps: boolean): string {
  return `${cookieName(isHttps)}=; Path=/; HttpOnly; SameSite=Lax; Max-Age=0${isHttps ? "; Secure" : ""}`;
}

function failed(status: number, message: string, headers: HeadersInit = {}): Response {
  console.warn(`github sign-in failed (${status}): ${message}`);
  return page(status, "Sign-in failed", `<p>${escapeHtml(message)}</p><p>Close this tab and add the connector again in your AI app.</p>`, headers);
}

export async function handleGitHubOAuth(request: Request, env: OAuthEnv): Promise<Response> {
  const url = new URL(request.url);
  const isHttps = url.protocol === "https:";

  if (url.pathname === "/login/github" && request.method === "GET") {
    // The chooser page (login.ts) already stored the request and set the state cookie.
    const state = url.searchParams.get("state") ?? "";
    if (!state || state !== readCookie(request, cookieName(isHttps)) || !(await env.OAUTH_KV.get(`gh_state:${state}`))) {
      return failed(400, "Sign-in expired. Start again from the connector.");
    }

    const ghAuth = new URL("https://github.com/login/oauth/authorize");
    ghAuth.searchParams.set("client_id", env.GITHUB_CLIENT_ID);
    ghAuth.searchParams.set("redirect_uri", `${url.origin}/callback`);
    ghAuth.searchParams.set("scope", "read:user");
    ghAuth.searchParams.set("state", state);

    return new Response(null, {
      status: 302,
      headers: { Location: ghAuth.toString(), "Cache-Control": "no-store", "Referrer-Policy": "no-referrer" },
    });
  }

  if (url.pathname === "/callback" && request.method === "GET") {
    const code = url.searchParams.get("code");
    const state = url.searchParams.get("state");
    const expectedState = readCookie(request, cookieName(isHttps));

    if (!code || !state || !expectedState || state !== expectedState) {
      return failed(400, "Sign-in expired. Start again from the connector.", { "Set-Cookie": clearCookie(isHttps) });
    }

    const stored = await env.OAUTH_KV.get(`gh_state:${state}`);
    await env.OAUTH_KV.delete(`gh_state:${state}`);
    if (!stored) {
      return failed(400, "This sign-in was already used. Start again from the connector.", { "Set-Cookie": clearCookie(isHttps) });
    }

    let oauthRequest: AuthRequest;
    try {
      oauthRequest = JSON.parse(stored) as AuthRequest;
    } catch {
      return failed(502, "This sign-in could not be read.", { "Set-Cookie": clearCookie(isHttps) });
    }

    let tokenResp: Response;
    try {
      tokenResp = await fetch("https://github.com/login/oauth/access_token", {
        method: "POST",
        headers: { Accept: "application/json", "Content-Type": "application/json" },
        signal: AbortSignal.timeout(10_000),
        body: JSON.stringify({
          client_id: env.GITHUB_CLIENT_ID,
          client_secret: env.GITHUB_CLIENT_SECRET,
          code,
          redirect_uri: `${url.origin}/callback`,
        }),
      });
    } catch {
      return failed(502, "Could not reach GitHub. Start again from the connector.", { "Set-Cookie": clearCookie(isHttps) });
    }

    const tokenData = (await tokenResp.json().catch(() => ({}))) as {
      access_token?: string;
      error?: string;
      error_description?: string;
    };

    if (!tokenResp.ok || !tokenData.access_token) {
      return failed(400, tokenData.error_description ?? tokenData.error ?? "GitHub token exchange failed", { "Set-Cookie": clearCookie(isHttps) });
    }

    let userResp: Response;
    try {
      userResp = await fetch("https://api.github.com/user", {
        headers: {
          Authorization: `Bearer ${tokenData.access_token}`,
          Accept: "application/vnd.github+json",
          "User-Agent": "blendra-mcp-worker",
        },
        signal: AbortSignal.timeout(10_000),
      });
    } catch {
      return failed(502, "Could not reach GitHub. Start again from the connector.", { "Set-Cookie": clearCookie(isHttps) });
    }

    if (!userResp.ok) {
      return failed(502, "Could not read your GitHub profile.", { "Set-Cookie": clearCookie(isHttps) });
    }

    const ghUser = (await userResp.json().catch(() => null)) as { id: number; login: string; name: string | null } | null;
    if (!ghUser || typeof ghUser.login !== "string") {
      return failed(502, "Could not read your GitHub profile.", { "Set-Cookie": clearCookie(isHttps) });
    }

    const allowed = (env.ALLOWED_GITHUB_USERNAMES ?? "")
      .split(",")
      .map((u) => u.trim().toLowerCase())
      .filter(Boolean);

    if (allowed.length === 0) {
      return failed(503, "GitHub sign-in is not configured on this server.", { "Set-Cookie": clearCookie(isHttps) });
    }
    if (!allowed.includes(ghUser.login.toLowerCase())) {
      return failed(403, `Access denied for GitHub user "${ghUser.login}". Only the repository owner can use this.`, { "Set-Cookie": clearCookie(isHttps) });
    }

    const scope = oauthRequest.scope.length > 0 ? oauthRequest.scope : ["mcp:read", "mcp:write"];
    let redirectTo: string;
    try {
      ({ redirectTo } = await env.OAUTH_PROVIDER.completeAuthorization({
      request: oauthRequest,
      userId: String(ghUser.id),
      metadata: { label: ghUser.login },
      scope,
      // The GitHub owner keeps the original shared relay, so the existing device token keeps working.
      props: { userId: String(ghUser.id), login: ghUser.login, name: ghUser.name ?? ghUser.login, relay: "relay" },
      }));
    } catch {
      return failed(502, "The server could not finish the sign-in.", { "Set-Cookie": clearCookie(isHttps) });
    }

    return new Response(null, {
      status: 302,
      headers: {
        Location: redirectTo,
        "Cache-Control": "no-store",
        "Referrer-Policy": "no-referrer",
        "Set-Cookie": clearCookie(isHttps),
      },
    });
  }

  return new Response("Not Found", { status: 404 });
}
