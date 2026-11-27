# KeystoneOS

An open-source, AI-native Android layer and future AOSP distribution designed for **true agentic phone control** — with a clean, fluid UX inspired by the polish of ColorOS, powered by official AI CLIs orchestrated through **Keystone Code** (our T3 Code fork) and natively connected to **Keystone Cloud** (`keystonecloud.ai/os`) & **Keystone Computers**.

> **Status:** Early open-source foundation (Phase 1: Privileged Android Agent Layer + MCP Server + Keystone Code / Keystone Cloud Bridge).

---

## Core Philosophy

1. **Official CLIs, Never Shady Wrappers:** Run official `claude` (Claude Code), `codex`, `antigravity`, and other CLIs through **Keystone Code** — locally on-device (Android AVF Linux VM / Termux) or remotely on **Keystone Computers** or your own machine.
2. **Every Capability is an MCP Tool:** UI trees, taps, Ghost Display sessions, notifications, clipboard, sensors, and recorded "Show It Once" skills are exposed via standard **Model Context Protocol (MCP)**.
3. **Ghost Display (Zero Screen-Fighting):** Agents operate apps on an invisible Android `VirtualDisplay` in the background while you keep using your phone normally.
4. **Fluid, Unobtrusive UX:** Inspired by ColorOS — a live top **Agent Fluid Pill** for active sessions and 1-tap Approve/Deny, plus a spring-animated **Intent Spotlight** bar.
5. **Security & Receipts First:** Per-app AI firewall (`allow` / `approve` / `deny` — banking & password managers hard-blocked by default), hardware-backed approval prompts, and immutable **Action Receipts** with instant kill-switch/revoke.

---

## Architecture

```
┌─────────────────────────────────────────────────────────────────────────┐
│  AI Orchestrator (Keystone Code running official CLIs)                  │
│  • On-device (Android AVF Debian VM / Termux)                           │
│  • Remote: Keystone Computers or your Mac / Linux / Windows machine     │
└───────────────────────────────────┬─────────────────────────────────────┘
                                    │ MCP (Streamable HTTP / stdio / WSS)
                                    ▼
┌─────────────────────────────────────────────────────────────────────────┐
│  packages/phone-mcp  (MCP Server + Tunnel + Policy Gate)                │
│  • Standard phone.* MCP tools (UI tree, Ghost Display, Skills, etc.)    │
│  • Transports: Local / Tailscale direct, Keystone Reverse Tunnel, ADB   │
└───────────────────────────────────┬─────────────────────────────────────┘
                                    │
                                    ▼
┌─────────────────────────────────────────────────────────────────────────┐
│  apps/android-daemon  (Android App — No Root Required in Phase 1)       │
│  • AccessibilityService (semantic UI trees + Show It Once recorder)     │
│  • Shizuku (ADB-level input/window/package control without root)        │
│  • VirtualDisplay ("Ghost Display" off-screen app execution)            │
│  • NotificationListener + Clipboard + Hardware Sensors                  │
│  • Jetpack Compose Overlay (Fluid Pill + Approval Sheet + Spotlight)    │
└─────────────────────────────────────────────────────────────────────────┘
```

---

## Repository Layout

| Path | Description |
| :--- | :--- |
| `packages/phone-mcp` | TypeScript MCP server exposing `phone.*` tools, per-app policy firewall, receipt logger, ADB driver (works today), and WebSocket daemon bridge |
| `apps/android-daemon` | Kotlin/Jetpack Compose Android daemon (Accessibility UI tree, Shizuku bridge, Ghost Display manager, policy firewall, Fluid Pill overlay) |
| `docs/ARCHITECTURE.md` | Full system design, Keystone Code + Keystone Computers integration, and security model |
| `docs/MCP_TOOLS.md` | Complete `phone.*` MCP tool & schema specification |
| `docs/AOSP_ROADMAP.md` | Roadmap from Phase 1 (stock Android overlay) → Phase 2 (on-device AVF VM) → Phase 3 (custom AOSP ROM) |

---

## Quick Start (Test `phone-mcp` Today via ADB)

Connect any Android phone with USB or Wireless Debugging enabled:

```bash
cd packages/phone-mcp
npm install
npm run build
npm test

# Run the MCP server over stdio (connect from Claude Code, Codex, or Keystone Code)
PHONE_DRIVER=adb node dist/index.js
```

Configure in your MCP client (e.g. Claude Code / Keystone Code / Keystone Cloud):

```json
{
  "mcpServers": {
    "keystoneos-phone": {
      "command": "node",
      "args": ["/path/to/packages/phone-mcp/dist/index.js"],
      "env": {
        "PHONE_DRIVER": "adb"
      }
    }
  }
}
```

---

## Security & Open-Source Policy

- This repository is **100% public open source** (Apache-2.0).
- **Never commit** API keys, tokens, Keystone credentials, Tailscale auth keys, or signing keystores. All secrets are supplied at runtime via environment variables or Android Keystore.
- See [SECURITY.md](SECURITY.md) for reporting vulnerabilities and firewall defaults.

## License

Apache-2.0 — see [LICENSE](LICENSE).
