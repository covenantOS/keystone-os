import { randomUUID } from "node:crypto";
import WebSocket from "ws";
import type {
  DeviceState,
  GhostDisplayInfo,
  NotificationItem,
  PhoneDriver,
  RecordedSkill,
  UiNode
} from "../types.js";

interface RpcResponse {
  id: string;
  result?: unknown;
  error?: { message: string };
}

/**
 * Connects to the on-device Android Agent Daemon over WebSocket:
 * - Local / Tailscale direct: ws://<phone-tailscale-ip>:8765/rpc
 * - Keystone Reverse Tunnel: wss://<keystone-tunnel-host>/phone/<deviceId>/rpc
 */
export class DaemonWsPhoneDriver implements PhoneDriver {
  readonly name = "daemon-ws";
  private readonly url: string;
  private readonly bearerToken: string | undefined;
  private ws: WebSocket | null = null;
  private pending = new Map<
    string,
    { resolve: (value: unknown) => void; reject: (err: Error) => void }
  >();

  constructor(url: string, bearerToken?: string) {
    this.url = url;
    this.bearerToken = bearerToken;
  }

  private async ensureConnected(): Promise<WebSocket> {
    if (this.ws && this.ws.readyState === WebSocket.OPEN) {
      return this.ws;
    }

    const headers: Record<string, string> = {};
    if (this.bearerToken) {
      headers.Authorization = `Bearer ${this.bearerToken}`;
    }

    const ws = new WebSocket(this.url, { headers });
    this.ws = ws;

    ws.on("message", (data) => {
      try {
        const msg = JSON.parse(data.toString()) as RpcResponse;
        const entry = this.pending.get(msg.id);
        if (!entry) return;
        this.pending.delete(msg.id);
        if (msg.error) {
          entry.reject(new Error(msg.error.message));
        } else {
          entry.resolve(msg.result);
        }
      } catch {
        // Ignore malformed frames
      }
    });

    ws.on("close", () => {
      for (const [, entry] of this.pending) {
        entry.reject(new Error("Connection to Android daemon closed."));
      }
      this.pending.clear();
      this.ws = null;
    });

    await new Promise<void>((resolve, reject) => {
      ws.once("open", () => resolve());
      ws.once("error", (err) => reject(err));
    });

    return ws;
  }

  private async rpc<T>(method: string, params: Record<string, unknown> = {}): Promise<T> {
    const ws = await this.ensureConnected();
    const id = randomUUID();
    return new Promise<T>((resolve, reject) => {
      const timer = setTimeout(() => {
        this.pending.delete(id);
        reject(new Error(`RPC timeout calling "${method}" on Android daemon.`));
      }, 30_000);

      this.pending.set(id, {
        resolve: (value) => {
          clearTimeout(timer);
          resolve(value as T);
        },
        reject: (err) => {
          clearTimeout(timer);
          reject(err);
        }
      });

      ws.send(JSON.stringify({ id, method, params }));
    });
  }

  getDeviceState(): Promise<DeviceState> {
    return this.rpc("device.state");
  }

  getUiTree(displayId?: number): Promise<UiNode[]> {
    return this.rpc("ui.tree", { displayId });
  }

  getScreenshot(displayId?: number): Promise<{ mimeType: string; base64: string }> {
    return this.rpc("ui.screenshot", { displayId });
  }

  listApps(includeSystem = false): Promise<Array<{ packageName: string; label?: string }>> {
    return this.rpc("apps.list", { includeSystem });
  }

  async launchApp(packageName: string, displayId?: number): Promise<void> {
    await this.rpc("apps.launch", { packageName, displayId });
  }

  async tap(target: { ref?: string; x?: number; y?: number; displayId?: number }): Promise<void> {
    await this.rpc("input.tap", target);
  }

  async swipe(params: {
    startX: number;
    startY: number;
    endX: number;
    endY: number;
    durationMs?: number;
    displayId?: number;
  }): Promise<void> {
    await this.rpc("input.swipe", params);
  }

  async typeText(text: string, ref?: string, displayId?: number): Promise<void> {
    await this.rpc("input.typeText", { text, ref, displayId });
  }

  async keyEvent(keycode: string, displayId?: number): Promise<void> {
    await this.rpc("input.keyEvent", { keycode, displayId });
  }

  createGhostDisplay(
    name: string,
    width = 1080,
    height = 2400,
    dpi = 420
  ): Promise<GhostDisplayInfo> {
    return this.rpc("ghost.create", { name, width, height, dpi });
  }

  async destroyGhostDisplay(displayId: number): Promise<void> {
    await this.rpc("ghost.destroy", { displayId });
  }

  listNotifications(): Promise<NotificationItem[]> {
    return this.rpc("notifications.list");
  }

  async replyNotification(id: string, text: string): Promise<void> {
    await this.rpc("notifications.reply", { id, text });
  }

  getClipboard(): Promise<string> {
    return this.rpc("clipboard.get");
  }

  async setClipboard(text: string): Promise<void> {
    await this.rpc("clipboard.set", { text });
  }

  startSkillRecording(name: string): Promise<{ recordingId: string }> {
    return this.rpc("skills.recordStart", { name });
  }

  stopSkillRecording(): Promise<RecordedSkill> {
    return this.rpc("skills.recordStop");
  }
}
