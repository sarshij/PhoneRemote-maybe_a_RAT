package com.remotecontrol

import android.content.Intent
import android.hardware.display.DisplayManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.remotecontrol.model.ConnectionConfig
import com.remotecontrol.model.ConnectionMode
import com.remotecontrol.model.ConnectionState
import com.remotecontrol.util.NetworkUtils
import com.remotecontrol.util.PreferencesManager

class MainActivity : ComponentActivity() {

    companion object {
        private const val TAG = "MainActivity"
        private const val SCREEN_CAPTURE_REQUEST = 1001
    }

    private val prefs by lazy { PreferencesManager(this) }
    private val mediaProjectionManager by lazy {
        getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
    }

    private val screenCaptureLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK && result.data != null) {
            val projection = mediaProjectionManager.getMediaProjection(
                result.resultCode, result.data!!
            )
            if (projection != null) {
                RemoteControlService.pendingMediaProjection = projection
                val cfg = RemoteControlService.pendingConfig
                if (cfg != null) {
                    startServiceWithConfig(cfg)
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PhoneRemoteTheme {
                MainScreen(
                    prefs = prefs,
                    onStartService = { cfg -> startRemoteService(cfg) },
                    onStopService = { stopRemoteService() },
                )
            }
        }
    }

    private fun startRemoteService(cfg: ConnectionConfig) {
        RemoteControlService.pendingConfig = cfg
        prefs.serverUrl = cfg.serverUrl
        prefs.authToken = cfg.authToken
        prefs.lastMode = if (cfg.mode == ConnectionMode.LOCAL) "local" else "remote"
        prefs.localPort = cfg.localPort

        if (cfg.mode == ConnectionMode.LOCAL) {
            startServiceWithConfig(cfg)
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val intent = mediaProjectionManager.createScreenCaptureIntent()
            screenCaptureLauncher.launch(intent)
        } else {
            startServiceWithConfig(cfg)
        }
    }

    private fun startServiceWithConfig(cfg: ConnectionConfig) {
        val intent = Intent(this, RemoteControlService::class.java).apply {
            action = "connect"
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }
    }

    private fun stopRemoteService() {
        val intent = Intent(this, RemoteControlService::class.java).apply {
            action = "disconnect"
        }
        startService(intent)
    }
}

@Composable
fun PhoneRemoteTheme(content: @Composable () -> Unit) {
    val darkColorScheme = darkColorScheme(
        primary = Color(0xFF6C5CE7),
        onPrimary = Color.White,
        primaryContainer = Color(0xFF3D3D5C),
        secondary = Color(0xFF00D68F),
        background = Color(0xFF0F0F13),
        surface = Color(0xFF1A1A23),
        surfaceVariant = Color(0xFF2A2A3A),
        onBackground = Color(0xFFE0E0E8),
        onSurface = Color(0xFFE0E0E8),
        onSurfaceVariant = Color(0xFF808090),
        error = Color(0xFFFF4D4F),
    )
    MaterialTheme(
        colorScheme = darkColorScheme,
        content = content,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    prefs: PreferencesManager,
    onStartService: (ConnectionConfig) -> Unit,
    onStopService: () -> Unit,
) {
    val context = LocalContext.current
    var mode by remember { mutableStateOf(
        if (prefs.lastMode == "local") ConnectionMode.LOCAL else ConnectionMode.REMOTE
    ) }
    var serverUrl by remember { mutableStateOf(prefs.serverUrl) }
    var authToken by remember { mutableStateOf(prefs.authToken) }
    var deviceName by remember { mutableStateOf(prefs.deviceName) }
    var localPort by remember { mutableStateOf(prefs.localPort.toString()) }
    var autoConnect by remember { mutableStateOf(prefs.autoConnect) }
    var showLog by remember { mutableStateOf(false) }
    var logs by remember { mutableStateOf(listOf("Ready")) }

    val serviceState = RemoteControlService.instance?.serviceState
        ?.collectAsStateWithLifecycle()
    val currentState = serviceState?.value ?: RemoteControlService.ServiceState.IDLE

    val isConnected = currentState == RemoteControlService.ServiceState.CONNECTED
    val isConnecting = currentState == RemoteControlService.ServiceState.CONNECTING

    val localIp = remember { NetworkUtils.getLocalIpAddress(context) }

    fun addLog(msg: String) {
        logs = (logs + "[${java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US)
            .format(java.util.Date())}] $msg").take(50)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Phone Remote", fontWeight = FontWeight.Bold)
                        Text(
                            when {
                                isConnected -> "Connected"
                                isConnecting -> "Connecting..."
                                else -> "Disconnected"
                            },
                            fontSize = 12.sp,
                            color = when {
                                isConnected -> MaterialTheme.colorScheme.secondary
                                isConnecting -> MaterialTheme.colorScheme.primary
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
                actions = {
                    if (isConnected) {
                        IconButton(onClick = {
                            onStopService()
                            addLog("Disconnected")
                        }) {
                            Icon(Icons.Default.PowerSettingsNew, "Disconnect",
                                tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Mode selector
            Text("Connection Mode", style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = mode == ConnectionMode.REMOTE,
                    onClick = { mode = ConnectionMode.REMOTE },
                    label = { Text("Remote") },
                    leadingIcon = {
                        Icon(Icons.Default.Cloud, "Remote",
                            modifier = Modifier.size(18.dp))
                    },
                )
                FilterChip(
                    selected = mode == ConnectionMode.LOCAL,
                    onClick = { mode = ConnectionMode.LOCAL },
                    label = { Text("Local") },
                    leadingIcon = {
                        Icon(Icons.Default.Wifi, "Local",
                            modifier = Modifier.size(18.dp))
                    },
                )
            }

            if (mode == ConnectionMode.REMOTE) {
                // Remote mode config
                Text("Server URL", style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(
                    value = serverUrl,
                    onValueChange = { serverUrl = it },
                    placeholder = { Text("https://your-server.trycloudflare.com") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                )

                Text("Auth Token", style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(
                    value = authToken,
                    onValueChange = { authToken = it },
                    placeholder = { Text("Paste your registration token") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                )

                Text("Device Name", style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(
                    value = deviceName,
                    onValueChange = { deviceName = it },
                    placeholder = { Text(android.os.Build.MODEL) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
            } else {
                // Local mode config
                Text("Local Network", style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Open this URL on your browser:",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "http://$localIp:$localPort",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text("Phone must be on the same WiFi network.",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                Text("Port", style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(
                    value = localPort,
                    onValueChange = { localPort = it.filter { c -> c.isDigit() }.take(5) },
                    modifier = Modifier.width(120.dp),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
            }

            // Permissions section
            Text("Permissions", style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            PermissionButton(
                text = "Accessibility Service",
                icon = Icons.Default.Visibility,
                description = "Required for tap, swipe, back, home actions",
                onClick = {
                    val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                    context.startActivity(intent)
                    addLog("Opened accessibility settings")
                }
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                PermissionButton(
                    text = "Notifications",
                    icon = Icons.Default.Notifications,
                    description = "Required to read notifications",
                    onClick = {
                        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                        }
                        context.startActivity(intent)
                    }
                )
            }
            PermissionButton(
                text = "Disable Battery Optimization",
                icon = Icons.Default.BatteryFull,
                description = "Prevents the system from killing the service",
                onClick = {
                    val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                        data = Uri.parse("package:${context.packageName}")
                    }
                    context.startActivity(intent)
                    addLog("Opened battery optimization settings")
                }
            )

            // Auto-connect
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("Auto-connect on boot",
                        style = MaterialTheme.typography.bodyLarge)
                    Text("Automatically start service after phone restart",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(
                    checked = autoConnect,
                    onCheckedChange = {
                        autoConnect = it
                        prefs.autoConnect = it
                        addLog(if (it) "Auto-connect enabled" else "Auto-connect disabled")
                    }
                )
            }

            // Connect/Disconnect button
            Button(
                onClick = {
                    if (isConnected || isConnecting) {
                        onStopService()
                        addLog("Disconnected")
                    } else {
                        val cfg = if (mode == ConnectionMode.REMOTE) {
                            ConnectionConfig(
                                mode = ConnectionMode.REMOTE,
                                serverUrl = serverUrl.trim(),
                                authToken = authToken.trim(),
                            )
                        } else {
                            ConnectionConfig(
                                mode = ConnectionMode.LOCAL,
                                localPort = localPort.toIntOrNull() ?: 8080,
                            )
                        }
                        prefs.deviceName = deviceName
                        if (mode == ConnectionMode.REMOTE &&
                            (serverUrl.isBlank() || authToken.isBlank())) {
                            addLog("Error: Server URL and Token are required")
                            return@Button
                        }
                        onStartService(cfg)
                        addLog("Starting service...")
                    }
                },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isConnected || isConnecting)
                        MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.primary
                ),
            ) {
                Icon(
                    if (isConnected || isConnecting) Icons.Default.Stop else Icons.Default.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    if (isConnected) "Disconnect"
                    else if (isConnecting) "Connecting..."
                    else "Start Service"
                )
            }

            // Live status
            if (isConnected) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text("Status", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Spacer(Modifier.height(4.dp))
                        Text("Mode: ${if (mode == ConnectionMode.REMOTE) "Remote" else "Local"}",
                            fontSize = 13.sp)
                        if (mode == ConnectionMode.LOCAL) {
                            Text("URL: http://$localIp:$localPort",
                                fontSize = 13.sp, fontFamily = FontFamily.Monospace)
                            Text("Connected browsers: ...",
                                fontSize = 13.sp)
                        }
                    }
                }
            }

            // Log viewer
            TextButton(onClick = { showLog = !showLog }) {
                Icon(Icons.Default.List, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (showLog) "Hide Log" else "Show Log")
            }
            if (showLog) {
                Card(
                    modifier = Modifier.fillMaxWidth().height(200.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = Color(0xFF0A0A0E)
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(8.dp).verticalScroll(rememberScrollState())
                    ) {
                        logs.reversed().forEach { log ->
                            Text(
                                log,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(32.dp))
        }
    }
}

@Composable
fun PermissionButton(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    onClick: () -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
    ) {
        Icon(icon, null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text, fontSize = 13.sp)
            Text(description, fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.Default.ChevronRight, null,
            modifier = Modifier.size(16.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
