# Keep PayEcho notification listener and boot receiver entry points intact
-keep class com.payecho.soundbox.service.PaymentNotificationListenerService { *; }
-keep class com.payecho.soundbox.service.BootCompletedReceiver { *; }
