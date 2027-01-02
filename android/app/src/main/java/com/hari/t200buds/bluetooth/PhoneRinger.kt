package com.hari.t200buds.bluetooth

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.hari.t200buds.R

object PhoneRinger {
    const val ACTION_STOP = "com.hari.t200buds.action.FIND_PHONE_STOP"
    private const val CHANNEL_ID = "t200_find_phone"
    private const val NOTIFICATION_ID = 7201
    private const val LIMIT_MS = 30_000L

    private val main = Handler(Looper.getMainLooper())
    private var player: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var ringing = false
    private var savedVolume = -1
    private var appCtx: Context? = null
    private val timeoutRunnable = Runnable { appCtx?.let { stopNow(it) } }

    fun ring(context: Context) = main.post { ringNow(context.applicationContext) }
    fun stop(context: Context) = main.post { stopNow(context.applicationContext) }
    fun isRinging(): Boolean = ringing

    private fun ringNow(c: Context) {
        if (ringing) return
        ringing = true
        appCtx = c
        val audio = c.getSystemService(AudioManager::class.java)
        runCatching {
            savedVolume = audio.getStreamVolume(AudioManager.STREAM_ALARM)
            val max = audio.getStreamMaxVolume(AudioManager.STREAM_ALARM)
            audio.setStreamVolume(AudioManager.STREAM_ALARM, (max - 1).coerceAtLeast(1), 0)
        }.onFailure { savedVolume = -1 }

        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val candidates = listOfNotNull(
            RingtoneManager.getActualDefaultRingtoneUri(c, RingtoneManager.TYPE_RINGTONE),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        )
        player = candidates.firstNotNullOfOrNull { uri ->
            val mp = MediaPlayer()
            runCatching {
                mp.setAudioAttributes(attrs)
                mp.setDataSource(c, uri)
                mp.isLooping = true
                mp.prepare()
                mp.start()
                mp
            }.onFailure { mp.release() }.getOrNull()
        }

        vibrator = vibratorOf(c)?.also {
            runCatching {
                it.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 700, 500), 0), attrs)
            }
        }
        showNotification(c)
        main.postDelayed(timeoutRunnable, LIMIT_MS)
    }

    private fun stopNow(c: Context) {
        main.removeCallbacks(timeoutRunnable)
        ringing = false
        player?.let { runCatching { it.stop() }; it.release() }
        player = null
        vibrator?.cancel()
        vibrator = null
        if (savedVolume >= 0) {
            runCatching {
                c.getSystemService(AudioManager::class.java)
                    .setStreamVolume(AudioManager.STREAM_ALARM, savedVolume, 0)
            }
        }
        savedVolume = -1
        c.getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID)
    }

    private fun vibratorOf(c: Context): Vibrator? =
        if (Build.VERSION.SDK_INT >= 31) c.getSystemService(VibratorManager::class.java)?.defaultVibrator
        else @Suppress("DEPRECATION") c.getSystemService(Vibrator::class.java)

    private fun showNotification(c: Context) {
        val nm = c.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Find My Phone", NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(null, null)
                enableVibration(false)
            }
        )
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val stopIntent = PendingIntent.getBroadcast(
            c, 0, Intent(c, StopReceiver::class.java).setAction(ACTION_STOP), flags
        )
        val n = Notification.Builder(c, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_buds)
            .setContentTitle("Finding your phone")
            .setContentText("Tap to silence realme Buds T200 ring alert")
            .setCategory(Notification.CATEGORY_ALARM)
            .setOngoing(true)
            .setContentIntent(stopIntent)
            .setDeleteIntent(stopIntent)
            .addAction(Notification.Action.Builder(null, "Stop", stopIntent).build())
            .build()
        runCatching { nm.notify(NOTIFICATION_ID, n) }
    }

    class StopReceiver : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == ACTION_STOP) stop(context)
        }
    }
}
