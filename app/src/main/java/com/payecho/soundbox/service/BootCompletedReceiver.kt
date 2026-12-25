package com.payecho.soundbox.service

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.service.notification.NotificationListenerService

/**
 * Requests Android to re-bind PayEcho's NotificationListenerService after reboot
 * or app updates so payment alerts keep working automatically.
 */
class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            if (PaymentNotificationListenerService.hasNotificationAccess(context)) {
                NotificationListenerService.requestRebind(
                    ComponentName(context, PaymentNotificationListenerService::class.java)
                )
                SoundboxKeepAliveService.sync(context)
            }
        }
    }
}
