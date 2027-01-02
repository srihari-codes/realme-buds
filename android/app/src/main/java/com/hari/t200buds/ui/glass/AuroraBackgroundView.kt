package com.hari.t200buds.ui.glass

import android.content.Context
import android.view.View
import com.hari.t200buds.protocol.AncMode
import com.hari.t200buds.ui.theme.GlassTheme

/**
 * Pure static matte OLED background — zero shaders, zero frame loops, zero wasted RAM/CPU.
 */
class AuroraBackgroundView(context: Context) : View(context) {
    init {
        setBackgroundColor(GlassTheme.BG_DEEP)
    }

    fun setAncMode(mode: AncMode) {
        // Intentionally static matte OLED canvas for ultra-low RAM, CPU & battery draw.
    }
}
