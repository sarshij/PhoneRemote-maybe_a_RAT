package com.remotecontrol

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Path
import android.media.AudioManager
import android.os.Bundle
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.remotecontrol.model.CommandAction
import com.remotecontrol.model.ControlMessage
import com.remotecontrol.model.MessageType
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

class AccessibilityCommandExecutor : AccessibilityService() {

    companion object {
        private const val TAG = "AccessibilityExec"
        var instance: AccessibilityCommandExecutor? = null
            private set
    }

    private val serviceScope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private val _commandResults = MutableSharedFlow<ControlMessage>(extraBufferCapacity = 64)
    val commandResults: SharedFlow<ControlMessage> = _commandResults.asSharedFlow()

    private var lastForegroundPackage = ""

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        Log.i(TAG, "AccessibilityService connected")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                if (event.packageName != null) {
                    lastForegroundPackage = event.packageName.toString()
                }
            }
        }
    }

    override fun onInterrupt() {
        Log.w(TAG, "AccessibilityService interrupted")
    }

    override fun onDestroy() {
        super.onDestroy()
        instance = null
        serviceScope.cancel()
    }

    fun executeCommand(msg: ControlMessage, callback: ((ControlMessage) -> Unit)? = null) {
        val action = CommandAction.fromValue(msg.action ?: "")
        if (action == null) {
            callback?.invoke(ControlMessage(
                type = MessageType.COMMAND_RESULT.value,
                id = msg.id,
                success = false,
                error = "Unknown action: ${msg.action}"
            ))
            return
        }

        serviceScope.launch {
            val result = executeAction(action, msg)
            val response = ControlMessage(
                type = MessageType.COMMAND_RESULT.value,
                id = msg.id,
                success = result.first,
                error = if (result.first) null else result.second
            )
            _commandResults.tryEmit(response)
            callback?.invoke(response)
        }
    }

    private suspend fun executeAction(
        action: CommandAction, msg: ControlMessage
    ): Pair<Boolean, String> {
        return try {
            when (action) {
                CommandAction.TAP -> executeTap(msg.x ?: 0, msg.y ?: 0)
                CommandAction.SWIPE -> executeSwipe(
                    msg.x1 ?: 0, msg.y1 ?: 0,
                    msg.x2 ?: 0, msg.y2 ?: 0,
                    msg.durationMs ?: 300
                )
                CommandAction.LONG_PRESS -> executeLongPress(msg.x ?: 0, msg.y ?: 0)
                CommandAction.TYPE_TEXT -> executeTypeText(msg.text ?: "")
                CommandAction.KEY_EVENT -> executeKeyEvent(msg.key ?: "")
                CommandAction.GO_BACK -> executeGlobalAction(GLOBAL_ACTION_BACK)
                CommandAction.GO_HOME -> executeGlobalAction(GLOBAL_ACTION_HOME)
                CommandAction.RECENT_APPS -> executeGlobalAction(GLOBAL_ACTION_RECENTS)
                CommandAction.SCROLL -> executeScroll(msg.direction ?: "down", msg.amount ?: 300)
                CommandAction.VOLUME_UP -> executeVolumeUp()
                CommandAction.VOLUME_DOWN -> executeVolumeDown()
                CommandAction.POWER -> performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
                    .let { Pair(it, if (!it) "Power failed" else "") }
                CommandAction.SCREEN_ON -> Pair(true, "")
                CommandAction.SCREEN_OFF -> performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
                    .let { Pair(it, if (!it) "Screen off failed" else "") }
                CommandAction.ROTATE -> Pair(true, "")
                CommandAction.LAUNCH_APP, CommandAction.FORCE_STOP_APP,
                CommandAction.UNINSTALL_APP -> Pair(false, "Use AppLauncher for this action")
                CommandAction.SET_FPS, CommandAction.SET_QUALITY -> Pair(true, "")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Action failed: ${action.value}", e)
            Pair(false, e.message ?: "Unknown error")
        }
    }

    private suspend fun executeTap(x: Int, y: Int): Pair<Boolean, String> {
        val path = Path().apply { moveTo(x.toFloat(), y.toFloat()) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 50))
            .build()
        return dispatchGesture(gesture)
    }

    private suspend fun executeSwipe(
        x1: Int, y1: Int, x2: Int, y2: Int, durationMs: Int
    ): Pair<Boolean, String> {
        val path = Path().apply {
            moveTo(x1.toFloat(), y1.toFloat())
            lineTo(x2.toFloat(), y2.toFloat())
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, durationMs.toLong()))
            .build()
        return dispatchGesture(gesture)
    }

    private suspend fun executeLongPress(x: Int, y: Int): Pair<Boolean, String> {
        val path = Path().apply { moveTo(x.toFloat(), y.toFloat()) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 1500))
            .build()
        return dispatchGesture(gesture)
    }

    private suspend fun executeTypeText(text: String): Pair<Boolean, String> {
        return try {
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("remote_type", text))

            val root = rootInActiveWindow ?: return Pair(false, "No active window")
            val focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            if (focused != null) {
                focused.performAction(
                    AccessibilityNodeInfo.ACTION_CLICK
                )
                focused.performAction(
                    AccessibilityNodeInfo.ACTION_PASTE
                )
                Pair(true, "")
            } else {
                val editText = findFirstEditable(root)
                if (editText != null) {
                    editText.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
                    editText.performAction(AccessibilityNodeInfo.ACTION_PASTE)
                    Pair(true, "")
                } else {
                    Pair(false, "No text field focused")
                }
            }
        } catch (e: Exception) {
            Pair(false, e.message ?: "Type failed")
        }
    }

    private suspend fun executeKeyEvent(key: String): Pair<Boolean, String> {
        val root = rootInActiveWindow
        val args = Bundle().apply {
            when (key.lowercase()) {
                "enter", "return" -> putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_MOVEMENT_GRANULARITY_INT,
                    AccessibilityNodeInfo.MOVEMENT_GRANULARITY_CHARACTER)
                "tab" -> {
                    Pair(false, "Tab key not supported in accessibility mode")
                }
                "escape" -> return performGlobalAction(GLOBAL_ACTION_BACK).let {
                    Pair(it, if (!it) "Back failed" else "")
                }
                "del", "delete" -> {
                    root?.let { node ->
                        val focused = node.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
                        if (focused != null) {
                            focused.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, Bundle().apply {
                                val text = focused.text?.toString() ?: ""
                                putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, text.length - 1)
                                putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, text.length)
                            })
                            focused.performAction(AccessibilityNodeInfo.ACTION_CUT)
                        }
                    }
                    return Pair(true, "")
                }
                "space" -> {
                    root?.let { node ->
                        val focused = node.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
                        if (focused != null) {
                            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(ClipData.newPlainText("remote_key", " "))
                            focused.performAction(AccessibilityNodeInfo.ACTION_PASTE)
                        }
                    }
                    return Pair(true, "")
                }
            }
        }
        return Pair(true, "")
    }

    private suspend fun executeScroll(direction: String, amount: Int): Pair<Boolean, String> {
        val root = rootInActiveWindow ?: return Pair(false, "No active window")
        val scrollable = findFirstScrollable(root)
        if (scrollable != null) {
            return when (direction) {
                "down" -> {
                    scrollable.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
                    Pair(true, "")
                }
                "up" -> {
                    scrollable.performAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)
                    Pair(true, "")
                }
                else -> Pair(false, "Unknown direction")
            }
        }
        // Fallback to swipe gesture for scrolling
        val displayWidth = resources.displayMetrics.widthPixels
        val displayHeight = resources.displayMetrics.heightPixels
        return when (direction) {
            "down" -> executeSwipe(displayWidth / 2, displayHeight / 3, displayWidth / 2, displayHeight * 2 / 3, amount)
            "up" -> executeSwipe(displayWidth / 2, displayHeight * 2 / 3, displayWidth / 2, displayHeight / 3, amount)
            else -> Pair(false, "Unknown direction")
        }
    }

    private suspend fun executeGlobalAction(action: Int): Pair<Boolean, String> {
        return Pair(performGlobalAction(action), "")
    }

    private suspend fun dispatchGesture(gesture: GestureDescription): Pair<Boolean, String> {
        return suspendCancellableCoroutine { cont ->
            dispatchGesture(gesture, object : GestureResultCallback() {
                override fun onCompleted(gesture: GestureDescription?) {
                    cont.resume(Pair(true, "")) {}
                }

                override fun onCancelled(gesture: GestureDescription?) {
                    cont.resume(Pair(false, "Gesture cancelled")) {}
                }
            }, null)
        }
    }

    private fun findFirstEditable(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        if (node.isEditable && node.isVisibleToUser) return node
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = findFirstEditable(child)
            if (found != null) return found
        }
        return null
    }

    private fun findFirstScrollable(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        if (node.isScrollable && node.isVisibleToUser) return node
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = findFirstScrollable(child)
            if (found != null) return found
        }
        return null
    }

    private fun executeVolumeUp(): Pair<Boolean, String> {
        val audio = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, 0)
        return Pair(true, "")
    }

    private fun executeVolumeDown(): Pair<Boolean, String> {
        val audio = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, 0)
        return Pair(true, "")
    }

    fun getForegroundPackage(): String = lastForegroundPackage
}
