package com.unbolt.dev

import android.app.WallpaperManager
import android.content.Context
import android.os.Build
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.ContextCompat

data class MatchedPalette(
    val primaryHex: Int,
    val secondaryHex: Int,
    val surfaceHex: Int,
    val borderHex: Int,
    val sourceLabel: String
)

object WallpaperAccentSync {
    fun extractCurrentPalette(context: Context): MatchedPalette {
        var primary = 0xFF7C3AED.toInt()
        var secondary = 0xFF22D3EE.toInt()
        var surface = 0xFF13192B.toInt()
        var label = "One UI Dynamic Accent"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                primary = ContextCompat.getColor(context, android.R.color.system_accent1_400)
                secondary = ContextCompat.getColor(context, android.R.color.system_accent2_400)
                surface = ContextCompat.getColor(context, android.R.color.system_neutral1_900)
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            runCatching {
                val wc = WallpaperManager.getInstance(context).getWallpaperColors(WallpaperManager.FLAG_SYSTEM)
                if (wc != null) {
                    primary = wc.primaryColor.toArgb()
                    secondary = wc.secondaryColor?.toArgb() ?: secondary
                    label = "Wallpaper + One UI Palette"
                }
            }
        }

        val border = Color(primary).copy(alpha = 0.85f).toArgb()
        return MatchedPalette(primary, secondary, surface, border, label)
    }
}
