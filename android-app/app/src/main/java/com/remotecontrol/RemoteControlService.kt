package com.remotecontrol

import android.app.*
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.display.DisplayManager
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.IBinder
import android.util.Log
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import com.remotecontrol.model.*
import com.remotecontrol.util.NetworkUtils
import com.remotecontrol.util.PreferencesManager
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

class RemoteControlService : Service() {

    companion object {
        private const val TAG = "RemoteControlService"
        private const val NOTIFICATION_ID = 1001
        private const val CHANNEL_ID = "remote_control_channel"

        var instance: RemoteControlService? = null
            private set

        // Set by MainActivity before starting service
        var pendingMediaProjection: MediaProjection? = null
        var pendingConfig: ConnectionConfig? = null
    }

    private val serviceScope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private val prefs by lazy { PreferencesManager(this) }

    private lateinit var localServerManager: LocalServerManager
    private lateinit var connectionManager: ConnectionManager
    private lateinit var fileManager: FileManager
    private lateinit var appLauncher: AppLauncher
    private lateinit var deviceInfoProvider: DeviceInfoProvider

    private var screenCapturer: ScreenCapturer? = null
    private var cameraStreamer: CameraStreamer? = null
    private var mediaProjection: MediaProjection? = null
    private var config: ConnectionConfig? = null
    private var notificationUpdateJob: Job? = null

    private val _serviceState = MutableStateFlow(ServiceState.IDLE)
    val serviceState: StateFlow<ServiceState> = _serviceState.asStateFlow()

    enum class ServiceState { IDLE, CONNECTING, CONNECTED, ERROR }

    override fun onCreate() {
        super.onCreate()
        instance = this
        localServerManager = LocalServerManager(this)
        connectionManager = ConnectionManager(serviceScope, localServerManager)
        fileManager = FileManager()
        appLauncher = AppLauncher(this)
        deviceInfoProvider = DeviceInfoProvider(this)
        createNotificationChannel()

        Log.i(TAG, "Service created")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            "connect" -> handleConnect(intent)
            "disconnect" -> handleDisconnect()
            "auto_connect" -> handleAutoConnect()
            "stop" -> {
                handleDisconnect()
                stopSelf()
            }
        }
        return START_STICKY
    }

    private fun handleConnect(intent: Intent) {
        val cfg = pendingConfig ?: return
        config = cfg
        pendingConfig = null
        _serviceState.value = ServiceState.CONNECTING

        val projection = pendingMediaProjection
        if (projection != null && cfg.mode == ConnectionMode.REMOTE) {
            mediaProjection = projection
            pendingMediaProjection = null
            startScreenCapture(projection)
        }

        val notificationText = when (cfg.mode) {
            ConnectionMode.REMOTE -> "Remote mode"
            ConnectionMode.LOCAL -> "Local mode on :${cfg.localPort}"
        }
        startForeground(NOTIFICATION_ID, createNotification(notificationText, cfg.mode))

        connectionManager.connect(cfg) { deviceId ->
            if (cfg.mode == ConnectionMode.REMOTE) {
                registerWithServer(deviceId)
            }
        }

        serviceScope.launch {
            connectionManager.connectionState.collect { state ->
                when (state) {
                    is ConnectionState.Connected -> _serviceState.value = ServiceState.CONNECTED
                    is ConnectionState.Error -> _serviceState.value = ServiceState.ERROR
                    is ConnectionState.Disconnected -> {
                        if (_serviceState.value != ServiceState.IDLE) {
                            _serviceState.value = ServiceState.IDLE
                        }
                    }
                    is ConnectionState.Connecting -> _serviceState.value = ServiceState.CONNECTING
                }
            }
        }

        startCommandHandler()
        startNotificationUpdater()
    }

    private fun handleDisconnect() {
        stopScreenCapture()
        stopCameraStream()
        connectionManager.disconnect()
        localServerManager.stop()
        mediaProjection?.stop()
        mediaProjection = null
        notificationUpdateJob?.cancel()
        _serviceState.value = ServiceState.IDLE
        stopForeground(STOP_FOREGROUND_REMOVE)
        Log.i(TAG, "Disconnected")
    }

    private fun handleAutoConnect() {
        if (prefs.serverRegistered && prefs.serverUrl.isNotEmpty() && prefs.authToken.isNotEmpty()) {
            Log.i(TAG, "Auto-connecting to server")
            val cfg = ConnectionConfig(
                mode = ConnectionMode.REMOTE,
                serverUrl = prefs.serverUrl,
                authToken = prefs.authToken,
            )
            pendingConfig = cfg
            handleConnect(Intent("connect"))
        }
    }

    private fun startScreenCapture(projection: MediaProjection) {
        val wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val capturer = ScreenCapturer(projection, wm) { jpeg, w, h ->
            connectionManager.sendVideoFrame(jpeg, w, h)
        }
        capturer.setQuality(prefs.quality)
        capturer.setTargetFps(prefs.targetFps)
        capturer.start()
        screenCapturer = capturer
        connectionManager.setScreenCapturer(capturer)
    }

    private fun stopScreenCapture() {
        screenCapturer?.stop()
        screenCapturer = null
        connectionManager.setScreenCapturer(null)
    }

    private fun stopCameraStream() {
        cameraStreamer?.stop()
        cameraStreamer = null
    }

    private fun startCommandHandler() {
        serviceScope.launch {
            for (msg in connectionManager.incomingMessages) {
                handleIncomingCommand(msg)
            }
        }
    }

    private suspend fun handleIncomingCommand(msg: ControlMessage) {
        when (msg.type) {
            MessageType.COMMAND.value -> handleCommand(msg)
            MessageType.DEVICE_INFO_REQUEST.value -> sendDeviceInfo(msg)
            MessageType.APP_LIST.value -> sendAppList(msg)
            MessageType.FILE_LIST.value -> handleFileList(msg)
            MessageType.FILE_READ.value -> handleFileRead(msg)
            MessageType.FILE_WRITE.value -> handleFileWrite(msg)
            MessageType.FILE_DELETE.value -> handleFileDelete(msg)
            MessageType.FILE_DOWNLOAD.value -> handleFileDownload(msg)
            MessageType.CLIPBOARD_UPDATE.value -> {
                msg.text?.let { updateClipboard(it) }
            }
            MessageType.CLIPBOARD_REQUEST.value -> sendClipboardContent(msg)
            MessageType.CAMERA_FRAME.value -> {
                // Camera frames are sent separately
            }
            MessageType.SCREEN_STATUS.value -> {
                connectionManager.sendMessage(ControlMessage(
                    type = MessageType.SCREEN_STATUS.value, id = msg.id,
                    text = if (screenCapturer?.isActive() == true) "on" else "off"
                ))
            }
            else -> Log.w(TAG, "Unknown message type: ${msg.type}")
        }
    }

    private suspend fun handleCommand(msg: ControlMessage) {
        val action = CommandAction.fromValue(msg.action ?: "") ?: return

        when (action) {
            CommandAction.LAUNCH_APP -> {
                val success = msg.packageName?.let { appLauncher.launchApp(it) } ?: false
                connectionManager.sendMessage(ControlMessage(
                    type = MessageType.COMMAND_RESULT.value, id = msg.id,
                    success = success, error = if (success) null else "Launch failed"
                ))
            }
            CommandAction.FORCE_STOP_APP -> {
                val success = msg.packageName?.let { appLauncher.forceStopApp(it) } ?: false
                connectionManager.sendMessage(ControlMessage(
                    type = MessageType.COMMAND_RESULT.value, id = msg.id,
                    success = success
                ))
            }
            CommandAction.UNINSTALL_APP -> {
                val success = msg.packageName?.let { appLauncher.uninstallApp(it) } ?: false
                connectionManager.sendMessage(ControlMessage(
                    type = MessageType.COMMAND_RESULT.value, id = msg.id,
                    success = success
                ))
            }
            CommandAction.SET_FPS -> {
                msg.fps?.let { screenCapturer?.setTargetFps(it) }
                connectionManager.sendMessage(ControlMessage(
                    type = MessageType.COMMAND_RESULT.value, id = msg.id, success = true
                ))
            }
            CommandAction.SET_QUALITY -> {
                msg.quality?.let { screenCapturer?.setQuality(it) }
                connectionManager.sendMessage(ControlMessage(
                    type = MessageType.COMMAND_RESULT.value, id = msg.id, success = true
                ))
            }
            else -> {
                val executor = AccessibilityCommandExecutor.instance
                if (executor != null) {
                    executor.executeCommand(msg) { result ->
                        connectionManager.sendMessage(result)
                    }
                } else {
                    connectionManager.sendMessage(ControlMessage(
                        type = MessageType.COMMAND_RESULT.value, id = msg.id,
                        success = false, error = "AccessibilityService not enabled"
                    ))
                }
            }
        }
    }

    private suspend fun sendDeviceInfo(request: ControlMessage) {
        val info = deviceInfoProvider.getDeviceInfo()
        connectionManager.sendMessage(ControlMessage(
            type = MessageType.DEVICE_INFO.value, id = request.id,
            model = info.model,
            manufacturer = info.manufacturer,
            androidVersion = info.androidVersion,
            sdkLevel = info.sdkLevel,
            batteryPercent = info.batteryPercent,
            batteryCharging = info.batteryCharging,
            storageTotal = info.storageTotal,
            storageFree = info.storageFree,
            networkType = info.networkType,
            ipAddress = info.ipAddress,
        ))
    }

    private suspend fun sendAppList(request: ControlMessage) {
        val apps = appLauncher.getInstalledApps()
        val appListJson = apps.joinToString(",", "[", "]") { app ->
            """{"name":"${app.name.replace("\"", "\\\"")}","packageName":"${app.packageName}","icon":"${app.icon ?: ""}"}"""
        }
        connectionManager.sendMessage(ControlMessage(
            type = MessageType.APP_LIST_RESULT.value, id = request.id,
            data = appListJson,
        ))
    }

    private suspend fun handleFileList(msg: ControlMessage) {
        val path = msg.path ?: "/storage/emulated/0"
        val result = fileManager.listDirectory(path)
        result.onSuccess { entries ->
            val filesJson = entries.joinToString(",", "[", "]") { f ->
                """{"name":"${f.name.replace("\"", "\\\"")}","fullPath":"${f.fullPath.replace("\"", "\\\"")}","isDir":${f.isDir},"size":${f.size},"modified":"${f.modified}"}"""
            }
            connectionManager.sendMessage(ControlMessage(
                type = MessageType.FILE_LIST_RESULT.value, id = msg.id,
                success = true, path = path, data = filesJson,
            ))
        }.onFailure { e ->
            connectionManager.sendMessage(ControlMessage(
                type = MessageType.FILE_LIST_RESULT.value, id = msg.id,
                success = false, error = e.message,
            ))
        }
    }

    private suspend fun handleFileRead(msg: ControlMessage) {
        val path = msg.path ?: return
        val offset = msg.offset ?: 0
        val result = fileManager.readFileChunk(path, offset)
        result.onSuccess { readResult ->
            connectionManager.sendMessage(ControlMessage(
                type = MessageType.FILE_CHUNK.value, id = msg.id,
                path = path, offset = readResult.offset.toInt(),
                data = readResult.data, success = true,
                totalSize = readResult.totalSize,
                isLast = readResult.isLast,
            ))
        }.onFailure { e ->
            connectionManager.sendMessage(ControlMessage(
                type = MessageType.FILE_CHUNK.value, id = msg.id,
                success = false, error = e.message,
            ))
        }
    }

    private suspend fun handleFileWrite(msg: ControlMessage) {
        val path = msg.path ?: return
        val data = msg.data ?: return
        val append = msg.append ?: false
        val result = fileManager.writeFile(path, data, append)
        result.onSuccess {
            connectionManager.sendMessage(ControlMessage(
                type = MessageType.FILE_WRITE_RESULT.value, id = msg.id, success = true,
            ))
        }.onFailure { e ->
            connectionManager.sendMessage(ControlMessage(
                type = MessageType.FILE_WRITE_RESULT.value, id = msg.id,
                success = false, error = e.message,
            ))
        }
    }

    private suspend fun handleFileDelete(msg: ControlMessage) {
        val path = msg.path ?: return
        val result = fileManager.deleteFile(path)
        result.onSuccess {
            connectionManager.sendMessage(ControlMessage(
                type = MessageType.FILE_DELETE_RESULT.value, id = msg.id, success = true,
            ))
        }.onFailure { e ->
            connectionManager.sendMessage(ControlMessage(
                type = MessageType.FILE_DELETE_RESULT.value, id = msg.id,
                success = false, error = e.message,
            ))
        }
    }

    private suspend fun handleFileDownload(msg: ControlMessage) {
        val url = msg.url ?: return
        val destination = msg.destination ?: return
        val result = fileManager.downloadFromUrl(url, destination) { downloaded, total ->
            serviceScope.launch {
                connectionManager.sendMessage(ControlMessage(
                    type = MessageType.FILE_DOWNLOAD_PROGRESS.value,
                    amount = downloaded.toInt(),
                    level = total.toInt(),
                ))
            }
        }
        result.onSuccess {
            connectionManager.sendMessage(ControlMessage(
                type = MessageType.FILE_DOWNLOAD_RESULT.value, id = msg.id, success = true,
            ))
        }.onFailure { e ->
            connectionManager.sendMessage(ControlMessage(
                type = MessageType.FILE_DOWNLOAD_RESULT.value, id = msg.id,
                success = false, error = e.message,
            ))
        }
    }

    private suspend fun updateClipboard(text: String) {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        clipboard.setPrimaryClip(android.content.ClipData.newPlainText("remote", text))
    }

    private suspend fun sendClipboardContent(request: ControlMessage) {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        val clip = clipboard.primaryClip
        val text = if (clip != null && clip.itemCount > 0) {
            clip.getItemAt(0)?.text?.toString() ?: ""
        } else ""
        connectionManager.sendMessage(ControlMessage(
            type = MessageType.CLIPBOARD_UPDATE.value, id = request.id, text = text,
        ))
    }

    private fun registerWithServer(deviceId: String) {
        prefs.deviceId = deviceId
        prefs.serverRegistered = true
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.notification_channel_desc)
                setShowBadge(false)
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(channel)
        }
    }

    private fun createNotification(text: String, mode: ConnectionMode): Notification {
        val disconnectIntent = Intent(this, RemoteControlService::class.java).apply {
            action = "disconnect"
        }
        val disconnectPendingIntent = PendingIntent.getService(
            this, 0, disconnectIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPendingIntent = PendingIntent.getActivity(
            this, 0, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_menu_share)
            .setOngoing(true)
            .setContentIntent(openPendingIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Disconnect", disconnectPendingIntent)
            .build()
    }

    private fun startNotificationUpdater() {
        notificationUpdateJob = serviceScope.launch {
            while (true) {
                delay(5000)
                val mode = config?.mode
                val state = _serviceState.value
                val text = when {
                    state == ServiceState.CONNECTED && mode == ConnectionMode.LOCAL ->
                        "Local: ${NetworkUtils.getLocalIpAddress(this@RemoteControlService)}:${config?.localPort ?: 8080}"
                    state == ServiceState.CONNECTED && mode == ConnectionMode.REMOTE ->
                        "Remote — Connected"
                    state == ServiceState.CONNECTING -> "Connecting..."
                    state == ServiceState.ERROR -> "Connection error"
                    else -> "Disconnected"
                }
                val notification = createNotification(text, mode ?: ConnectionMode.REMOTE)
                val nm = getSystemService(NotificationManager::class.java)
                nm.notify(NOTIFICATION_ID, notification)
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        instance = null
        handleDisconnect()
        serviceScope.cancel()
        Log.i(TAG, "Service destroyed")
    }
}
