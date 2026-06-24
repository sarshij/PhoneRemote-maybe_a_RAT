const screenCanvas = document.getElementById("screen-canvas");
const screenCtx = screenCanvas.getContext("2d");
let lastFrameTime = 0;
let frameCount = 0;
let fpsInterval = null;
let currentFps = 0;
let phoneWidth = 1080;
let phoneHeight = 1920;
let frameBuffer = null;

function initScreenViewer() {
  resizeCanvas();
  window.addEventListener("resize", resizeCanvas);

  fpsInterval = setInterval(() => {
    currentFps = frameCount;
    frameCount = 0;
    document.getElementById("fps-display").textContent = currentFps + " fps";
  }, 1000);
}

function resizeCanvas() {
  const area = document.getElementById("screen-area");
  if (!area || !screenCanvas) return;
  screenCanvas.width = area.clientWidth;
  screenCanvas.height = area.clientHeight;
  drawFrame();
}

function handleVideoFrame(blob) {
  if (isPaused) return;

  const now = Date.now();
  if (now - lastFrameTime < 1000 / targetFps) return;
  lastFrameTime = now;

  blob.arrayBuffer().then(buffer => {
    const view = new DataView(buffer);
    const seq = view.getUint32(0);
    const w = view.getUint32(4);
    const h = view.getUint32(8);
    const jpegData = buffer.slice(12);

    phoneWidth = w;
    phoneHeight = h;

    createImageBitmap(new Blob([jpegData], { type: "image/jpeg" }))
      .then(bitmap => {
        frameBuffer = bitmap;
        drawFrame();
        bitmap.close();
        frameCount++;
      })
      .catch(err => console.warn("[Screen] Decode error:", err));
  });
}

function drawFrame() {
  if (!frameBuffer || !screenCanvas || !screenCtx) return;
  screenCtx.clearRect(0, 0, screenCanvas.width, screenCanvas.height);
  const scale = Math.min(
    screenCanvas.width / phoneWidth,
    screenCanvas.height / phoneHeight
  );
  const w = phoneWidth * scale;
  const h = phoneHeight * scale;
  const x = (screenCanvas.width - w) / 2;
  const y = (screenCanvas.height - h) / 2;
  screenCtx.drawImage(frameBuffer, x, y, w, h);
}

function togglePause() {
  isPaused = !isPaused;
  document.getElementById("pause-btn").textContent = isPaused ? "Resume" : "Pause";
}

function setTargetFps(fps) {
  targetFps = parseInt(fps);
  sendCommand("set_fps", { fps: targetFps });
}

function setQuality(q) {
  quality = parseInt(q);
  sendCommand("set_quality", { quality });
}
