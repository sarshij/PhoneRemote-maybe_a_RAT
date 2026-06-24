package com.remotecontrol.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class ControlMessage(
    val type: String,
    val id: String? = null,
    val action: String? = null,
    val x: Int? = null,
    val y: Int? = null,
    val x1: Int? = null,
    val y1: Int? = null,
    val x2: Int? = null,
    val y2: Int? = null,
    val durationMs: Int? = null,
    val text: String? = null,
    val key: String? = null,
    val direction: String? = null,
    val amount: Int? = null,
    val level: Int? = null,
    val packageName: String? = null,
    val path: String? = null,
    val url: String? = null,
    val destination: String? = null,
    val offset: Int? = null,
    val chunkSize: Int? = null,
    val data: String? = null,
    val append: Boolean? = null,
    val success: Boolean? = null,
    val error: String? = null,
    val fps: Int? = null,
    val quality: Int? = null,
    val deviceId: String? = null,
    val reason: String? = null,
    val model: String? = null,
    val manufacturer: String? = null,
    val sdkLevel: Int? = null,
    val storageTotal: String? = null,
    val storageFree: String? = null,
    val batteryCharging: Boolean? = null,
    val batteryPercent: Int? = null,
    val androidVersion: String? = null,
    val networkType: String? = null,
    val ipAddress: String? = null,
    val signalStrength: String? = null,
    val locationLat: Double? = null,
    val locationLng: Double? = null,
    val totalSize: Long? = null,
    val isLast: Boolean? = null,
) {
    companion object {
        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
        fun fromJson(text: String): ControlMessage = json.decodeFromString(serializer(), text)
        fun toJson(msg: ControlMessage): String = json.encodeToString(serializer(), msg)
    }
}

enum class CommandAction(val value: String) {
    TAP("tap"),
    SWIPE("swipe"),
    LONG_PRESS("long_press"),
    TYPE_TEXT("type_text"),
    KEY_EVENT("key_event"),
    GO_BACK("go_back"),
    GO_HOME("go_home"),
    RECENT_APPS("recent_apps"),
    SCROLL("scroll"),
    VOLUME_UP("volume_up"),
    VOLUME_DOWN("volume_down"),
    POWER("power"),
    SCREEN_ON("screen_on"),
    SCREEN_OFF("screen_off"),
    ROTATE("rotate"),
    LAUNCH_APP("launch_app"),
    FORCE_STOP_APP("force_stop_app"),
    UNINSTALL_APP("uninstall_app"),
    SET_FPS("set_fps"),
    SET_QUALITY("set_quality"),
    ;

    companion object {
        fun fromValue(value: String): CommandAction? =
            entries.find { it.value == value }
    }
}

enum class MessageType(val value: String) {
    HELLO("hello"),
    PING("ping"),
    PONG("pong"),
    DISCONNECT("disconnect"),
    COMMAND("command"),
    COMMAND_RESULT("command_result"),
    DEVICE_INFO_REQUEST("device_info_request"),
    DEVICE_INFO("device_info"),
    APP_LIST("app_list"),
    APP_LIST_RESULT("app_list_result"),
    APP_LAUNCH("app_launch"),
    APP_LAUNCH_RESULT("app_launch_result"),
    FILE_LIST("file_list"),
    FILE_LIST_RESULT("file_list_result"),
    FILE_READ("file_read"),
    FILE_CHUNK("file_chunk"),
    FILE_WRITE("file_write"),
    FILE_WRITE_RESULT("file_write_result"),
    FILE_DELETE("file_delete"),
    FILE_DELETE_RESULT("file_delete_result"),
    FILE_DOWNLOAD("file_download"),
    FILE_DOWNLOAD_PROGRESS("file_download_progress"),
    FILE_DOWNLOAD_RESULT("file_download_result"),
    CLIPBOARD_UPDATE("clipboard_update"),
    CLIPBOARD_REQUEST("clipboard_request"),
    NOTIFICATION("notification"),
    CAMERA_FRAME("camera_frame"),
    SCREEN_STATUS("screen_status"),
    PHONE_ONLINE("phone_online"),
    PHONE_OFFLINE("phone_offline"),
    ;
}
