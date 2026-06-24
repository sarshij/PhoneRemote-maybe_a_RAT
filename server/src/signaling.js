const { v4: uuidv4 } = require("uuid");
const { hashToken } = require("./auth");
const config = require("./config");

class SignalingServer {
  constructor(wss, deviceStore) {
    this.wss = wss;
    this.deviceStore = deviceStore;
    this.phoneConnections = new Map();
    this.browserConnections = new Map();
    this.pairedSessions = new Map();

    wss.on("connection", (ws, req) => {
      this._handleConnection(ws, req);
    });
  }

  _handleConnection(ws, req) {
    const url = new URL(req.url, "http://localhost");
    const path = url.pathname;
    const token = url.searchParams.get("token");

    if (path === "/ws/phone") {
      this._handlePhoneConnection(ws, token);
    } else if (path === "/ws/browser") {
      this._handleBrowserConnection(ws, token);
    } else {
      ws.close(4004, "Invalid path");
    }
  }

  _handlePhoneConnection(ws, token) {
    if (!token) {
      ws.close(4001, "Missing token");
      return;
    }

    const tokenHash = hashToken(token);
    const device = this.deviceStore.getDeviceByTokenHash(tokenHash);

    if (!device) {
      ws.close(4003, "Invalid token");
      return;
    }

    const deviceId = device.id;
    this.deviceStore.updateLastSeen(deviceId);

    if (this.phoneConnections.has(deviceId)) {
      const oldWs = this.phoneConnections.get(deviceId);
      try { oldWs.close(4000, "Replaced by new connection"); } catch (e) {}
    }

    this.phoneConnections.set(deviceId, ws);
    ws.deviceId = deviceId;
    ws.role = "phone";
    ws.lastActivity = Date.now();

    ws.send(JSON.stringify({
      type: "hello",
      deviceId: deviceId,
      serverVersion: "1.0.0",
    }));

    console.log(`[Phone] Connected: ${deviceId} (${device.name})`);

    this._notifyWaitingBrowser(deviceId);

    ws.on("message", (data) => this._handlePhoneMessage(deviceId, data));
    ws.on("close", () => this._handlePhoneDisconnect(deviceId));
    ws.on("pong", () => { ws.lastActivity = Date.now(); });

    this._startHeartbeat(ws, deviceId);
  }

  _handleBrowserConnection(ws, token) {
    if (!token) {
      ws.close(4001, "Missing token");
      return;
    }

    const tokenHash = hashToken(token);
    const device = this.deviceStore.getDeviceByTokenHash(tokenHash);

    if (!device) {
      ws.close(4003, "Invalid token");
      return;
    }

    const sessionId = uuidv4();
    const deviceId = device.id;
    this.browserConnections.set(sessionId, ws);
    ws.sessionId = sessionId;
    ws.deviceId = deviceId;
    ws.role = "browser";
    ws.lastActivity = Date.now();

    ws.send(JSON.stringify({
      type: "hello",
      sessionId: sessionId,
      deviceId: deviceId,
      deviceName: device.name,
    }));

    console.log(`[Browser] Connected: ${sessionId} for device ${deviceId}`);

    const phoneWs = this.phoneConnections.get(deviceId);
    if (phoneWs && phoneWs.readyState === 1) {
      ws.send(JSON.stringify({ type: "phone_online", deviceId }));
    }

    ws.on("message", (data) => this._handleBrowserMessage(sessionId, deviceId, data));
    ws.on("close", () => this._handleBrowserDisconnect(sessionId, deviceId));
    ws.on("pong", () => { ws.lastActivity = Date.now(); });

    this._startHeartbeat(ws, sessionId);
  }

  _handlePhoneMessage(deviceId, data) {
    const phoneWs = this.phoneConnections.get(deviceId);
    if (!phoneWs) return;
    phoneWs.lastActivity = Date.now();

    if (data instanceof Buffer) {
      const browserWs = this._getPairedBrowser(deviceId);
      if (browserWs && browserWs.readyState === 1) {
        browserWs.send(data);
      }
    } else {
      try {
        const msg = JSON.parse(data.toString());
        if (msg.type === "ping") {
          phoneWs.send(JSON.stringify({ type: "pong" }));
          return;
        }
        const browserWs = this._getPairedBrowser(deviceId);
        if (browserWs && browserWs.readyState === 1) {
          browserWs.send(data.toString());
        }
      } catch (e) {
        console.warn(`[Phone:${deviceId}] Invalid message from phone`);
      }
    }
  }

  _handleBrowserMessage(sessionId, deviceId, data) {
    const browserWs = this.browserConnections.get(sessionId);
    if (!browserWs) return;
    browserWs.lastActivity = Date.now();

    if (data instanceof Buffer) {
      const phoneWs = this.phoneConnections.get(deviceId);
      if (phoneWs && phoneWs.readyState === 1) {
        phoneWs.send(data);
      }
    } else {
      try {
        const msg = JSON.parse(data.toString());
        if (msg.type === "ping") {
          browserWs.send(JSON.stringify({ type: "pong" }));
          return;
        }
        const phoneWs = this.phoneConnections.get(deviceId);
        if (phoneWs && phoneWs.readyState === 1) {
          phoneWs.send(data.toString());
        }
      } catch (e) {
        console.warn(`[Browser:${sessionId}] Invalid message from browser`);
      }
    }
  }

  _handlePhoneDisconnect(deviceId) {
    console.log(`[Phone] Disconnected: ${deviceId}`);
    this.phoneConnections.delete(deviceId);

    const browserWs = this._getPairedBrowser(deviceId);
    if (browserWs && browserWs.readyState === 1) {
      browserWs.send(JSON.stringify({ type: "phone_offline", deviceId }));
    }
  }

  _handleBrowserDisconnect(sessionId, deviceId) {
    console.log(`[Browser] Disconnected: ${sessionId}`);
    this.browserConnections.delete(sessionId);
  }

  _getPairedBrowser(deviceId) {
    for (const [_, ws] of this.browserConnections) {
      if (ws.deviceId === deviceId && ws.readyState === 1) {
        return ws;
      }
    }
    return null;
  }

  _notifyWaitingBrowser(deviceId) {
    for (const [_, ws] of this.browserConnections) {
      if (ws.deviceId === deviceId && ws.readyState === 1) {
        ws.send(JSON.stringify({ type: "phone_online", deviceId }));
      }
    }
  }

  _startHeartbeat(ws, id) {
    const interval = setInterval(() => {
      if (ws.readyState !== 1) {
        clearInterval(interval);
        return;
      }
      if (Date.now() - ws.lastActivity > config.heartbeatTimeoutMs) {
        console.log(`[Heartbeat] Timeout: ${id}`);
        clearInterval(interval);
        ws.terminate();
        return;
      }
      try { ws.ping(); } catch (e) { clearInterval(interval); }
    }, config.heartbeatIntervalMs);

    ws.on("close", () => clearInterval(interval));
  }

  getPhoneStatus(deviceId) {
    const ws = this.phoneConnections.get(deviceId);
    return ws && ws.readyState === 1 ? "online" : "offline";
  }

  getStatus() {
    const phones = [];
    for (const [deviceId, ws] of this.phoneConnections) {
      if (ws.readyState === 1) {
        phones.push(deviceId);
      }
    }
    return {
      onlinePhones: phones,
      connectedBrowsers: this.browserConnections.size,
    };
  }
}

module.exports = SignalingServer;
