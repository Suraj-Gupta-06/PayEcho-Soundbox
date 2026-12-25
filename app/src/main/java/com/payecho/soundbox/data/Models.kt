package com.payecho.soundbox.data

import java.util.Locale

data class UpiAppInfo(
    val packageName: String,
    val displayName: String,
    val shortName: String,
    val badgeColorHex: Long,
    val defaultEnabled: Boolean = true,
    val isChatApp: Boolean = false
)

enum class VoiceLanguage(
    val id: String,
    val label: String,
    val subtitle: String,
    val locale: Locale
) {
    ENGLISH_IN(
        id = "en_IN",
        label = "English (India)",
        subtitle = "Received 500 rupees from Rahul",
        locale = Locale.Builder().setLanguage("en").setRegion("IN").build()
    ),
    HINDI(
        id = "hi_IN",
        label = "Hindi",
        subtitle = "Rahul se 500 rupaye prapt hue",
        locale = Locale.Builder().setLanguage("hi").setRegion("IN").build()
    ),
    HINGLISH(
        id = "hinglish",
        label = "Hinglish",
        subtitle = "Rahul se 500 rupees received",
        locale = Locale.Builder().setLanguage("en").setRegion("IN").build()
    );

    companion object {
        fun fromId(id: String?): VoiceLanguage =
            entries.firstOrNull { it.id == id } ?: ENGLISH_IN
    }
}

data class PaymentEvent(
    val id: String,
    val packageName: String,
    val appName: String,
    val senderName: String?,
    val amountPaise: Long,
    val formattedAmount: String,
    val spokenText: String,
    val timestampMillis: Long
)

data class AppSettings(
    val isEnabled: Boolean = true,
    val enabledPackages: Set<String> = UpiAppRegistry.defaultEnabledPackages(),
    val speakSenderName: Boolean = true,
    val speakAppName: Boolean = false,
    val playChimeBeforeSpeech: Boolean = true,
    val loudMode: Boolean = false,
    val postVisualNotification: Boolean = true,
    val hideDetailsOnLockscreen: Boolean = false,
    val keepAliveForegroundService: Boolean = true,
    val voiceLanguage: VoiceLanguage = VoiceLanguage.ENGLISH_IN,
    val selectedVoiceName: String? = null,
    val speechRate: Float = 0.96f,
    val speechPitch: Float = 1.0f
)

data class VoiceOption(
    val id: String,
    val label: String,
    val detail: String,
    val localeTag: String
)

data class ParsedPayment(
    val packageName: String,
    val appName: String,
    val senderName: String?,
    val amountPaise: Long,
    val formattedAmount: String
)
