package com.example.presence

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.app.KeyguardManager
import android.os.Build
import android.os.PowerManager
import com.example.agent.AgentEventBus
import com.example.agent.OverlayCommand
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Monitors screen interactivity, lock-screen state, and user presence so Aurora — SpaceWalk
 * routes updates through the floating Omni orb when active, or rich push notifications /
 * external messaging when the user is away.
 */
object AuroraPresenceMonitor {

    private val _isUserPresent = MutableStateFlow(true)
    val isUserPresent: StateFlow<Boolean> = _isUserPresent.asStateFlow()

    private val _isScreenOn = MutableStateFlow(true)
    val isScreenOn: StateFlow<Boolean> = _isScreenOn.asStateFlow()

    private var refCount = 0
    private var receiver: BroadcastReceiver? = null

    fun refreshNow(context: Context): Boolean {
        val pm = runCatching { context.getSystemService(Context.POWER_SERVICE) as? PowerManager }.getOrNull()
        val km = runCatching { context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager }.getOrNull()
        val interactive = runCatching { pm?.isInteractive }.getOrNull() ?: true
        val locked = runCatching { km?.isKeyguardLocked }.getOrNull() ?: false
        _isScreenOn.value = interactive
        val present = interactive && !locked
        _isUserPresent.value = present
        return present
    }

    fun isAway(context: Context): Boolean = !refreshNow(context)

    @Synchronized
    fun register(context: Context) {
        refCount++
        if (receiver != null) return
        val appCtx = context.applicationContext
        refreshNow(appCtx)
        val rec = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                when (intent.action) {
                    Intent.ACTION_SCREEN_OFF -> {
                        _isScreenOn.value = false
                        _isUserPresent.value = false
                    }
                    Intent.ACTION_SCREEN_ON -> {
                        _isScreenOn.value = true
                        refreshNow(ctx)
                    }
                    Intent.ACTION_USER_PRESENT -> {
                        _isScreenOn.value = true
                        _isUserPresent.value = true
                        // Trigger "Welcome Back" arrival choreography if updates arrived while away
                        if (AgentEventBus.awayUnreadCount.value > 0) {
                            AgentEventBus.emitCommand(OverlayCommand(OverlayCommand.Type.WELCOME_BACK))
                        }
                    }
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        val ok = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                appCtx.registerReceiver(rec, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("DEPRECATION")
                appCtx.registerReceiver(rec, filter)
            }
            true
        }.getOrDefault(false)
        if (ok) {
            receiver = rec
        } else {
            refCount = (refCount - 1).coerceAtLeast(0)
        }
    }

    @Synchronized
    fun unregister(context: Context) {
        if (refCount > 0) refCount--
        if (refCount > 0 || receiver == null) return
        runCatching { context.applicationContext.unregisterReceiver(receiver) }
        receiver = null
    }
}
