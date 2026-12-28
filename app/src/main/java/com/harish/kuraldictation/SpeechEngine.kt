package com.harish.kuraldictation
import android.content.*
import android.os.*
import android.speech.*
/**
 * Free speech-to-text: Android SpeechRecognizer.
 * Android 12+ (API 31): createOnDeviceSpeechRecognizer() = fully on-device when the
 * phone has the language pack (Gboard offline Tamil pack ~45MB). Otherwise falls back
 * to the system recognizer with EXTRA_PREFER_OFFLINE. No paid API, no key, zero rupees.
 * Tanglish note: one language at a time (ta-IN or en-IN) — mixed Tanglish is imperfect;
 * see README model section for the Whisper/IndicConformer upgrade path.
 */
class SpeechEngine(private val ctx: Context, private val onPartial: (String) -> Unit,
                   private val onFinal: (String) -> Unit, private val onDone: () -> Unit) {
    private var rec: SpeechRecognizer? = null
    var listening = false; private set
    fun start() {
        if (listening) return
        rec = if (Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(ctx))
            SpeechRecognizer.createOnDeviceSpeechRecognizer(ctx)
        else SpeechRecognizer.createSpeechRecognizer(ctx)
        rec?.setRecognitionListener(object : RecognitionListener {
            override fun onResults(b: Bundle?) {
                val t = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                cleanup(); if (t.isNotBlank()) onFinal(t) else onDone()
            }
            override fun onPartialResults(b: Bundle?) {
                b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let(onPartial)
            }
            override fun onError(e: Int) { cleanup(); onDone() }
            override fun onReadyForSpeech(p: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(r: Float) {}
            override fun onBufferReceived(b: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onEvent(t: Int, p: Bundle?) {}
        })
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Prefs.language(ctx))
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        listening = true; rec?.startListening(i)
    }
    fun stop() { rec?.stopListening() }
    private fun cleanup() { listening = false; rec?.destroy(); rec = null }
}
