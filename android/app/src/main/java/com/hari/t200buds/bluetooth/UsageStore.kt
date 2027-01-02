package com.hari.t200buds.bluetooth

import android.content.Context
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class UsageStore(context: Context) {
    private val prefs = context.getSharedPreferences("t200_usage", Context.MODE_PRIVATE)
    private val dayFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    private fun todayKey(): String = dayFmt.format(Calendar.getInstance().time)

    fun addTick(deltaSec: Long, audioPlaying: Boolean) {
        val day = todayKey()
        val connTotal = prefs.getLong("total_conn_sec", 0L) + deltaSec
        val dayConn = prefs.getLong("conn_$day", 0L) + deltaSec
        val editor = prefs.edit()
            .putLong("total_conn_sec", connTotal)
            .putLong("conn_$day", dayConn)
        if (audioPlaying) {
            editor.putLong("total_audio_sec", prefs.getLong("total_audio_sec", 0L) + deltaSec)
            editor.putLong("audio_$day", prefs.getLong("audio_$day", 0L) + deltaSec)
        }
        editor.apply()
    }

    fun totalConnectedSec(): Long = prefs.getLong("total_conn_sec", 0L)
    fun totalAudioSec(): Long = prefs.getLong("total_audio_sec", 0L)
    fun todayConnectedSec(): Long = prefs.getLong("conn_${todayKey()}", 0L)
    fun todayAudioSec(): Long = prefs.getLong("audio_${todayKey()}", 0L)

    fun last7Days(): List<Pair<String, Long>> {
        val labels = SimpleDateFormat("EEE", Locale.US)
        val cal = Calendar.getInstance()
        val result = ArrayList<Pair<String, Long>>(7)
        cal.add(Calendar.DAY_OF_YEAR, -6)
        repeat(7) {
            val key = dayFmt.format(cal.time)
            val label = labels.format(cal.time).take(2)
            val sec = prefs.getLong("conn_$key", 0L)
            result.add(label to sec)
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        return result
    }

    fun reset() {
        prefs.edit().clear().apply()
    }

    companion object {
        fun formatDuration(seconds: Long): String {
            val totalMin = seconds / 60
            val h = totalMin / 60
            val m = totalMin % 60
            return when {
                h >= 10 -> "${h}h ${m}m"
                h > 0 -> "${h}h %02dm".format(m)
                m > 0 -> "${m}m"
                else -> "${seconds}s"
            }
        }
    }
}
