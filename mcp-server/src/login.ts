/// <reference types="@cloudflare/workers-types" />
import type { AuthRequest } from "@cloudflare/workers-oauth-provider";
import { loadGoogleKeys, verifyGoogleIdToken } from "./googleAuth.js";
import { STATE_TTL, stateCookieName, type OAuthEnv } from "./githubHandler.js";

const PAGE = (body: string) => `<!doctype html><html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>Blendra sign in</title><style>
body{margin:0;min-height:100vh;display:grid;place-items:center;background:#241e1a;color:#f0e6da;font-family:system-ui,sans-serif}
main{width:min(360px,90vw);background:#2b2420;border:1px solid #3a312b;border-radius:18px;padding:28px}
h1{margin:0 0 6px;font-size:22px}p{margin:0 0 20px;color:#b8a898;font-size:14px;line-height:1.5}
a.btn{display:block;text-align:center;padding:12px;border-radius:12px;margin-top:10px;text-decoration:none;font-weight:600}
.g{background:#e0a96d;color:#241e1a}.h{border:1px solid #4a3f38;color:#f0e6da}
</style></head><body><main>${body}</main></body></html>`;

const html = (status: number, body: string, headers: HeadersInit = {}) =>
  new Response(PAGE(body), { status, headers: { "Content-Type": "text/html; charset=utf-8", "Cache-Control": "no-store", ...headers } });

/** /authorize shows the sign-in choices; /login/google and /google/callback finish the Google path. */
export async function handleLogin(request: Request, env: OAuthEnv): Promise<Response> {
  const url = new URL(request.url);
  const isHttps = url.protocol === "https:";
  const cookie = (state: string, maxAge: number) =>
    `${stateCookieName(isHttps)}=${encodeURIComponent(state)}; Path=/; HttpOnly; SameSite=Lax; Max-Age=${maxAge}${isHttps ? "; Secure" : ""}`;
  const googleReady = Boolean(env.GOOGLE_CLIENT_ID && env.AUTH_SECRET && env.AUTH_SECRET.length >= 24);

  if (url.pathname === "/authorize" && request.method === "GET") {
    let oauthRequest: AuthRequest;
    try {
      oauthRequest = await env.OAUTH_PROVIDER.parseAuthRequest(request);
    } catch (err) {
      return new Response(err instanceof Error ? err.message : "Invalid OAuth request", { status: 400 });
    }
    const state = crypto.randomUUID();
    await env.OAUTH_KV.put(`gh_state:${state}`, JSON.stringify(oauthRequest), { expirationTtl: STATE_TTL });
    const buttons =
      (googleReady ? `<a class="btn g" href="/login/google?state=${state}">Continue with Google</a>` : "") +
      `<a class="btn h" href="/login/github?state=${state}">Owner sign-in (GitHub)</a>`;
    return html(200, `<h1>Blendra</h1><p>Sign in to let your AI connect to the Blendra app that is signed in with the same account.</p>${buttons}`, {
      "Set-Cookie": cookie(state, STATE_TTL),
    });
  }

  if (url.pathname === "/login/google" && request.method === "GET") {
    const state = url.searchParams.get("state") ?? "";
    if (!googleReady) return html(503, "<h1>Google sign-in is not set up</h1><p>The server needs GOOGLE_CLIENT_ID and AUTH_SECRET.</p>");
    if (!state || state !== readState(request, isHttps) || !(await env.OAUTH_KV.get(`gh_state:${state}`))) {
      return html(400, "<h1>Sign-in expired</h1><p>Start again from the connector.</p>");
    }
    const g = new URL("https://accounts.google.com/o/oauth2/v2/auth");
    g.searchParams.set("client_id", env.GOOGLE_CLIENT_ID!);
    g.searchParams.set("redirect_uri", `${url.origin}/google/callback`);
    g.searchParams.set("response_type", "id_token");
    g.searchParams.set("scope", "openid email profile");
    g.searchParams.set("nonce", state);
    g.searchParams.set("state", state);
    g.searchParams.set("prompt", "select_account");
    return new Response(null, { status: 302, headers: { Location: g.toString() } });
  }

  // Google returns the ID token in the URL fragment, which only a page can read; the page posts it back here.
  if (url.pathname === "/google/callback" && request.method === "GET") {
    return html(
      200,
      `<h1>Signing in...</h1><p id="m">One moment.</p><script>
const h=new URLSearchParams(location.hash.slice(1));
const q=new URLSearchParams(location.search);
const m=document.getElementById("m");
const gerr=h.get("error")||q.get("error");
if(gerr){m.textContent="Google refused: "+gerr+(h.get("error_description")?" ("+h.get("error_description")+")":"");}
else if(!h.get("id_token")){m.textContent="Google did not return a sign-in token. Start again from the connector.";}
else{
fetch("/google/callback",{method:"POST",headers:{"Content-Type":"application/json"},body:JSON.stringify({id_token:h.get("id_token"),state:h.get("state")})})
.then(async r=>{const t=await r.text();let j=null;try{j=JSON.parse(t)}catch(e){}
if(j&&j.redirectTo){location.replace(j.redirectTo)}
else{m.textContent=(j&&j.error)||("Server answered "+r.status+": "+t.slice(0,160))}})
.catch(e=>{m.textContent="Could not reach the server: "+e});
}
</script>`,
    );
  }

  if (url.pathname === "/google/callback" && request.method === "POST") {
    const fail = (status: number, error: string) =>
      new Response(JSON.stringify({ error }), { status, headers: { "Content-Type": "application/json" } });
    if (!googleReady) return fail(503, "Google sign-in is not set up.");
    const text = await request.text();
    if (text.length > 10_000) return fail(400, "Request too large.");
    let body: { id_token?: unknown; state?: unknown };
    try {
      body = JSON.parse(text);
    } catch {
      return fail(400, "Bad request.");
    }
    const state = typeof body.state === "string" ? body.state : "";
    if (!state || state !== readState(request, isHttps)) return fail(400, "Sign-in expired. Start again from the connector.");
    const stored = await env.OAUTH_KV.get(`gh_state:${state}`);
    await env.OAUTH_KV.delete(`gh_state:${state}`);
    if (!stored || typeof body.id_token !== "string") return fail(400, "Sign-in expired. Start again from the connector.");
    let user;
    try {
      user = await verifyGoogleIdToken(body.id_token, env.GOOGLE_CLIENT_ID!, loadGoogleKeys, Math.floor(Date.now() / 1000), state);
    } catch (err) {
      return fail(401, `Google sign-in was refused (${err instanceof Error ? err.message : "invalid token"}).`);
    }
    try {
      const oauthRequest = JSON.parse(stored) as AuthRequest;
      const scope = oauthRequest.scope.length > 0 ? oauthRequest.scope : ["mcp:read", "mcp:write"];
      const { redirectTo } = await env.OAUTH_PROVIDER.completeAuthorization({
        request: oauthRequest,
        userId: `google-${user.sub}`,
        metadata: { label: user.email },
        scope,
        props: { userId: `google-${user.sub}`, login: user.email, name: user.name, relay: `user:${user.sub}` },
      });
      return new Response(JSON.stringify({ redirectTo }), {
        headers: { "Content-Type": "application/json", "Set-Cookie": cookie("", 0) },
      });
    } catch (err) {
      return fail(500, `The server could not finish the sign-in (${err instanceof Error ? err.message : "unknown error"}).`);
    }
  }

  return new Response("Not Found", { status: 404 });
}

function readState(request: Request, isHttps: boolean): string | null {
  const raw = request.headers.get("Cookie");
  if (!raw) return null;
  const name = stateCookieName(isHttps);
  for (const part of raw.split(";")) {
    const i = part.indexOf("=");
    if (i !== -1 && part.slice(0, i).trim() === name) return decodeURIComponent(part.slice(i + 1).trim());
  }
  return null;
}
