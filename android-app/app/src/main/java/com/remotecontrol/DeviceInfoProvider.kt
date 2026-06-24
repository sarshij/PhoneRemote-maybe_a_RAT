package com.remotecontrol

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.location.Location
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.telephony.TelephonyManager
import com.remotecontrol.util.NetworkUtils
import java.io.File

class DeviceInfoProvider(private val context: Context) {

    data class DeviceInfo(
        val model: String = Build.MODEL,
        val manufacturer: String = Build.MANUFACTURER,
        val androidVersion: String = Build.VERSION.RELEASE,
        val sdkLevel: Int = Build.VERSION.SDK_INT,
        val batteryPercent: Int = 0,
        val batteryCharging: Boolean = false,
        val storageTotal: String = "",
        val storageFree: String = "",
        val storageUsedPercent: Int = 0,
        val networkType: String = "",
        val ipAddress: String = "",
        val signalStrength: String = "",
        val locationLat: Double = 0.0,
        val locationLng: Double = 0.0,
    )

    fun getDeviceInfo(): DeviceInfo {
        val batteryInfo = getBatteryInfo()
        val storageInfo = getStorageInfo()
        return DeviceInfo(
            batteryPercent = batteryInfo.first,
            batteryCharging = batteryInfo.second,
            storageTotal = storageInfo.first,
            storageFree = storageInfo.second,
            storageUsedPercent = storageInfo.third,
            networkType = NetworkUtils.getNetworkType(context),
            ipAddress = NetworkUtils.getLocalIpAddress(context),
        )
    }

    private fun getBatteryInfo(): Pair<Int, Boolean> {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        if (intent == null) return Pair(50, false)
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val percent = if (level >= 0 && scale > 0) (level * 100 / scale) else 50
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL
        return Pair(percent, charging)
    }

    private fun getStorageInfo(): Triple<String, String, Int> {
        return try {
            val path = Environment.getDataDirectory()
            val stat = StatFs(path.path)
            val blockSize = stat.blockSizeLong
            val totalBlocks = stat.blockCountLong
            val freeBlocks = stat.availableBlocksLong
            val totalBytes = totalBlocks * blockSize
            val freeBytes = freeBlocks * blockSize
            val usedPercent = if (totalBytes > 0) {
                ((totalBytes - freeBytes) * 100 / totalBytes).toInt()
            } else 0
            Triple(
                formatBytes(totalBytes),
                formatBytes(freeBytes),
                usedPercent,
            )
        } catch (e: Exception) {
            Triple("Unknown", "Unknown", 0)
        }
    }

    private fun formatBytes(bytes: Long): String {
        return when {
            bytes < 1024 -> "$bytes B"
            bytes < 1048576 -> "${bytes / 1024} KB"
            bytes < 1073741824L -> "${bytes / 1048576} MB"
            else -> "${bytes / 1073741824L} GB"
        }
    }
}
