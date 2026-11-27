# Keystone Code Profile & On-Device CLI Bootstrap (`packages/t3-profile`)

KeystoneOS runs **official, unmodified agent CLIs** (`claude`, `codex`, `antigravity`, etc.) orchestrated through **Keystone Code** (our T3 Code fork) — never unofficial OAuth wrappers.

## Two Execution Modes

1. **On-Device (Android 15/16+ AVF Debian VM or Termux):**
   - Run `./bootstrap-android-vm.sh` inside the Android Linux Terminal (AVF Debian VM) to install Node.js, `@keystoneos/phone-mcp`, and your preferred official CLIs.
   - Connect Keystone Code directly to the local daemon (`ws://127.0.0.1:8765/rpc`) + your Keystone Cloud MCP workspace.
2. **Remote (Keystone Computers or Your Own Computer):**
   - Run Keystone Code on **Keystone Computers** or your Mac/Linux/Windows machine.
   - Point `@keystoneos/phone-mcp` at your phone via Tailscale (`ws://<phone-tailscale-ip>:8765/rpc`) or an authenticated **Keystone Cloud Reverse Tunnel** (`wss://<your-keystone-host>/phone/<deviceId>/rpc`).

See [mcp-servers.example.json](mcp-servers.example.json) for a clean, secret-free MCP configuration template.
