# Android Agent Daemon (`apps/android-daemon`)

Privileged on-device Android daemon (no root required) that gives AI agents structured perception, off-screen **Ghost Display** execution, **Show It Once** skill recording, and a ColorOS-inspired **Agent Fluid Pill** overlay.

## Key Components

| File | Responsibility |
| :--- | :--- |
| `AgentAccessibilityService.kt` | Extracts semantic UI node trees (`ref` IDs + bounds + labels) and records "Show It Once" workflows |
| `GhostDisplayManager.kt` | Manages off-screen Android `VirtualDisplay` instances so agents operate apps without stealing your screen |
| `FluidPillOverlay.kt` | Jetpack Compose floating status pill inspired by ColorOS Fluid Cloud — shows live agent tasks & 1-tap Approve / Deny / Stop |
| `AndroidManifest.xml` | Declares AccessibilityService, NotificationListenerService, ForegroundService, and Shizuku integration |

## Build the Debug APK

```bash
cd apps/android-daemon
./gradlew assembleDebug
# Output: app/build/outputs/apk/debug/app-debug.apk
```

## Transport Modes

1. **Local / Tailscale Direct:** Runs an authenticated local WebSocket RPC server (`ws://<ip>:8765/rpc`) for on-device Keystone Code (AVF Linux VM / Termux) or Tailscale-connected computers.
2. **Keystone Cloud Reverse Tunnel:** Initiates an outbound TLS/WSS connection to a user-configured Keystone Cloud endpoint so **Keystone Computers** or any Keystone-connected client can invoke `phone.*` MCP tools behind carrier CGNAT.
