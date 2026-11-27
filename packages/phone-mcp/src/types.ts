export type PolicyDecision = "allow" | "approve" | "deny";

export interface Bounds {
  left: number;
  top: number;
  right: number;
  bottom: number;
  centerX: number;
  centerY: number;
}

export interface UiNode {
  ref: string;
  text: string;
  contentDesc: string;
  resourceId: string;
  className: string;
  packageName: string;
  clickable: boolean;
  editable: boolean;
  scrollable: boolean;
  enabled: boolean;
  bounds: Bounds;
}

export interface DeviceState {
  batteryLevel: number | null;
  charging: boolean | null;
  screenOn: boolean | null;
  foregroundPackage: string | null;
  foregroundActivity: string | null;
  driver: string;
  timestamp: string;
}

export interface NotificationItem {
  id: string;
  packageName: string;
  title: string;
  text: string;
  timestamp: number;
  replyable: boolean;
}

export interface GhostDisplayInfo {
  displayId: number;
  name: string;
  width: number;
  height: number;
  dpi: number;
}

export interface SkillStep {
  index: number;
  action: "launch_app" | "tap" | "type_text" | "swipe" | "key_event";
  packageName?: string;
  selector?: {
    text?: string;
    contentDesc?: string;
    resourceId?: string;
  };
  value?: string;
}

export interface RecordedSkill {
  id: string;
  name: string;
  createdAt: string;
  steps: SkillStep[];
}

export interface ActionReceipt {
  id: string;
  timestamp: string;
  tool: string;
  targetPackage: string | null;
  decision: PolicyDecision;
  reason: string;
  args: Record<string, unknown>;
  ok: boolean;
  error?: string;
}

export interface PhoneDriver {
  readonly name: string;
  getDeviceState(): Promise<DeviceState>;
  getUiTree(displayId?: number): Promise<UiNode[]>;
  getScreenshot(displayId?: number): Promise<{ mimeType: string; base64: string }>;
  listApps(includeSystem?: boolean): Promise<Array<{ packageName: string; label?: string }>>;
  launchApp(packageName: string, displayId?: number): Promise<void>;
  tap(target: { ref?: string; x?: number; y?: number; displayId?: number }): Promise<void>;
  swipe(params: {
    startX: number;
    startY: number;
    endX: number;
    endY: number;
    durationMs?: number;
    displayId?: number;
  }): Promise<void>;
  typeText(text: string, ref?: string, displayId?: number): Promise<void>;
  keyEvent(keycode: string, displayId?: number): Promise<void>;
  createGhostDisplay(name: string, width?: number, height?: number, dpi?: number): Promise<GhostDisplayInfo>;
  destroyGhostDisplay(displayId: number): Promise<void>;
  listNotifications(): Promise<NotificationItem[]>;
  replyNotification(id: string, text: string): Promise<void>;
  getClipboard(): Promise<string>;
  setClipboard(text: string): Promise<void>;
  startSkillRecording(name: string): Promise<{ recordingId: string }>;
  stopSkillRecording(): Promise<RecordedSkill>;
}
