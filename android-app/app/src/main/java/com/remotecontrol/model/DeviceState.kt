package com.remotecontrol.model

sealed class ConnectionState {
    data object Disconnected : ConnectionState()
    data object Connecting : ConnectionState()
    data class Connected(val mode: ConnectionMode, val deviceId: String) : ConnectionState()
    data class Error(val message: String) : ConnectionState()
}

data class DeviceInfo(
    val model: String = "",
    val manufacturer: String = "",
    val androidVersion: String = "",
    val sdkLevel: Int = 0,
    val batteryPercent: Int = 0,
    val batteryCharging: Boolean = false,
    val storageTotal: String = "",
    val storageFree: String = "",
    val networkType: String = "",
    val ipAddress: String = "",
    val signalStrength: String = "",
    val locationLat: Double = 0.0,
    val locationLng: Double = 0.0,
)

data class ConnectionConfig(
    val mode: ConnectionMode = ConnectionMode.REMOTE,
    val serverUrl: String = "",
    val authToken: String = "",
    val localPort: Int = 8080,
)
