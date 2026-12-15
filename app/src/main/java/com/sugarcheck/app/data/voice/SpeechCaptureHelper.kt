package com.sugarcheck.app.data.voice

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class SpeechCaptureState(
    val isListening: Boolean = false,
    val transcript: String = "",
    val errorMessage: String? = null,
    val isAvailable: Boolean = true
)

/**
 * Wraps Android SpeechRecognizer with API 33+ Segmented Session support and
 * seamless segment restarts (reusing the recognizer to avoid ERROR_SERVER_DISCONNECTED 11).
 */
class SpeechCaptureHelper(private val context: Context) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var keepListening = false
    private var committedTranscript = ""
    private var currentSegmentPartial = ""
    private var isSegmentedSessionActive = false

    private val _state = MutableStateFlow(
        SpeechCaptureState(isAvailable = SpeechRecognizer.isRecognitionAvailable(context))
    )
    val state: StateFlow<SpeechCaptureState> = _state.asStateFlow()

    fun startListening(initialPrefix: String = "") {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            _state.value = _state.value.copy(
                isAvailable = false,
                isListening = false,
                errorMessage = "El reconocimiento de voz de Google no está disponible en este dispositivo."
            )
            return
        }

        mainHandler.removeCallbacksAndMessages(null)
        keepListening = true
        committedTranscript = initialPrefix.trim()
        currentSegmentPartial = ""
        _state.value = _state.value.copy(
            isListening = true,
            transcript = committedTranscript,
            errorMessage = null
        )
        launchRecognitionSession(forceRecreate = recognizer == null)
    }

    private fun ensureRecognizer(forceRecreate: Boolean): SpeechRecognizer {
        if (forceRecreate) {
            destroyRecognizerOnly()
        }
        return recognizer ?: SpeechRecognizer.createSpeechRecognizer(context).also { sr ->
            sr.setRecognitionListener(listener)
            recognizer = sr
        }
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            if (keepListening) {
                _state.value = _state.value.copy(isListening = true, errorMessage = null)
            }
        }

        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}

        override fun onError(error: Int) {
            Log.d(TAG, "onError=$error keepListening=$keepListening")
            if (!keepListening) return

            val isRecoverable = error == SpeechRecognizer.ERROR_NO_MATCH ||
                error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT ||
                error == SpeechRecognizer.ERROR_CLIENT ||
                error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY ||
                error == SpeechRecognizer.ERROR_SERVER_DISCONNECTED

            if (isRecoverable) {
                if (currentSegmentPartial.isNotEmpty()) {
                    committedTranscript = combineText(committedTranscript, currentSegmentPartial)
                    currentSegmentPartial = ""
                    _state.value = _state.value.copy(transcript = committedTranscript)
                }
                val needsRecreate = error == SpeechRecognizer.ERROR_SERVER_DISCONNECTED ||
                    error == SpeechRecognizer.ERROR_CLIENT
                val delayMs = if (needsRecreate) 500L else 250L
                scheduleNextSession(delayMs = delayMs, forceRecreate = needsRecreate)
                return
            }

            keepListening = false
            val msg = when (error) {
                SpeechRecognizer.ERROR_AUDIO -> "Error accediendo al micrófono."
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Falta permiso de micrófono."
                SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                    "El dictado por red falló; puedes escribir o revisar conexión."
                else -> "Error de voz ($error)."
            }
            _state.value = _state.value.copy(isListening = false, errorMessage = msg)
        }

        override fun onSegmentResults(segmentResults: Bundle) {
            val segmentText = segmentResults
                .getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                ?.trim()
                .orEmpty()
            Log.d(TAG, "onSegmentResults: '$segmentText'")
            currentSegmentPartial = ""
            if (segmentText.isNotEmpty()) {
                committedTranscript = combineText(committedTranscript, segmentText)
                _state.value = _state.value.copy(transcript = committedTranscript)
            }
        }

        override fun onEndOfSegmentedSession() {
            Log.d(TAG, "onEndOfSegmentedSession keepListening=$keepListening")
            if (keepListening) {
                scheduleNextSession(delayMs = 250L, forceRecreate = false)
            } else {
                _state.value = _state.value.copy(isListening = false)
            }
        }

        override fun onResults(results: Bundle?) {
            val spoken = results
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                ?.trim()
                .orEmpty()

            val segmentToCommit = if (spoken.isNotEmpty()) spoken else currentSegmentPartial
            currentSegmentPartial = ""
            if (segmentToCommit.isNotEmpty()) {
                committedTranscript = combineText(committedTranscript, segmentToCommit)
                _state.value = _state.value.copy(transcript = committedTranscript)
            }

            if (keepListening) {
                scheduleNextSession(delayMs = 300L, forceRecreate = false)
            } else {
                _state.value = _state.value.copy(isListening = false)
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val partial = partialResults
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                ?.trim()
                .orEmpty()
            if (partial.isNotEmpty()) {
                currentSegmentPartial = partial
                _state.value = _state.value.copy(
                    transcript = combineText(committedTranscript, partial)
                )
            }
        }

        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    private fun launchRecognitionSession(forceRecreate: Boolean) {
        if (!keepListening) return
        val sr = ensureRecognizer(forceRecreate)
        isSegmentedSessionActive = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-MX")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "es-MX")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 10_000L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 6_000L)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                putExtra(
                    RecognizerIntent.EXTRA_SEGMENTED_SESSION,
                    RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS
                )
            }
        }
        runCatching { sr.startListening(intent) }
            .onFailure {
                scheduleNextSession(delayMs = 400L, forceRecreate = true)
            }
    }

    private fun scheduleNextSession(delayMs: Long, forceRecreate: Boolean) {
        mainHandler.removeCallbacksAndMessages(null)
        mainHandler.postDelayed({
            if (keepListening) {
                launchRecognitionSession(forceRecreate = forceRecreate)
            }
        }, delayMs)
    }

    fun stopListening() {
        keepListening = false
        mainHandler.removeCallbacksAndMessages(null)
        if (currentSegmentPartial.isNotEmpty()) {
            committedTranscript = combineText(committedTranscript, currentSegmentPartial)
            currentSegmentPartial = ""
            _state.value = _state.value.copy(transcript = committedTranscript)
        }
        destroyRecognizerOnly()
        _state.value = _state.value.copy(isListening = false, errorMessage = null)
    }

    fun updateTranscript(text: String) {
        committedTranscript = text
        currentSegmentPartial = ""
        _state.value = _state.value.copy(transcript = text, errorMessage = null)
    }

    fun reset() {
        stopAndRelease()
        committedTranscript = ""
        currentSegmentPartial = ""
        _state.value = SpeechCaptureState(isAvailable = SpeechRecognizer.isRecognitionAvailable(context))
    }

    fun stopAndRelease() {
        keepListening = false
        mainHandler.removeCallbacksAndMessages(null)
        destroyRecognizerOnly()
        _state.value = _state.value.copy(isListening = false)
    }

    private fun destroyRecognizerOnly() {
        runCatching { recognizer?.cancel() }
        runCatching { recognizer?.destroy() }
        recognizer = null
    }

    private fun combineText(base: String, addition: String): String {
        val cleanBase = base.trim()
        val cleanAdd = addition.trim()
        return when {
            cleanBase.isEmpty() -> cleanAdd
            cleanAdd.isEmpty() -> cleanBase
            else -> "$cleanBase $cleanAdd"
        }
    }

    companion object {
        private const val TAG = "SugarCheckSpeech"
    }
}
