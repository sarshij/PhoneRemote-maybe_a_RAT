let allApps = [];

function initAppLauncher() {}

function requestAppList() {
  sendMessage({ type: "app_list" });
}

function onAppListResult(msg) {
  let apps = msg.apps;
  if (!apps && msg.data) {
    try { apps = typeof msg.data === 'string' ? JSON.parse(msg.data) : msg.data; } catch(e) { apps = null; }
  }
  if (!apps) return;
  allApps = apps;
  renderApps(apps);
}

function renderApps(apps) {
  const container = document.getElementById("app-grid");
  if (!container) return;

  if (!apps || apps.length === 0) {
    container.innerHTML = `<p style="color:var(--text-dim);font-size:13px;">No apps found</p>`;
    return;
  }

  container.innerHTML = apps.map(app => `
    <div class="app-item" ondblclick="launchApp('${escapeHtml(app.packageName)}')"
         oncontextmenu="event.preventDefault();showAppMenu('${escapeHtml(app.packageName)}')">
      <div class="app-icon">
        ${app.icon ? `<img src="data:image/png;base64,${app.icon}" style="width:40px;height:40px;border-radius:8px;">` : '📱'}
      </div>
      <div class="app-label">${escapeHtml(app.name || app.packageName)}</div>
    </div>
  `).join("");
}

function filterApps(query) {
  const q = query.toLowerCase().trim();
  if (!q) {
    renderApps(allApps);
    return;
  }
  const filtered = allApps.filter(a =>
    (a.name && a.name.toLowerCase().includes(q)) ||
    (a.packageName && a.packageName.toLowerCase().includes(q))
  );
  renderApps(filtered);
}

function launchApp(packageName) {
  sendCommand("launch_app", { packageName });
}

function showAppMenu(packageName) {
  const choice = confirm(
    `App: ${packageName}\n\nOK = Force stop\nCancel = Cancel`
  );
  if (choice) {
    sendCommand("force_stop_app", { packageName });
  }
}
