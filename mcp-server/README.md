# Blendra MCP server

Relay between an AI (through MCP) and the Blendra Android app. Runs free on Cloudflare Workers (no credit card).

```
AI app --HTTPS /mcp (OAuth)--> relay <--WebSocket /device (device token)-- Blendra app
```

- `/mcp`: Streamable HTTP MCP endpoint, stateless. Protected by OAuth (`@cloudflare/workers-oauth-provider`). The login page offers
  **Continue with Google** (any account, each gets its own relay) and **Owner sign-in (GitHub)** (limited to `ALLOWED_GITHUB_USERNAMES`).
- `/device`: the app opens this WebSocket outbound. One app per relay; a new connection replaces the old one. The app sends `ping`, answered with `pong`.
  Tokens: the shared `DEVICE_TOKEN` (owner relay) or a per-account token `u.<google id>.<hmac>` that the app gets from `POST /auth/google`.
- `/auth/google`: the app posts a Google ID token, the server verifies it (signature, issuer, audience, expiry) and returns that account's device token.
- `/healthz`: open health check.
- Tools: see `src/tools.ts` (scene editing, DraMesh mesh tools, `screenshot`, `get_guide`). There is no tool for files or commands. Arguments are
  validated here and again in the app, and deleting asks the user on the phone.

Two entry points share the same tools:

| Entry | File | Use |
|---|---|---|
| Cloudflare Workers + Durable Object | `src/worker.ts`, `wrangler.toml` | Production: free plan, never sleeps |
| Node server (static Bearer tokens `MCP_TOKEN` and `DEVICE_TOKEN`, no OAuth) | `src/index.ts`, `Dockerfile` | Local development and tests |

## Deploy on Cloudflare (free)

1. Fork the repo. In Cloudflare, create a Worker from it: root directory `mcp-server`, build command `npm install`, deploy command `npx wrangler deploy`.
2. Create a KV namespace (Workers, KV) and put its id in `wrangler.toml` under `OAUTH_KV`.
3. Variables (`wrangler.toml` `[vars]` or the dashboard): `GOOGLE_CLIENT_ID` (public), `GITHUB_CLIENT_ID`, `ALLOWED_GITHUB_USERNAMES`.
4. Secrets (dashboard, Settings, Variables and Secrets): `AUTH_SECRET` (32+ random characters, signs per-account tokens),
   `DEVICE_TOKEN` (24+ characters, for owner use), `GITHUB_CLIENT_SECRET`. Do not commit secrets.
5. Google: see `../docs/google-sign-in-setup.md` (add `https://<your-worker>/google/callback` as a redirect URI).
   GitHub (optional): create an OAuth app with the callback `https://<your-worker>/callback`.
6. In your AI app add a custom connector with the URL `https://<your-worker>/mcp`, and sign in.
7. In Blendra tap **MCP**, enter `wss://<your-worker>/device`, then **Continue with Google** (or enter the device token), and connect.

Replace the Worker name and Google client ID in `wrangler.toml` and `app/.../AuthClient.kt` / `GoogleSignIn.kt` if you host your own copy.

## Tests

```bash
npm install
npm test              # Node server with a fake app and a real MCP client, plus Google token and device-token tests
npm run test:worker   # smoke test of the Worker in a local workerd (healthz, OAuth protection, Google endpoints, device socket)
```
