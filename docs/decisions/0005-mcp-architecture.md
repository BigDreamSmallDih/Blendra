# 0005 - MCP architecture (Fly.io relay)

## Status
Accepted. Implemented: command validation and execution in the app (`app/.../mcp`) and the relay server
(`mcp-server`, tested end to end with a fake app). Not built yet: the WebSocket client, pairing screen and
delete confirmation dialog in the app.

## Context
Claude should be able to model through MCP. The server needs a public HTTPS address, and the phone must
not accept inbound connections.

Vercel was considered first. Its functions are serverless: no WebSocket and no shared memory, so a
relay there would need long-polling plus Redis and adds 1-2 s of latency per command. The project owner
chose Fly.io instead, which runs a normal long-lived Node process.

## Decision
1. **Server**: TypeScript on Node 22 in a Docker image, one machine on Fly.io (`mcp-server/fly.toml`).
   Exactly one machine, because the link to the app is one in-memory WebSocket.
2. **Claude side**: MCP Streamable HTTP at `/mcp`, stateless, `Authorization: Bearer MCP_TOKEN`.
3. **App side**: the app opens an authenticated outbound WebSocket to `/device` (`Bearer DEVICE_TOKEN`).
   Nothing listens on the phone. One app at a time; a new connection replaces the old one and cancels
   its pending commands. Ping every 20 s to detect dead links.
4. **Two separate secrets**, each at least 24 characters; the server refuses to start otherwise. The MCP
   token cannot open the device socket and vice versa.
5. **Tools** (allow-list): `create_object`, `transform_object`, `delete_object`, `inspect_scene`,
   `export_scene`. `set_material` is added when objects have editable materials; it is not faked now.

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
