package com.englishcoach.ai.audio

import android.content.Context
import android.media.MediaPlayer
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.resume

/**
 * Offline audio on the phone: Android's on-device text-to-speech for lesson audio
 * (vocabulary, listening, model answers), plus playback of tutor audio from the PC (Piper).
 */
class Speech(context: Context) {
    private val app = context.applicationContext
    private var ready = false
    private val pendingCallbacks = mutableMapOf<String, (Boolean) -> Unit>()

    private val _speaking = MutableStateFlow(false)
    val speaking: StateFlow<Boolean> = _speaking.asStateFlow()

    var rate: Float = 0.9f

    private val tts: TextToSpeech = TextToSpeech(app) { status ->
        if (status == TextToSpeech.SUCCESS) {
            val r = tts.setLanguage(Locale.US)
            if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) tts.setLanguage(Locale.UK)
            ready = true
        }
    }.apply {
        setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) { if (id?.startsWith("say") == true) _speaking.value = true }
            override fun onDone(id: String?) {
                if (id?.startsWith("say") == true) _speaking.value = false
                id?.let { pendingCallbacks.remove(it)?.invoke(true) }
            }
            @Deprecated("Deprecated in Java")
            override fun onError(id: String?) {
                if (id?.startsWith("say") == true) _speaking.value = false
                id?.let { pendingCallbacks.remove(it)?.invoke(false) }
            }
        })
    }

    private var player: MediaPlayer? = null

    val isAvailable get() = ready

    fun speak(text: String, slow: Boolean = false) {
        stop()
        tts.setSpeechRate(if (slow) rate * 0.75f else rate)
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "say-" + UUID.randomUUID())
    }

    /** Speaks dialogue lines with two different pitches so speakers are distinguishable. */
    fun speakDialogue(lines: List<Pair<String, String>>) {
        stop()
        tts.setSpeechRate(rate)
        val speakers = lines.map { it.first }.distinct()
        lines.forEachIndexed { i, (speaker, text) ->
            tts.setPitch(if (speakers.indexOf(speaker) % 2 == 0) 1.0f else 0.8f)
            tts.speak(text, if (i == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD, null, "say-$i-" + UUID.randomUUID())
        }
        tts.setPitch(1.0f)
    }

    fun playFile(file: File, onDone: () -> Unit = {}) {
        stop()
        player = MediaPlayer().apply {
            setDataSource(file.absolutePath)
            setOnCompletionListener { _speaking.value = false; onDone() }
            setOnErrorListener { _, _, _ -> _speaking.value = false; onDone(); true }
            prepare()
            start()
        }
        _speaking.value = true
    }

    fun stop() {
        if (ready) tts.stop()
        player?.runCatching { if (isPlaying) stop(); release() }
        player = null
        _speaking.value = false
    }

    /** Pre-renders speech to a WAV file for offline audio packs. */
    suspend fun synthesizeToFile(text: String, out: File): Boolean = suspendCancellableCoroutine { cont ->
        if (!ready) { cont.resume(false); return@suspendCancellableCoroutine }
        val id = "file-" + UUID.randomUUID()
        pendingCallbacks[id] = { ok -> if (cont.isActive) cont.resume(ok && out.exists()) }
        tts.setSpeechRate(rate)
        val r = tts.synthesizeToFile(text, Bundle(), out, id)
        if (r != TextToSpeech.SUCCESS) { pendingCallbacks.remove(id); if (cont.isActive) cont.resume(false) }
    }
}
