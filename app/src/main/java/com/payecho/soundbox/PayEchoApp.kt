package com.payecho.soundbox

import android.app.Application
import com.payecho.soundbox.audio.SoundboxAudioManager
import com.payecho.soundbox.data.PaymentStore
import com.payecho.soundbox.service.PaymentNotificationHelper

class PayEchoApp : Application() {

    lateinit var store: PaymentStore
        private set

    lateinit var audioManager: SoundboxAudioManager
        private set

    override fun onCreate() {
        super.onCreate()
        store = PaymentStore(this)
        audioManager = SoundboxAudioManager(this)
        PaymentNotificationHelper.ensureChannels(this)
    }
}
