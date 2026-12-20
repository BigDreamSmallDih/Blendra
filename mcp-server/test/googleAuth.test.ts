import assert from "node:assert/strict";
import test from "node:test";
import { b64urlEncode, parseUserDeviceToken, userDeviceToken, verifyGoogleIdToken } from "../src/googleAuth.js";

const CLIENT = "123.apps.googleusercontent.com";
const NOW = 1_800_000_000;
const enc = new TextEncoder();

async function makeKey() {
  const pair = (await crypto.subtle.generateKey(
    { name: "RSASSA-PKCS1-v1_5", modulusLength: 2048, publicExponent: new Uint8Array([1, 0, 1]), hash: "SHA-256" },
    true,
    ["sign", "verify"],
  )) as CryptoKeyPair;
  const jwk = { ...(await crypto.subtle.exportKey("jwk", pair.publicKey)), kid: "k1" };
  return { priv: pair.privateKey, loader: async () => [jwk] };
}

async function sign(priv: CryptoKey, claims: Record<string, unknown>, header: Record<string, unknown> = { alg: "RS256", kid: "k1" }) {
  const h = b64urlEncode(enc.encode(JSON.stringify(header)));
  const p = b64urlEncode(enc.encode(JSON.stringify(claims)));
  const sig = new Uint8Array(await crypto.subtle.sign("RSASSA-PKCS1-v1_5", priv, enc.encode(`${h}.${p}`)));
  return `${h}.${p}.${b64urlEncode(sig)}`;
}

const good = { iss: "https://accounts.google.com", aud: CLIENT, exp: NOW + 600, iat: NOW - 10, sub: "1234567890", email: "a@gmail.com", email_verified: true, name: "Ada" };

test("a valid Google token gives the account", async () => {
  const { priv, loader } = await makeKey();
  const u = await verifyGoogleIdToken(await sign(priv, good), CLIENT, loader, NOW);
  assert.deepEqual(u, { sub: "1234567890", email: "a@gmail.com", name: "Ada" });
  assert.equal((await verifyGoogleIdToken(await sign(priv, { ...good, iss: "accounts.google.com" }), CLIENT, loader, NOW)).sub, "1234567890");
  assert.equal((await verifyGoogleIdToken(await sign(priv, { ...good, nonce: "n1" }), CLIENT, loader, NOW, "n1")).sub, "1234567890");
});

test("bad Google tokens are refused", async () => {
  const { priv, loader } = await makeKey();
  const other = await makeKey();
  const cases: Array<[string, string, string | undefined]> = [
    ["wrong audience", await sign(priv, { ...good, aud: "other" }), undefined],
    ["expired", await sign(priv, { ...good, exp: NOW - 1 }), undefined],
    ["wrong issuer", await sign(priv, { ...good, iss: "https://evil.example" }), undefined],
    ["unverified email", await sign(priv, { ...good, email_verified: false }), undefined],
    ["no account id", await sign(priv, { ...good, sub: "abc" }), undefined],
    ["wrong nonce", await sign(priv, { ...good, nonce: "x" }), "y"],
    ["wrong signature", await sign(other.priv, good), undefined],
    ["alg none", await sign(priv, good, { alg: "none", kid: "k1" }), undefined],
    ["unknown key", await sign(priv, good, { alg: "RS256", kid: "zzz" }), undefined],
    ["not a jwt", "abc", undefined],
  ];
  for (const [name, token, nonce] of cases) {
    await assert.rejects(() => verifyGoogleIdToken(token, CLIENT, loader, NOW, nonce), undefined, `case: ${name}`);
  }
  const tampered = (await sign(priv, good)).split(".");
  tampered[1] = b64urlEncode(enc.encode(JSON.stringify({ ...good, sub: "999" })));
  await assert.rejects(() => verifyGoogleIdToken(tampered.join("."), CLIENT, loader, NOW), undefined, "case: tampered payload");
});

test("device tokens are per account and cannot be forged", async () => {
  const secret = "s".repeat(32);
  const t1 = await userDeviceToken(secret, "111");
  const t2 = await userDeviceToken(secret, "222");
  assert.notEqual(t1, t2);
  assert.equal(await parseUserDeviceToken(secret, t1), "111");
  assert.equal(await parseUserDeviceToken(secret, t2), "222");
  assert.equal(await parseUserDeviceToken("x".repeat(32), t1), null);
  assert.equal(await parseUserDeviceToken(secret, t1.replace("111", "222")), null);
  assert.equal(await parseUserDeviceToken(secret, "u.111."), null);
  assert.equal(await parseUserDeviceToken(secret, "d".repeat(32)), null);
});
