package com.remotecontrol.util

import android.content.Context
import android.content.SharedPreferences

class PreferencesManager(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("phone_remote_prefs", Context.MODE_PRIVATE)

    var serverUrl: String
        get() = prefs.getString(KEY_SERVER_URL, "") ?: ""
        set(value) = prefs.edit().putString(KEY_SERVER_URL, value).apply()

    var authToken: String
        get() = prefs.getString(KEY_AUTH_TOKEN, "") ?: ""
        set(value) = prefs.edit().putString(KEY_AUTH_TOKEN, value).apply()

    var deviceId: String
        get() = prefs.getString(KEY_DEVICE_ID, "") ?: ""
        set(value) = prefs.edit().putString(KEY_DEVICE_ID, value).apply()

    var deviceName: String
        get() = prefs.getString(KEY_DEVICE_NAME, android.os.Build.MODEL) ?: android.os.Build.MODEL
        set(value) = prefs.edit().putString(KEY_DEVICE_NAME, value).apply()

    var autoConnect: Boolean
        get() = prefs.getBoolean(KEY_AUTO_CONNECT, false)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_CONNECT, value).apply()

    var lastMode: String
        get() = prefs.getString(KEY_LAST_MODE, "remote") ?: "remote"
        set(value) = prefs.edit().putString(KEY_LAST_MODE, value).apply()

    var localPort: Int
        get() = prefs.getInt(KEY_LOCAL_PORT, 8080)
        set(value) = prefs.edit().putInt(KEY_LOCAL_PORT, value).apply()

    var serverRegistered: Boolean
        get() = prefs.getBoolean(KEY_SERVER_REGISTERED, false)
        set(value) = prefs.edit().putBoolean(KEY_SERVER_REGISTERED, value).apply()

    var quality: Int
        get() = prefs.getInt(KEY_QUALITY, 60)
        set(value) = prefs.edit().putInt(KEY_QUALITY, value.coerceIn(1, 100)).apply()

    var targetFps: Int
        get() = prefs.getInt(KEY_TARGET_FPS, 15)
        set(value) = prefs.edit().putInt(KEY_TARGET_FPS, value.coerceIn(1, 30)).apply()

    fun clearCredentials() {
        prefs.edit()
            .remove(KEY_SERVER_URL)
            .remove(KEY_AUTH_TOKEN)
            .remove(KEY_DEVICE_ID)
            .remove(KEY_SERVER_REGISTERED)
            .apply()
    }

    companion object {
        private const val KEY_SERVER_URL = "server_url"
        private const val KEY_AUTH_TOKEN = "auth_token"
        private const val KEY_DEVICE_ID = "device_id"
        private const val KEY_DEVICE_NAME = "device_name"
        private const val KEY_AUTO_CONNECT = "auto_connect"
        private const val KEY_LAST_MODE = "last_mode"
        private const val KEY_LOCAL_PORT = "local_port"
        private const val KEY_SERVER_REGISTERED = "server_registered"
        private const val KEY_QUALITY = "quality"
        private const val KEY_TARGET_FPS = "target_fps"
    }
}
