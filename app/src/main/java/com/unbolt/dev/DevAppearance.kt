// SPDX-License-Identifier: GPL-3.0-or-later
package com.unbolt.dev

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

/**
 * The suite appearance model, shared by the Appearance tab and every surface in Dev.
 * The six palettes are the same six the suite ships, so a skin picked here matches
 * PolyQon, Hub, Manager and Home instead of inventing a Dev-only look.
 */
data class DevPalette(
    val id: String,
    val name: String,
    val bg: Color,
    val surface: Color,
    val surfaceAlt: Color,
    val line: Color,
    val accent: Color,
    val accent2: Color,
    val accent3: Color,
    val text: Color,
    val dim: Color,
)

val DevPalettes = listOf(
    DevPalette("orbit-ice", "Orbit Ice", Color(0xFF070B14), Color(0xFF0E1525), Color(0xFF162138), Color(0xFF283A5E),
        Color(0xFF6C8CFF), Color(0xFF38BDF8), Color(0xFF34D399), Color(0xFFF8FAFC), Color(0xFF94A3B8)),
    DevPalette("obsidian", "Obsidian", Color(0xFF05070B), Color(0xFF0B0F17), Color(0xFF131926), Color(0xFF222C3F),
        Color(0xFF10B981), Color(0xFF38BDF8), Color(0xFFA78BFA), Color(0xFFF8FAFC), Color(0xFF94A3B8)),
    DevPalette("paper", "Paper", Color(0xFF12110E), Color(0xFF1C1A15), Color(0xFF27241D), Color(0xFF3E392E),
        Color(0xFFA5B4FC), Color(0xFFF0ABFC), Color(0xFFFCD34D), Color(0xFFF5F3EE), Color(0xFFB8B4A8)),
    DevPalette("phosphor", "Phosphor", Color(0xFF040A06), Color(0xFF09160E), Color(0xFF102418), Color(0xFF1D402B),
        Color(0xFF22C55E), Color(0xFF4ADE80), Color(0xFF38BDF8), Color(0xFFF0FFF6), Color(0xFF86A896)),
    DevPalette("sakura", "Sakura", Color(0xFF120910), Color(0xFF1E101B), Color(0xFF2B1727), Color(0xFF472640),
        Color(0xFFF472B6), Color(0xFFC084FC), Color(0xFF38BDF8), Color(0xFFFDF2F8), Color(0xFFB49AAE)),
    DevPalette("abyss", "Abyss", Color(0xFF050C12), Color(0xFF0B1824), Color(0xFF122536), Color(0xFF1F3E59),
        Color(0xFF38BDF8), Color(0xFF818CF8), Color(0xFF34D399), Color(0xFFF0F9FF), Color(0xFF8FB3C7)),
)

/** Light mode swaps to a paper-white canvas but keeps the chosen accent. */
private val LightBase = DevPalette(
    "light", "Light", Color(0xFFF3F6FB), Color(0xFFFFFFFF), Color(0xFFE9EEF7), Color(0xFFCBD5E1),
    Color(0xFF6C8CFF), Color(0xFF0EA5E9), Color(0xFF059669), Color(0xFF0F172A), Color(0xFF475569),
)

object DevAppearance {
    private const val PREFS = "dev_appearance"

    var mode by mutableStateOf("dark")          // dark | light | system
        private set
    var palette by mutableStateOf(DevPalettes.first())
        private set
    var systemDark by mutableStateOf(true)

    private var context: Context? = null

    fun load(ctx: Context) {
        context = ctx.applicationContext
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        mode = p.getString("mode", "dark") ?: "dark"
        val id = p.getString("palette", DevPalettes.first().id)
        palette = DevPalettes.firstOrNull { it.id == id } ?: DevPalettes.first()
    }

    val isDark: Boolean get() = when (mode) {
        "light" -> false
        "dark" -> true
        else -> systemDark
    }

    /** The colours every surface reads: the chosen palette, or the light base. */
    val effective: DevPalette
        get() = if (isDark) palette else LightBase.copy(accent = palette.accent, accent2 = palette.accent2, accent3 = palette.accent3)

    fun setMode(ctx: Context, value: String) {
        mode = value
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("mode", value).apply()
    }

    fun setPalette(ctx: Context, p: DevPalette) {
        palette = p
        mode = "dark"
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("palette", p.id).putString("mode", "dark").apply()
    }

    fun toggleLight(ctx: Context) = setMode(ctx, if (isDark) "light" else "dark")
}
