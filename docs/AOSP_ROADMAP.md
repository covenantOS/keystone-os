# Roadmap: From Agent Layer to Full AI-Native AOSP ROM

Building a full Android ROM on day one is a trap (device trees, camera HALs, Play Integrity). We ship value immediately in Phase 1 and graduate to a full AOSP distribution once the protocol and UX are battle-tested.

## Phase 1: Privileged Agent Layer (Works on Any Modern Android Phone)
- **No root, no unlocked bootloader required.**
- `packages/phone-mcp` with ADB driver, WebSocket daemon bridge, Policy Firewall, and Receipts.
- `apps/android-daemon` (Kotlin + Jetpack Compose):
  - AccessibilityService UI tree parser + semantic `ref` targeting.
  - Shizuku integration for fast input/window/package control.
  - `VirtualDisplay` Ghost Display manager.
  - NotificationListener + inline reply + "Show It Once" skill recorder.
  - ColorOS-inspired **Agent Fluid Pill** + **Intent Spotlight** overlay.
- Outbound WebSocket tunnel to **Keystone** / **Keystone Compute** + local/Tailscale direct mode.
- Forked **T3 Code** profile pre-wired with `phone-mcp` + Keystone MCP.

## Phase 2: On-Device Local Runtime (AVF Linux VM)
- Package a one-tap setup for Android 15/16+ **AVF Debian VM** (and Termux fallback).
- Run the forked **T3 Code** server + official CLIs (`claude`, `codex`, `antigravity`) directly on the phone with zero external computer needed, while seamlessly bursting heavy jobs to **Keystone Compute**.
- Local SLM (e.g., Qwen/Gemma on NPU) for instant offline notification triage and fast intent routing.

## Phase 3: Full Custom AOSP Distribution
- Fork AOSP / LineageOS targeting open developer hardware (Pixel series / Fairphone / future ODM device).
- Promote `android-daemon` into a native system service (`android.os.agent`) with first-class `INJECT_EVENTS`, protected Ghost Displays, and zero Shizuku dependency.
- Build a custom **SystemUI & Launcher** inspired by ColorOS's fluidity, spring physics, and Fluid Cloud — designed from the ground up around intents, live agent pills, and ephemeral micro-apps.
