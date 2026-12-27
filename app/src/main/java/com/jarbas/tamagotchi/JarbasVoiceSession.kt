package com.jarbas.tamagotchi

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale
import java.util.UUID

enum class VoicePersona { MASCULINA, FEMININA }

class JarbasVoiceSession(
    context: Context,
    private val store: JarbasAtomicStore,
    private val onTurnReady: (generationId: Long) -> Unit = {}
) : TextToSpeech.OnInitListener {

    private val appContext = context.applicationContext
    private var tts: TextToSpeech? = null
    private var ready = false
    private var currentGenerationId = 0L

    init {
        tts = TextToSpeech(appContext, this)
    }

    override fun onInit(status: Int) {
        ready = status == TextToSpeech.SUCCESS
        if (ready) {
            tts?.language = Locale("pt", "PT")
            applyPersona(loadPersona())
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}
                override fun onDone(utteranceId: String?) {
                    val gen = utteranceId?.substringAfterLast(":", "")?.toLongOrNull() ?: return
                    if (gen == currentGenerationId) {
                        playEndCue()
                        onTurnReady(gen)
                    }
                }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {}
            })
        }
    }

    fun loadPersona(): VoicePersona {
        val raw = store.loadState().voicePersona
        return runCatching { VoicePersona.valueOf(raw) }.getOrDefault(VoicePersona.MASCULINA)
    }

    fun setPersona(persona: VoicePersona) {
        val state = store.loadState()
        state.voicePersona = persona.name
        store.saveState(state)
        applyPersona(persona)
    }

    private fun applyPersona(persona: VoicePersona) {
        if (!ready) return
        when (persona) {
            VoicePersona.MASCULINA -> {
                tts?.setPitch(0.88f)
                tts?.setSpeechRate(1.04f)
            }
            VoicePersona.FEMININA -> {
                tts?.setPitch(1.18f)
                tts?.setSpeechRate(1.06f)
            }
        }
    }

    fun speak(text: String, generationId: Long) {
        currentGenerationId = generationId
        if (!ready || text.isBlank()) {
            onTurnReady(generationId)
            return
        }
        val utteranceId = "${UUID.randomUUID()}:$generationId"
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
    }

    fun bargeIn(newGenerationId: Long) {
        currentGenerationId = newGenerationId
        if (ready) {
            tts?.stop()
        }
    }

    fun canUseMediaAudio(): Boolean {
        val am = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return true
        return am.getStreamVolume(AudioManager.STREAM_MUSIC) >= 0
    }

    private fun playEndCue() {
        runCatching {
            val tg = ToneGenerator(AudioManager.STREAM_MUSIC, 35)
            tg.startTone(ToneGenerator.TONE_PROP_BEEP, 70)
            tg.release()
        }
    }

    fun shutdown() {
        tts?.stop()
        tts?.shutdown()
        tts = null
        ready = false
    }
}
