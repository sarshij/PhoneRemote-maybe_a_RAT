let lastDeviceInfo = null;
let notifications = [];

function initInfoPanel() {}

function requestDeviceInfo() {
  sendMessage({ type: "device_info_request" });
}

function onDeviceInfo(msg) {
  const info = msg.info || {
    model: msg.model || '',
    manufacturer: msg.manufacturer || '',
    androidVersion: msg.androidVersion || '',
    sdkLevel: msg.sdkLevel || 0,
    batteryPercent: msg.batteryPercent || 0,
    batteryCharging: !!msg.batteryCharging,
    storageTotal: msg.storageTotal || '',
    storageFree: msg.storageFree || '',
    storageUsedPercent: msg.storageUsedPercent || 0,
    networkType: msg.networkType || '',
    ipAddress: msg.ipAddress || '',
    signalStrength: msg.signalStrength || '',
  };
  lastDeviceInfo = info;
  renderInfo(info);
}

function renderInfo(info) {
  const container = document.getElementById("info-content");
  if (!container || !info) return;

  const batteryClass = info.batteryPercent < 20 ? "critical" : info.batteryPercent < 40 ? "low" : "";
  const storageUsedPercent = info.storageUsedPercent || calcStorageUsed(info);

  container.innerHTML = `
    <div class="info-section">
      <h3>Device</h3>
      <div class="info-row"><span class="label">Model</span><span>${escapeHtml(info.model || '-')}</span></div>
      <div class="info-row"><span class="label">Manufacturer</span><span>${escapeHtml(info.manufacturer || '-')}</span></div>
      <div class="info-row"><span class="label">Android</span><span>${escapeHtml(info.androidVersion || '-')}</span></div>
      <div class="info-row"><span class="label">Network</span><span>${escapeHtml(info.networkType || '-')}</span></div>
      <div class="info-row"><span class="label">IP</span><span>${escapeHtml(info.ipAddress || '-')}</span></div>
    </div>

    <div class="info-section">
      <h3>Battery</h3>
      <div class="info-row"><span class="label">Level</span><span>${info.batteryPercent || 0}% ${info.batteryCharging ? '⚡' : ''}</span></div>
      <div class="battery-bar">
        <div class="battery-fill ${batteryClass}" style="width:${info.batteryPercent || 0}%"></div>
      </div>
    </div>

    <div class="info-section">
      <h3>Storage</h3>
      <div class="info-row"><span class="label">Total</span><span>${info.storageTotal || '-'}</span></div>
      <div class="info-row"><span class="label">Free</span><span>${info.storageFree || '-'}</span></div>
      <div class="storage-bar">
        <div class="storage-fill used" style="width:${storageUsedPercent}%"></div>
      </div>
    </div>

    <div class="info-section">
      <h3>Clipboard</h3>
      <div class="info-row" id="clipboard-display" style="word-break:break-all;">
        <span style="color:var(--text-dim);">${lastClipboardText || 'No clipboard data'}</span>
      </div>
    </div>

    <div class="info-section">
      <h3>Notifications (${notifications.length})</h3>
      ${notifications.length === 0 ? '<p style="color:var(--text-dim);font-size:13px;">No notifications</p>' :
        notifications.slice(-10).reverse().map(n => `
          <div class="notification-item">
            <div class="notif-app">${escapeHtml(n.app || 'Unknown')}</div>
            <div class="notif-text">${escapeHtml(n.text || n.title || '')}</div>
          </div>
        `).join('')}
    </div>
  `;
}

function onNotificationReceived(msg) {
  notifications.push(msg);
  if (notifications.length > 50) notifications.shift();
  if (lastDeviceInfo) renderInfo(lastDeviceInfo);
}

function onScreenStatus(msg) {
  console.log("[Screen] Status:", msg.on ? "ON" : "OFF");
}

function calcStorageUsed(info) {
  if (info.storageTotal && info.storageFree) {
    const parse = (s) => {
      const v = parseFloat(s);
      if (s.includes('TB')) return v * 1024;
      if (s.includes('GB')) return v;
      if (s.includes('MB')) return v / 1024;
      return v;
    };
    const total = parse(info.storageTotal);
    const free = parse(info.storageFree);
    if (total > 0) return Math.round((total - free) / total * 100);
  }
  return 0;
}

function escapeHtml(str) {
  if (!str) return "-";
  const div = document.createElement("div");
  div.textContent = str;
  return div.innerHTML;
}
