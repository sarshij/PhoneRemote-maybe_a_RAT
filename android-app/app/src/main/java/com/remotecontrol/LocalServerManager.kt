package com.remotecontrol

import android.content.Context
import android.util.Log
import com.remotecontrol.R
import io.ktor.http.ContentType
import io.ktor.server.application.*
import io.ktor.server.engine.*
import io.ktor.server.netty.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import io.ktor.server.websocket.*
import io.ktor.websocket.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.BufferedReader
import java.io.InputStreamReader
import java.nio.ByteBuffer

class LocalServerManager(private val context: Context) {

    private var server: ApplicationEngine? = null
    private var serverScope: CoroutineScope? = null
    private val connectedClients = mutableListOf<WebSocketSession>()
    private val _activeConnections = MutableStateFlow(0)
    val activeConnections: StateFlow<Int> = _activeConnections.asStateFlow()

    var onConnection: ((WebSocketSession) -> Unit)? = null
    var onMessage: ((WebSocketSession, String) -> Unit)? = null
    var onDisconnect: (() -> Unit)? = null

    fun start(port: Int = 8080) {
        stop()
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        serverScope = scope
        val ctx = context

        server = embeddedServer(Netty, port = port, host = "0.0.0.0") {
            install(WebSockets) {
                pingPeriod = java.time.Duration.ofSeconds(30)
                timeout = java.time.Duration.ofSeconds(15)
            }

            routing {
                get("/") {
                    try {
                        val inputStream = ctx.resources.openRawResource(R.raw.local_web)
                        val text = BufferedReader(InputStreamReader(inputStream)).use { it.readText() }
                        call.respondText(text, ContentType.Text.Html)
                    } catch (e: Exception) {
                        call.respondText("Phone Remote Server Running", ContentType.Text.Plain)
                    }
                }

                webSocket("/ws") {
                    Log.i(TAG, "Local client connected")
                    connectedClients.add(this)
                    _activeConnections.value = connectedClients.size
                    onConnection?.invoke(this)

                    try {
                        for (frame in incoming) {
                            when (frame) {
                                is Frame.Text -> {
                                    val text = frame.readText()
                                    onMessage?.invoke(this, text)
                                }
                                is Frame.Ping -> {
                                    send(Frame.Pong(frame.data))
                                }
                                else -> {}
                            }
                        }
                    } catch (e: Exception) {
                        Log.w(TAG, "WebSocket error: ${e.message}")
                    } finally {
                        connectedClients.remove(this)
                        _activeConnections.value = connectedClients.size
                        if (connectedClients.isEmpty()) {
                            onDisconnect?.invoke()
                        }
                        Log.i(TAG, "Local client disconnected")
                    }
                }
            }
        }.start(wait = false)

        Log.i(TAG, "Local server started on port $port")
    }

    fun broadcast(message: String) {
        serverScope?.launch {
            val dead = mutableListOf<WebSocketSession>()
            for (client in connectedClients) {
                try {
                    client.send(Frame.Text(message))
                } catch (e: Exception) {
                    dead.add(client)
                }
            }
            connectedClients.removeAll(dead)
            if (dead.isNotEmpty()) _activeConnections.value = connectedClients.size
        }
    }

    fun broadcastBinary(data: ByteArray) {
        serverScope?.launch {
            val dead = mutableListOf<WebSocketSession>()
            for (client in connectedClients) {
                try {
                    client.send(Frame.Binary(true, ByteBuffer.wrap(data)))
                } catch (e: Exception) {
                    dead.add(client)
                }
            }
            connectedClients.removeAll(dead)
            if (dead.isNotEmpty()) _activeConnections.value = connectedClients.size
        }
    }

    fun stop() {
        server?.stop(1000, 1000)
        server = null
        serverScope?.cancel()
        serverScope = null
        connectedClients.clear()
        _activeConnections.value = 0
        Log.i(TAG, "Local server stopped")
    }

    fun isRunning() = server != null

    companion object {
        private const val TAG = "LocalServerManager"
    }
}
