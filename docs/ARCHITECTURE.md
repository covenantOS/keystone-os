# Architecture

## 1. System Overview

This project turns Android into a first-class **AI-native operating system** without forcing users into a single closed model or vendor.

There are three planes:

1. **Execution & Orchestration Plane (Keystone Code + Official CLIs)**
   - Runs official, unmodified agent CLIs (`claude`, `codex`, `antigravity`, `gemini`, etc.) using the user's own subscriptions or API keys.
   - Runs in two seamless modes:
     - **On-Device:** Inside Android's hardware-accelerated **AVF Debian VM** (Android 15/16+) or **Termux/Ubuntu**.
     - **Remote / Cloud:** On **Keystone Computers** or the user's own Mac/Linux/Windows machine.
2. **Protocol & Connectivity Plane (`packages/phone-mcp` + Keystone)**
   - Exposes every phone capability as a typed **MCP tool** (`phone.*`).
   - Supports three transports:
     - `daemon-ws`: Direct local/Tailscale WebSocket to the on-device Android daemon.
     - `keystone-tunnel`: Outbound authenticated WSS reverse tunnel from the phone to a Keystone endpoint (works behind carrier CGNAT and survives Wi-Fi ↔ 5G switches).
     - `adb`: Immediate USB / Wireless ADB driver for testing and development before installing the daemon APK.
   - Integrates natively with **Keystone** so the phone becomes just another connected workspace surface alongside the user's cloud apps, CRM, email, calendar, and skills.
3. **Device Control & UX Plane (`apps/android-daemon` → future AOSP SystemUI)**
   - **Perception:** Semantic Accessibility UI tree (`ui_tree`) + selective screenshots (only when needed).
   - **Action:** Shizuku (`uid=2000`, no root) + Accessibility actions + Intent launcher.
   - **Ghost Display:** Android `VirtualDisplay` allowing agents to launch and operate apps completely off-screen while the user uses the main display uninterrupted.
   - **Show It Once:** Records a user's manual multi-step workflow as semantic Accessibility selectors + intents, compiling it into a replayable JSON skill.
   - **ColorOS-Inspired UX:**
     - **Agent Fluid Pill:** Compact live status island at the top of the screen showing active agent tasks and 1-tap Approve / Deny / Stop controls.
     - **Intent Spotlight:** Spring-physics prompt bar callable from anywhere.
   - **Firewall & Receipts:** Per-app policy engine (`allow` | `approve` | `deny`) + local append-only receipt log.

---

## 2. Policy & Firewall Model

Every `phone.*` tool call passes through the **Policy Gate** before touching the device:

| Decision | Behavior | Default Examples |
| :--- | :--- | :--- |
| `allow` | Executes immediately and logs a receipt | `phone_device_state`, `phone_list_apps`, `phone_ui_tree` (non-sensitive apps) |
| `approve` | Pauses execution, pops the on-device **Fluid Pill** approval prompt, waits for user tap/biometric | `phone_send_notification_reply`, `phone_tap` on Send/Pay/Confirm buttons, `phone_clipboard_set` |
| `deny` | Hard-rejected before touching the device | Reading UI tree or tapping inside banking apps, password managers (`1password`, `bitwarden`), 2FA authenticators, or Android Settings → Security |

---

## 3. Keystone Code & Keystone Cloud Suite Integration

KeystoneOS (`keystonecloud.ai/os`) is the open-source AI-native Android OS and phone MCP layer in the **Keystone Cloud** suite — alongside **Keystone Computers** (cloud machines), **Keystone Code** (our T3 Code fork for desktop/cloud coding), and **Keystone Mobile** (companion app for account logins, app/site/customer status, and coding/Swarm sessions).

Rather than building a proprietary chat wrapper or violating provider OAuth terms:

1. Run **Keystone Code** (T3 Code fork) with a lightweight mobile/headless runner profile.
2. Register `keystoneos-phone` (`packages/phone-mcp`) and **Keystone Cloud** as default MCP servers in the Keystone Code profile.
3. Users authenticate their own official CLIs (`claude`, `codex`, `antigravity`, etc.) inside Keystone Code — either on **Keystone Computers**, their desktop, or directly in the phone's Linux VM.
4. The phone's **Intent Spotlight** and **Fluid Pill** act as a native mobile frontend to those Keystone Code sessions (stream events, approve tool calls, view receipts, switch providers).
