package com.harish.kuraldictation

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log

/**
 * Free speech-to-text: Android SpeechRecognizer.
 * Android 12+ (API 31): createOnDeviceSpeechRecognizer() = fully on-device when the
 * phone has the language pack (Gboard offline Tamil pack ~45MB). Otherwise falls back
 * to the system recognizer with EXTRA_PREFER_OFFLINE. No paid API, no key, zero rupees.
 * Tanglish note: one language at a time (ta-IN or en-IN) — mixed Tanglish is imperfect;
 * see README model section for the Whisper/IndicConformer upgrade path.
 *
 * v0.1.1 session rules (one session = one bubble):
 *  - the latest partial is kept, and promoted to the result if the final result is blank,
 *    so spoken words never disappear;
 *  - the recognizer language is checked before listening (API 33+), logged, and en-IN is
 *    used for the session when ta-IN is not usable;
 *  - recoverable errors restart listening a capped number of times, never in a tight loop,
 *    and the recognizer's start/stop beep is muted while we do it;
 *  - exactly one result (onResult) and one end (onEnd) per session.
 */
class SpeechEngine(
    private val ctx: Context,
    private val onPartial: (String) -> Unit,
    private val onStatus: (String) -> Unit,
    private val onResult: (String) -> Unit,
    private val onEnd: () -> Unit
) {
    companion object {
        private const val TAG = "KuralSpeech"
        private const val MAX_RESTARTS = 2
        private const val RESTART_DELAY_MS = 900L
        private const val STOP_GRACE_MS = 1600L
        private const val SUPPORT_CHECK_TIMEOUT_MS = 1500L
        private const val BEEP_MUTE_MS = 900L
        private const val FALLBACK_LANG = "en-IN"
    }

    private val main = Handler(Looper.getMainLooper())
    private var rec: SpeechRecognizer? = null
    private var listening = false

    /** True from start() until the session ends. Used by the service to toggle dictation. */
    var active = false; private set

    private var latestPartial = ""
    private var restarts = 0
    private var requestedLang = "ta-IN"
    private var lang = "ta-IN"
    private var preferOffline = true
    private var onDevice = false
    private var resultDelivered = false
    private var cancelled = false
    private var stopping = false

    // Beep control: the recognizer service plays a tone on start/stop. We mute the media
    // stream for under a second around those calls and always put the volume back.
    private var mutedVolume = -1

    fun start() {
        if (active) return
        active = true
        cancelled = false
        stopping = false
        resultDelivered = false
        latestPartial = ""
        restarts = 0
        requestedLang = Prefs.language(ctx)
        lang = requestedLang
        preferOffline = true
        onDevice = Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(ctx)
        Log.i(TAG, "start: requested=$requestedLang onDevice=$onDevice sdk=${Build.VERSION.SDK_INT}")
        createRecognizer()
        if (onDevice && Build.VERSION.SDK_INT >= 33) checkSupportThenListen() else listen()
    }

    /** User asked to finish now (bubble tap or triple press again). Keep whatever was heard. */
    fun stop() {
        if (!active || stopping) return
        stopping = true
        Log.i(TAG, "stop requested: partial=${latestPartial.isNotBlank()}")
        onStatus("Nindren…")
        main.postDelayed({
            if (active && !resultDelivered) {
                if (latestPartial.isNotBlank()) deliver(latestPartial) else finish()
            }
        }, STOP_GRACE_MS)
        runCatching { rec?.stopListening() }
    }

    /** Hard cancel: no result, session ends immediately. */
    fun cancel() {
        if (!active && rec == null) return
        Log.i(TAG, "cancel")
        cancelled = true
        active = false
        finish()
    }

    private fun createRecognizer() {
        rec?.let { old -> runCatching { old.destroy() } }
        rec = if (onDevice) SpeechRecognizer.createOnDeviceSpeechRecognizer(ctx)
        else SpeechRecognizer.createSpeechRecognizer(ctx)
        rec?.setRecognitionListener(listener)
        Log.i(TAG, "recognizer created: onDevice=$onDevice")
    }

    private fun buildIntent(language: String) = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, language)
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, preferOffline)
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, ctx.packageName)
    }

    /**
     * API 33+: ask the recognizer whether it really has the requested language before we
     * spend a session on it. Runs only for the on-device recognizer, where
     * installedOnDeviceLanguages is meaningful. Times out into a normal listen.
     */
    @androidx.annotation.RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun checkSupportThenListen() {
        val recognizer = rec ?: run { listen(); return }
        var answered = false
        val timeout = Runnable {
            if (!answered) {
                answered = true
                Log.w(TAG, "language support check timed out; listening with $lang")
                listen()
            }
        }
        main.postDelayed(timeout, SUPPORT_CHECK_TIMEOUT_MS)
        try {
            recognizer.checkRecognitionSupport(buildIntent(lang), ctx.mainExecutor,
                object : RecognitionSupportCallback {
                    override fun onSupportResult(support: RecognitionSupport) {
                        if (answered) return
                        answered = true
                        main.removeCallbacks(timeout)
                        val installed = support.installedOnDeviceLanguages
                        val pending = support.pendingOnDeviceLanguages
                        val supported = support.supportedOnDeviceLanguages
                        Log.i(TAG, "language check: requested=$lang installed=$installed pending=$pending supported=$supported")
                        when {
                            installed.contains(lang) ->
                                Log.i(TAG, "language check: $lang installed on device")
                            supported.contains(lang) || pending.contains(lang) -> {
                                Log.w(TAG, "language check: $lang not installed; offline pack missing")
                                onStatus("Tamil pack illa — Settings-la download pannunga")
                            }
                            else -> {
                                // The on-device recognizer cannot do this language at all:
                                // use the system recognizer, which may have it online.
                                Log.w(TAG, "language check: $lang not on-device; using system recognizer")
                                onDevice = false
                                preferOffline = false
                                createRecognizer()
                                onStatus("Tamil on-device illa — online try")
                            }
                        }
                        listen()
                    }

                    override fun onError(error: Int) {
                        if (answered) return
                        answered = true
                        main.removeCallbacks(timeout)
                        Log.w(TAG, "language check error=$error; listening with $lang")
                        listen()
                    }
                })
        } catch (t: Throwable) {
            if (!answered) {
                answered = true
                main.removeCallbacks(timeout)
                Log.w(TAG, "language check threw: ${t.message}")
                listen()
            }
        }
    }

    private fun listen() {
        if (!active || cancelled) return
        if (rec == null) createRecognizer()
        val recognizer = rec ?: run { finish(); return }
        muteBeep()
        try {
            recognizer.startListening(buildIntent(lang))
            listening = true
            Log.i(TAG, "listening: lang=$lang preferOffline=$preferOffline")
        } catch (t: Throwable) {
            listening = false
            Log.w(TAG, "startListening failed: ${t.message}")
            if (restarts < MAX_RESTARTS) restart("Restart…") else finishWith("Start aagala")
        }
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            Log.i(TAG, "onReadyForSpeech lang=$lang")
            onStatus("Pesunga…")
        }

        override fun onBeginningOfSpeech() {}

        override fun onRmsChanged(rmsdB: Float) {}

        override fun onBufferReceived(buffer: ByteArray?) {}

        override fun onEndOfSpeech() {
            Log.i(TAG, "onEndOfSpeech")
        }

        override fun onEvent(eventType: Int, params: Bundle?) {}

        override fun onPartialResults(partialResults: Bundle?) {
            val text = partialResults
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull().orEmpty()
            if (text.isNotBlank()) {
                latestPartial = text
                onPartial(text)
            }
        }

        override fun onResults(results: Bundle?) {
            val text = results
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull().orEmpty()
            Log.i(TAG, "onResults: blank=${text.isBlank()} partialKept=${latestPartial.isNotBlank()}")
            when {
                text.isNotBlank() -> deliver(text)
                latestPartial.isNotBlank() -> deliver(latestPartial)
                else -> finish()
            }
        }

        override fun onError(error: Int) {
            handleError(error)
        }
    }

    private fun handleError(error: Int) {
        if (!active) return
        Log.w(TAG, "onError=$error lang=$lang restarts=$restarts stopping=$stopping partialKept=${latestPartial.isNotBlank()}")
        if (stopping) {
            // The user already asked to finish; take what we have.
            if (latestPartial.isNotBlank()) deliver(latestPartial) else finish()
            return
        }
        when (error) {
            SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
            SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> {
                if (lang != FALLBACK_LANG) {
                    Log.w(TAG, "language $lang unavailable; falling back to $FALLBACK_LANG for this session")
                    lang = FALLBACK_LANG
                    preferOffline = false
                    restarts = 0
                    onStatus("Tamil pack illa — English mode")
                    restartNow()
                } else {
                    finishWith("Language support illa")
                }
            }
            SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                if (latestPartial.isNotBlank()) deliver(latestPartial)
                else if (restarts < MAX_RESTARTS) restart("Ketkala… innum pesunga")
                else finishWith("Ketkala — malli try pannunga")
            }
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> {
                if (restarts < MAX_RESTARTS) restart("Restart…") else finishWith("Busy-a irukku")
            }
            SpeechRecognizer.ERROR_CLIENT -> {
                if (cancelled || resultDelivered) finish()
                else if (restarts < 1) restart("Restart…")
                else finish()
            }
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> finishWith("Mic permission venum")
            else -> {
                if (latestPartial.isNotBlank()) deliver(latestPartial)
                else if (restarts < MAX_RESTARTS) restart("Restart…")
                else finishWith("Error $error")
            }
        }
    }

    private fun restart(status: String) {
        if (!active || cancelled) { finish(); return }
        restarts++
        Log.i(TAG, "restart #$restarts ($status)")
        onStatus(status)
        listening = false
        main.postDelayed({
            if (active && !cancelled) {
                createRecognizer()
                listen()
            }
        }, RESTART_DELAY_MS)
    }

    private fun restartNow() {
        if (!active || cancelled) { finish(); return }
        listening = false
        main.postDelayed({
            if (active && !cancelled) {
                createRecognizer()
                listen()
            }
        }, 250L)
    }

    private fun deliver(text: String) {
        if (resultDelivered) return
        resultDelivered = true
        val clean = text.trim()
        Log.i(TAG, "deliver: ${clean.length} chars")
        active = false
        cleanup()
        if (clean.isNotEmpty()) onResult(clean)
        onEnd()
    }

    private fun finishWith(status: String) {
        onStatus(status)
        finish()
    }

    private fun finish() {
        active = false
        cleanup()
        onEnd()
    }

    private fun cleanup() {
        listening = false
        unmuteBeep()
        main.removeCallbacksAndMessages(null)
        val old = rec
        rec = null
        if (old != null) {
            runCatching { old.cancel() }
            runCatching { old.destroy() }
        }
    }

    // ---- beep control -------------------------------------------------------

    private fun muteBeep() {
        if (mutedVolume >= 0) return
        try {
            val am = ctx.getSystemService(AudioManager::class.java) ?: return
            if (am.isStreamMute(AudioManager.STREAM_MUSIC)) return // user already silent
            val current = am.getStreamVolume(AudioManager.STREAM_MUSIC)
            if (current <= 0) return
            am.setStreamVolume(AudioManager.STREAM_MUSIC, 0, 0)
            mutedVolume = current
            Log.i(TAG, "beep mute: media volume $current -> 0")
            main.postDelayed({ unmuteBeep() }, BEEP_MUTE_MS)
        } catch (t: Throwable) {
            Log.w(TAG, "beep mute unavailable: ${t.message}")
        }
    }

    private fun unmuteBeep() {
        val restore = mutedVolume
        if (restore < 0) return
        mutedVolume = -1
        try {
            val am = ctx.getSystemService(AudioManager::class.java) ?: return
            am.setStreamVolume(AudioManager.STREAM_MUSIC, restore, 0)
            Log.i(TAG, "beep mute: media volume restored to $restore")
        } catch (t: Throwable) {
            Log.w(TAG, "beep unmute failed: ${t.message}")
        }
    }
}
