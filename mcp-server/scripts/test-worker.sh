#!/usr/bin/env bash
# Smoke-tests the Cloudflare Worker in a local workerd (`wrangler dev`): /mcp is OAuth-protected, so tool tests run on Node.
set -euo pipefail
cd "$(dirname "$0")/.."
M=$(printf 'm%.0s' {1..32}); D=$(printf 'd%.0s' {1..32})
npx wrangler dev --port 8787 --ip 127.0.0.1 --var "MCP_TOKEN:$M" --var "DEVICE_TOKEN:$D" --var "AUTH_SECRET:$(printf "a%.0s" {1..32})" > /tmp/wrangler-dev.log 2>&1 &
PID=$!
trap 'kill $PID 2>/dev/null || true; pkill -f workerd 2>/dev/null || true' EXIT
for _ in $(seq 1 60); do curl -sf http://127.0.0.1:8787/healthz >/dev/null && break; sleep 1; done
curl -sf http://127.0.0.1:8787/healthz >/dev/null || { cat /tmp/wrangler-dev.log; exit 1; }
WORKER_BASE=127.0.0.1:8787 timeout 90 node --import tsx --test test/worker-smoke.test.ts
