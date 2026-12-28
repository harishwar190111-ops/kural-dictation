package com.harish.kuraldictation
import android.content.Context
object Prefs {
    private fun p(c: Context) = c.getSharedPreferences("kural", Context.MODE_PRIVATE)
    fun enabled(c: Context) = p(c).getBoolean("enabled", false)
    fun setEnabled(c: Context, v: Boolean) = p(c).edit().putBoolean("enabled", v).apply()
    fun language(c: Context) = p(c).getString("lang", "ta-IN") ?: "ta-IN"
    fun setLanguage(c: Context, v: String) = p(c).edit().putString("lang", v).apply()
}
