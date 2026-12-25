package com.payecho.soundbox.service

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.payecho.soundbox.PayEchoApp
import com.payecho.soundbox.data.PaymentDeduplicator
import com.payecho.soundbox.data.PaymentEvent
import com.payecho.soundbox.data.UpiAppRegistry
import com.payecho.soundbox.data.UpiNotificationParser
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

/**
 * System-bound NotificationListenerService that listens ONLY to allowlisted
 * official UPI payment apps on-device.
 */
class PaymentNotificationListenerService : NotificationListenerService() {

    private val deduplicator = PaymentDeduplicator()

    override fun onListenerConnected() {
        super.onListenerConnected()
        _isConnected.value = true
        (application as? PayEchoApp)?.audioManager?.warmUp()
        SoundboxKeepAliveService.sync(this)
    }

    override fun onListenerDisconnected() {
        _isConnected.value = false
        super.onListenerDisconnected()
        // Ask Android to rebind the listener automatically if permission is still enabled
        if (hasNotificationAccess(this)) {
            requestRebind(ComponentName(this, PaymentNotificationListenerService::class.java))
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val pkg = sbn.packageName ?: return

        // Ignore our own notifications and any non-allowlisted package immediately
        if (pkg == packageName) return
        if (!UpiAppRegistry.isVerifiedUpiApp(pkg)) return

        val app = application as? PayEchoApp ?: return
        val settings = app.store.settings.value
        if (!settings.isEnabled) return
        if (pkg !in settings.enabledPackages) return

        val notification = sbn.notification ?: return
        val flags = notification.flags
        // Skip ongoing foreground notices and group summary placeholders
        if ((flags and Notification.FLAG_GROUP_SUMMARY) != 0) return
        if ((flags and Notification.FLAG_ONGOING_EVENT) != 0) return

        val extras = notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
        val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()

        val parsed = UpiNotificationParser.parse(
            packageName = pkg,
            title = title,
            text = text,
            bigText = bigText,
            subText = subText
        ) ?: return

        if (deduplicator.isDuplicate(sbn.key, sbn.postTime, parsed)) {
            return
        }

        val nowMillis = System.currentTimeMillis()
        val lagMillis = (nowMillis - sbn.postTime).coerceAtLeast(0L)
        val spokenText = UpiNotificationParser.buildSpokenText(parsed, settings)
        val event = PaymentEvent(
            id = UUID.randomUUID().toString(),
            packageName = parsed.packageName,
            appName = parsed.appName,
            senderName = parsed.senderName,
            amountPaise = parsed.amountPaise,
            formattedAmount = parsed.formattedAmount,
            spokenText = spokenText,
            timestampMillis = nowMillis
        )

        // Immediately start audio announcement (acquires wake lock synchronously)
        app.audioManager.enqueueAnnouncement(spokenText, settings)
        app.store.recordAlertLag(lagMillis)
        app.store.addPayment(event)
        PaymentNotificationHelper.showPaymentNotification(this, event, settings)
    }

    companion object {
        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        fun hasNotificationAccess(context: Context): Boolean {
            val enabledListeners = Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners"
            ) ?: return false
            val componentName = ComponentName(
                context,
                PaymentNotificationListenerService::class.java
            ).flattenToString()
            return enabledListeners.split(":").any {
                it.equals(componentName, ignoreCase = true)
            }
        }
    }
}
