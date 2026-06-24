# 📱 Athena - Phone Remote Control

![Android](https://img.shields.io/badge/Android-3DDC84?style=for-the-badge&logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-0095D5?style=for-the-badge&logo=kotlin&logoColor=white)
![Node.js](https://img.shields.io/badge/Node.js-43853D?style=for-the-badge&logo=node.js&logoColor=white)
![Status](https://img.shields.io/badge/Status-Active-brightgreen?style=for-the-badge)

A powerful, robust system to remotely control your Android phone directly from any web browser. 

## 🚀 Modes of Operation

- 🏠 **Local Mode**: Phone and browser on the same WiFi network — no central server needed.
- 🌍 **Remote Mode**: Phone connects via a relay server (your laptop) to be accessed from anywhere in the world.

---

## ✨ Features

- **Real-time Screen Viewing**: Watch your phone's screen with low latency.
- **Full Touch Control**: Supports taps, swipes, and long presses seamlessly.
- **Keyboard Input**: Type directly from your computer keyboard to your phone.
- **Hardware Keys**: Virtual buttons for Back, Home, Recent Apps, Power, and Volume control.
- **File Manager**: Easily browse, upload, download, and delete files on your phone.
- **App Manager**: View installed apps, launch them, or force stop them.
- **Camera Stream**: View live feeds from both front and rear cameras.
- **Device Info**: Monitor battery level, storage, network type, and IP address.
- **Clipboard Sync**: Automatic two-way clipboard synchronization between browser and phone.

---

## 🏗️ Project Structure

The project consists of two main components:

- **`server/`**: A Node.js relay server for handling Remote Mode connections. Includes a REST API, WebSocket signaling, and the web control interface.
- **`android-app/`**: An Android application built with Kotlin and Jetpack Compose that acts as the client on the phone.

---

## ⚙️ Architecture

```mermaid
graph TD
    subgraph Local Mode
        P1[Android Phone <br> Server on :8080] <-->|WebSocket <br> Same WiFi| B1[Web Browser]
    end

    subgraph Remote Mode
        P2[Android Phone] <-->|WebSocket| S[Laptop Server <br> Node.js Relay]
        S <-->|WebSocket via <br> Cloudflare Tunnel| B2[Web Browser]
    end
```

All communication occurs over a single WebSocket connection:
- **Binary Messages**: MJPEG video frames.
- **Text Messages**: JSON commands (control, files, clipboard).

---

## 🛠️ Setup & Installation

### Part 1: Server Setup (Laptop)

Required for **Remote Mode**. Ensure you have Node.js 18+ and `cloudflared` installed.

```bash
cd server
npm install
npm start # or node src/index.js
```

**Expose to the Internet:**
In a separate terminal, start the Cloudflare tunnel:
```bash
cloudflared tunnel --url http://localhost:3000
```
*Keep both terminals running for remote access.*

### Part 2: Android App Setup

1. Open the `android-app` folder in Android Studio (Hedgehog 2023.1.1 or later).
2. Ensure you have Android SDK 34 installed.
3. Enable **Developer Options** and **USB Debugging** on your target phone.
4. Build the APK and install it on your device.
5. **Critical Permissions**: 
   - Enable Accessibility Service (for touch control)
   - Disable Battery Optimization (to keep the app running)
   - Allow Notifications (Android 13+)

---

## 📖 Usage Guide

### Local Mode (Same WiFi)
1. Open the app and select **Local**.
2. Note the URL displayed (e.g., `http://192.168.x.x:8080`).
3. Tap **Start Service**.
4. Open the URL in your computer's browser.

### Remote Mode (Anywhere)
1. Start your local server and Cloudflare tunnel.
2. Register your device via the API:
   ```bash
   curl -X POST https://your-tunnel.trycloudflare.com/api/register \
     -H "Content-Type: application/json" \
     -d '{"name":"My Phone","model":"Pixel","androidVersion":"14"}'
   ```
3. Save the returned `token`.
4. In the Android app, select **Remote**, enter the Tunnel URL and Auth Token, then tap **Start Service**.
5. Open the Tunnel URL in your browser, enter the token, and connect!

---

## ⌨️ Keyboard Shortcuts

| Shortcut | Action |
|----------|--------|
| `Ctrl+Shift+B` | Back |
| `Ctrl+Shift+H` | Home |
| `Ctrl+Shift+R` | Recent Apps |
| `Ctrl+Shift+P` | Power |
| `Ctrl+Shift+↑` | Volume Up |
| `Ctrl+Shift+↓` | Volume Down |
| `Ctrl+Shift+S` | Rotate Screen |
| Normal Typing | Send text to phone |

---

## ⚠️ Troubleshooting & Constraints

- **App Killed in Background**: Disable battery optimizations (especially crucial on Xiaomi, Huawei, OnePlus).
- **No Touch Control**: Ensure the Accessibility Service is enabled for the app.
- **Screen Limitations**: Streaming stops when the phone screen is completely off, and gestures cannot be injected on the lock screen.
- **Permission Dialog**: Android 12+ requires accepting the MediaProjection dialog on every service start.

---

## 🛡️ Security Notes
- The authentication token is your only barrier to access. Keep it secure.
- Remote connections are encrypted via Cloudflare's TLS.
- In Local mode, anyone on the same WiFi can access the control page.

---

## Credits
Built by **SARSHIJ KARN**
