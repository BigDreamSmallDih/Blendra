// Google ID-token verification and per-account device tokens. Web Crypto only, so it runs in Workers and in Node.

export interface GoogleUser {
  sub: string;
  email: string;
  name: string;
}

export type KeyLoader = () => Promise<Array<JsonWebKey & { kid?: string }>>;

const enc = new TextEncoder();

export function b64urlEncode(bytes: Uint8Array): string {
  let s = "";
  for (const b of bytes) s += String.fromCharCode(b);
  return btoa(s).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
}

export function b64urlDecode(text: string): Uint8Array<ArrayBuffer> {
  const pad = "=".repeat((4 - (text.length % 4)) % 4);
  const bin = atob(text.replace(/-/g, "+").replace(/_/g, "/") + pad);
  const out = new Uint8Array(new ArrayBuffer(bin.length));
  for (let i = 0; i < bin.length; i++) out[i] = bin.charCodeAt(i);
  return out;
}

function parseJson(bytes: Uint8Array): Record<string, unknown> {
  const v = JSON.parse(new TextDecoder().decode(bytes));
  if (typeof v !== "object" || v === null || Array.isArray(v)) throw new Error("not an object");
  return v as Record<string, unknown>;
}

/**
 * Checks a Google ID token: RS256 signature against Google's published keys, issuer, audience (our Web client ID),
 * expiry, verified email, and (when given) the nonce. Throws an Error with a short reason when anything is off.
 */
export async function verifyGoogleIdToken(
  idToken: string,
  clientId: string,
  loadKeys: KeyLoader,
  nowSeconds: number,
  nonce?: string,
): Promise<GoogleUser> {
  if (idToken.length > 8192) throw new Error("token too long");
  const parts = idToken.split(".");
  if (parts.length !== 3) throw new Error("not a JWT");
  const [h, p, s] = parts as [string, string, string];
  let header: Record<string, unknown>;
  let claims: Record<string, unknown>;
  try {
    header = parseJson(b64urlDecode(h));
    claims = parseJson(b64urlDecode(p));
  } catch {
    throw new Error("malformed token");
  }
  if (header.alg !== "RS256" || typeof header.kid !== "string") throw new Error("unsupported algorithm");
  const jwk = (await loadKeys()).find((k) => k.kid === header.kid);
  if (!jwk) throw new Error("unknown signing key");
  const key = await crypto.subtle.importKey(
    "jwk",
    { kty: jwk.kty, n: jwk.n, e: jwk.e, alg: "RS256", ext: true },
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
    false,
    ["verify"],
  );
  const ok = await crypto.subtle.verify("RSASSA-PKCS1-v1_5", key, b64urlDecode(s), enc.encode(`${h}.${p}`));
  if (!ok) throw new Error("bad signature");
  if (claims.iss !== "https://accounts.google.com" && claims.iss !== "accounts.google.com") throw new Error("wrong issuer");
  if (claims.aud !== clientId) throw new Error("wrong audience");
  if (typeof claims.exp !== "number" || claims.exp <= nowSeconds) throw new Error("token expired");
  if (typeof claims.iat === "number" && claims.iat > nowSeconds + 300) throw new Error("token from the future");
  if (typeof claims.sub !== "string" || !/^\d{1,40}$/.test(claims.sub)) throw new Error("no account id");
  if (claims.email_verified !== true) throw new Error("email not verified");
  if (nonce !== undefined && claims.nonce !== nonce) throw new Error("wrong nonce");
  const email = typeof claims.email === "string" ? claims.email : "";
  const name = typeof claims.name === "string" ? claims.name : email;
  return { sub: claims.sub, email: email.slice(0, 200), name: name.slice(0, 200) };
}

let cached: { keys: Array<JsonWebKey & { kid?: string }>; at: number } | null = null;

/** Google's current signing keys, kept for an hour. */
export const loadGoogleKeys: KeyLoader = async () => {
  const now = Date.now();
  if (cached && now - cached.at < 3600_000) return cached.keys;
  const res = await fetch("https://www.googleapis.com/oauth2/v3/certs");
  if (!res.ok) throw new Error("could not load Google keys");
  const body = (await res.json()) as { keys?: Array<JsonWebKey & { kid?: string }> };
  if (!Array.isArray(body.keys)) throw new Error("bad key list");
  cached = { keys: body.keys, at: now };
  return body.keys;
};

async function mac(secret: string, message: string): Promise<string> {
  const key = await crypto.subtle.importKey("raw", enc.encode(secret), { name: "HMAC", hash: "SHA-256" }, false, ["sign"]);
  return b64urlEncode(new Uint8Array(await crypto.subtle.sign("HMAC", key, enc.encode(message))));
}

/** The token the app uses on /device for one Google account: `u.<sub>.<hmac>`. Stateless; nothing is stored. */
export async function userDeviceToken(secret: string, sub: string): Promise<string> {
  return `u.${sub}.${await mac(secret, `device:${sub}`)}`;
}

/** The account id inside a valid user token, or null. */
export async function parseUserDeviceToken(secret: string, token: string): Promise<string | null> {
  const m = /^u\.(\d{1,40})\.([A-Za-z0-9_-]{20,64})$/.exec(token);
  if (!m) return null;
  const expected = await mac(secret, `device:${m[1]}`);
  const a = enc.encode(m[2]!);
  const b = enc.encode(expected);
  if (a.length !== b.length) return null;
  let diff = 0;
  for (let i = 0; i < a.length; i++) diff |= a[i]! ^ b[i]!;
  return diff === 0 ? m[1]! : null;
}
