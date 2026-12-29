package com.harish.kuraldictation

import android.content.Context
import android.os.Bundle
import android.os.Looper
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSpeechRecognizer
import java.time.Duration

/**
 * Session logic of SpeechEngine: partial retention, blank-final promotion, capped restarts,
 * language fallback and stop-with-partial. Runs the real engine against Robolectric's
 * SpeechRecognizer shadow, so the callback wiring is exercised, not just the helpers.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class SpeechEngineTest {

    private lateinit var ctx: Context
    private val partials = mutableListOf<String>()
    private val statuses = mutableListOf<String>()
    private val results = mutableListOf<String>()
    private var ends = 0

    @Before
    fun setUp() {
        ctx = ApplicationProvider.getApplicationContext()
        ShadowSpeechRecognizer.reset()
        ShadowSpeechRecognizer.setIsOnDeviceRecognitionAvailable(false)
        Prefs.setLanguage(ctx, "ta-IN")
        partials.clear(); statuses.clear(); results.clear(); ends = 0
    }

    private fun newEngine() = SpeechEngine(
        ctx,
        onPartial = { partials.add(it) },
        onStatus = { statuses.add(it) },
        onResult = { results.add(it) },
        onEnd = { ends++ }
    )

    private fun shadow(): ShadowSpeechRecognizer =
        shadowOf(ShadowSpeechRecognizer.getLatestSpeechRecognizer())

    private fun bundleOf(text: String?): Bundle = Bundle().apply {
        if (text != null) putStringArrayList(
            SpeechRecognizer.RESULTS_RECOGNITION, arrayListOf(text)
        )
    }

    private fun idle(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    /** Runs the tasks the recognizer posts when it connects, so the listener is wired. */
    private fun settle() = shadowOf(Looper.getMainLooper()).idle()

    private fun beginListening(engine: SpeechEngine): SpeechEngine {
        engine.start()
        settle()
        return engine
    }

    @Test
    fun `starts listening with the saved language and partial results on`() {
        val engine = beginListening(newEngine())
        val intent = shadow().lastRecognizerIntent
        assertNotNull("engine must call startListening", intent)
        assertEquals("ta-IN", intent.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE))
        assertTrue(intent.getBooleanExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false))
        assertTrue(engine.active)
    }

    @Test
    fun `partial text is shown live in the bubble`() {
        val engine = beginListening(newEngine())
        shadow().triggerOnReadyForSpeech(Bundle())
        shadow().triggerOnPartialResults(bundleOf("வணக்கம்"))
        shadow().triggerOnPartialResults(bundleOf("வணக்கம் ஹரிஷ்"))
        assertEquals(listOf("வணக்கம்", "வணக்கம் ஹரிஷ்"), partials)
        assertTrue("bubble must still be open while partials arrive", engine.active)
    }

    @Test
    fun `blank final result uses the last partial instead of dropping it`() {
        val engine = beginListening(newEngine())
        shadow().triggerOnPartialResults(bundleOf("நான் நலமாக இருக்கிறேன்"))
        shadow().triggerOnResults(bundleOf(null)) // recognizer returned nothing
        assertEquals(listOf("நான் நலமாக இருக்கிறேன்"), results)
        assertEquals(1, ends)
        assertTrue(!engine.active)
    }

    @Test
    fun `final result wins over the partial`() {
        val engine = beginListening(newEngine())
        shadow().triggerOnPartialResults(bundleOf("hello w"))
        shadow().triggerOnResults(bundleOf("hello world"))
        assertEquals(listOf("hello world"), results)
        assertEquals(1, ends)
    }

    @Test
    fun `no match with a partial keeps what was heard and ends the session once`() {
        val engine = beginListening(newEngine())
        shadow().triggerOnPartialResults(bundleOf("test text"))
        shadow().triggerOnError(SpeechRecognizer.ERROR_NO_MATCH)
        assertEquals(listOf("test text"), results)
        assertEquals(1, ends)
    }

    @Test
    fun `no match without a partial restarts at most twice then ends`() {
        val engine = beginListening(newEngine())
        shadow().triggerOnError(SpeechRecognizer.ERROR_SPEECH_TIMEOUT)
        idle(1000)
        assertEquals("first restart must start listening again", "ta-IN",
            shadow().lastRecognizerIntent.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE))
        shadow().triggerOnError(SpeechRecognizer.ERROR_SPEECH_TIMEOUT)
        idle(1000)
        shadow().triggerOnError(SpeechRecognizer.ERROR_SPEECH_TIMEOUT)
        idle(1000)
        assertEquals("no text was heard, nothing is inserted", 0, results.size)
        assertEquals(1, ends)
        assertTrue("session must be over after the restart cap", !engine.active)
        assertTrue(statuses.any { it.contains("Ketkala") })
    }

    @Test
    fun `language not supported falls back to en-IN for that session`() {
        val engine = beginListening(newEngine())
        shadow().triggerOnError(SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED)
        idle(400)
        assertEquals("en-IN",
            shadow().lastRecognizerIntent.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE))
        assertTrue(statuses.any { it.contains("English mode") })
        assertEquals("saved preference must not change", "ta-IN", Prefs.language(ctx))
    }

    @Test
    fun `stop keeps the partial that was already heard`() {
        val engine = beginListening(newEngine())
        shadow().triggerOnPartialResults(bundleOf("முடிவு"))
        engine.stop()
        idle(1700)
        assertEquals(listOf("முடிவு"), results)
        assertEquals(1, ends)
    }

    @Test
    fun `on-device support check error still starts listening`() {
        ShadowSpeechRecognizer.setIsOnDeviceRecognitionAvailable(true)
        val engine = beginListening(newEngine())
        shadow().triggerSupportError(SpeechRecognizer.ERROR_CANNOT_CHECK_SUPPORT)
        idle(100)
        assertNotNull("must listen even when the support check fails",
            shadow().lastRecognizerIntent)
        assertTrue(engine.active)
    }
}
