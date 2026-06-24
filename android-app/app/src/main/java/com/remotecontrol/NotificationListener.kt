package com.remotecontrol

import android.annotation.SuppressLint
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Base64
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch

@SuppressLint("OverrideAbstract")
class NotificationListener : NotificationListenerService() {

    companion object {
        private const val TAG = "NotificationListener"
        val _notifications = MutableSharedFlow<Map<String, Any?>>(extraBufferCapacity = 64)
        val notifications: SharedFlow<Map<String, Any?>> = _notifications.asSharedFlow()
    }

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        try {
            val notification = sbn.notification
            val extras = notification.extras ?: return
            val title = extras.getCharSequence(android.app.Notification.EXTRA_TITLE)?.toString() ?: ""
            val text = extras.getCharSequence(android.app.Notification.EXTRA_TEXT)?.toString()
                ?: extras.getCharSequence(android.app.Notification.EXTRA_BIG_TEXT)?.toString() ?: ""
            val app = sbn.packageName

            if (title.isNotEmpty() || text.isNotEmpty()) {
                val msg = mapOf<String, Any?>(
                    "type" to "notification",
                    "app" to app,
                    "title" to title,
                    "text" to text,
                    "timestamp" to sbn.postTime,
                )
                scope.launch { _notifications.emit(msg) }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to capture notification", e)
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {}

    override fun onListenerConnected() {
        Log.i(TAG, "Notification listener connected")
    }
}
