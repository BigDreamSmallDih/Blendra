# 0005 - MCP architecture (Vercel relay)

## Status
Accepted. Slice 1 (command validation and execution inside the app) is implemented. The relay and the
network link in the app are not built yet.

## Context
Claude should be able to model through MCP. The server is hosted on Vercel (`*.vercel.app`).
The original plan was an authenticated outbound WebSocket from the app to the server.
Vercel functions are serverless: they cannot hold WebSocket connections or keep state in memory between
requests. So a WebSocket relay cannot live on Vercel.

## Decision
1. **MCP server**: TypeScript, Streamable HTTP, stateless, deployed as a Vercel function.
2. **Device link**: the app opens an outbound HTTPS connection to the relay and **long-polls** for commands
   (`GET /api/device/poll`), then posts results (`POST /api/device/result`). No inbound port on the phone.
3. **Shared state**: Vercel functions share nothing, so the command queue and results sit in Redis
   (Upstash, from the Vercel Marketplace). An MCP tool call enqueues a command, then waits for its result
   (bounded wait, then a clear "device not responding" error).
4. **Pairing / auth**: the app shows a pairing token the user copies into the MCP client configuration.
   Every relay endpoint requires it. Tokens can be rotated from the app.
5. **Tools** (allow-list): `create_object`, `delete_object`, `transform_object`, `inspect_scene`,
   `export_scene`. `set_material` is added when objects have editable materials; it is not faked now.

## Safety rules (from the project spec)
- Claude never accesses device files and never executes commands. The command set is closed
  (`mcp/Command.kt`); `CommandParser` rejects unknown tools and unknown arguments and every out-of-range value.
- Destructive commands (`delete_object`) are not executed until the user accepts a dialog on the device.
- Remote edits go through the normal undo history, so the user can always undo them.
- Limits: 500 objects, 100 character names, 16 KB requests, 2 MB exports.
- The relay is a transport only. Validation happens in the app, which does not trust the relay.
