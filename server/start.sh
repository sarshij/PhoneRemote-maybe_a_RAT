#!/bin/bash
# Phone Remote Control Server
# Usage:
#   ./start.sh              # Start server on port 3000
#   ./start.sh --tunnel      # Start server + Cloudflare Tunnel
#   ./start.sh --port 8080   # Start on custom port

set -e

PORT=${PORT:-3000}

if [[ "$*" == *"--port"* ]]; then
  idx=$(echo "$*" | grep -oP '(?<=--port )\d+')
  [ -n "$idx" ] && PORT=$idx
fi

echo "========================================"
echo "  Phone Remote Control Server"
echo "========================================"
echo ""

# Install dependencies if needed
if [ ! -d "node_modules" ]; then
  echo "[*] Installing dependencies..."
  npm install
fi

# Create data directory
mkdir -p data

# Start server
echo "[*] Starting server on port $PORT..."
echo ""
echo "    Local access: http://localhost:$PORT"
echo ""
echo "    For remote access, run in another terminal:"
echo "    cloudflared tunnel --url http://localhost:$PORT"
echo ""

exec node src/index.js
