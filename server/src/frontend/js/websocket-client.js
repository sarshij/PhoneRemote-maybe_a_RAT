let ws = null;
let wsDeviceId = null;
let wsToken = null;
let messageHandlers = {};
let isPaused = false;
let targetFps = 15;
let quality = 60;
let messageId = 0;

function connectWebSocket(deviceId, token) {
  wsDeviceId = deviceId;
  wsToken = token;
  const wsUrl = baseUrl.replace(/^http/, "ws") + "/ws/browser?token=" + encodeURIComponent(token);

  updateStatus("connecting", "Connecting...");

  ws = new WebSocket(wsUrl);

  ws.onopen = () => {
    updateStatus("connected", "Connected");
    console.log("[WS] Connected");
    sendMessage({ type: "ping" });
    requestDeviceInfo();
    requestAppList();
    requestClipboard();
  };

  ws.onmessage = (event) => {
    if (event.data instanceof Blob) {
      handleVideoFrame(event.data);
      return;
    }
    try {
      const msg = JSON.parse(event.data);
      handleMessage(msg);
    } catch (e) {
      console.warn("[WS] Invalid JSON:", event.data);
    }
  };

  ws.onclose = (event) => {
    console.log("[WS] Disconnected:", event.code, event.reason);
    updateStatus("disconnected", "Disconnected");
    setTimeout(() => {
      if (ws && ws.readyState !== WebSocket.OPEN) {
        connectWebSocket(deviceId, token);
      }
    }, 3000);
  };

  ws.onerror = (err) => {
    console.error("[WS] Error:", err);
    updateStatus("disconnected", "Connection error");
  };
}

function sendMessage(msg, callback) {
  if (!ws || ws.readyState !== WebSocket.OPEN) {
    console.warn("[WS] Cannot send, not connected");
    if (callback) callback(null);
    return;
  }
  msg.id = msg.id || "msg_" + (messageId++);
  if (callback) messageHandlers[msg.id] = callback;
  ws.send(JSON.stringify(msg));
}

function sendBinary(data) {
  if (ws && ws.readyState === WebSocket.OPEN) {
    ws.send(data);
  }
}

function sendCommand(action, params, callback) {
  const msg = { type: "command", action, ...params };
  if (callback) {
    msg.id = "cmd_" + (messageId++);
    messageHandlers[msg.id] = callback;
  }
  sendMessage(msg);
}

function handleMessage(msg) {
  if (msg.id && messageHandlers[msg.id]) {
    messageHandlers[msg.id](msg);
    delete messageHandlers[msg.id];
    return;
  }

  switch (msg.type) {
    case "hello":
      console.log("[WS] Server hello:", msg);
      break;
    case "pong":
      break;
    case "phone_online":
      updateStatus("connected", "Phone connected");
      break;
    case "phone_offline":
      updateStatus("connected", "Phone offline");
      break;
    case "command_result":
      onCommandResult(msg);
      break;
    case "device_info":
      onDeviceInfo(msg);
      break;
    case "app_list_result":
      onAppListResult(msg);
      break;
    case "file_list_result":
      onFileListResult(msg);
      break;
    case "file_chunk":
      onFileChunk(msg);
      break;
    case "file_write_result":
      onFileWriteResult(msg);
      break;
    case "file_delete_result":
      onFileDeleteResult(msg);
      break;
    case "file_download_progress":
      onFileDownloadProgress(msg);
      break;
    case "file_download_result":
      onFileDownloadResult(msg);
      break;
    case "clipboard_update":
      onClipboardUpdate(msg);
      break;
    case "notification":
      onNotificationReceived(msg);
      break;
    case "camera_frame":
      onCameraFrame(msg);
      break;
    case "screen_status":
      onScreenStatus(msg);
      break;
    default:
      console.log("[WS] Unhandled message:", msg.type);
  }
}

function updateStatus(state, text) {
  const el = document.getElementById("connection-status");
  const textEl = document.getElementById("status-text");
  if (!el || !textEl) return;
  el.className = "connection-status " + state;
  textEl.textContent = text;
}
