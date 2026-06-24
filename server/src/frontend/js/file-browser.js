let currentPath = "/storage/emulated/0";
let fileReadCallbacks = {};
let activeDownload = null;

function initFileBrowser() {}

function listFiles(path) {
  currentPath = path;
  sendMessage({ type: "file_list", path }, (msg) => onFileListResult(msg));
}

function onFileListResult(msg) {
  if (!msg.success) {
    document.getElementById("file-list").innerHTML =
      `<p style="color:var(--danger);font-size:13px;">Error: ${msg.error || "Failed to list files"}</p>`;
    return;
  }

  updateBreadcrumb(msg.path || currentPath);

  let files = msg.files;
  if (!files && msg.data) {
    try { files = typeof msg.data === 'string' ? JSON.parse(msg.data) : msg.data; } catch(e) { files = null; }
  }

  const container = document.getElementById("file-list");
  if (!files || files.length === 0) {
    container.innerHTML = `<p style="color:var(--text-dim);font-size:13px;">Empty directory</p>`;
    return;
  }

  container.innerHTML = files.map(f => {
    const icon = f.isDir ? "📁" : "📄";
    const size = f.isDir ? "" : formatSize(f.size);
    return `
      <div class="file-list-item" onclick="${f.isDir ? `listFiles('${escapePath(f.fullPath || currentPath + '/' + f.name)}')` : ''}">
        <span class="file-icon">${icon}</span>
        <span class="file-name">${escapeHtml(f.name)}</span>
        <span class="file-size">${size}</span>
        <span class="file-actions-btns">
          ${!f.isDir ? `<button class="btn btn-small btn-secondary" onclick="event.stopPropagation();downloadFile('${escapePath(f.fullPath || currentPath + '/' + f.name)}')">DL</button>
          <button class="btn btn-small btn-danger" onclick="event.stopPropagation();deleteFile('${escapePath(f.fullPath || currentPath + '/' + f.name)}')">Del</button>` : ''}
        </span>
      </div>
    `;
  }).join("");
}

function updateBreadcrumb(path) {
  const el = document.getElementById("file-breadcrumb");
  const parts = path.split("/").filter(p => p);
  let html = `<span onclick="listFiles('/')">/</span>`;
  let accum = "";
  parts.forEach((p, i) => {
    accum += "/" + p;
    html += `<span class="sep">/</span><span onclick="listFiles('${escapePath(accum)}')">${escapeHtml(p)}</span>`;
  });
  el.innerHTML = html;
}

function uploadFile() {
  document.getElementById("file-upload-input").click();
}

function handleFileSelected(event) {
  const file = event.target.files[0];
  if (!file) return;

  const reader = new FileReader();
  reader.onload = (e) => {
    const base64 = e.target.result.split(",")[1];
    const destPath = currentPath + "/" + file.name;
    showProgress("Uploading...");

    sendMessage({
      type: "file_write",
      path: destPath,
      data: base64,
      append: false,
    }, (msg) => {
      hideProgress();
      if (msg.success) {
        listFiles(currentPath);
      } else {
        alert("Upload failed: " + (msg.error || "Unknown error"));
      }
    });
  };
  reader.readAsDataURL(file);
  event.target.value = "";
}

function downloadFile(path) {
  activeDownload = { path, chunks: [], totalSize: 0, receivedSize: 0 };
  showProgress("Downloading...");

  sendMessage({
    type: "file_read",
    path,
    offset: 0,
    chunkSize: 65536,
  }, (msg) => onFileChunk(msg));
}

function onFileChunk(msg) {
  if (!activeDownload) return;

  if (msg.error) {
    hideProgress();
    alert("Download error: " + msg.error);
    activeDownload = null;
    return;
  }

  activeDownload.chunks.push(msg.data);
  activeDownload.totalSize = msg.totalSize;
  activeDownload.receivedSize = msg.offset + atob(msg.data).length;

  const pct = Math.round((activeDownload.receivedSize / activeDownload.totalSize) * 100);
  updateProgress(pct);

  if (!msg.isLast) {
    sendMessage({
      type: "file_read",
      path: activeDownload.path,
      offset: msg.offset + 65536,
      chunkSize: 65536,
    }, (m) => onFileChunk(m));
  } else {
    const fullBase64 = activeDownload.chunks.join("");
    const byteChars = atob(fullBase64);
    const byteNums = new Array(byteChars.length);
    for (let i = 0; i < byteChars.length; i++) {
      byteNums[i] = byteChars.charCodeAt(i);
    }
    const byteArray = new Uint8Array(byteNums);
    const blob = new Blob([byteArray]);
    const url = URL.createObjectURL(blob);
    const a = document.createElement("a");
    a.href = url;
    a.download = activeDownload.path.split("/").pop();
    a.click();
    URL.revokeObjectURL(url);

    hideProgress();
    activeDownload = null;
  }
}

function deleteFile(path) {
  if (!confirm("Delete " + path.split("/").pop() + "?")) return;
  sendMessage({ type: "file_delete", path }, (msg) => {
    if (msg.success) listFiles(currentPath);
    else alert("Delete failed: " + (msg.error || "Unknown error"));
  });
}

function onFileWriteResult(msg) {
  if (msg.success) listFiles(currentPath);
  else alert("Write failed: " + (msg.error || "Unknown error"));
}

function onFileDeleteResult(msg) {
  if (msg.success) listFiles(currentPath);
}

function onFileDownloadProgress(msg) {
  const downloaded = msg.amount || msg.bytesDownloaded || 0;
  const total = msg.totalSize || msg.totalBytes || 0;
  if (downloaded > 0 && total > 0) {
    updateProgress(Math.round((downloaded / total) * 100));
  }
}

function onFileDownloadResult(msg) {
  if (msg.success) {
    alert("Download complete");
    listFiles(currentPath);
  }
  hideProgress();
}

function showProgress(text) {
  const el = document.getElementById("file-progress");
  const textEl = document.getElementById("file-progress-text");
  if (el) el.style.display = "block";
  if (textEl) textEl.textContent = text;
}

function updateProgress(pct) {
  const fill = document.getElementById("file-progress-fill");
  const text = document.getElementById("file-progress-text");
  if (fill) fill.style.width = pct + "%";
  if (text) text.textContent = pct + "%";
}

function hideProgress() {
  const el = document.getElementById("file-progress");
  if (el) el.style.display = "none";
}

function formatSize(bytes) {
  if (!bytes) return "";
  if (bytes < 1024) return bytes + " B";
  if (bytes < 1048576) return (bytes / 1024).toFixed(1) + " KB";
  return (bytes / 1048576).toFixed(1) + " MB";
}

function escapePath(p) {
  return p.replace(/'/g, "\\'");
}

function escapeHtml(str) {
  const div = document.createElement("div");
  div.textContent = str;
  return div.innerHTML;
}
