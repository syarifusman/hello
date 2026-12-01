package com.usman.lantang

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.audiofx.AudioEffect
import android.media.audiofx.LoudnessEnhancer
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat

/**
 * Layanan latar depan (foreground service) yang menjalankan penguat kenyaringan.
 *
 * Dua jalur penguatan dipakai sekaligus:
 * 1. Global (audio session 0) — memperkuat seluruh keluaran media pada perangkat
 *    yang mengizinkannya (umumnya berfungsi pada MIUI/HyperOS).
 * 2. Per-sesi — pemutar musik/video yang "sopan" (Spotify, YouTube Music, VLC, dll.)
 *    mengumumkan ID sesi audionya; layanan ini menempelkan penguat langsung ke sesi itu.
 *    Jalur ini tetap bekerja walaupun jalur global ditolak sistem.
 */
class BoostService : Service() {

    companion object {
        const val ACTION_START = "com.usman.lantang.START"
        const val ACTION_UPDATE = "com.usman.lantang.UPDATE"
        const val ACTION_STOP = "com.usman.lantang.STOP"

        private const val CHANNEL_ID = "lantang_boost"
        private const val NOTIF_ID = 7
    }

    private var globalEnhancer: LoudnessEnhancer? = null
    private val sessionEnhancers = mutableMapOf<Int, LoudnessEnhancer>()
    private var receiverRegistered = false

    private val sessionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val sessionId = intent.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, AudioEffect.ERROR)
            if (sessionId <= 0) return
            when (intent.action) {
                AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION -> attachSession(sessionId)
                AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION -> detachSession(sessionId)
            }
            publishStatus()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
        val filter = IntentFilter().apply {
            addAction(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION)
            addAction(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION)
        }
        // Siaran ini dikirim oleh aplikasi pemutar lain, maka harus EXPORTED.
        ContextCompat.registerReceiver(this, sessionReceiver, filter, ContextCompat.RECEIVER_EXPORTED)
        receiverRegistered = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopForegroundCompat()
            stopSelf()
            return START_NOT_STICKY
        }

        startForegroundCompat()
        Prefs.setRunning(this, true)

        if (globalEnhancer == null) setupGlobal()
        applyGain()
        publishStatus()
        // Bila sistem mematikan layanan karena memori, Android akan menghidupkannya kembali.
        return START_STICKY
    }

    private fun setupGlobal() {
        globalEnhancer = try {
            LoudnessEnhancer(0).apply { enabled = true }
        } catch (e: Throwable) {
            null
        }
    }

    private fun attachSession(sessionId: Int) {
        if (sessionEnhancers.containsKey(sessionId)) return
        try {
            val le = LoudnessEnhancer(sessionId)
            le.setTargetGain(Prefs.gainMb(this))
            le.enabled = true
            sessionEnhancers[sessionId] = le
        } catch (_: Throwable) {
            // Sesi sudah ditutup atau ditolak; abaikan.
        }
    }

    private fun detachSession(sessionId: Int) {
        sessionEnhancers.remove(sessionId)?.let {
            try { it.enabled = false } catch (_: Throwable) {}
            it.release()
        }
    }

    private fun applyGain() {
        val mb = Prefs.gainMb(this)
        globalEnhancer?.let {
            try {
                it.setTargetGain(mb)
                it.enabled = true
            } catch (_: Throwable) {
                it.release()
                globalEnhancer = null
            }
        }
        val dead = mutableListOf<Int>()
        sessionEnhancers.forEach { (id, le) ->
            try { le.setTargetGain(mb) } catch (_: Throwable) { dead += id }
        }
        dead.forEach { detachSession(it) }
        updateNotification()
    }

    private fun publishStatus() {
        val global = if (globalEnhancer != null) getString(R.string.status_global_ok)
                     else getString(R.string.status_global_fail)
        val sessions = getString(R.string.status_sessions, sessionEnhancers.size)
        Prefs.setStatus(this, "$global\n$sessions")
    }

    // ---------- Notifikasi ----------

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(
                CHANNEL_ID, getString(R.string.channel_name), NotificationManager.IMPORTANCE_LOW
            ).apply { setShowBadge(false) }
            getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        }
    }

    private fun buildNotification(): Notification {
        val openApp = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, BoostService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_boost)
            .setContentTitle(getString(R.string.notif_title))
            .setContentText(getString(R.string.notif_text, Prefs.gainDb(this)))
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(openApp)
            .addAction(0, getString(R.string.notif_stop), stop)
            .build()
    }

    private fun startForegroundCompat() {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0
        ServiceCompat.startForeground(this, NOTIF_ID, buildNotification(), type)
    }

    private fun stopForegroundCompat() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
    }

    private fun updateNotification() {
        getSystemService(NotificationManager::class.java).notify(NOTIF_ID, buildNotification())
    }

    override fun onDestroy() {
        if (receiverRegistered) {
            try { unregisterReceiver(sessionReceiver) } catch (_: Throwable) {}
        }
        globalEnhancer?.let {
            try { it.enabled = false } catch (_: Throwable) {}
            it.release()
        }
        globalEnhancer = null
        sessionEnhancers.keys.toList().forEach { detachSession(it) }
        Prefs.setRunning(this, false)
        Prefs.setStatus(this, getString(R.string.status_off))
        super.onDestroy()
    }
}
