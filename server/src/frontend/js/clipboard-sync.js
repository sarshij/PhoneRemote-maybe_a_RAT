let lastClipboardText = "";

function initClipboardSync() {
  document.addEventListener("copy", () => {
    setTimeout(() => {
      navigator.clipboard.readText().then(text => {
        if (text && text !== lastClipboardText) {
          lastClipboardText = text;
          sendMessage({ type: "clipboard_update", text });
        }
      }).catch(() => {});
    }, 100);
  });

  setInterval(() => {
    navigator.clipboard.readText().then(text => {
      if (text && text !== lastClipboardText) {
        lastClipboardText = text;
        sendMessage({ type: "clipboard_update", text });
      }
    }).catch(() => {});
  }, 2000);
}

function onClipboardUpdate(msg) {
  if (msg.text && msg.text !== lastClipboardText) {
    lastClipboardText = msg.text;
    navigator.clipboard.writeText(msg.text).catch(() => {});
    updateClipboardDisplay(msg.text);
  }
}

function updateClipboardDisplay(text) {
  const infoContent = document.getElementById("info-content");
  if (!infoContent) return;
  const existing = document.getElementById("clipboard-display");
  if (existing) {
    existing.textContent = text.length > 100 ? text.slice(0, 100) + "..." : text;
  }
}
