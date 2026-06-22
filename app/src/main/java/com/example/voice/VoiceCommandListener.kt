package com.example.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log

class VoiceCommandListener(
    private val context: Context,
    private val onCommandDetected: (String) -> Unit
) {
    private var speechRecognizer: SpeechRecognizer? = null
    private var isListening = false

    private val recognizerIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            Log.d("FormCheckAI_Voice", "Speech Recognizer onReadyForSpeech")
        }

        override fun onBeginningOfSpeech() {
            Log.d("FormCheckAI_Voice", "Speech Recognizer onBeginningOfSpeech")
        }

        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}

        override fun onEndOfSpeech() {
            Log.d("FormCheckAI_Voice", "Speech Recognizer onEndOfSpeech")
        }

        override fun onError(error: Int) {
            val errorMessage = when (error) {
                SpeechRecognizer.ERROR_AUDIO -> "Audio recording error"
                SpeechRecognizer.ERROR_CLIENT -> "Client side error"
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Insufficient permissions"
                SpeechRecognizer.ERROR_NETWORK -> "Network error"
                SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network timeout"
                SpeechRecognizer.ERROR_NO_MATCH -> "No recognition match"
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Recognition service busy"
                SpeechRecognizer.ERROR_SERVER -> "Server error"
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech input"
                else -> "Unknown error"
            }
            Log.w("FormCheckAI_Voice", "Speech Recognizer error: $errorMessage ($error)")
            
            // Auto restart listening if still supposed to be active
            if (isListening) {
                restartListening()
            }
        }

        override fun onResults(results: Bundle?) {
            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            processMatches(matches)
            if (isListening) {
                restartListening()
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            processMatches(matches)
        }

        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    private fun processMatches(matches: List<String>?) {
        if (matches != null) {
            for (match in matches) {
                val cleaned = match.lowercase().trim()
                Log.d("FormCheckAI_Voice", "Heard text: $cleaned")
                if (cleaned.contains("finish") || 
                    cleaned.contains("save") || 
                    cleaned.contains("done") || 
                    cleaned.contains("stop") ||
                    cleaned.contains("completed")
                ) {
                    Log.d("FormCheckAI_Voice", "MATCHED WORKOUT DESTINATION VOICE COMMAND: '$cleaned'")
                    onCommandDetected(cleaned)
                    break // Action triggered
                }
            }
        }
    }

    fun start() {
        if (isListening) return
        isListening = true
        initAndStart()
    }

    private fun initAndStart() {
        try {
            if (SpeechRecognizer.isRecognitionAvailable(context)) {
                speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
                    setRecognitionListener(listener)
                    startListening(recognizerIntent)
                }
                Log.d("FormCheckAI_Voice", "Speech Recognizer instantiated successfully and active.")
            } else {
                Log.w("FormCheckAI_Voice", "Speech recognition not natively supported on this device's ROM.")
            }
        } catch (e: Exception) {
            Log.e("FormCheckAI_Voice", "Failed to setup and start SpeechRecognizer", e)
        }
    }

    private fun restartListening() {
        try {
            speechRecognizer?.destroy()
            speechRecognizer = null
        } catch (e: Exception) {}

        if (isListening) {
            initAndStart()
        }
    }

    fun stop() {
        isListening = false
        try {
            speechRecognizer?.stopListening()
            speechRecognizer?.destroy()
            speechRecognizer = null
            Log.d("FormCheckAI_Voice", "Speech Recognizer stopped and fully cleared.")
        } catch (e: Exception) {
            Log.e("FormCheckAI_Voice", "Failed to stop/destroy SpeechRecognizer cleanly", e)
        }
    }
}
