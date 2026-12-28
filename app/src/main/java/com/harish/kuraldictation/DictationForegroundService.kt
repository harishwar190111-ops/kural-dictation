package com.harish.kuraldictation
import android.app.*
import android.content.*
import android.os.*
import androidx.core.app.NotificationCompat
/** Runs ONLY while user toggle is ON. Turning toggle OFF stops this service fully. */
class DictationForegroundService : Service() {
    override fun onBind(i: Intent?) = null
    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        val ch = "kural_dictation"
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(ch, "Kural Dictation", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(this, ch).setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("Kural Dictation ON").setContentText("Volume button 3 times press pannunga — pesunga, text varum")
            .setContentIntent(open).setOngoing(true).build()
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, n,
            android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE or
            android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(1, n)
        return START_NOT_STICKY // killed = stays dead, no silent restart
    }
    companion object {
        fun start(c: Context) { c.startForegroundService(Intent(c, DictationForegroundService::class.java)) }
        fun stop(c: Context) { c.stopService(Intent(c, DictationForegroundService::class.java)) }
    }
}
