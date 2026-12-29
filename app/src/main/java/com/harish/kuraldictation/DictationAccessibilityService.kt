package com.harish.kuraldictation

import android.accessibilityservice.AccessibilityService
import android.content.ClipData
import android.content.ClipboardManager
import android.os.Bundle
import android.util.Log
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Triple volume press (same key 3x within 1.4s) toggles dictation.
 * Works ONLY when Prefs.enabled is true — toggle OFF in app = keys pass through, nothing runs.
 * Text insertion: focused editable node ACTION_SET_TEXT (append), verified by re-reading the
 * field; fallback clipboard + paste. The bubble stays up until the final result arrives.
 */
class DictationAccessibilityService : AccessibilityService() {
    companion object { private const val TAG = "KuralDictation" }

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
        val running = engine
        if (running != null && running.active) { running.stop(); return } // keep bubble, finish with what was heard
        bubble?.hide()
        bubble = OverlayBubble(this) { engine?.stop() }.also { it.show() }
        engine = SpeechEngine(this,
            onPartial = { text -> bubble?.setText(text) },
            onStatus = { status -> bubble?.setText(status) },
            onResult = { text ->
                val typed = insertText(text)
                bubble?.setText(if (typed) "✓ Typed" else "📋 Copied — paste pannunga")
            },
            onEnd = { bubble?.hideSoon(900) })
        engine?.start()
    }

    /** Returns true when the text is confirmed inside the focused field. */
    private fun insertText(text: String): Boolean {
        val clean = text.trim()
        if (clean.isEmpty()) return false
        val node = rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: lastFocused
        if (node != null && node.isEditable) {
            val existing = node.text?.toString().orEmpty()
            val joined = if (existing.isBlank()) clean else "$existing $clean"
            val set = node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,
                Bundle().apply {
                    putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, joined)
                })
            if (set) {
                val after = focusedFieldText()
                if (after == null || after.contains(clean)) {
                    Log.i(TAG, "insert: set-text ok (field readable=${after != null})")
                    return true
                }
                Log.w(TAG, "insert: set-text said ok but field did not change")
            }
        }
        // Fallback: clipboard + paste into the focused field
        val cm = getSystemService(ClipboardManager::class.java)
        cm?.setPrimaryClip(ClipData.newPlainText("kural", clean))
        val pasted = node?.performAction(AccessibilityNodeInfo.ACTION_PASTE) == true
        val after = focusedFieldText()
        if (pasted && after != null && after.contains(clean)) {
            Log.i(TAG, "insert: paste ok")
            return true
        }
        Log.w(TAG, "insert: copied to clipboard, pasted=$pasted, fieldReadable=${after != null}")
        return false
    }

    private fun focusedFieldText(): String? =
        rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.text?.toString()

    override fun onDestroy() {
        engine?.cancel()
        bubble?.hide()
        super.onDestroy()
    }
}
