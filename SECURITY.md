# Security Policy

## Core Security Principles

An AI-native phone OS has high privileges by design. Security cannot be an afterthought:

1. **Zero Secrets in Repo:** Never commit API keys, OAuth tokens, Keystone workspace tokens, Tailscale keys, or Android signing keystores.
2. **Deny-by-Default Sensitive Apps:** Banking apps, password managers, authenticator apps, and system security settings are hard-blocked (`deny`) in the default firewall policy (`policy/default-policy.json`).
3. **Human-in-the-Loop Approvals:** High-impact actions (sending messages/emails, making calls, submitting payments, installing apps, modifying system settings) default to `approve` — requiring an explicit on-device tap or biometric confirmation via the Fluid Pill before execution.
4. **Immutable Action Receipts:** Every tool call writes a structured audit entry (timestamp, caller, tool name, sanitized args, policy decision, outcome) that the user can inspect or revoke at any time.
5. **Outbound-Only Remote Transport:** When connected to Keystone or a remote host, the phone initiates an authenticated outbound TLS/WSS tunnel. No inbound ports are exposed on the device.

## Reporting a Vulnerability

Please report security issues privately via GitHub Security Advisories rather than opening a public issue.
