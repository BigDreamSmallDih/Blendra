# Blendra MCP server

Relay between an MCP client (Claude) and the Blendra Android app.

```
Claude --HTTPS /mcp (Bearer MCP_TOKEN)--> this server <--WebSocket /device (Bearer DEVICE_TOKEN)-- Blendra app
```

- `/mcp`: Streamable HTTP MCP endpoint, stateless. Tools: `create_object`, `transform_object`,
  `delete_object` (the user confirms on the phone), `inspect_scene`, `export_scene`.
- `/device`: the app opens this WebSocket outbound. One app at a time; a new connection replaces the old one.
- `/healthz`: open health check.
- There is no tool for files or commands. Arguments are validated here and again in the app.
- Two different secrets of at least 24 characters are required: `MCP_TOKEN` and `DEVICE_TOKEN`.
  The server refuses to start without them.

## Run locally

```bash
npm ci
npm test
MCP_TOKEN=$(openssl rand -hex 24) DEVICE_TOKEN=$(openssl rand -hex 24) npm run build && npm start
```

## Deploy on Fly.io

Needs [flyctl](https://fly.io/docs/flyctl/install/) and a Fly account (a card may be required).

```bash
cd mcp-server
# 1. Pick a unique app name: edit `app = "..."` in fly.toml, then
fly apps create <your-app-name>
# 2. Secrets (keep a copy: you need both values later)
MCP_TOKEN=$(openssl rand -hex 24); DEVICE_TOKEN=$(openssl rand -hex 24)
fly secrets set MCP_TOKEN=$MCP_TOKEN DEVICE_TOKEN=$DEVICE_TOKEN
echo "MCP_TOKEN=$MCP_TOKEN"; echo "DEVICE_TOKEN=$DEVICE_TOKEN"
# 3. Deploy a single machine
fly deploy --ha=false
curl https://<your-app-name>.fly.dev/healthz
```

Then add the server to the MCP client with URL `https://<your-app-name>.fly.dev/mcp` and the header
`Authorization: Bearer <MCP_TOKEN>`. The app gets `wss://<your-app-name>.fly.dev/device` and `DEVICE_TOKEN`.
