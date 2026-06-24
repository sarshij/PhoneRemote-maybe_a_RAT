package com.remotecontrol

import android.util.Log
import com.remotecontrol.model.ConnectionConfig
import com.remotecontrol.model.ConnectionMode
import com.remotecontrol.model.ConnectionState
import com.remotecontrol.model.ControlMessage
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import io.ktor.websocket.Frame
import okhttp3.*
import okio.ByteString
import okio.ByteString.Companion.toByteString
import java.net.URI
import java.util.concurrent.TimeUnit
import kotlin.random.Random

class ConnectionManager(
    private val appScope: CoroutineScope,
    private val localServerManager: LocalServerManager,
) {
    private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _incomingMessages = Channel<ControlMessage>(Channel.BUFFERED)
    val incomingMessages = _incomingMessages

    private var webSocket: WebSocket? = null
    private var okHttpClient: OkHttpClient? = null
    private var config: ConnectionConfig? = null
    private var heartbeatJob: Job? = null
    private var reconnectJob: Job? = null
    private var screenCapturer: ScreenCapturer? = null
    private var reconnectAttempts = 0
    private val maxReconnectDelay = 60000L

    fun setScreenCapturer(capturer: ScreenCapturer?) {
        screenCapturer = capturer
    }

    fun connect(cfg: ConnectionConfig, onRegistered: ((String) -> Unit)? = null) {
        if (_connectionState.value is ConnectionState.Connected) {
            disconnect()
        }
        config = cfg
        _connectionState.value = ConnectionState.Connecting

        when (cfg.mode) {
            ConnectionMode.REMOTE -> connectRemote(cfg, onRegistered)
            ConnectionMode.LOCAL -> connectLocal(cfg)
        }
    }

    private fun connectRemote(cfg: ConnectionConfig, onRegistered: ((String) -> Unit)? = null) {
        reconnectAttempts = 0
        val wsUrl = cfg.serverUrl
            .replace("http://", "ws://")
            .replace("https://", "wss://")
            .trimEnd('/') + "/ws/phone?token=" + cfg.authToken

        val client = OkHttpClient.Builder()
            .pingInterval(30, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .build()
        okHttpClient = client

        val request = Request.Builder()
            .url(wsUrl)
            .build()

        webSocket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(ws: WebSocket, response: Response) {
                Log.i(TAG, "Remote WebSocket opened")
                reconnectAttempts = 0
                _connectionState.value = ConnectionState.Connected(
                    ConnectionMode.REMOTE, cfg.authToken
                )
                startHeartbeat()
            }

            override fun onMessage(ws: WebSocket, text: String) {
                handleTextMessage(text)
            }

            override fun onMessage(ws: WebSocket, bytes: ByteString) {
                // Binary messages from browser (unused direction)
            }

            override fun onClosing(ws: WebSocket, code: Int, reason: String) {
                Log.i(TAG, "Remote WS closing: $code $reason")
            }

            override fun onClosed(ws: WebSocket, code: Int, reason: String) {
                Log.i(TAG, "Remote WS closed: $code $reason")
                handleDisconnect()
            }

            override fun onFailure(ws: WebSocket, t: Throwable, response: Response?) {
                Log.e(TAG, "Remote WS failure: ${t.message}")
                handleDisconnect()
            }
        })
    }

    private fun connectLocal(cfg: ConnectionConfig) {
        localServerManager.start(cfg.localPort)
        localServerManager.onConnection = { ws ->
            _connectionState.value = ConnectionState.Connected(
                ConnectionMode.LOCAL, "local"
            )
            appScope.launch {
                ws.send(Frame.Text("""{"type":"hello","device":"${android.os.Build.MODEL}","version":"1.0.0"}"""))
            }
            startHeartbeat()
        }
        localServerManager.onMessage = { ws, text ->
            handleTextMessage(text)
        }
        localServerManager.onDisconnect = {
            handleDisconnect()
        }
        _connectionState.value = ConnectionState.Connected(
            ConnectionMode.LOCAL, "local"
        )
    }

    private fun handleTextMessage(text: String) {
        try {
            val msg = ControlMessage.fromJson(text)
            if (msg.type == "ping") {
                sendMessage(ControlMessage(type = "pong"))
                return
            }
            _incomingMessages.trySend(msg)
        } catch (e: Exception) {
            Log.w(TAG, "Invalid JSON: ${e.message}")
        }
    }

    private fun handleDisconnect() {
        _connectionState.value = ConnectionState.Disconnected
        heartbeatJob?.cancel()
        if (config?.mode == ConnectionMode.REMOTE) {
            scheduleReconnect()
        }
    }

    private fun scheduleReconnect() {
        reconnectJob?.cancel()
        val config = config ?: return
        reconnectAttempts++
        val delay = (1000L * (1 shl (reconnectAttempts - 1).coerceAtMost(6)))
            .coerceAtMost(maxReconnectDelay)
        Log.i(TAG, "Reconnecting in ${delay}ms (attempt $reconnectAttempts)")

        reconnectJob = appScope.launch {
            delay(delay)
            if (_connectionState.value !is ConnectionState.Connected) {
                connectRemote(config)
            }
        }
    }

    private fun startHeartbeat() {
        heartbeatJob?.cancel()
        heartbeatJob = appScope.launch {
            while (true) {
                delay(30000)
                sendMessage(ControlMessage(type = "ping"))
            }
        }
    }

    fun sendMessage(msg: ControlMessage) {
        val json = msg.toJson()
        when (config?.mode) {
            ConnectionMode.REMOTE -> {
                webSocket?.send(json)
            }
            ConnectionMode.LOCAL -> {
                localServerManager.broadcast(json)
            }
            null -> {}
        }
    }

    fun sendVideoFrame(jpegBytes: ByteArray, width: Int, height: Int) {
        val header = ByteArray(12)
        val seq = (Math.random() * Int.MAX_VALUE).toInt()
        header[0] = (seq shr 24).toByte()
        header[1] = (seq shr 16).toByte()
        header[2] = (seq shr 8).toByte()
        header[3] = seq.toByte()
        header[4] = (width shr 24).toByte()
        header[5] = (width shr 16).toByte()
        header[6] = (width shr 8).toByte()
        header[7] = width.toByte()
        header[8] = (height shr 24).toByte()
        header[9] = (height shr 16).toByte()
        header[10] = (height shr 8).toByte()
        header[11] = height.toByte()

        val frame = header + jpegBytes

        when (config?.mode) {
            ConnectionMode.REMOTE -> {
                webSocket?.send(frame.toByteString())
            }
            ConnectionMode.LOCAL -> {
                localServerManager.broadcastBinary(frame)
            }
            null -> {}
        }
    }

    fun disconnect() {
        reconnectJob?.cancel()
        heartbeatJob?.cancel()
        webSocket?.close(1000, "User disconnect")
        webSocket = null
        okHttpClient?.dispatcher?.executorService?.shutdown()
        okHttpClient = null
        localServerManager.stop()
        _connectionState.value = ConnectionState.Disconnected
    }

    companion object {
        private const val TAG = "ConnectionManager"
    }
}

internal fun ControlMessage.toJson(): String {
    val sb = StringBuilder()
    sb.append("{\"type\":\"${type}\"")
    id?.let { sb.append(",\"id\":\"$it\"") }
    action?.let { sb.append(",\"action\":\"$it\"") }
    x?.let { sb.append(",\"x\":$it") }
    y?.let { sb.append(",\"y\":$it") }
    x1?.let { sb.append(",\"x1\":$it") }
    y1?.let { sb.append(",\"y1\":$it") }
    x2?.let { sb.append(",\"x2\":$it") }
    y2?.let { sb.append(",\"y2\":$it") }
    durationMs?.let { sb.append(",\"durationMs\":$it") }
    text?.let { sb.append(",\"text\":\"${escapeJson(it)}\"") }
    key?.let { sb.append(",\"key\":\"$it\"") }
    direction?.let { sb.append(",\"direction\":\"$it\"") }
    amount?.let { sb.append(",\"amount\":$it") }
    level?.let { sb.append(",\"level\":$it") }
    packageName?.let { sb.append(",\"packageName\":\"$it\"") }
    path?.let { sb.append(",\"path\":\"${escapeJson(it)}\"") }
    url?.let { sb.append(",\"url\":\"${escapeJson(it)}\"") }
    destination?.let { sb.append(",\"destination\":\"${escapeJson(it)}\"") }
    offset?.let { sb.append(",\"offset\":$it") }
    chunkSize?.let { sb.append(",\"chunkSize\":$it") }
    data?.let {
        if (it.startsWith("{") || it.startsWith("[")) {
            sb.append(",\"data\":${it}")
        } else {
            sb.append(",\"data\":\"${escapeJson(it)}\"")
        }
    }
    append?.let { sb.append(",\"append\":$it") }
    success?.let { sb.append(",\"success\":$it") }
    error?.let { sb.append(",\"error\":\"${escapeJson(it)}\"") }
    fps?.let { sb.append(",\"fps\":$it") }
    quality?.let { sb.append(",\"quality\":$it") }
    reason?.let { sb.append(",\"reason\":\"$it\"") }
    manufacturer?.let { sb.append(",\"manufacturer\":\"${escapeJson(it)}\"") }
    sdkLevel?.let { sb.append(",\"sdkLevel\":$it") }
    storageTotal?.let { sb.append(",\"storageTotal\":\"${escapeJson(it)}\"") }
    storageFree?.let { sb.append(",\"storageFree\":\"${escapeJson(it)}\"") }
    batteryCharging?.let { sb.append(",\"batteryCharging\":$it") }
    batteryPercent?.let { sb.append(",\"batteryPercent\":$it") }
    androidVersion?.let { sb.append(",\"androidVersion\":\"${escapeJson(it)}\"") }
    networkType?.let { sb.append(",\"networkType\":\"${escapeJson(it)}\"") }
    ipAddress?.let { sb.append(",\"ipAddress\":\"${escapeJson(it)}\"") }
    signalStrength?.let { sb.append(",\"signalStrength\":\"${escapeJson(it)}\"") }
    locationLat?.let { sb.append(",\"locationLat\":$it") }
    locationLng?.let { sb.append(",\"locationLng\":$it") }
    totalSize?.let { sb.append(",\"totalSize\":$it") }
    isLast?.let { sb.append(",\"isLast\":$it") }
    sb.append("}")
    return sb.toString()
}

internal fun ControlMessage.Companion.fromJson(json: String): ControlMessage {
    val map = mutableMapOf<String, Any?>()
    val trimmed = json.trim()
    if (trimmed.startsWith("{")) {
        val content = trimmed.substring(1, trimmed.length - 1)
        var depth = 0
        var inString = false
        var escaped = false
        val sb = StringBuilder()
        var key: String? = null
        for (ch in content) {
            if (escaped) { sb.append(ch); escaped = false; continue }
            if (ch == '\\' && inString) { sb.append(ch); escaped = true; continue }
            if (ch == '"' && !escaped) { inString = !inString; if (!inString) { /* end of string */ }; sb.append(ch); continue }
            if (!inString) {
                when {
                    ch == ':' -> {
                        key = sb.toString().trim().removeSurrounding("\"")
                        sb.clear()
                    }
                    ch == ',' && depth == 0 -> {
                        val value = sb.toString().trim()
                        map[key ?: ""] = parseJsonValue(value)
                        key = null
                        sb.clear()
                    }
                    ch == '{' || ch == '[' -> depth++
                    ch == '}' || ch == ']' -> depth--
                    else -> sb.append(ch)
                }
            } else {
                sb.append(ch)
            }
        }
        if (key != null) {
            map[key] = parseJsonValue(sb.toString().trim())
        }
    }
    return ControlMessage(
        type = map["type"] as? String ?: "",
        id = map["id"] as? String,
        action = map["action"] as? String,
        x = (map["x"] as? Number)?.toInt(),
        y = (map["y"] as? Number)?.toInt(),
        x1 = (map["x1"] as? Number)?.toInt(),
        y1 = (map["y1"] as? Number)?.toInt(),
        x2 = (map["x2"] as? Number)?.toInt(),
        y2 = (map["y2"] as? Number)?.toInt(),
        durationMs = (map["durationMs"] as? Number)?.toInt(),
        text = map["text"] as? String,
        key = map["key"] as? String,
        direction = map["direction"] as? String,
        amount = (map["amount"] as? Number)?.toInt(),
        level = (map["level"] as? Number)?.toInt(),
        packageName = map["packageName"] as? String,
        path = map["path"] as? String,
        url = map["url"] as? String,
        destination = map["destination"] as? String,
        offset = (map["offset"] as? Number)?.toInt(),
        chunkSize = (map["chunkSize"] as? Number)?.toInt(),
        data = map["data"] as? String,
        append = map["append"] as? Boolean,
        success = map["success"] as? Boolean,
        error = map["error"] as? String,
        fps = (map["fps"] as? Number)?.toInt(),
        quality = (map["quality"] as? Number)?.toInt(),
        reason = map["reason"] as? String,
    )
}

private fun parseJsonValue(value: String): Any? {
    val v = value.trim()
    if (v == "null") return null
    if (v == "true") return true
    if (v == "false") return false
    if (v.startsWith("\"")) return v.removeSurrounding("\"").replace("\\\"", "\"").replace("\\\\", "\\")
    return v.toIntOrNull() ?: v.toDoubleOrNull() ?: v
}

private fun escapeJson(s: String): String {
    return s.replace("\\", "\\\\")
        .replace("\"", "\\\"")
        .replace("\n", "\\n")
        .replace("\r", "\\r")
        .replace("\t", "\\t")
}
