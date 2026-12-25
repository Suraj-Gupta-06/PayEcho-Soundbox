package com.payecho.soundbox.service

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.service.notification.NotificationListenerService
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.payecho.soundbox.MainActivity
import com.payecho.soundbox.PayEchoApp
import com.payecho.soundbox.R

/**
 * Lightweight foreground keep-alive service that keeps PayEcho out of Android's
 * App Standby / Doze freezer bucket and keeps the TTS engine warmed up in RAM.
 *
 * Without this on aggressive OEMs (Xiaomi, Vivo, Oppo, Realme, OnePlus, Samsung),
 * NotificationListenerService callbacks can be deferred by 10–15 minutes until
 * the next Doze maintenance window.
 */
class SoundboxKeepAliveService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        val app = application as? PayEchoApp
        val settings = app?.store?.settings?.value
        if (settings == null || !settings.isEnabled || !settings.keepAliveForegroundService ||
            !PaymentNotificationListenerService.hasNotificationAccess(this)
        ) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        PaymentNotificationHelper.ensureChannels(this)
        val notification = buildStatusNotification(settings.enabledPackages.size)

        try {
            val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            } else {
                0
            }
            ServiceCompat.startForeground(this, STATUS_NOTIFICATION_ID, notification, fgsType)
        } catch (e: Exception) {
            Log.e(TAG, "Unable to enter foreground keep-alive mode", e)
            stopSelf()
            return START_NOT_STICKY
        }

        // Keep TTS warm and ensure the notification listener stays bound
        app.audioManager.warmUp()
        if (!PaymentNotificationListenerService.isConnected.value) {
            runCatching {
                NotificationListenerService.requestRebind(
                    ComponentName(this, PaymentNotificationListenerService::class.java)
                )
            }
        }

        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        val app = application as? PayEchoApp ?: return
        val settings = app.store.settings.value
        if (settings.isEnabled && settings.keepAliveForegroundService &&
            PaymentNotificationListenerService.hasNotificationAccess(this)
        ) {
            sync(this)
        }
    }

    private fun buildStatusNotification(enabledAppCount: Int): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            this,
            100,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, PaymentNotificationHelper.CHANNEL_KEEPALIVE)
            .setSmallIcon(R.drawable.ic_stat_soundbox)
            .setContentTitle("PayEcho is active")
            .setContentText("Listening for instant UPI alerts ($enabledAppCount apps)")
            .setOngoing(true)
            .setSilent(true)
            .setShowWhen(false)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setVisibility(NotificationCompat.VISIBILITY_SECRET)
            .setContentIntent(contentIntent)
            .build()
    }

    companion object {
        private const val TAG = "SoundboxKeepAlive"
        private const val STATUS_NOTIFICATION_ID = 901
        private const val ACTION_START = "com.payecho.soundbox.action.START_KEEPALIVE"
        private const val ACTION_STOP = "com.payecho.soundbox.action.STOP_KEEPALIVE"

        fun sync(context: Context) {
            val app = context.applicationContext as? PayEchoApp ?: return
            val settings = app.store.settings.value
            val shouldRun = settings.isEnabled &&
                settings.keepAliveForegroundService &&
                PaymentNotificationListenerService.hasNotificationAccess(context)

            if (shouldRun) {
                val startIntent = Intent(context, SoundboxKeepAliveService::class.java).apply {
                    action = ACTION_START
                }
                try {
                    ContextCompat.startForegroundService(context, startIntent)
                } catch (e: Exception) {
                    Log.w(TAG, "Foreground service start deferred by OS", e)
                }
            } else {
                val stopIntent = Intent(context, SoundboxKeepAliveService::class.java).apply {
                    action = ACTION_STOP
                }
                runCatching { context.startService(stopIntent) }
            }
        }
    }
}
