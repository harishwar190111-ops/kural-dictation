package com.harish.kuraldictation
import android.content.Context
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.os.*
import android.provider.Settings
import android.view.*
import android.widget.*
import kotlin.math.sin
/** Premium liquid-glass floating bubble: frosted pill, animated waveform bars, live partial text. Tap = stop. */
class OverlayBubble(private val ctx: Context, private val onTap: () -> Unit) {
    private val wm = ctx.getSystemService(WindowManager::class.java)
    private var view: LinearLayout? = null
    private var label: TextView? = null
    private var bars: TextView? = null
    private val handler = Handler(Looper.getMainLooper()); private var tick = 0
    private var hideToken = 0
    private val anim = object : Runnable { override fun run() {
        tick++; bars?.text = (0..6).joinToString("") { i ->
            val h = ((sin((tick + i * 2) * 0.7) + 1) * 3).toInt().coerceIn(1, 6); "▂▃▄▅▆▇"[h - 1].toString() }
        handler.postDelayed(this, 120) } }
    fun canShow() = Settings.canDrawOverlays(ctx)
    fun show() {
        if (view != null || !canShow()) return
        val pill = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL; setPadding(48, 28, 48, 28)
            background = GradientDrawable().apply { cornerRadius = 64f
                setColor(Color.argb(215, 18, 26, 48)); setStroke(2, Color.argb(120, 45, 212, 191)) }
            setOnClickListener { onTap() }
        }
        bars = TextView(ctx).apply { textSize = 22f; setTextColor(Color.rgb(45, 212, 191)); gravity = Gravity.CENTER }
        label = TextView(ctx).apply { text = "Pesunga…"; textSize = 15f; setTextColor(Color.WHITE); gravity = Gravity.CENTER; maxLines = 2 }
        pill.addView(bars); pill.addView(label); view = pill
        val type = if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                   else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE
        wm.addView(pill, WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT, type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL; y = 180 })
        handler.post(anim)
    }
    fun setText(t: String) { label?.text = t }
    /** Keep the bubble up long enough to read the result, then hide it. */
    fun hideSoon(delayMs: Long) {
        val token = ++hideToken
        handler.postDelayed({ if (token == hideToken) hide() }, delayMs)
    }
    fun hide() {
        hideToken++
        handler.removeCallbacks(anim)
        view?.let { runCatching { wm.removeView(it) } }
        view = null
    }
}
