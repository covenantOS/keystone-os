import { randomUUID } from "node:crypto";
import { appendFile, mkdir, readFile } from "node:fs/promises";
import { dirname } from "node:path";
import type { ActionReceipt, PolicyDecision } from "./types.js";

const REDACT_KEYS = new Set(["password", "secret", "token", "pin", "otp", "apiKey"]);

function sanitizeArgs(args: Record<string, unknown>): Record<string, unknown> {
  const out: Record<string, unknown> = {};
  for (const [key, value] of Object.entries(args)) {
    if (REDACT_KEYS.has(key.toLowerCase())) {
      out[key] = "[REDACTED]";
    } else if (typeof value === "string" && value.length > 240) {
      out[key] = `${value.slice(0, 240)}… (${value.length} chars)`;
    } else {
      out[key] = value;
    }
  }
  return out;
}

export class ReceiptLogger {
  private readonly filePath: string | null;
  private readonly memoryBuffer: ActionReceipt[] = [];
  private readonly maxBuffer = 200;

  constructor(filePath: string | null = null) {
    this.filePath = filePath;
  }

  async record(entry: {
    tool: string;
    targetPackage: string | null;
    decision: PolicyDecision;
    reason: string;
    args: Record<string, unknown>;
    ok: boolean;
    error?: string;
  }): Promise<ActionReceipt> {
    const receipt: ActionReceipt = {
      id: randomUUID(),
      timestamp: new Date().toISOString(),
      tool: entry.tool,
      targetPackage: entry.targetPackage,
      decision: entry.decision,
      reason: entry.reason,
      args: sanitizeArgs(entry.args),
      ok: entry.ok,
      ...(entry.error ? { error: entry.error } : {})
    };

    this.memoryBuffer.push(receipt);
    if (this.memoryBuffer.length > this.maxBuffer) {
      this.memoryBuffer.shift();
    }

    if (this.filePath) {
      await mkdir(dirname(this.filePath), { recursive: true });
      await appendFile(this.filePath, `${JSON.stringify(receipt)}\n`, "utf8");
    }

    return receipt;
  }

  async list(limit = 25): Promise<ActionReceipt[]> {
    if (this.filePath) {
      try {
        const raw = await readFile(this.filePath, "utf8");
        const lines = raw.trim().split("\n").filter(Boolean);
        return lines
          .slice(-limit)
          .map((line) => JSON.parse(line) as ActionReceipt)
          .reverse();
      } catch {
        // Fall back to in-memory buffer if file does not exist yet
      }
    }
    return [...this.memoryBuffer].slice(-limit).reverse();
  }
}
