package com.hari.t200buds.bluetooth

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.view.KeyEvent

/**
 * Optional phone-side custom action runner driven by live 0x0204 F1 button events.
 * Stored locally in SharedPreferences so users can bind extra actions (flashlight, ring phone, etc.).
 */
class MacroRunner(private val context: Context) {
    private val prefs = context.getSharedPreferences("t200_macros", Context.MODE_PRIVATE)
    private var torchOn = false

    enum class MacroType(val id: String, val label: String) {
        NONE("none", "Disabled"),
        FLASHLIGHT("torch", "Toggle Flashlight"),
        RING_PHONE("ring", "Ring My Phone"),
        VOLUME_MUTE("mute", "Mute / Unmute Media"),
        MEDIA_NEXT("next", "Skip Track");

        companion object {
            fun fromId(id: String?): MacroType = values().firstOrNull { it.id == id } ?: NONE
        }
    }

    fun isEnabled(): Boolean = prefs.getBoolean("f1_enabled", false)
    fun setEnabled(enabled: Boolean) = prefs.edit().putBoolean("f1_enabled", enabled).apply()

    fun getBinding(side: Int, act: Int): MacroType =
        MacroType.fromId(prefs.getString("b_${side}_$act", null))

    fun setBinding(side: Int, act: Int, type: MacroType) =
        prefs.edit().putString("b_${side}_$act", type.id).apply()

    fun handleF1(side: Int, act: Int): String? {
        if (!isEnabled()) return null
        val type = getBinding(side, act)
        if (type == MacroType.NONE) return null
        return runMacro(type)
    }

    fun runMacro(type: MacroType): String {
        return when (type) {
            MacroType.NONE -> ""
            MacroType.FLASHLIGHT -> toggleTorch()
            MacroType.RING_PHONE -> {
                if (PhoneRinger.isRinging()) PhoneRinger.stop(context) else PhoneRinger.ring(context)
                "Toggled Phone Ring"
            }
            MacroType.VOLUME_MUTE -> {
                val am = context.getSystemService(AudioManager::class.java)
                val cur = am.getStreamVolume(AudioManager.STREAM_MUSIC)
                am.adjustStreamVolume(
                    AudioManager.STREAM_MUSIC,
                    if (cur > 0) AudioManager.ADJUST_MUTE else AudioManager.ADJUST_UNMUTE,
                    0
                )
                if (cur > 0) "Muted media" else "Unmuted media"
            }
            MacroType.MEDIA_NEXT -> {
                val am = context.getSystemService(AudioManager::class.java)
                am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_NEXT))
                am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_NEXT))
                "Skipped track"
            }
        }
    }

    private fun toggleTorch(): String = runCatching {
        val cm = context.getSystemService(CameraManager::class.java)
        val camId = cm.cameraIdList.firstOrNull { id ->
            cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        } ?: return "No flash found"
        torchOn = !torchOn
        cm.setTorchMode(camId, torchOn)
        if (torchOn) "Flashlight ON" else "Flashlight OFF"
    }.getOrElse { "Torch error: ${it.message}" }
}
