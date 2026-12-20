package com.englishcoach.ai.ai

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

/**
 * Android's built-in speech recognition. Prefers the fully on-device recognizer
 * (Android 12+) and otherwise asks the system recognizer to work offline.
 * Must be used from the main thread.
 */
class SpeechToText(private val context: Context) {

    interface Listener {
        fun onPartial(text: String) {}
        fun onLevel(level: Float) {}
        fun onResult(text: String, seconds: Double)
        fun onError(message: String)
    }

    private var recognizer: SpeechRecognizer? = null
    private var startedAt = 0L
    private var triedFallback = false

    val isAvailable: Boolean
        get() = SpeechRecognizer.isRecognitionAvailable(context) ||
            (Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(context))

    val isOnDevice: Boolean
        get() = Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(context)

    private fun intent() = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-US")
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2500L)
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 2000L)
    }

    fun start(listener: Listener, forceSystem: Boolean = false) {
        if (!forceSystem) triedFallback = false
        cancel()
        val useOnDevice = !forceSystem && isOnDevice
        val r = if (useOnDevice && Build.VERSION.SDK_INT >= 31) SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
        else SpeechRecognizer.createSpeechRecognizer(context)
        recognizer = r
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { startedAt = System.currentTimeMillis() }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) { listener.onLevel(((rmsdB + 2f) / 12f).coerceIn(0f, 1f)) }
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onPartialResults(partialResults: Bundle?) {
                partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let(listener::onPartial)
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
            override fun onResults(results: Bundle?) {
                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                val secs = if (startedAt > 0) (System.currentTimeMillis() - startedAt) / 1000.0 else 0.0
                listener.onResult(text, secs)
                release()
            }
            override fun onError(error: Int) {
                val languageMissing = error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED || error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE
                if (useOnDevice && languageMissing && !triedFallback) {
                    // Ask Android to fetch the offline English pack for next time, and use the system recognizer now.
                    if (Build.VERSION.SDK_INT >= 33) runCatching { recognizer?.triggerModelDownload(intent()) }
                    triedFallback = true
                    release()
                    start(listener, forceSystem = true)
                    return
                }
                release()
                listener.onError(message(error))
            }
        })
        r.startListening(intent())
    }

    /** Stop listening and deliver what was heard. */
    fun stop() { recognizer?.stopListening() }

    fun cancel() { recognizer?.cancel(); release() }

    private fun release() { recognizer?.destroy(); recognizer = null }

    private fun message(code: Int) = when (code) {
        SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "I couldn't hear any speech. Please try again closer to the mic."
        SpeechRecognizer.ERROR_AUDIO -> "Microphone problem. Close other apps using the mic and try again."
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is needed to practise speaking."
        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, SpeechRecognizer.ERROR_SERVER ->
            "Offline speech recognition isn't installed. Open Settings → System → Languages → Speech, download English (US) for offline use, or connect to the internet."
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Speech recognition is busy. Try again in a moment."
        SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> "English speech recognition isn't available on this phone yet. Download it in your phone's speech settings."
        else -> "Speech recognition error ($code). You can type your answer instead."
    }
}
