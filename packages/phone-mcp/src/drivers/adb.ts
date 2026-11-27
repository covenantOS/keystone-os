import { execFile } from "node:child_process";
import { promisify } from "node:util";
import type {
  Bounds,
  DeviceState,
  GhostDisplayInfo,
  NotificationItem,
  PhoneDriver,
  RecordedSkill,
  UiNode
} from "../types.js";

const execFileAsync = promisify(execFile);

export function parseBounds(raw: string): Bounds | null {
  const match = raw.match(/\[(\d+),(\d+)\]\[(\d+),(\d+)\]/);
  if (!match) return null;
  const left = Number(match[1]);
  const top = Number(match[2]);
  const right = Number(match[3]);
  const bottom = Number(match[4]);
  return {
    left,
    top,
    right,
    bottom,
    centerX: Math.round((left + right) / 2),
    centerY: Math.round((top + bottom) / 2)
  };
}

function readXmlAttr(tag: string, name: string): string {
  const regex = new RegExp(`${name}="([^"]*)"`);
  const match = tag.match(regex);
  return match ? match[1] : "";
}

export function parseUiAutomatorXml(xml: string): UiNode[] {
  const nodes: UiNode[] = [];
  const nodeRegex = /<node\s+([^>]+?)\/?>/g;
  let match: RegExpExecArray | null;
  let index = 1;

  while ((match = nodeRegex.exec(xml)) !== null) {
    const attrs = match[1];
    const bounds = parseBounds(readXmlAttr(attrs, "bounds"));
    if (!bounds) continue;

    const text = readXmlAttr(attrs, "text");
    const contentDesc = readXmlAttr(attrs, "content-desc");
    const resourceId = readXmlAttr(attrs, "resource-id");
    const className = readXmlAttr(attrs, "class");
    const packageName = readXmlAttr(attrs, "package");
    const clickable = readXmlAttr(attrs, "clickable") === "true";
    const editable =
      className.includes("EditText") || readXmlAttr(attrs, "focusable") === "true";
    const scrollable = readXmlAttr(attrs, "scrollable") === "true";
    const enabled = readXmlAttr(attrs, "enabled") !== "false";

    // Filter out pure layout containers with no label and no interactivity
    if (!text && !contentDesc && !clickable && !scrollable) {
      continue;
    }

    nodes.push({
      ref: `e${index++}`,
      text,
      contentDesc,
      resourceId,
      className,
      packageName,
      clickable,
      editable,
      scrollable,
      enabled,
      bounds
    });
  }

  return nodes;
}

const KEYCODE_MAP: Record<string, string> = {
  HOME: "KEYCODE_HOME",
  BACK: "KEYCODE_BACK",
  ENTER: "KEYCODE_ENTER",
  RECENTS: "KEYCODE_APP_SWITCH",
  POWER: "KEYCODE_POWER",
  VOLUME_UP: "KEYCODE_VOLUME_UP",
  VOLUME_DOWN: "KEYCODE_VOLUME_DOWN",
  DELETE: "KEYCODE_DEL",
  TAB: "KEYCODE_TAB"
};

export class AdbPhoneDriver implements PhoneDriver {
  readonly name = "adb";
  private readonly serial: string | undefined;
  private lastUiTree: Map<string, UiNode> = new Map();

  constructor(serial?: string) {
    this.serial = serial;
  }

  private async adb(args: string[]): Promise<string> {
    const fullArgs = this.serial ? ["-s", this.serial, ...args] : args;
    const { stdout } = await execFileAsync("adb", fullArgs, {
      maxBuffer: 20 * 1024 * 1024
    });
    return stdout;
  }

  private async shell(command: string): Promise<string> {
    return this.adb(["shell", command]);
  }

  async getDeviceState(): Promise<DeviceState> {
    const [batteryOut, focusOut] = await Promise.all([
      this.shell("dumpsys battery").catch(() => ""),
      this.shell("dumpsys window | grep -E 'mCurrentFocus|mFocusedApp'").catch(() => "")
    ]);

    const levelMatch = batteryOut.match(/level:\s*(\d+)/);
    const poweredMatch = batteryOut.match(/(AC|USB|Wireless) powered:\s*true/);
    const focusMatch = focusOut.match(/([a-zA-Z0-9._]+)\/([a-zA-Z0-9._$]+)/);

    return {
      batteryLevel: levelMatch ? Number(levelMatch[1]) : null,
      charging: batteryOut ? Boolean(poweredMatch) : null,
      screenOn: focusOut.length > 0 ? !focusOut.includes("mCurrentFocus=null") : null,
      foregroundPackage: focusMatch ? focusMatch[1] : null,
      foregroundActivity: focusMatch ? focusMatch[2] : null,
      driver: this.name,
      timestamp: new Date().toISOString()
    };
  }

  async getUiTree(): Promise<UiNode[]> {
    await this.shell("uiautomator dump /sdcard/window_dump.xml");
    const xml = await this.shell("cat /sdcard/window_dump.xml");
    const nodes = parseUiAutomatorXml(xml);
    this.lastUiTree = new Map(nodes.map((n) => [n.ref, n]));
    return nodes;
  }

  async getScreenshot(): Promise<{ mimeType: string; base64: string }> {
    const fullArgs = this.serial
      ? ["-s", this.serial, "exec-out", "screencap", "-p"]
      : ["exec-out", "screencap", "-p"];
    const { stdout } = await execFileAsync("adb", fullArgs, {
      encoding: "buffer",
      maxBuffer: 25 * 1024 * 1024
    });
    return {
      mimeType: "image/png",
      base64: Buffer.from(stdout).toString("base64")
    };
  }

  async listApps(includeSystem = false): Promise<Array<{ packageName: string }>> {
    const flag = includeSystem ? "" : "-3";
    const out = await this.shell(`pm list packages ${flag}`);
    return out
      .split("\n")
      .map((line) => line.trim().replace(/^package:/, ""))
      .filter(Boolean)
      .map((packageName) => ({ packageName }));
  }

  async launchApp(packageName: string, displayId?: number): Promise<void> {
    if (displayId !== undefined) {
      await this.shell(
        `cmd activity start-activity --display ${displayId} -p ${packageName}`
      );
      return;
    }
    await this.shell(`monkey -p ${packageName} -c android.intent.category.LAUNCHER 1`);
  }

  async tap(target: { ref?: string; x?: number; y?: number; displayId?: number }): Promise<void> {
    let x = target.x;
    let y = target.y;
    if (target.ref) {
      const node = this.lastUiTree.get(target.ref);
      if (!node) {
        throw new Error(`Unknown element ref "${target.ref}". Call phone_ui_tree first.`);
      }
      x = node.bounds.centerX;
      y = node.bounds.centerY;
    }
    if (x === undefined || y === undefined) {
      throw new Error("Either ref or both x and y must be provided.");
    }
    const displayFlag = target.displayId !== undefined ? `-d ${target.displayId} ` : "";
    await this.shell(`input ${displayFlag}tap ${Math.round(x)} ${Math.round(y)}`);
  }

  async swipe(params: {
    startX: number;
    startY: number;
    endX: number;
    endY: number;
    durationMs?: number;
    displayId?: number;
  }): Promise<void> {
    const duration = params.durationMs ?? 300;
    const displayFlag = params.displayId !== undefined ? `-d ${params.displayId} ` : "";
    await this.shell(
      `input ${displayFlag}swipe ${Math.round(params.startX)} ${Math.round(params.startY)} ${Math.round(params.endX)} ${Math.round(params.endY)} ${Math.round(duration)}`
    );
  }

  async typeText(text: string, ref?: string, displayId?: number): Promise<void> {
    if (ref) {
      await this.tap({ ref, displayId });
    }
    const escaped = text.replace(/ /g, "%s").replace(/(["'\\$&|;<>()`])/g, "\\$1");
    const displayFlag = displayId !== undefined ? `-d ${displayId} ` : "";
    await this.shell(`input ${displayFlag}text "${escaped}"`);
  }

  async keyEvent(keycode: string, displayId?: number): Promise<void> {
    const mapped = KEYCODE_MAP[keycode.toUpperCase()] ?? keycode;
    const displayFlag = displayId !== undefined ? `-d ${displayId} ` : "";
    await this.shell(`input ${displayFlag}keyevent ${mapped}`);
  }

  async createGhostDisplay(): Promise<GhostDisplayInfo> {
    throw new Error(
      "Ghost Display requires the on-device Android daemon (PHONE_DRIVER=daemon-ws)."
    );
  }

  async destroyGhostDisplay(): Promise<void> {
    throw new Error(
      "Ghost Display requires the on-device Android daemon (PHONE_DRIVER=daemon-ws)."
    );
  }

  async listNotifications(): Promise<NotificationItem[]> {
    throw new Error(
      "Structured notification access requires the on-device Android daemon (PHONE_DRIVER=daemon-ws)."
    );
  }

  async replyNotification(): Promise<void> {
    throw new Error(
      "Inline notification replies require the on-device Android daemon (PHONE_DRIVER=daemon-ws)."
    );
  }

  async getClipboard(): Promise<string> {
    throw new Error(
      "Clipboard access requires the on-device Android daemon (PHONE_DRIVER=daemon-ws)."
    );
  }

  async setClipboard(): Promise<void> {
    throw new Error(
      "Clipboard access requires the on-device Android daemon (PHONE_DRIVER=daemon-ws)."
    );
  }

  async startSkillRecording(): Promise<{ recordingId: string }> {
    throw new Error(
      "Show It Once skill recording requires the on-device Android daemon (PHONE_DRIVER=daemon-ws)."
    );
  }

  async stopSkillRecording(): Promise<RecordedSkill> {
    throw new Error(
      "Show It Once skill recording requires the on-device Android daemon (PHONE_DRIVER=daemon-ws)."
    );
  }
}
