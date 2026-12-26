package com.example.presence

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.core.graphics.drawable.IconCompat
import com.example.MainActivity
import com.example.R
import com.example.agent.AgentEventBus
import com.example.data.AuroraSettings
import com.example.data.EncryptedSettingsStore
import com.example.data.MessageFrequency
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.Calendar
import java.util.concurrent.TimeUnit

/**
 * Proactive background messaging engine for Aurora — SpaceWalk.
 * Delivers rich lock-screen MessagingStyle notifications with direct reply (RemoteInput),
 * Read Aloud, Open Report, and Approve/Deny actions, plus optional Telegram Bot / ntfy.sh /
 * custom JSON webhook mirroring.
 */
object ProactiveNotifier {
    const val CHANNEL_UPDATES = "aurora_proactive_updates"
    const val CHANNEL_APPROVALS = "aurora_safety_approvals"
    const val KEY_DIRECT_REPLY = "key_aurora_direct_reply"

    const val ACTION_REPLY = "com.example.ACTION_AURORA_REPLY"
    const val ACTION_READ_ALOUD = "com.example.ACTION_AURORA_READ_ALOUD"
    const val ACTION_APPROVE = "com.example.ACTION_AURORA_APPROVE"
    const val ACTION_DENY = "com.example.ACTION_AURORA_DENY"
    const val EXTRA_TEXT = "extra_text"
    const val EXTRA_NOTIF_ID = "extra_notif_id"

    private const val SENDER_NAME = "Aurora — SpaceWalk"
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(
                CHANNEL_UPDATES,
                "Aurora — SpaceWalk Updates",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "Completed tasks, research reports, and scheduled check-ins."
                enableVibration(true)
            },
        )
        nm.createNotificationChannel(
            NotificationChannel(
                CHANNEL_APPROVALS,
                "Safety Approval Gates",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "Requires your approval before executing sensitive shell or screen actions."
                enableVibration(true)
            },
        )
    }

    fun notifyTaskComplete(
        context: Context,
        settings: AuroraSettings,
        title: String,
        summary: String,
        forceNotify: Boolean = false,
    ) {
        if (!settings.awayNotificationsEnabled && !forceNotify) return
        val away = AuroraPresenceMonitor.isAway(context)
        if (!away && !forceNotify && settings.messageFrequency == MessageFrequency.CRITICAL_ONLY) return
        if (away) AgentEventBus.recordAwayUpdate(title)

        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val quiet = EncryptedSettingsStore.isWithinQuietHours(settings, hour)
        if (quiet && !forceNotify) return

        ensureChannels(context)
        val notifId = 2001
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val openIntent = PendingIntent.getActivity(
            context,
            101,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("open_latest_report", true)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val readIntent = PendingIntent.getBroadcast(
            context,
            102,
            Intent(context, ProactiveActionReceiver::class.java).apply {
                action = ACTION_READ_ALOUD
                putExtra(EXTRA_TEXT, "$title. $summary")
                putExtra(EXTRA_NOTIF_ID, notifId)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val remoteInput = RemoteInput.Builder(KEY_DIRECT_REPLY)
            .setLabel("Reply to Omni...")
            .build()
        val replyIntent = PendingIntent.getBroadcast(
            context,
            103,
            Intent(context, ProactiveActionReceiver::class.java).apply {
                action = ACTION_REPLY
                putExtra(EXTRA_NOTIF_ID, notifId)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
        )

        val replyAction = NotificationCompat.Action.Builder(
            R.drawable.ic_tile_aurora,
            "Reply",
            replyIntent,
        ).addRemoteInput(remoteInput).build()

        val sender = buildAuroraPerson(context)
        val style = NotificationCompat.MessagingStyle(sender)
            .setConversationTitle(SENDER_NAME)
            .addMessage("$title\n${summary.take(280)}", System.currentTimeMillis(), sender)

        val notification = NotificationCompat.Builder(context, CHANNEL_UPDATES)
            .setSmallIcon(R.drawable.ic_tile_aurora)
            .setStyle(style)
            .setContentTitle(SENDER_NAME)
            .setContentText(summary.take(140))
            .setContentIntent(openIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .addAction(R.drawable.ic_tile_aurora, "Open Report", openIntent)
            .addAction(R.drawable.ic_tile_aurora, "Read Aloud", readIntent)
            .addAction(replyAction)
            .build()

        runCatching { nm.notify(notifId, notification) }
        runCatching {
            val preset = com.example.audio.MessageSoundPreset.entries.firstOrNull {
                it.id.equals(settings.messageSoundPreset, ignoreCase = true)
            } ?: com.example.audio.MessageSoundPreset.AURORA_CHIME
            com.example.audio.SoundEffectEngine.playMessageAlert(
                context = context,
                preset = preset,
                customUri = settings.customMessageSoundUri,
            )
        }
        mirrorExternally(settings, "*$SENDER_NAME* — $title\n\n${summary.take(1800)}")
    }

    fun notifyApprovalRequired(
        context: Context,
        settings: AuroraSettings,
        toolName: String,
        preview: String,
    ) {
        ensureChannels(context)
        val notifId = 2002
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val approvePending = PendingIntent.getBroadcast(
            context,
            201,
            Intent(context, ProactiveActionReceiver::class.java).apply {
                action = ACTION_APPROVE
                putExtra(EXTRA_NOTIF_ID, notifId)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val denyPending = PendingIntent.getBroadcast(
            context,
            202,
            Intent(context, ProactiveActionReceiver::class.java).apply {
                action = ACTION_DENY
                putExtra(EXTRA_NOTIF_ID, notifId)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val sender = buildAuroraPerson(context)
        val style = NotificationCompat.MessagingStyle(sender)
            .setConversationTitle(SENDER_NAME)
            .addMessage("Approval needed for `$toolName`:\n${preview.take(200)}", System.currentTimeMillis(), sender)

        val notification = NotificationCompat.Builder(context, CHANNEL_APPROVALS)
            .setSmallIcon(R.drawable.ic_tile_aurora)
            .setStyle(style)
            .setContentTitle("$SENDER_NAME • Approval Required")
            .setContentText("$toolName: ${preview.take(120)}")
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .addAction(R.drawable.ic_tile_aurora, "Approve", approvePending)
            .addAction(R.drawable.ic_tile_aurora, "Deny", denyPending)
            .build()

        runCatching { nm.notify(notifId, notification) }
        mirrorExternally(settings, "*$SENDER_NAME* — Approval needed for `$toolName`: $preview")
    }

    private fun buildAuroraPerson(context: Context): Person {
        val bmp = createOrbAvatarBitmap(context, 96)
        return Person.Builder()
            .setName(SENDER_NAME)
            .setIcon(IconCompat.createWithBitmap(bmp))
            .build()
    }

    private fun createOrbAvatarBitmap(context: Context, size: Int): Bitmap {
        val decoded = runCatching {
            android.graphics.BitmapFactory.decodeResource(context.resources, R.drawable.img_spacewalk_orb_logo)
        }.getOrNull()
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val path = android.graphics.Path().apply {
            addCircle(size / 2f, size / 2f, size / 2f, android.graphics.Path.Direction.CW)
        }
        canvas.clipPath(path)
        if (decoded != null) {
            val scaled = Bitmap.createScaledBitmap(decoded, size, size, true)
            canvas.drawBitmap(scaled, 0f, 0f, null)
        } else {
            val c = size / 2f
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    c * 0.78f,
                    c * 0.72f,
                    c * 1.1f,
                    intArrayOf(0xFF7CE8FF.toInt(), 0xFF3E6BFF.toInt(), 0xFF7E49C9.toInt()),
                    floatArrayOf(0f, 0.58f, 1f),
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawCircle(c, c, c, p)
        }
        return bmp
    }

    private fun mirrorExternally(settings: AuroraSettings, text: String) {
        ioScope.launch {
            // Telegram Bot API
            if (settings.telegramEnabled && settings.telegramBotToken.isNotBlank() && settings.telegramChatId.isNotBlank()) {
                runCatching {
                    val url = "https://api.telegram.org/bot${settings.telegramBotToken.trim()}/sendMessage"
                    val json = JSONObject()
                        .put("chat_id", settings.telegramChatId.trim())
                        .put("text", text)
                        .put("parse_mode", "Markdown")
                    http.newCall(
                        Request.Builder()
                            .url(url)
                            .post(json.toString().toRequestBody("application/json".toMediaType()))
                            .build(),
                    ).execute().close()
                }
            }

            // ntfy.sh push
            if (settings.ntfyEnabled && settings.ntfyTopic.isNotBlank()) {
                runCatching {
                    val server = settings.ntfyServerUrl.trim().trimEnd('/').ifBlank { "https://ntfy.sh" }
                    val url = "$server/${settings.ntfyTopic.trim()}"
                    http.newCall(
                        Request.Builder()
                            .url(url)
                            .addHeader("Title", "Aurora - SpaceWalk")
                            .post(text.toRequestBody("text/plain; charset=utf-8".toMediaType()))
                            .build(),
                    ).execute().close()
                }
            }

            // Custom JSON Webhook (Discord / Slack / custom)
            if (settings.customWebhookUrl.isNotBlank()) {
                runCatching {
                    val body = JSONObject()
                        .put("content", text)
                        .put("username", SENDER_NAME)
                    http.newCall(
                        Request.Builder()
                            .url(settings.customWebhookUrl.trim())
                            .post(body.toString().toRequestBody("application/json".toMediaType()))
                            .build(),
                    ).execute().close()
                }
            }
        }
    }
}
