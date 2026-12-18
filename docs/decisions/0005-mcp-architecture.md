# 0005 - MCP architecture (Cloudflare Workers relay)

## Status
Accepted. Implemented: command validation and execution in the app (`app/.../mcp`) and the relay server
(`mcp-server`, tested end to end with a fake app, on Node and on a local workerd). Not built yet: the WebSocket client, pairing screen and
delete confirmation dialog in the app.

## Context
Claude should be able to model through MCP. The server needs a public HTTPS address, and the phone must
not accept inbound connections.

Hosting options considered:
- **Vercel**: serverless, no WebSocket and no shared memory; a relay would need long-polling plus Redis and
  adds 1-2 s per command.
- **Fly.io** and **Render**: normal long-lived Node processes, but both ask for a credit card, which the project
  owner does not have.
- **Cloudflare Workers + Durable Objects**: free plan, no card, WebSocket support, no idle sleep. Chosen.

## Decision
1. **Server**: TypeScript. A Worker routes requests; one Durable Object (`DeviceRelay`) holds the app's
   WebSocket (hibernation API) and matches commands with results, so every request reaches the same
   connection. The tool code (`tools.ts`) is shared with a plain Node server (`index.ts`, Dockerfile) used for
   local development and tests.
2. **Claude side**: MCP Streamable HTTP at `/mcp`, stateless, `Authorization: Bearer MCP_TOKEN`.
3. **App side**: the app opens an authenticated outbound WebSocket to `/device` (`Bearer DEVICE_TOKEN`).
   Nothing listens on the phone. One app at a time; a new connection replaces the old one and cancels
   its pending commands. The app sends the text `ping` (auto-answered with `pong` without waking the object) to keep the link alive.
4. **Two separate secrets**, each at least 24 characters; the server refuses to start otherwise. The MCP
   token cannot open the device socket and vice versa.
5. **Tools** (allow-list): `create_object`, `transform_object`, `delete_object`, `inspect_scene`,
   `export_scene`, `set_material`, `rename_object`, `set_visibility`, `duplicate_object`, `select_object`,
   `set_camera`, `undo`, `redo`, `screenshot`. Materials are colour (`#RRGGBB`), roughness and metallic.
   `screenshot` captures the viewport with `PixelCopy` (JPEG, at most 1024 px wide, 1.5 MB) so Claude can
   see what the user sees; it is returned as an MCP image. Image textures need UV coordinates on the meshes
   and are not implemented yet.

## Wire protocol
```
server -> app : {"type":"command","id":"<uuid>","tool":"create_object","args":{...}}
app -> server : {"type":"result","id":"<uuid>","ok":true,"result":{...}}
                {"type":"result","id":"<uuid>","ok":false,"error":"..."}
```
Timeouts: 15 s per command, 60 s for `delete_object` (the user has to confirm on the phone).

## Safety rules (from the project spec)
- Claude never accesses device files and never executes commands. The command set is closed
  (`mcp/Command.kt`, `mcp-server/src/tools.ts`); both sides reject unknown tools, unknown arguments and
  out-of-range values.
- Destructive commands (`delete_object`) are not executed until the user accepts a dialog on the device.
- Remote edits go through the normal undo history, so the user can always undo them.
- Limits: 500 objects, 100 character names, 16 KB requests, 2 MB exports.
- The relay is a transport only. The app validates again and does not trust the relay.
