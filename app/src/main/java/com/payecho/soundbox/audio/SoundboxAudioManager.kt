package com.payecho.soundbox.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import com.payecho.soundbox.R
import com.payecho.soundbox.data.AppSettings
import com.payecho.soundbox.data.VoiceLanguage
import com.payecho.soundbox.data.VoiceOption
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.ArrayDeque
import java.util.Locale
import java.util.UUID

/**
 * Reliable serialized soundbox audio engine.
 *
 * Key behaviors:
 * - Strictly queues back-to-back payments (FIFO) so simultaneous payments never cut each other off.
 * - Plays an optional pleasant chime before each spoken readout.
 * - Requests AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK so background music lowers temporarily.
 * - Supports Loud Mode (temporary STREAM_MUSIC boost, safely restored after the queue drains).
 * - Acquires a bounded partial wake lock while announcing so screen-off readouts finish cleanly.
 */
class SoundboxAudioManager(context: Context) : TextToSpeech.OnInitListener {

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val powerManager = appContext.getSystemService(Context.POWER_SERVICE) as PowerManager

    private data class Announcement(
        val id: String,
        val text: String,
        val language: VoiceLanguage,
        val voiceName: String?,
        val speechRate: Float,
        val speechPitch: Float,
        val playChime: Boolean,
        val loudMode: Boolean
    )

    private val queue = ArrayDeque<Announcement>()
    private var tts: TextToSpeech? = null
    private var isTtsReady = false
    private val _ttsReadyFlow = MutableStateFlow(false)
    val ttsReadyFlow: StateFlow<Boolean> = _ttsReadyFlow.asStateFlow()
    private var isTtsInitializing = false
    private var isProcessing = false
    private var activeMediaPlayer: MediaPlayer? = null
    private var activeFocusRequest: AudioFocusRequest? = null
    private var savedMusicVolume: Int? = null
    private var wakeLock: PowerManager.WakeLock? = null

    private val watchdogRunnable = Runnable {
        Log.w(TAG, "Announcement watchdog triggered; resetting queue state")
        stopMediaPlayer()
        isProcessing = false
        processNextOnMain()
    }

    init {
        ensureTtsInitialized()
    }

    fun enqueueAnnouncement(text: String, settings: AppSettings) {
        if (text.isBlank()) return
        val item = Announcement(
            id = "payecho_${UUID.randomUUID()}",
            text = text,
            language = settings.voiceLanguage,
            voiceName = settings.selectedVoiceName,
            speechRate = settings.speechRate,
            speechPitch = settings.speechPitch,
            playChime = settings.playChimeBeforeSpeech,
            loudMode = settings.loudMode
        )
        // Acquire wake lock SYNCHRONOUSLY before posting to the main handler so
        // the CPU cannot fall back asleep between notification callback and speech.
        acquireWakeLock()
        mainHandler.post {
            queue.addLast(item)
            if (!isTtsReady) {
                ensureTtsInitialized()
            }
            if (!isProcessing) {
                processNextOnMain()
            }
        }
    }

    fun warmUp() {
        mainHandler.post { ensureTtsInitialized() }
    }

    /**
     * Returns a human-readable status for the currently selected voice language.
     */
    fun getLanguageStatus(language: VoiceLanguage): String {
        val engine = tts ?: return "Initializing voice engine..."
        if (!isTtsReady) return "Initializing voice engine..."
        val availability = engine.isLanguageAvailable(language.locale)
        return when (availability) {
            TextToSpeech.LANG_AVAILABLE,
            TextToSpeech.LANG_COUNTRY_AVAILABLE,
            TextToSpeech.LANG_COUNTRY_VAR_AVAILABLE -> "Voice ready (${language.label})"
            TextToSpeech.LANG_MISSING_DATA -> "Voice pack missing — tap to download in TTS settings"
            else -> "Fallback voice active (device lacks ${language.label})"
        }
    }

    fun isLanguagePackReady(language: VoiceLanguage): Boolean {
        val engine = tts ?: return false
        if (!isTtsReady) return false
        val status = engine.isLanguageAvailable(language.locale)
        return status >= TextToSpeech.LANG_AVAILABLE
    }

    /**
     * Lists offline on-device TTS voices installed for the selected language.
     * Prioritizes exact region matches (e.g., en-IN / hi-IN) and higher quality voices.
     */
    fun getAvailableVoices(language: VoiceLanguage): List<VoiceOption> {
        val engine = tts ?: return emptyList()
        if (!isTtsReady) return emptyList()
        return try {
            val allVoices = engine.voices ?: return emptyList()
            val targetLang = language.locale.language
            val targetCountry = language.locale.country

            val filtered = allVoices
                .filter { v ->
                    !v.isNetworkConnectionRequired &&
                        v.locale != null &&
                        v.locale.language.equals(targetLang, ignoreCase = true)
                }
                .sortedWith(
                    compareByDescending<Voice> { it.locale.country.equals(targetCountry, ignoreCase = true) }
                        .thenByDescending { it.quality }
                        .thenBy { it.name }
                )

            val counters = mutableMapOf<String, Int>()
            filtered.map { voice ->
                val regionLabel = voice.locale.getDisplayCountry(Locale.ENGLISH).ifBlank {
                    voice.locale.getDisplayLanguage(Locale.ENGLISH)
                }
                val idx = (counters[regionLabel] ?: 0) + 1
                counters[regionLabel] = idx
                val qualityText = when {
                    voice.quality >= Voice.QUALITY_HIGH -> "High quality • Offline"
                    voice.quality >= Voice.QUALITY_NORMAL -> "Standard • Offline"
                    else -> "Compact • Offline"
                }
                VoiceOption(
                    id = voice.name,
                    label = "$regionLabel Voice $idx",
                    detail = qualityText,
                    localeTag = voice.locale.toLanguageTag()
                )
            }.take(8)
        } catch (e: Exception) {
            Log.w(TAG, "Unable to query installed TTS voices", e)
            emptyList()
        }
    }

    fun getCurrentEngineLabel(): String {
        val engine = tts ?: return "System TTS"
        val defaultPkg = engine.defaultEngine ?: return "System TTS"
        val match = engine.engines.firstOrNull { it.name == defaultPkg }
        return match?.label?.takeIf { it.isNotBlank() } ?: defaultPkg
    }

    private fun ensureTtsInitialized() {
        if (isTtsReady || isTtsInitializing) return
        isTtsInitializing = true
        try {
            tts = TextToSpeech(appContext, this)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize TextToSpeech", e)
            isTtsInitializing = false
        }
    }

    override fun onInit(status: Int) {
        mainHandler.post {
            isTtsInitializing = false
            if (status == TextToSpeech.SUCCESS) {
                isTtsReady = true
                _ttsReadyFlow.value = true
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) = Unit

                    override fun onDone(utteranceId: String?) {
                        mainHandler.post { onCurrentFinished() }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        mainHandler.post { onCurrentFinished() }
                    }

                    override fun onError(utteranceId: String?, errorCode: Int) {
                        Log.w(TAG, "TTS error code=$errorCode for $utteranceId")
                        mainHandler.post { onCurrentFinished() }
                    }
                })
                if (!isProcessing && queue.isNotEmpty()) {
                    processNextOnMain()
                }
            } else {
                Log.e(TAG, "TTS init failed with status=$status")
                isTtsReady = false
                _ttsReadyFlow.value = false
                // Still play chime so user gets alerted if TTS engine fails
                if (!isProcessing && queue.isNotEmpty()) {
                    processNextOnMain()
                }
            }
        }
    }

    private fun processNextOnMain() {
        mainHandler.removeCallbacks(watchdogRunnable)
        val next = queue.pollFirst()
        if (next == null) {
            isProcessing = false
            restoreVolumeAndAbandonFocus()
            releaseWakeLock()
            return
        }

        isProcessing = true
        mainHandler.postDelayed(watchdogRunnable, ANNOUNCEMENT_TIMEOUT_MS)

        prepareAudioSession(next.loudMode)

        if (next.playChime) {
            playChime(onComplete = { speakItem(next) })
        } else {
            speakItem(next)
        }
    }

    private fun playChime(onComplete: () -> Unit) {
        stopMediaPlayer()
        try {
            val mp = MediaPlayer.create(appContext, R.raw.payment_chime)
            if (mp == null) {
                onComplete()
                return
            }
            activeMediaPlayer = mp
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            mp.setOnCompletionListener {
                stopMediaPlayer()
                mainHandler.postDelayed({ onComplete() }, 90L)
            }
            mp.setOnErrorListener { _, _, _ ->
                stopMediaPlayer()
                mainHandler.post { onComplete() }
                true
            }
            mp.start()
        } catch (e: Exception) {
            Log.w(TAG, "Failed to play payment chime", e)
            stopMediaPlayer()
            onComplete()
        }
    }

    private fun speakItem(item: Announcement) {
        val engine = tts
        if (!isTtsReady || engine == null) {
            onCurrentFinished()
            return
        }

        try {
            engine.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )

            val selectedVoice = item.voiceName?.let { desiredName ->
                runCatching { engine.voices?.firstOrNull { it.name == desiredName && !it.isNetworkConnectionRequired } }
                    .getOrNull()
            }
            if (selectedVoice != null) {
                engine.voice = selectedVoice
            } else {
                val langResult = engine.setLanguage(item.language.locale)
                if (langResult == TextToSpeech.LANG_MISSING_DATA ||
                    langResult == TextToSpeech.LANG_NOT_SUPPORTED
                ) {
                    // Fall back gracefully to English (India) -> US -> default
                    val fallbackResult = engine.setLanguage(Locale.Builder().setLanguage("en").setRegion("IN").build())
                    if (fallbackResult < TextToSpeech.LANG_AVAILABLE) {
                        engine.setLanguage(Locale.US)
                    }
                }
            }

            engine.setSpeechRate(item.speechRate.coerceIn(0.6f, 1.5f))
            engine.setPitch(item.speechPitch.coerceIn(0.7f, 1.4f))

            val speakResult = engine.speak(
                item.text,
                TextToSpeech.QUEUE_ADD,
                null,
                item.id
            )
            if (speakResult == TextToSpeech.ERROR) {
                onCurrentFinished()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error while speaking payment announcement", e)
            onCurrentFinished()
        }
    }

    private fun onCurrentFinished() {
        mainHandler.removeCallbacks(watchdogRunnable)
        isProcessing = false
        processNextOnMain()
    }

    private fun prepareAudioSession(loudMode: Boolean) {
        if (activeFocusRequest == null) {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(attrs)
                .setAcceptsDelayedFocusGain(false)
                .setOnAudioFocusChangeListener { }
                .build()
            activeFocusRequest = req
            audioManager.requestAudioFocus(req)
        }

        if (loudMode && savedMusicVolume == null) {
            try {
                val current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                val target = (max * 0.90f).toInt().coerceAtLeast(current)
                if (target > current) {
                    savedMusicVolume = current
                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Unable to boost volume for Loud Mode", e)
            }
        }
    }

    private fun restoreVolumeAndAbandonFocus() {
        savedMusicVolume?.let { previous ->
            try {
                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, previous, 0)
            } catch (e: Exception) {
                Log.w(TAG, "Unable to restore volume after announcement", e)
            }
            savedMusicVolume = null
        }

        activeFocusRequest?.let { req ->
            try {
                audioManager.abandonAudioFocusRequest(req)
            } catch (_: Exception) {
            }
            activeFocusRequest = null
        }
    }

    private fun stopMediaPlayer() {
        try {
            activeMediaPlayer?.apply {
                if (isPlaying) stop()
                release()
            }
        } catch (_: Exception) {
        }
        activeMediaPlayer = null
    }

    private fun acquireWakeLock() {
        try {
            if (wakeLock == null) {
                wakeLock = powerManager.newWakeLock(
                    PowerManager.PARTIAL_WAKE_LOCK,
                    "PayEcho:SoundboxWakeLock"
                ).apply {
                    setReferenceCounted(false)
                }
            }
            wakeLock?.acquire(WAKELOCK_TIMEOUT_MS)
        } catch (_: Exception) {
        }
    }

    private fun releaseWakeLock() {
        try {
            wakeLock?.let {
                if (it.isHeld) it.release()
            }
        } catch (_: Exception) {
        }
    }

    fun release() {
        mainHandler.post {
            mainHandler.removeCallbacks(watchdogRunnable)
            queue.clear()
            stopMediaPlayer()
            restoreVolumeAndAbandonFocus()
            releaseWakeLock()
            tts?.stop()
            tts?.shutdown()
            tts = null
            isTtsReady = false
            isTtsInitializing = false
        }
    }

    companion object {
        private const val TAG = "SoundboxAudioManager"
        private const val ANNOUNCEMENT_TIMEOUT_MS = 18_000L
        private const val WAKELOCK_TIMEOUT_MS = 45_000L
    }
}
