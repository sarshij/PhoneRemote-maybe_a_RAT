const express = require("express");
const http = require("http");
const path = require("path");
const { WebSocketServer } = require("ws");
const config = require("./config");
const { deviceStore } = require("./database");
const createApiRouter = require("./api");
const SignalingServer = require("./signaling");

const app = express();
const server = http.createServer(app);

const wss = new WebSocketServer({ server, path: null });
const signalingServer = new SignalingServer(wss, deviceStore);

app.use(express.static(config.frontendDir));
app.use("/api", createApiRouter(deviceStore, signalingServer));

app.get("*", (req, res) => {
  if (req.path.startsWith("/api") || req.path.startsWith("/ws")) {
    return res.status(404).json({ error: "Not found" });
  }
  res.sendFile(path.join(config.frontendDir, "login.html"));
});

server.listen(config.port, () => {
  console.log(`
╔══════════════════════════════════════════════════╗
║          Phone Remote Control Server             ║
╠══════════════════════════════════════════════════╣
║  Server running on http://0.0.0.0:${String(config.port).padEnd(5)}         ║
║                                                  ║
║  For remote access:                             ║
║  cloudflared tunnel --url http://localhost:${String(config.port).padEnd(5)} ║
║                                                  ║
║  Open http://localhost:${String(config.port).padEnd(5)} in browser      ║
╚══════════════════════════════════════════════════╝
  `);
});

process.on("uncaughtException", (err) => {
  console.error("Uncaught exception:", err);
});

process.on("unhandledRejection", (reason) => {
  console.error("Unhandled rejection:", reason);
});
