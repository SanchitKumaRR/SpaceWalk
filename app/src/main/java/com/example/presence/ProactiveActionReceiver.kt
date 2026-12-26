package com.example.presence

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput
import com.example.agent.AgentEventBus
import com.example.audio.VoiceEngine

/**
 * Handles inline lock-screen notification actions: RemoteInput Reply, Read Aloud, Approve, Deny.
 */
class ProactiveActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        val notifId = intent.getIntExtra(ProactiveNotifier.EXTRA_NOTIF_ID, -1)

        when (intent.action) {
            ProactiveNotifier.ACTION_REPLY -> {
                val bundle = RemoteInput.getResultsFromIntent(intent)
                val reply = bundle?.getCharSequence(ProactiveNotifier.KEY_DIRECT_REPLY)?.toString().orEmpty()
                if (reply.isNotBlank()) {
                    AgentEventBus.submitRemoteReply(reply)
                }
                if (notifId > 0) nm?.cancel(notifId)
            }
            ProactiveNotifier.ACTION_READ_ALOUD -> {
                val text = intent.getStringExtra(ProactiveNotifier.EXTRA_TEXT).orEmpty()
                if (text.isNotBlank()) {
                    val voice = VoiceEngine(context.applicationContext)
                    voice.speak(text)
                }
            }
            ProactiveNotifier.ACTION_APPROVE -> {
                AgentEventBus.resolveApproval(true)
                if (notifId > 0) nm?.cancel(notifId)
            }
            ProactiveNotifier.ACTION_DENY -> {
                AgentEventBus.resolveApproval(false)
                if (notifId > 0) nm?.cancel(notifId)
            }
        }
    }
}
