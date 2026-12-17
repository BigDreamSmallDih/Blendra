# Blendra MCP server

Relay between an MCP client (Claude) and the Blendra Android app.

```
Claude --HTTPS /mcp (Bearer MCP_TOKEN)--> relay <--WebSocket /device (Bearer DEVICE_TOKEN)-- Blendra app
```

- `/mcp`: Streamable HTTP MCP endpoint, stateless. Tools: `create_object`, `transform_object`,
  `delete_object` (the user confirms on the phone), `inspect_scene`, `export_scene`.
- `/device`: the app opens this WebSocket outbound. One app at a time; a new connection replaces the old one.
  The app may send the text `ping` to keep the link alive (answered with `pong`).
- `/healthz`: open health check.
- There is no tool for files or commands. Arguments are validated here and again in the app.
- Two different secrets of at least 24 characters are required: `MCP_TOKEN` and `DEVICE_TOKEN`.

Two entry points share the same tools:

| Entry | File | Use |
|---|---|---|
| Cloudflare Workers + Durable Object | `src/worker.ts`, `wrangler.toml` | Production: free plan, no credit card, never sleeps |
| Node server | `src/index.ts`, `Dockerfile` | Local development, or any host that runs Docker |

## Tests

```bash
npm ci
npm test              # Node server, with a fake app and a real MCP client
npm run test:worker   # the same tests against the Worker in a local workerd
```

## Deploy on Cloudflare (free, no card)

Option A, from the browser (works from a phone):
1. Create a free account at dash.cloudflare.com.
2. Workers & Pages -> Create -> import the GitHub repository `Blendra`, branch `main`,
   root directory `mcp-server`. Build command empty, deploy command `npx wrangler deploy`.
3. In the Worker's Settings -> Variables and Secrets add two **secrets**: `MCP_TOKEN` and `DEVICE_TOKEN`
   (two different random strings, 24+ characters each; keep a copy).
4. Open `https://<worker>.<account>.workers.dev/healthz`; it should answer `{"ok":true}`.

Option B, from a computer with Node:
```bash
cd mcp-server && npm ci
npx wrangler login
npx wrangler secret put MCP_TOKEN
npx wrangler secret put DEVICE_TOKEN
npm run deploy
```

Then add the server to the MCP client with URL `https://<worker>.<account>.workers.dev/mcp` and the header
`Authorization: Bearer <MCP_TOKEN>`. The app gets `wss://<worker>.<account>.workers.dev/device` and `DEVICE_TOKEN`.
