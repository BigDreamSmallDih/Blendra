import { randomUUID } from "node:crypto";
import type { WebSocket } from "ws";

/** Anything that can deliver a command to the app and return its answer. */
export interface DeviceCaller {
  call(tool: string, args: unknown, timeoutMs: number): Promise<unknown>;
}

/** Raised when a command cannot be delivered or answered; the message is safe to show to the client. */
export class DeviceError extends Error {}

interface Pending {
  resolve: (value: unknown) => void;
  reject: (error: Error) => void;
  timer: NodeJS.Timeout;
}

/**
 * The single connection to the Blendra app.
 *
 * Wire protocol (JSON text frames):
 *   server -> app : {"type":"command","id":"<uuid>","tool":"create_object","args":{...}}
 *   app -> server : {"type":"result","id":"<uuid>","ok":true,"result":{...}}
 *                   {"type":"result","id":"<uuid>","ok":false,"error":"..."}
 * The app validates every command again; the relay is only a transport.
 * Only one app is connected at a time: a new connection replaces the old one.
 */
export class DeviceHub implements DeviceCaller {
  private socket: WebSocket | null = null;
  private pending = new Map<string, Pending>();

  get connected(): boolean {
    return this.socket !== null && this.socket.readyState === 1;
  }

  attach(ws: WebSocket): void {
    const old = this.socket;
    this.socket = ws;
    if (old && old !== ws) {
      this.failAll("the app connected again from somewhere else");
      old.close(4000, "replaced");
    }
    ws.on("message", (data, isBinary) => {
      if (isBinary) return;
      this.onMessage(data.toString("utf8"));
    });
    ws.on("close", () => {
      if (this.socket === ws) {
        this.socket = null;
        this.failAll("the app disconnected");
      }
    });
    ws.on("error", () => ws.close());
  }

  /** Sends a command and waits for the app's answer. Rejects with [DeviceError]. */
  call(tool: string, args: unknown, timeoutMs: number): Promise<unknown> {
    const ws = this.socket;
    if (!ws || ws.readyState !== 1) {
      return Promise.reject(
        new DeviceError("The Blendra app is not connected. Open the app and turn on the connection."),
      );
    }
    const id = randomUUID();
    return new Promise<unknown>((resolve, reject) => {
      const timer = setTimeout(() => {
        this.pending.delete(id);
        reject(new DeviceError("The Blendra app did not answer in time."));
      }, timeoutMs);
      this.pending.set(id, { resolve, reject, timer });
      ws.send(JSON.stringify({ type: "command", id, tool, args }), (err) => {
        if (err) this.settle(id)?.reject(new DeviceError("Could not send the command to the app."));
      });
    });
  }

  private settle(id: string): Pending | undefined {
    const p = this.pending.get(id);
    if (!p) return undefined;
    clearTimeout(p.timer);
    this.pending.delete(id);
    return p;
  }

  private failAll(reason: string): void {
    for (const id of [...this.pending.keys()]) this.settle(id)?.reject(new DeviceError(`Command cancelled: ${reason}.`));
  }

  private onMessage(text: string): void {
    let msg: unknown;
    try {
      msg = JSON.parse(text);
    } catch {
      return;
    }
    if (typeof msg !== "object" || msg === null) return;
    const m = msg as Record<string, unknown>;
    if (m.type !== "result" || typeof m.id !== "string") return;
    const p = this.settle(m.id);
    if (!p) return; // unknown or already timed out
    if (m.ok === true) p.resolve(m.result);
    else p.reject(new DeviceError(typeof m.error === "string" ? m.error.slice(0, 500) : "The app rejected the command."));
  }
}
