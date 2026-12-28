package com.harish.kuraldictation
import android.accessibilityservice.AccessibilityService
import android.content.*
import android.os.Bundle
import android.view.KeyEvent
import android.view.accessibility.*
/**
 * Triple volume press (same key 3x within 1.4s) toggles dictation.
 * Works ONLY when Prefs.enabled is true — toggle OFF in app = keys pass through, nothing runs.
 * Text insertion: focused editable node ACTION_SET_TEXT (append), fallback clipboard paste.
 */
class DictationAccessibilityService : AccessibilityService() {
    private var presses = mutableListOf<Pair<Int, Long>>()
    private var bubble: OverlayBubble? = null
    private var engine: SpeechEngine? = null
    private var lastFocused: AccessibilityNodeInfo? = null

    override fun onAccessibilityEvent(e: AccessibilityEvent?) {
        if (e?.eventType == AccessibilityEvent.TYPE_VIEW_FOCUSED) e.source?.let { lastFocused = it }
    }
    override fun onInterrupt() {}
    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (!Prefs.enabled(this)) return false
        if (event.action != KeyEvent.ACTION_DOWN) return false
        if (event.keyCode != KeyEvent.KEYCODE_VOLUME_UP && event.keyCode != KeyEvent.KEYCODE_VOLUME_DOWN) return false
        val now = System.currentTimeMillis()
        presses = presses.filter { now - it.second < 1400 }.toMutableList()
        presses.add(event.keyCode to now)
        val same = presses.count { it.first == event.keyCode }
        if (same >= 3) { presses.clear(); toggleDictation(); return true } // consume 3rd press
        return false // first presses still change volume normally
    }
    private fun toggleDictation() {
        if (engine?.listening == true) { engine?.stop(); return }
        bubble = OverlayBubble(this) { engine?.stop() }.also { it.show() }
        engine = SpeechEngine(this,
            onPartial = { bubble?.setText(it) },
            onFinal = { insertText(it); bubble?.hide() },
            onDone = { bubble?.hide() })
        engine?.start()
    }
    private fun insertText(text: String) {
        val node = rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: lastFocused
        if (node != null && node.isEditable) {
            val existing = node.text?.toString().orEmpty()
            val joined = if (existing.isBlank()) text else "$existing $text"
            val ok = node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,
                Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, joined) })
            if (ok) return
        }
        // Fallback: clipboard + paste into focused field
        val cm = getSystemService(ClipboardManager::class.java)
        cm.setPrimaryClip(ClipData.newPlainText("kural", text))
        node?.performAction(AccessibilityNodeInfo.ACTION_PASTE)
    }
    override fun onDestroy() { bubble?.hide(); super.onDestroy() }
}
