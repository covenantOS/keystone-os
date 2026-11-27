#!/usr/bin/env bash
set -euo pipefail

# KeystoneOS On-Device Linux VM Bootstrap (Android 15/16+ AVF Debian VM)
# Installs Node.js, builds @keystoneos/phone-mcp, and prepares official CLI slots.

echo "[KeystoneOS] Updating Debian packages..."
sudo apt-get update -y
sudo apt-get install -y curl git ca-certificates build-essential

if ! command -v node >/dev/null 2>&1; then
  echo "[KeystoneOS] Installing Node.js 22 LTS..."
  curl -fsSL https://deb.nodesource.com/setup_22.x | sudo -E bash -
  sudo apt-get install -y nodejs
fi

echo "[KeystoneOS] Building @keystoneos/phone-mcp..."
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "${SCRIPT_DIR}/../phone-mcp"
npm install
npm run build
npm test

echo ""
echo "[KeystoneOS] Ready!"
echo "Next: install your official CLIs (e.g. Claude Code, Codex CLI) and sign in with your own accounts."
echo "Configure Keystone Code (T3 Code fork) with packages/t3-profile/mcp-servers.example.json."
