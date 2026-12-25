package com.payecho.soundbox.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * 100% local on-device persistence backed by private SharedPreferences + JSON.
 * No cloud sync, no backup, no external dependencies.
 */
class PaymentStore(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private val _history = MutableStateFlow(loadHistory())
    val history: StateFlow<List<PaymentEvent>> = _history.asStateFlow()

    private val _lastAlertLagMillis = MutableStateFlow(
        prefs.getLong(KEY_LAST_LAG_MS, -1L).takeIf { it >= 0L }
    )
    val lastAlertLagMillis: StateFlow<Long?> = _lastAlertLagMillis.asStateFlow()

    fun recordAlertLag(lagMillis: Long) {
        val safeLag = lagMillis.coerceAtLeast(0L)
        _lastAlertLagMillis.value = safeLag
        prefs.edit().putLong(KEY_LAST_LAG_MS, safeLag).apply()
    }

    @Synchronized
    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        val updated = transform(_settings.value)
        _settings.value = updated
        persistSettings(updated)
    }

    @Synchronized
    fun addPayment(event: PaymentEvent) {
        val updated = (listOf(event) + _history.value).take(MAX_HISTORY_ITEMS)
        _history.value = updated
        persistHistory(updated)
    }

    @Synchronized
    fun clearHistory() {
        _history.value = emptyList()
        prefs.edit().remove(KEY_HISTORY).apply()
    }

    private fun loadSettings(): AppSettings {
        val savedPackages = prefs.getStringSet(KEY_ENABLED_PACKAGES, null)
        return AppSettings(
            isEnabled = prefs.getBoolean(KEY_ENABLED, true),
            enabledPackages = savedPackages?.toSet() ?: UpiAppRegistry.defaultEnabledPackages(),
            speakSenderName = prefs.getBoolean(KEY_SPEAK_SENDER, true),
            speakAppName = prefs.getBoolean(KEY_SPEAK_APP, false),
            playChimeBeforeSpeech = prefs.getBoolean(KEY_PLAY_CHIME, true),
            loudMode = prefs.getBoolean(KEY_LOUD_MODE, false),
            postVisualNotification = prefs.getBoolean(KEY_POST_NOTIFICATION, true),
            hideDetailsOnLockscreen = prefs.getBoolean(KEY_HIDE_LOCKSCREEN, false),
            keepAliveForegroundService = prefs.getBoolean(KEY_KEEP_ALIVE, true),
            voiceLanguage = VoiceLanguage.fromId(prefs.getString(KEY_LANGUAGE, null)),
            selectedVoiceName = prefs.getString(KEY_VOICE_NAME, null)?.takeIf { it.isNotBlank() },
            speechRate = prefs.getFloat(KEY_SPEECH_RATE, 0.96f).coerceIn(0.6f, 1.5f),
            speechPitch = prefs.getFloat(KEY_SPEECH_PITCH, 1.0f).coerceIn(0.7f, 1.4f)
        )
    }

    private fun persistSettings(s: AppSettings) {
        prefs.edit()
            .putBoolean(KEY_ENABLED, s.isEnabled)
            .putStringSet(KEY_ENABLED_PACKAGES, s.enabledPackages)
            .putBoolean(KEY_SPEAK_SENDER, s.speakSenderName)
            .putBoolean(KEY_SPEAK_APP, s.speakAppName)
            .putBoolean(KEY_PLAY_CHIME, s.playChimeBeforeSpeech)
            .putBoolean(KEY_LOUD_MODE, s.loudMode)
            .putBoolean(KEY_POST_NOTIFICATION, s.postVisualNotification)
            .putBoolean(KEY_HIDE_LOCKSCREEN, s.hideDetailsOnLockscreen)
            .putBoolean(KEY_KEEP_ALIVE, s.keepAliveForegroundService)
            .putString(KEY_LANGUAGE, s.voiceLanguage.id)
            .putString(KEY_VOICE_NAME, s.selectedVoiceName.orEmpty())
            .putFloat(KEY_SPEECH_RATE, s.speechRate)
            .putFloat(KEY_SPEECH_PITCH, s.speechPitch)
            .apply()
    }

    private fun loadHistory(): List<PaymentEvent> {
        val raw = prefs.getString(KEY_HISTORY, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id")
                    val pkg = obj.optString("pkg")
                    val app = obj.optString("app")
                    val sender = obj.optString("sender").takeIf { it.isNotBlank() }
                    val amountPaise = obj.optLong("amountPaise", 0L)
                    val formatted = obj.optString("formatted")
                    val spoken = obj.optString("spoken")
                    val ts = obj.optLong("ts", 0L)
                    val wasSimulated = obj.optBoolean("sim", false)
                    if (!wasSimulated && id.isNotBlank() && amountPaise > 0L) {
                        add(
                            PaymentEvent(
                                id = id,
                                packageName = pkg,
                                appName = app,
                                senderName = sender,
                                amountPaise = amountPaise,
                                formattedAmount = formatted.ifBlank {
                                    UpiNotificationParser.formatRupees(amountPaise)
                                },
                                spokenText = spoken,
                                timestampMillis = ts
                            )
                        )
                    }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun persistHistory(items: List<PaymentEvent>) {
        val arr = JSONArray()
        for (item in items) {
            val obj = JSONObject()
                .put("id", item.id)
                .put("pkg", item.packageName)
                .put("app", item.appName)
                .put("sender", item.senderName.orEmpty())
                .put("amountPaise", item.amountPaise)
                .put("formatted", item.formattedAmount)
                .put("spoken", item.spokenText)
                .put("ts", item.timestampMillis)
            arr.put(obj)
        }
        prefs.edit().putString(KEY_HISTORY, arr.toString()).apply()
    }

    companion object {
        private const val PREFS_NAME = "payecho_local_store"
        private const val MAX_HISTORY_ITEMS = 250

        private const val KEY_ENABLED = "enabled"
        private const val KEY_ENABLED_PACKAGES = "enabled_packages"
        private const val KEY_SPEAK_SENDER = "speak_sender"
        private const val KEY_SPEAK_APP = "speak_app"
        private const val KEY_PLAY_CHIME = "play_chime"
        private const val KEY_LOUD_MODE = "loud_mode"
        private const val KEY_POST_NOTIFICATION = "post_notification"
        private const val KEY_HIDE_LOCKSCREEN = "hide_lockscreen"
        private const val KEY_KEEP_ALIVE = "keep_alive_fgs"
        private const val KEY_LAST_LAG_MS = "last_alert_lag_ms"
        private const val KEY_LANGUAGE = "language"
        private const val KEY_VOICE_NAME = "selected_voice_name"
        private const val KEY_SPEECH_RATE = "speech_rate"
        private const val KEY_SPEECH_PITCH = "speech_pitch"
        private const val KEY_HISTORY = "history_json"
    }
}
