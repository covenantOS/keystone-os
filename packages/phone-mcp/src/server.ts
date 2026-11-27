import { McpServer } from "@modelcontextprotocol/sdk/server/mcp.js";
import { z } from "zod";
import { PolicyFirewall } from "./policy.js";
import { ReceiptLogger } from "./receipts.js";
import type { PhoneDriver } from "./types.js";

export interface CreateServerOptions {
  driver: PhoneDriver;
  firewall?: PolicyFirewall;
  receipts?: ReceiptLogger;
}

export function createPhoneMcpServer(options: CreateServerOptions): McpServer {
  const { driver } = options;
  const firewall = options.firewall ?? new PolicyFirewall();
  const receipts = options.receipts ?? new ReceiptLogger();

  const server = new McpServer({
    name: "keystoneos-phone",
    version: "0.1.0"
  });

  async function guarded<T>(
    tool: string,
    args: Record<string, unknown>,
    opts: { targetPackage?: string | null; targetLabel?: string | null; approvedByUser?: boolean },
    fn: () => Promise<T>
  ): Promise<{ content: Array<{ type: "text"; text: string }>; isError?: boolean }> {
    const evalResult = firewall.evaluate({
      tool,
      targetPackage: opts.targetPackage,
      targetLabel: opts.targetLabel,
      approvedByUser: opts.approvedByUser
    });

    if (evalResult.decision === "deny") {
      await receipts.record({
        tool,
        targetPackage: opts.targetPackage ?? null,
        decision: "deny",
        reason: evalResult.reason,
        args,
        ok: false,
        error: evalResult.reason
      });
      return {
        isError: true,
        content: [{ type: "text", text: `BLOCKED BY FIREWALL: ${evalResult.reason}` }]
      };
    }

    if (evalResult.decision === "approve") {
      await receipts.record({
        tool,
        targetPackage: opts.targetPackage ?? null,
        decision: "approve",
        reason: evalResult.reason,
        args,
        ok: false,
        error: "Pending user approval"
      });
      return {
        isError: true,
        content: [
          {
            type: "text",
            text: `APPROVAL REQUIRED: ${evalResult.reason} Re-run with approvedByUser=true after user confirms on the Fluid Pill.`
          }
        ]
      };
    }

    try {
      const result = await fn();
      await receipts.record({
        tool,
        targetPackage: opts.targetPackage ?? null,
        decision: "allow",
        reason: evalResult.reason,
        args,
        ok: true
      });
      return {
        content: [{ type: "text", text: JSON.stringify(result, null, 2) }]
      };
    } catch (err) {
      const message = err instanceof Error ? err.message : String(err);
      await receipts.record({
        tool,
        targetPackage: opts.targetPackage ?? null,
        decision: "allow",
        reason: evalResult.reason,
        args,
        ok: false,
        error: message
      });
      return {
        isError: true,
        content: [{ type: "text", text: `ERROR: ${message}` }]
      };
    }
  }

  server.tool("phone_device_state", "Read battery, screen, and foreground app state.", {}, () =>
    guarded("phone_device_state", {}, {}, () => driver.getDeviceState())
  );

  server.tool(
    "phone_ui_tree",
    "Read the semantic Accessibility UI tree for the active display or a Ghost Display.",
    { displayId: z.number().int().optional() },
    async ({ displayId }) => {
      const state = await driver.getDeviceState().catch(() => null);
      return guarded(
        "phone_ui_tree",
        { displayId },
        { targetPackage: state?.foregroundPackage },
        () => driver.getUiTree(displayId)
      );
    }
  );

  server.tool(
    "phone_screenshot",
    "Capture a PNG screenshot of the main display or a Ghost Display.",
    { displayId: z.number().int().optional() },
    async ({ displayId }) => {
      const state = await driver.getDeviceState().catch(() => null);
      return guarded(
        "phone_screenshot",
        { displayId },
        { targetPackage: state?.foregroundPackage },
        () => driver.getScreenshot(displayId)
      );
    }
  );

  server.tool(
    "phone_list_apps",
    "List installed Android apps.",
    { includeSystem: z.boolean().optional() },
    ({ includeSystem }) =>
      guarded("phone_list_apps", { includeSystem }, {}, () => driver.listApps(includeSystem))
  );

  server.tool(
    "phone_launch_app",
    "Launch an app by package name, optionally on an off-screen Ghost Display.",
    {
      packageName: z.string(),
      displayId: z.number().int().optional()
    },
    ({ packageName, displayId }) =>
      guarded("phone_launch_app", { packageName, displayId }, { targetPackage: packageName }, () =>
        driver.launchApp(packageName, displayId).then(() => ({ launched: packageName, displayId }))
      )
  );

  server.tool(
    "phone_tap",
    "Tap a UI element by semantic ref (from phone_ui_tree) or (x, y) coordinates.",
    {
      ref: z.string().optional(),
      x: z.number().optional(),
      y: z.number().optional(),
      label: z.string().optional(),
      displayId: z.number().int().optional(),
      approvedByUser: z.boolean().optional()
    },
    async (args) => {
      const state = await driver.getDeviceState().catch(() => null);
      return guarded(
        "phone_tap",
        args,
        {
          targetPackage: state?.foregroundPackage,
          targetLabel: args.label,
          approvedByUser: args.approvedByUser
        },
        () => driver.tap(args).then(() => ({ tapped: args.ref ?? [args.x, args.y] }))
      );
    }
  );

  server.tool(
    "phone_swipe",
    "Perform a swipe gesture on the main display or a Ghost Display.",
    {
      startX: z.number(),
      startY: z.number(),
      endX: z.number(),
      endY: z.number(),
      durationMs: z.number().int().optional(),
      displayId: z.number().int().optional()
    },
    (args) =>
      guarded("phone_swipe", args, {}, () => driver.swipe(args).then(() => ({ swiped: true })))
  );

  server.tool(
    "phone_type_text",
    "Type text into the focused input or a target element ref.",
    {
      text: z.string(),
      ref: z.string().optional(),
      displayId: z.number().int().optional()
    },
    async ({ text, ref, displayId }) => {
      const state = await driver.getDeviceState().catch(() => null);
      return guarded(
        "phone_type_text",
        { text, ref, displayId },
        { targetPackage: state?.foregroundPackage },
        () => driver.typeText(text, ref, displayId).then(() => ({ typed: true }))
      );
    }
  );

  server.tool(
    "phone_key_event",
    "Send an Android key event (HOME, BACK, ENTER, RECENTS, etc.).",
    {
      keycode: z.string(),
      displayId: z.number().int().optional()
    },
    ({ keycode, displayId }) =>
      guarded("phone_key_event", { keycode, displayId }, {}, () =>
        driver.keyEvent(keycode, displayId).then(() => ({ keycode }))
      )
  );

  server.tool(
    "phone_ghost_create",
    "Create an invisible off-screen VirtualDisplay (Ghost Display) for background agent execution.",
    {
      name: z.string().default("agent-ghost"),
      width: z.number().int().default(1080),
      height: z.number().int().default(2400),
      dpi: z.number().int().default(420)
    },
    ({ name, width, height, dpi }) =>
      guarded("phone_ghost_create", { name, width, height, dpi }, {}, () =>
        driver.createGhostDisplay(name, width, height, dpi)
      )
  );

  server.tool(
    "phone_ghost_destroy",
    "Destroy a Ghost Display by displayId.",
    { displayId: z.number().int() },
    ({ displayId }) =>
      guarded("phone_ghost_destroy", { displayId }, {}, () =>
        driver.destroyGhostDisplay(displayId).then(() => ({ destroyed: displayId }))
      )
  );

  server.tool(
    "phone_notifications_list",
    "List active notifications (automatically redacts packages blocked by the firewall).",
    {},
    () =>
      guarded("phone_notifications_list", {}, {}, async () => {
        const items = await driver.listNotifications();
        return items.filter((item) => !firewall.isPackageDenied(item.packageName));
      })
  );

  server.tool(
    "phone_notifications_reply",
    "Send an inline reply to a replyable notification (requires user approval).",
    {
      id: z.string(),
      text: z.string(),
      approvedByUser: z.boolean().optional()
    },
    ({ id, text, approvedByUser }) =>
      guarded(
        "phone_notifications_reply",
        { id, text },
        { approvedByUser },
        () => driver.replyNotification(id, text).then(() => ({ replied: id }))
      )
  );

  server.tool(
    "phone_clipboard_get",
    "Read the current device clipboard (requires user approval).",
    { approvedByUser: z.boolean().optional() },
    ({ approvedByUser }) =>
      guarded("phone_clipboard_get", {}, { approvedByUser }, () => driver.getClipboard())
  );

  server.tool(
    "phone_clipboard_set",
    "Set the device clipboard text.",
    { text: z.string() },
    ({ text }) =>
      guarded("phone_clipboard_set", { text }, {}, () =>
        driver.setClipboard(text).then(() => ({ updated: true }))
      )
  );

  server.tool(
    "phone_skill_record_start",
    "Start a 'Show It Once' recording of user interactions to compile a reusable Skill.",
    { name: z.string() },
    ({ name }) =>
      guarded("phone_skill_record_start", { name }, {}, () => driver.startSkillRecording(name))
  );

  server.tool(
    "phone_skill_record_stop",
    "Stop recording and return the compiled portable Skill JSON.",
    {},
    () => guarded("phone_skill_record_stop", {}, {}, () => driver.stopSkillRecording())
  );

  server.tool(
    "phone_receipts_list",
    "List recent immutable Action Receipts for audit and transparency.",
    { limit: z.number().int().min(1).max(100).default(25) },
    async ({ limit }) => ({
      content: [{ type: "text", text: JSON.stringify(await receipts.list(limit), null, 2) }]
    })
  );

  return server;
}
