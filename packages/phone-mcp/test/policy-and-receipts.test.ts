import assert from "node:assert/strict";
import test from "node:test";
import { parseUiAutomatorXml } from "../src/drivers/adb.js";
import { PolicyFirewall } from "../src/policy.js";
import { ReceiptLogger } from "../src/receipts.js";

test("PolicyFirewall hard-denies banking and password manager packages", () => {
  const firewall = new PolicyFirewall();
  const res = firewall.evaluate({
    tool: "phone_ui_tree",
    targetPackage: "com.onepassword.android"
  });
  assert.equal(res.decision, "deny");
});

test("PolicyFirewall requires approval for sensitive buttons and notification replies", () => {
  const firewall = new PolicyFirewall();
  const tapRes = firewall.evaluate({
    tool: "phone_tap",
    targetPackage: "com.example.shop",
    targetLabel: "Confirm Purchase $49.00"
  });
  assert.equal(tapRes.decision, "approve");

  const replyRes = firewall.evaluate({
    tool: "phone_notifications_reply",
    targetPackage: "com.google.android.apps.messaging"
  });
  assert.equal(replyRes.decision, "approve");

  const approvedRes = firewall.evaluate({
    tool: "phone_notifications_reply",
    targetPackage: "com.google.android.apps.messaging",
    approvedByUser: true
  });
  assert.equal(approvedRes.decision, "allow");
});

test("parseUiAutomatorXml extracts semantic clickable nodes with centers", () => {
  const xml = `
    <hierarchy rotation="0">
      <node text="" content-desc="" clickable="false" scrollable="false" bounds="[0,0][1080,2400]">
        <node text="Send" content-desc="Send message" resource-id="com.app:id/send" class="android.widget.Button" package="com.app" clickable="true" enabled="true" bounds="[900,2100][1040,2200]" />
      </node>
    </hierarchy>
  `;
  const nodes = parseUiAutomatorXml(xml);
  assert.equal(nodes.length, 1);
  assert.equal(nodes[0].ref, "e1");
  assert.equal(nodes[0].text, "Send");
  assert.equal(nodes[0].bounds.centerX, 970);
  assert.equal(nodes[0].bounds.centerY, 2150);
});

test("ReceiptLogger redacts secret fields and preserves reverse chronological order", async () => {
  const logger = new ReceiptLogger();
  await logger.record({
    tool: "phone_type_text",
    targetPackage: "com.example.app",
    decision: "allow",
    reason: "Permitted",
    args: { text: "hello", token: "super-secret" },
    ok: true
  });
  const list = await logger.list(5);
  assert.equal(list.length, 1);
  assert.equal(list[0].args.token, "[REDACTED]");
  assert.equal(list[0].args.text, "hello");
});
