const express = require("express");
const { v4: uuidv4 } = require("uuid");
const { generateToken, hashToken } = require("./auth");

function createApiRouter(deviceStore, signalingServer) {
  const router = express.Router();
  router.use(express.json());

  router.get("/health", (req, res) => {
    const status = signalingServer.getStatus();
    res.json({ status: "ok", uptime: process.uptime(), ...status });
  });

  router.post("/register", (req, res) => {
    const { name, model, androidVersion } = req.body || {};
    if (!name || typeof name !== "string" || name.trim().length === 0) {
      return res.status(400).json({ error: "Device name is required" });
    }
    const deviceId = uuidv4().slice(0, 8);
    const token = generateToken();
    const tokenHash = hashToken(token);
    deviceStore.registerDevice(deviceId, name.trim(), tokenHash);
    if (model) deviceStore.updateDeviceInfo(deviceId, model, androidVersion || "");
    console.log(`[Register] Device: ${deviceId}, Name: ${name}`);
    res.json({ deviceId, token, name: name.trim() });
  });

  router.get("/devices", (req, res) => {
    const devices = deviceStore.getAllDevices().map((d) => ({
      id: d.id,
      name: d.name,
      model: d.model,
      androidVersion: d.android_version,
      online: signalingServer.getPhoneStatus(d.id) === "online",
      lastSeen: d.last_seen,
    }));
    res.json(devices);
  });

  router.get("/devices/:id", (req, res) => {
    const device = deviceStore.getDevice(req.params.id);
    if (!device) return res.status(404).json({ error: "Device not found" });
    res.json({
      id: device.id,
      name: device.name,
      model: device.model,
      androidVersion: device.android_version,
      online: signalingServer.getPhoneStatus(device.id) === "online",
      lastSeen: device.last_seen,
    });
  });

  router.delete("/devices/:id", (req, res) => {
    const device = deviceStore.getDevice(req.params.id);
    if (!device) return res.status(404).json({ error: "Device not found" });
    deviceStore.deleteDevice(req.params.id);
    res.json({ success: true });
  });

  router.post("/devices/:id/command", (req, res) => {
    const deviceId = req.params.id;
    const { action, ...params } = req.body || {};
    if (!action) return res.status(400).json({ error: "Action is required" });
    if (signalingServer.getPhoneStatus(deviceId) !== "online") {
      return res.status(503).json({ error: "Device offline" });
    }
    res.json({ success: true, queued: true });
  });

  return router;
}

module.exports = createApiRouter;
