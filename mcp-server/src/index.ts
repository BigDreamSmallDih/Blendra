import { createApp, loadConfig } from "./server.js";

const config = loadConfig(process.env);
const port = Number(process.env.PORT ?? 8080);
const { server } = createApp(config);
server.listen(port, "0.0.0.0", () => {
  console.log(`Blendra MCP server listening on :${port}`);
});
