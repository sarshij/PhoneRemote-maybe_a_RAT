let isDragging = false;
let dragStartX = 0;
let dragStartY = 0;
let keyboardBuffer = "";
let keyboardTimer = null;

function initInputHandler() {
  const canvas = document.getElementById("screen-canvas");
  if (!canvas) return;

  canvas.addEventListener("mousedown", onMouseDown);
  canvas.addEventListener("mousemove", onMouseMove);
  canvas.addEventListener("mouseup", onMouseUp);
  canvas.addEventListener("dblclick", onDoubleClick);
  canvas.addEventListener("wheel", onWheel);
  canvas.addEventListener("contextmenu", e => e.preventDefault());

  canvas.addEventListener("touchstart", onTouchStart, { passive: false });
  canvas.addEventListener("touchmove", onTouchMove, { passive: false });
  canvas.addEventListener("touchend", onTouchEnd, { passive: false });

  document.addEventListener("keydown", onKeyDown);
  document.addEventListener("keyup", onKeyUp);

  const kbInput = document.getElementById("keyboard-input");
  if (kbInput) {
    kbInput.addEventListener("keydown", (e) => {
      if (e.key === "Enter") sendKeyboardText();
    });
  }
}

function scaleCoordinates(clientX, clientY) {
  const rect = screenCanvas.getBoundingClientRect();
  const scale = Math.min(
    screenCanvas.width / phoneWidth,
    screenCanvas.height / phoneHeight
  );
  const displayW = phoneWidth * scale;
  const displayH = phoneHeight * scale;
  const offsetX = (screenCanvas.width - displayW) / 2;
  const offsetY = (screenCanvas.height - displayH) / 2;

  const x = Math.round((clientX - rect.left - offsetX) / scale);
  const y = Math.round((clientY - rect.top - offsetY) / scale);

  return {
    x: Math.max(0, Math.min(x, phoneWidth - 1)),
    y: Math.max(0, Math.min(y, phoneHeight - 1)),
  };
}

function onMouseDown(e) {
  const pos = scaleCoordinates(e.clientX, e.clientY);
  isDragging = true;
  dragStartX = pos.x;
  dragStartY = pos.y;
}

function onMouseMove(e) {
  if (!isDragging) return;
  const pos = scaleCoordinates(e.clientX, e.clientY);
  const dx = pos.x - dragStartX;
  const dy = pos.y - dragStartY;
  if (Math.abs(dx) > 20 || Math.abs(dy) > 20) {
    isDragging = false;
    sendCommand("swipe", {
      x1: dragStartX, y1: dragStartY,
      x2: pos.x, y2: pos.y,
      durationMs: 300,
    });
  }
}

function onMouseUp(e) {
  if (isDragging) {
    isDragging = false;
    const pos = scaleCoordinates(e.clientX, e.clientY);
    sendCommand("tap", { x: pos.x, y: pos.y });
  }
}

function onDoubleClick(e) {
  const pos = scaleCoordinates(e.clientX, e.clientY);
  sendCommand("long_press", { x: pos.x, y: pos.y, durationMs: 1500 });
}

function onWheel(e) {
  const direction = e.deltaY > 0 ? "down" : "up";
  sendCommand("scroll", { direction, amount: Math.abs(Math.round(e.deltaY)) });
}

let lastTouch = null;
function onTouchStart(e) {
  e.preventDefault();
  const touch = e.touches[0];
  if (!touch) return;
  const pos = scaleCoordinates(touch.clientX, touch.clientY);
  lastTouch = { x: pos.x, y: pos.y, time: Date.now() };
  isDragging = true;
  dragStartX = pos.x;
  dragStartY = pos.y;
}

function onTouchMove(e) {
  e.preventDefault();
  if (!isDragging || !e.touches[0]) return;
  const pos = scaleCoordinates(e.touches[0].clientX, e.touches[0].clientY);
  const dx = pos.x - dragStartX;
  const dy = pos.y - dragStartY;
  if (Math.abs(dx) > 20 || Math.abs(dy) > 20) {
    isDragging = false;
    sendCommand("swipe", {
      x1: dragStartX, y1: dragStartY,
      x2: pos.x, y2: pos.y,
      durationMs: 200,
    });
  }
}

function onTouchEnd(e) {
  e.preventDefault();
  if (isDragging) {
    isDragging = false;
    const elapsed = Date.now() - lastTouch.time;
    if (elapsed > 800) {
      sendCommand("long_press", { x: lastTouch.x, y: lastTouch.y, durationMs: 1500 });
    } else {
      sendCommand("tap", { x: lastTouch.x, y: lastTouch.y });
    }
  }
}

function onKeyDown(e) {
  if (e.ctrlKey && e.shiftKey) {
    e.preventDefault();
    switch (e.key) {
      case "B": case "b": sendCommand("go_back"); return;
      case "H": case "h": sendCommand("go_home"); return;
      case "R": case "r": sendCommand("recent_apps"); return;
      case "P": case "p": sendCommand("power"); return;
      case "S": case "s": sendCommand("rotate"); return;
    }
    if (e.key === "ArrowUp") { sendCommand("volume_up"); return; }
    if (e.key === "ArrowDown") { sendCommand("volume_down"); return; }
    return;
  }

  if (e.key === "Backspace") return;
  if (e.target.tagName === "INPUT" || e.target.tagName === "TEXTAREA") return;

  if (e.key.length === 1) {
    keyboardBuffer += e.key;
    clearTimeout(keyboardTimer);
    keyboardTimer = setTimeout(() => {
      if (keyboardBuffer) {
        sendCommand("type_text", { text: keyboardBuffer });
        keyboardBuffer = "";
      }
    }, 500);
  }
}

function onKeyUp(e) {
  if (e.key === "Backspace" && keyboardBuffer) {
    keyboardBuffer = keyboardBuffer.slice(0, -1);
  }
}
