package com.bhavyam.assistant.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import java.util.Locale

/**
 * Pure Study Voice Commands (NO wake words, NO personas, NO API key required).
 * Uses ONLY Android built-in SpeechRecognizer + TextToSpeech for simple study commands:
 * "Start focus 25 min", "Strict mode on", "Block shorts", "Block adult sites",
 * "Quiz banao", "Notes summarize karo", "Revision plan banao", "Status".
 */
class LocalSpeechInput(
    private val context: Context,
    private val onResult: (String) -> Unit,
    private val onError: (String) -> Unit,
    private val onListeningChanged: (Boolean) -> Unit
) {
    private var recognizer: SpeechRecognizer? = null
    private var retriedOnlineFallback = false

    fun isAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(context)

    fun startOnce(languageTag: String = "en-IN", preferOffline: Boolean = true) {
        if (!isAvailable()) {
            onError("Speech recognition unavailable on this device. Install Google Speech Services or type below.")
            return
        }
        if (preferOffline) retriedOnlineFallback = false
        stop()
        recognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) = onListeningChanged(true)
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() = onListeningChanged(false)
                override fun onError(error: Int) {
                    onListeningChanged(false)
                    if (preferOffline && !retriedOnlineFallback &&
                        (error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED ||
                            error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ||
                            error == SpeechRecognizer.ERROR_SERVER_DISCONNECTED ||
                            error == SpeechRecognizer.ERROR_NETWORK)
                    ) {
                        retriedOnlineFallback = true
                        startOnce(languageTag, preferOffline = false)
                        return
                    }
                    val msg = when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH -> "Didn't catch that. Tap mic and speak clearly."
                        SpeechRecognizer.ERROR_NETWORK -> "Offline speech pack missing. Download EN-IN/HI in Android Settings or type command."
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission needed (Settings -> Allow Mic)."
                        else -> "Speech error code $error"
                    }
                    onError(msg)
                }

                override fun onResults(results: Bundle?) {
                    onListeningChanged(false)
                    val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull().orEmpty()
                    if (text.isNotBlank()) onResult(text) else onError("No speech recognized.")
                }

                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
        }

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, preferOffline)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        runCatching { recognizer?.startListening(intent) }
            .onFailure { onError("Failed to start speech recognizer: ${it.message}") }
    }

    fun stop() {
        runCatching {
            recognizer?.stopListening()
            recognizer?.destroy()
        }
        recognizer = null
        onListeningChanged(false)
    }
}

/** Simple persona-free Android TextToSpeech helper for study feedback. */
class SimpleStudyTts(context: Context) {
    private var ready = false
    private val tts: TextToSpeech = TextToSpeech(context.applicationContext) { status ->
        ready = (status == TextToSpeech.SUCCESS)
        if (ready) {
            runCatching { ttsInstance?.language = Locale("en", "IN") }
        }
    }
    private val ttsInstance: TextToSpeech? get() = runCatching { tts }.getOrNull()

    fun speak(text: String) {
        if (!ready || text.isBlank()) return
        runCatching { tts.speak(text.take(240), TextToSpeech.QUEUE_FLUSH, null, "study_tts") }
    }

    fun shutdown() {
        runCatching {
            tts.stop()
            tts.shutdown()
        }
    }
}
