package com.payecho.soundbox.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.payecho.soundbox.MainActivity
import com.payecho.soundbox.R
import com.payecho.soundbox.data.AppSettings
import com.payecho.soundbox.data.PaymentEvent
import java.util.concurrent.atomic.AtomicInteger

object PaymentNotificationHelper {

    const val CHANNEL_VOICE_SILENT = "payecho_payment_alerts_voice"
    const val CHANNEL_WITH_CHIME = "payecho_payment_alerts_chime"
    const val CHANNEL_KEEPALIVE = "payecho_status_keepalive"

    private val notificationIdCounter = AtomicInteger(1000)

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        // Channel 0: Low-importance silent ongoing status channel for foreground keep-alive
        val keepAliveChannel = NotificationChannel(
            CHANNEL_KEEPALIVE,
            context.getString(R.string.channel_keepalive_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = context.getString(R.string.channel_keepalive_desc)
            setSound(null, null)
            enableVibration(false)
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_SECRET
        }
        manager.createNotificationChannel(keepAliveChannel)

        // Channel 1: High-importance silent visual banner (paired with queued TTS + chime)
        val voiceChannel = NotificationChannel(
            CHANNEL_VOICE_SILENT,
            context.getString(R.string.channel_payment_voice_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.channel_payment_voice_desc)
            setSound(null, null)
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 140, 80, 180)
            lockscreenVisibility = Notification.VISIBILITY_PRIVATE
        }

        // Channel 2: High-importance notification with bundled custom chime URI
        val chimeUri = Uri.Builder()
            .scheme(ContentResolver.SCHEME_ANDROID_RESOURCE)
            .authority(context.packageName)
            .appendPath(R.raw.payment_chime.toString())
            .build()

        val chimeChannel = NotificationChannel(
            CHANNEL_WITH_CHIME,
            context.getString(R.string.channel_payment_sound_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.channel_payment_sound_desc)
            setSound(
                chimeUri,
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 140, 80, 180)
            lockscreenVisibility = Notification.VISIBILITY_PRIVATE
        }

        manager.createNotificationChannel(voiceChannel)
        manager.createNotificationChannel(chimeChannel)
    }

    fun showPaymentNotification(
        context: Context,
        event: PaymentEvent,
        settings: AppSettings
    ) {
        if (!settings.postVisualNotification) return
        if (!hasPostNotificationPermission(context)) return

        ensureChannels(context)

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = "Received ${event.formattedAmount}"
        val body = buildString {
            if (!event.senderName.isNullOrBlank()) {
                append("From ${event.senderName} • ")
            }
            append(event.appName)
        }

        val publicNotification = NotificationCompat.Builder(context, CHANNEL_VOICE_SILENT)
            .setSmallIcon(R.drawable.ic_stat_soundbox)
            .setContentTitle("Payment received")
            .setContentText("Open PayEcho to view details")
            .build()

        val builder = NotificationCompat.Builder(context, CHANNEL_VOICE_SILENT)
            .setSmallIcon(R.drawable.ic_stat_soundbox)
            .setContentTitle(title)
            .setContentText(body)
            .setSubText(event.appName)
            .setStyle(NotificationCompat.BigTextStyle().bigText("$body\n\"${event.spokenText}\""))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_EVENT)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .setVisibility(
                if (settings.hideDetailsOnLockscreen) {
                    NotificationCompat.VISIBILITY_PRIVATE
                } else {
                    NotificationCompat.VISIBILITY_PUBLIC
                }
            )
            .setPublicVersion(publicNotification)
            .setColor(0xFF0F766E.toInt())

        NotificationManagerCompat.from(context)
            .notify(notificationIdCounter.incrementAndGet(), builder.build())
    }

    fun hasPostNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }
}
