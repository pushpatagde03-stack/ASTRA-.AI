package com.example.ui.components

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.example.R
import java.util.Locale

@Stable
class SpeechToTextController internal constructor(
    private val isListeningProvider: () -> Boolean,
    private val onToggleAction: () -> Unit,
    private val onStopAction: () -> Unit
) {
    val isListening: Boolean
        get() = isListeningProvider()

    fun toggleListening() = onToggleAction()

    fun stopListening() = onStopAction()
}

internal fun mergeDictationTranscript(existingBase: String, spokenText: String): String {
    val cleanSpoken = spokenText.trim()
    if (cleanSpoken.isEmpty()) return existingBase
    if (existingBase.isBlank()) return cleanSpoken
    val separator = if (existingBase.last().isWhitespace()) "" else " "
    return existingBase + separator + cleanSpoken
}

@Composable
fun rememberSpeechToTextController(
    currentText: String,
    onTextUpdated: (String) -> Unit,
    onStatusMessage: (String) -> Unit
): SpeechToTextController {
    val context = LocalContext.current
    val latestText by rememberUpdatedState(currentText)
    val latestOnTextUpdated by rememberUpdatedState(onTextUpdated)
    val latestOnMessage by rememberUpdatedState(onStatusMessage)

    var isListening by remember { mutableStateOf(false) }
    var baseTextBeforeDictation by remember { mutableStateOf("") }
    var recognizer by remember { mutableStateOf<SpeechRecognizer?>(null) }

    val fallbackSpeechLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        isListening = false
        if (result.resultCode == Activity.RESULT_OK) {
            val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val transcript = matches?.firstOrNull().orEmpty()
            if (transcript.isNotBlank()) {
                latestOnTextUpdated(mergeDictationTranscript(baseTextBeforeDictation, transcript))
            }
        }
    }

    fun buildSpeechIntent(): Intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
    }

    fun beginDictationSession() {
        baseTextBeforeDictation = latestText
        val appContext = context.applicationContext

        if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
            try {
                isListening = true
                fallbackSpeechLauncher.launch(buildSpeechIntent())
            } catch (_: ActivityNotFoundException) {
                isListening = false
                latestOnMessage(context.getString(R.string.voice_unavailable))
            }
            return
        }

        val activeRecognizer = recognizer ?: SpeechRecognizer.createSpeechRecognizer(appContext).also {
            recognizer = it
        }
        activeRecognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                isListening = true
            }

            override fun onBeginningOfSpeech() {
                isListening = true
            }

            override fun onRmsChanged(rmsdB: Float) = Unit

            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onEndOfSpeech() {
                isListening = false
            }

            override fun onError(error: Int) {
                isListening = false
                val msg = when (error) {
                    SpeechRecognizer.ERROR_AUDIO -> "Microphone audio error. Please try again."
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                        context.getString(R.string.voice_permission_denied)
                    SpeechRecognizer.ERROR_NETWORK,
                    SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                        "Network unavailable for speech recognition."
                    SpeechRecognizer.ERROR_NO_MATCH,
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                        "Didn't catch any speech. Tap the mic to try again."
                    SpeechRecognizer.ERROR_CLIENT -> null
                    else -> "Voice recognition couldn't start (code $error)."
                }
                if (msg != null) {
                    latestOnMessage(msg)
                }
            }

            override fun onResults(results: Bundle?) {
                isListening = false
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val transcript = matches?.firstOrNull().orEmpty()
                if (transcript.isNotBlank()) {
                    latestOnTextUpdated(mergeDictationTranscript(baseTextBeforeDictation, transcript))
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val partial = matches?.firstOrNull().orEmpty()
                if (partial.isNotBlank()) {
                    latestOnTextUpdated(mergeDictationTranscript(baseTextBeforeDictation, partial))
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })

        try {
            isListening = true
            activeRecognizer.startListening(buildSpeechIntent())
        } catch (_: Exception) {
            isListening = false
            latestOnMessage(context.getString(R.string.voice_unavailable))
        }
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            beginDictationSession()
        } else {
            isListening = false
            latestOnMessage(context.getString(R.string.voice_permission_denied))
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { recognizer?.destroy() }
            recognizer = null
        }
    }

    return remember {
        SpeechToTextController(
            isListeningProvider = { isListening },
            onToggleAction = {
                if (isListening) {
                    isListening = false
                    runCatching { recognizer?.stopListening() }
                } else {
                    val hasMicPermission = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.RECORD_AUDIO
                    ) == PackageManager.PERMISSION_GRANTED
                    if (hasMicPermission) {
                        beginDictationSession()
                    } else {
                        audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                }
            },
            onStopAction = {
                if (isListening) {
                    isListening = false
                    runCatching { recognizer?.stopListening() }
                }
            }
        )
    }
}
