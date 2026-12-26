package com.example.presence

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.EncryptedSettingsStore

/**
 * Lightweight AlarmManager scheduler for proactive check-ins ("Check again in 2 hours" /
 * "Morning briefing at 8 AM").
 */
object CheckInScheduler {
    private const val EXTRA_PROMPT = "extra_checkin_prompt"
    private const val EXTRA_ID = "extra_checkin_id"

    fun schedule(context: Context, id: Long, prompt: String, triggerAtMillis: Long) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = PendingIntent.getBroadcast(
            context,
            id.toInt(),
            Intent(context, ScheduledCheckInReceiver::class.java).apply {
                putExtra(EXTRA_PROMPT, prompt)
                putExtra(EXTRA_ID, id)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        runCatching {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
        }
    }

    fun cancel(context: Context, id: Long) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = PendingIntent.getBroadcast(
            context,
            id.toInt(),
            Intent(context, ScheduledCheckInReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        am.cancel(pi)
    }

    class ScheduledCheckInReceiver : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val prompt = intent.getStringExtra(EXTRA_PROMPT).orEmpty().ifBlank { "Scheduled check-in" }
            val settings = EncryptedSettingsStore(context.applicationContext).settings.value
            ProactiveNotifier.notifyTaskComplete(
                context = context.applicationContext,
                settings = settings,
                title = "Scheduled Check-In",
                summary = prompt,
                forceNotify = true,
            )
        }
    }
}
