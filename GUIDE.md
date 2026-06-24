# Phone Remote Control — Complete Setup & Usage Guide

## What This Is

A system to remotely control an Android phone from any browser. Two modes:

- **Local Mode**: Phone and browser on the same WiFi — no server needed
- **Remote Mode**: Phone connects via laptop relay anywhere in the world

---

## Project Structure

```
opencode/
├── server/                     # Node.js relay server (for remote mode)
│   ├── src/index.js            # Main entry point
│   ├── src/signaling.js        # WebSocket relay
│   ├── src/api.js              # REST API for device registration
│   ├── src/database.js         # SQLite device storage
│   ├── src/frontend/           # Web control interface
│   │   ├── login.html          # Login page
│   │   ├── dashboard.html      # Device list page
│   │   ├── remote.html         # Main remote control page
│   │   ├── css/style.css       # Dark theme styles
│   │   └── js/*.js             # Control logic modules
│   └── package.json
│
├── android-app/                # Android app (Kotlin + Compose)
│   ├── app/src/main/java/com/remotecontrol/
│   │   ├── MainActivity.kt     # Phone-side UI (Compose)
│   │   ├── RemoteControlService.kt  # Foreground service
│   │   ├── ConnectionManager.kt     # Dual-mode WebSocket
│   │   ├── LocalServerManager.kt    # Ktor embedded server
│   │   ├── ScreenCapturer.kt        # MediaProjection → JPEG
│   │   ├── AccessibilityCommandExecutor.kt  # Gesture injection
│   │   ├── FileManager.kt       # File operations
│   │   ├── AppLauncher.kt       # App management
│   │   ├── DeviceInfoProvider.kt # Battery/storage/network info
│   │   ├── CameraStreamer.kt    # Camera preview
│   │   ├── NotificationListener.kt  # Read notifications
│   │   ├── BootReceiver.kt      # Auto-start on boot
│   │   └── ...                  # Models + utilities
│   └── app/build.gradle.kts     # Android build config
│
└── GUIDE.md                    # You are here
```

---

## Part 1: Server Setup (Laptop)

### Prerequisites
- Node.js 18+ installed on your laptop
- npm (comes with Node.js)
- [cloudflared](https://developers.cloudflare.com/cloudflare-one/connections/connect-networks/downloads/) (for remote mode)

### Step 1: Start the Server

```bash
cd server
chmod +x start.sh

# Install dependencies (first time only)
npm install

# Start server
node src/index.js

# Or use the script:
./start.sh
```

Expected output:
```
╔══════════════════════════════════════════════════╗
║          Phone Remote Control Server             ║
╠══════════════════════════════════════════════════╣
║  Server running on http://0.0.0.0:3000           ║
║                                                  ║
║  For remote access:                             ║
║  cloudflared tunnel --url http://localhost:3000  ║
║                                                  ║
║  Open http://localhost:3000 in browser           ║
╚══════════════════════════════════════════════════╝
```

### Step 2: Expose to Internet (for Remote Mode Only)

In a **second terminal**, run:

```bash
cloudflared tunnel --url http://localhost:3000 OR & "C:\Program Files (x86)\cloudflared\cloudflared.exe" tunnel --url http://localhost:3000
```

This generates a URL like `https://random-name.trycloudflare.com`.

**Keep both terminals running.** The laptop must stay on and connected to the internet for remote mode to work.

---

## Part 2: Android App Setup

### Prerequisites
- Android Studio Hedgehog (2023.1.1) or later
- Android SDK 34 installed
- USB cable for initial debug install
- The old phone you want to control

### Step 1: Open in Android Studio

```bash
# From the project root
cd android-app
```

Open this folder in Android Studio:
- File → Open → Select `android-app/` directory
- Wait for Gradle sync to complete

### Step 2: Fix Gradle if Needed

If the Gradle sync fails due to version issues, update these files:

**`android-app/build.gradle.kts`**:
```kotlin
plugins {
    id("com.android.application") version "8.2.0" apply false  // Update to latest
    id("org.jetbrains.kotlin.android") version "1.9.21" apply false  // Update to latest
    kotlin("plugin.serialization") version "1.9.21" apply false
}
```

**`android-app/app/build.gradle.kts`**: Update `compileSdk` and `targetSdk` to match your installed SDK.

### Step 3: Enable Developer Options on Old Phone

1. Settings → About Phone → Tap "Build Number" 7 times
2. Settings → Developer Options → Enable "USB Debugging"
3. Settings → Developer Options → Enable "Install via USB"

### Step 4: Build & Install APK

```bash
# In Android Studio:
Build → Build Bundle(s) / APK(s) → Build APK(s)

# The APK will be at:
# android-app/app/build/outputs/apk/debug/app-debug.apk
```

Transfer the APK to your old phone and install it. Or connect via USB and click Run.

### Step 5: Grant Permissions

After installing, open the Phone Remote app. You need to grant these permissions in order:

1. **Enable Accessibility Service**:
   - Settings → Accessibility → Installed Apps → Phone Remote
   - Toggle ON → Confirm

2. **Disable Battery Optimization**:
   - Tap "Disable Battery Optimization" button in the app
   - Or: Settings → Apps → Phone Remote → Battery → Unrestricted
   - **Critical**: On Xiaomi/Huawei/OnePlus, also:
     - Settings → Apps → Permissions → Auto-start → Enable
     - Lock the app in recent tasks (pull down on app card)

3. **Allow Notifications** (Android 13+):
   - System will prompt. Allow.

---

## Part 3: Using Local Mode

**No server needed. Phone and browser must be on the same WiFi.**

### On the Phone:
1. Open Phone Remote app
2. Select "Local" mode
3. Note the displayed URL: `http://192.168.x.x:8080`
4. Tap "Start Service"

### On the Controlling Device (laptop/another phone):
1. Open a browser
2. Navigate to the URL shown on the phone: `http://192.168.x.x:8080`
3. You'll see the phone screen and control buttons immediately

### What Works in Local Mode:
- ✅ Real-time screen viewing
- ✅ Tap (click on screen)
- ✅ Swipe (click + drag)
- ✅ Back, Home, Recent Apps buttons
- ✅ Keyboard input (type on your keyboard → appears on phone)
- ✅ All sidebar features (files, apps, info, camera, clipboard)

---

## Part 4: Using Remote Mode

**Requires: laptop running server + Cloudflare Tunnel + both devices have internet.**

### Step 1: Register the Phone

1. Start the server and Cloudflare Tunnel on your laptop
2. Copy the Cloudflare URL: `https://random-name.trycloudflare.com`
3. Register your phone via API:

```bash
curl -X POST https://chart-innocent-sperm-champions.trycloudflare.com/api/register \
  -H "Content-Type: application/json" \
  -d '{"name":"My Old Phone","model":"Pixel 6","androidVersion":"14"}'
```
OR
````bash
curl -X POST "https://chart-innocent-sperm-champions.trycloudflare.com/api/register" ^
-H "Content-Type: application/json" ^
-d "{\"name\":\"My Old Phone\",\"model\":\"Pixel 6\",\"androidVersion\":\"14\"}"
```

Response:
```json
{
  "deviceId": "abc12345",
  "token": "a1b2c3d4e5f6...32-hex-chars...",
  "name": "My Old Phone"
}
```

**Save the token.** You'll need it for both the phone app and browser.

### Step 2: Connect the Phone

1. Open Phone Remote app on your old phone
2. Select "Remote" mode
3. Enter:
   - Server URL: `https://random-name.trycloudflare.com`
   - Auth Token: the token from Step 1
   - Device Name: any name you want
4. Tap "Start Service"
5. Grant screen recording permission when the system dialog appears
6. The phone will show "Connected" status

### Step 3: Control from Browser

1. Open `https://random-name.trycloudflare.com` in your browser
2. Enter the same auth token
3. Click "Connect"
4. You'll see the dashboard with your phone listed
5. Click "Control Device"
6. The remote control interface loads

---

## Part 5: Features Reference

### Screen Area
- **Click** = Tap on phone at that position
- **Click + Drag** = Swipe on phone
- **Double-click** = Long press (1.5s)
- **Scroll wheel** = Scroll up/down
- **Right-click** = Back button

### Keyboard Shortcuts
| Shortcut | Action |
|----------|--------|
| `Ctrl+Shift+B` | Back |
| `Ctrl+Shift+H` | Home |
| `Ctrl+Shift+R` | Recent Apps |
| `Ctrl+Shift+P` | Power |
| `Ctrl+Shift+↑` | Volume Up |
| `Ctrl+Shift+↓` | Volume Down |
| `Ctrl+Shift+S` | Rotate Screen |
| Type normally | Send text to phone |

### Input Tab
Home, Back, Recent, Power, Wake, Sleep, Rotate, Vol+/Vol- buttons.

### Keyboard Tab
- Text input box + Send button
- Special keys: Enter, Tab, Esc, Del, Space
- All keyboard shortcuts listed

### Files Tab
- Navigate phone file system (breadcrumb at top)
- **Upload**: Click "Upload" → Select file from your computer → Sent to phone
- **Download**: Click "DL" next to any file → Saved to your computer
- **Delete**: Click "Del" next to any file
- Progress bar shows transfer status

### Apps Tab
- Shows all installed apps in a grid
- Search bar to filter
- Tap to launch an app
- Long-click or double-tap → Force stop

### Info Tab
- Device model and Android version
- Battery level with visual bar
- Storage used/free with visual bar
- Network type and IP address
- Clipboard content (two-way synced)
- Recent notifications from phone

### Camera Tab
- "Front Camera" / "Rear Camera" buttons
- Live camera feed from phone
- "Stop" to end camera streaming

### Clipboard Sync
- **Phone → Browser**: Copy on phone → appears in browser sidebar automatically
- **Browser → Phone**: Copy on laptop → automatically pasted on phone
- Works both ways, updates every 2 seconds

---

## Part 6: Troubleshooting

### "AccessibilityService not enabled"
**Solution**: Settings → Accessibility → Phone Remote → Toggle ON.
This is required for tap, swipe, back, home, recent commands.
Screen viewing, file browsing, app listing work without it.

### Phone disconnects after screen off
**Solution**: The app keeps running, but screen streaming stops when the phone screen turns off (Android limitation). Stream will resume when the screen wakes up. You can still send commands (back, tap, etc.) to wake the phone.

### Connection keeps dropping (Remote Mode)
Check:
1. Is the laptop still running the server? (Terminal 1)
2. Is the Cloudflare Tunnel still up? (Terminal 2)
3. Is the phone connected to the internet? (WiFi or mobile data)
4. Did the laptop go to sleep? (Disable sleep in power settings)

### "Battery optimization" kills the app
**Solution**: This is the #1 issue on Chinese OEM phones (Xiaomi, Huawei, OnePlus, Oppo, Vivo).

**Xiaomi**:
- Settings → Apps → Manage Apps → Phone Remote → Battery saver → No restrictions
- Settings → Apps → Permissions → Autostart → ON

**Huawei**:
- Settings → Battery → Launch → Phone Remote → Manage manually → ALL ON

**OnePlus/Oppo**:
- Settings → Battery → Battery Optimization → Phone Remote → Don't optimize
- Recent apps → Lock the app

**Samsung**:
- Settings → Battery → Background usage limits → Never sleeping apps → Add Phone Remote

### Screen capture keeps asking permission
**Solution**: Android 12+ requires MediaProjection consent every time the service starts. This is a system limitation we cannot bypass. The dialog only shows once per session.

### Local mode not working
Check:
1. Phone and browser on the same WiFi network?
2. Check the phone's WiFi IP in the app's local mode display
3. Try `ping <phone-ip>` from laptop
4. Firewall on phone blocking port 8080? (Try a different port like 8088)

### Blank screen / No video
Check:
1. Did you grant screen recording permission?
2. Try lowering quality to "Low" (30%) or FPS to "5"
3. Is the phone screen on?
4. Check the browser console (F12) for errors

### App crashes on startup
**Solution**: The app was built with compileSdk=34. If your phone is on Android 13 (SDK 33) or earlier, rebuild with the correct target SDK, or ensure the phone is on Android 14+.

---

## Part 7: Important Constraints (Read This)

### Things the app CANNOT do:
- ❌ Work if the phone is off or dead battery
- ❌ Hide the persistent notification (Android requires it)
- ❌ Bypass the screen recording permission dialog (Android 12+)
- ❌ Stream video while phone screen is off (black frames)
- ❌ Work without internet in remote mode
- ❌ Inject touch gestures on the lock screen
- ❌ Be published on Google Play Store

### Battery Impact:
| Activity | Drain |
|----------|-------|
| Idle (connected, no streaming) | ~3-5%/hr |
| Screen streaming at 15fps | ~15-20%/hr |
| Plus file transfers or camera | +5-10%/hr |

### Bandwidth (Remote Mode, Cloudflare Free Tier):
| Quality | Data per Hour |
|---------|---------------|
| Low (30%) at 10fps | ~150-250 MB |
| Medium (60%) at 15fps | ~300-500 MB |
| High (85%) at 15fps | ~500-800 MB |

Cloudflare free tier: **1 GB/month**. Use Local mode for heavy use.

### Latency Expectations:
| Network | Tap → Response |
|---------|----------------|
| Same WiFi (Local mode) | ~50-100ms |
| Same WiFi (Remote via laptop) | ~100-200ms |
| 4G/5G mobile data | ~200-500ms |
| Poor connection | ~500-2000ms |

---

## Part 8: Architecture Summary

```
┌──────────────────────────────────────────────────────────────┐
│                    LOCAL MODE                                 │
│                                                              │
│  Phone (server on :8080)  ◄──── WebSocket ────►  Browser     │
│  - Ktor HTTP+WS server    same WiFi          - Canvas screen │
│  - MJPEG stream           no relay           - Input handler │
│  - Command execution                        - File browser   │
│                                                              │
└──────────────────────────────────────────────────────────────┘

┌──────────────────────────────────────────────────────────────┐
│                    REMOTE MODE                                │
│                                                              │
│  Phone ◄──WebSocket──► Laptop Server ◄──WebSocket──► Browser │
│                       (Node.js relay)                        │
│                            ↕                                 │
│                     Cloudflare Tunnel                         │
│                    (free, no open ports)                      │
│                                                              │
│  All communication: single WebSocket connection each          │
│  - Binary messages = MJPEG video frames (12 byte header)     │
│  - Text messages = JSON commands, files, clipboard, etc.     │
│  - Server is a DUMB RELAY: forwards bytes between peers      │
│                                                              │
└──────────────────────────────────────────────────────────────┘
```

### Protocol at a Glance

**Binary Frame (Video)**:
```
[4 bytes: seq num] [4 bytes: width] [4 bytes: height] [...JPEG data...]
```

**Text Message (Control)**:
```json
{"type":"command","id":"cmd_001","action":"tap","x":500,"y":300}
```

**Server does NOT decode or inspect frames. It's a pure relay.**

---

## Part 9: Security Notes

- The auth token is the only barrier to accessing your phone. Keep it secret.
- Cloudflare Tunnel provides TLS encryption automatically.
- All WebSocket connections use token authentication.
- The phone always shows a persistent notification when connected.
- Anyone with your token + server URL can control your phone while you're connected.
- Change the token periodically: delete the device via API and re-register.
- For local mode, anyone on the same WiFi can access the phone's control page. Consider adding a password in future versions.

---

## Quick Start (Cheat Sheet)

```bash
# Terminal 1: Start server
cd server && npm install && node src/index.js

# Terminal 2: Expose to internet
cloudflared tunnel --url http://localhost:3000

# Register phone
curl -X POST https://your-tunnel.trycloudflare.com/api/register \
  -H "Content-Type: application/json" \
  -d '{"name":"My Phone","model":"Pixel 6","androidVersion":"14"}'

# List devices
curl https://your-tunnel.trycloudflare.com/api/devices
```

Then:
1. Set up Android app with the token
2. Open browser to the tunnel URL
3. Control your phone from anywhere
