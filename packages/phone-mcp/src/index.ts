#!/usr/bin/env node
import { StdioServerTransport } from "@modelcontextprotocol/sdk/server/stdio.js";
import { AdbPhoneDriver } from "./drivers/adb.js";
import { DaemonWsPhoneDriver } from "./drivers/daemon-ws.js";
import { PolicyFirewall } from "./policy.js";
import { ReceiptLogger } from "./receipts.js";
import { createPhoneMcpServer } from "./server.js";
import type { PhoneDriver } from "./types.js";

function createDriverFromEnv(): PhoneDriver {
  const mode = (process.env.PHONE_DRIVER ?? "adb").toLowerCase();
  if (mode === "daemon-ws") {
    const url = process.env.PHONE_DAEMON_URL;
    if (!url) {
      throw new Error("PHONE_DAEMON_URL is required when PHONE_DRIVER=daemon-ws");
    }
    return new DaemonWsPhoneDriver(url, process.env.PHONE_DAEMON_TOKEN);
  }
  return new AdbPhoneDriver(process.env.ANDROID_SERIAL);
}

async function main() {
  const driver = createDriverFromEnv();
  const receipts = new ReceiptLogger(process.env.PHONE_RECEIPTS_PATH ?? null);
  const firewall = new PolicyFirewall();
  const server = createPhoneMcpServer({ driver, firewall, receipts });
  const transport = new StdioServerTransport();
  await server.connect(transport);
}

main().catch((err) => {
  console.error("[phone-mcp] fatal:", err);
  process.exit(1);
});
