let lastCommandResults = {};

function initControlPanel() {
  document.querySelectorAll(".sidebar-tab").forEach(tab => {
    tab.addEventListener("click", () => switchTab(tab.dataset.tab));
  });
}

function switchTab(tabName) {
  document.querySelectorAll(".sidebar-tab").forEach(t => t.classList.remove("active"));
  document.querySelectorAll(".tab-panel").forEach(p => p.classList.remove("active"));
  const tab = document.querySelector(`.sidebar-tab[data-tab="${tabName}"]`);
  const panel = document.getElementById(`tab-${tabName}`);
  if (tab) tab.classList.add("active");
  if (panel) panel.classList.add("active");

  if (tabName === "files") listFiles(currentPath || "/");
  if (tabName === "apps") requestAppList();
  if (tabName === "info") requestDeviceInfo();
}

function sendCommand(action, params, callback) {
  const msg = { type: "command", action, ...params };
  sendMessage(msg, (result) => {
    if (callback) callback(result);
    if (result && !result.success) {
      console.warn("[Command] Failed:", action, result.error);
    }
  });
}

function sendKeyEvent(key) {
  sendCommand("key_event", { key });
}

function sendKeyboardText() {
  const input = document.getElementById("keyboard-input");
  if (!input || !input.value.trim()) return;
  sendCommand("type_text", { text: input.value });
  input.value = "";
}

function onCommandResult(msg) {
  lastCommandResults[msg.id] = msg;
  if (!msg.success && msg.error) {
    console.warn("[Command] Error:", msg.error);
  }
}

function requestDeviceInfo() {
  sendMessage({ type: "device_info_request" });
}

function requestAppList() {
  sendMessage({ type: "app_list" });
}

function requestClipboard() {
  sendMessage({ type: "clipboard_request" });
}
