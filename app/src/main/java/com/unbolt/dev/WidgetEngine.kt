package com.unbolt.dev

import android.app.ActivityManager
import android.content.Context
import android.media.MediaScannerConnection
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

enum class KustomLayerType(val label: String, val shortAdd: String) {
    TEXT("Text / Formula", "+ Text"),
    SHAPE("Glass Box", "+ Shape"),
    PROGRESS("Progress Bar", "+ Bar"),
    SPARKLINE("Vitals Wave", "+ Wave"),
    BOLT("Unbolt Glyph", "+ Bolt")
}

data class KustomLayer(
    val id: String,
    val name: String,
    val type: KustomLayerType,
    val formula: String = "\$df(hh:mm)\$",
    val xPercent: Float = 0.5f,
    val yPercent: Float = 0.5f,
    val widthPercent: Float = 0.86f,
    val heightDp: Float = 44f,
    val fontSize: Float = 24f,
    val bold: Boolean = true,
    val colorHex: Int = 0xFFF8FAFC.toInt(),
    val bgAlpha: Float = 0.16f,
    val cornerRadius: Float = 14f,
    val progressValue: Float = 0.78f,
    val visible: Boolean = true
)

data class KustomWidgetPreset(
    val title: String,
    val gridSize: String,
    val bgColor: Int,
    val bgAlpha: Float,
    val borderColor: Int,
    val cornerRadius: Float,
    val layers: List<KustomLayer>
)

/**
 * Real metrics of one suite panel (): widget previews used to
 * be drawn at a fixed scale, so a 440 dpi phone came out mis-sized. The lab now
 * reads the running display's metrics and matches them to the registered panels
 * (the same display presets LabControls can apply), falling back to live metrics.
 */
data class PanelMetrics(
    val name: String,
    val widthPx: Int,
    val heightPx: Int,
    val densityDpi: Int
) {
    val density: Float get() = densityDpi / 160f
    val widthDp: Float get() = widthPx / density
    val heightDp: Float get() = heightPx / density

    /** One UI Home lays widgets on a 4-column grid: one cell is a quarter of the width. */
    fun columns(grid: String): Int = grid.substringBefore('x').toIntOrNull()?.coerceIn(1, 5) ?: 4
    fun rows(grid: String): Int = grid.substringAfter('x').toIntOrNull()?.coerceIn(1, 4) ?: 2

    /** Launcher size of a widget in dp at this panel's real density. */
    fun widgetWidthDp(grid: String): Float = widthDp / 4f * columns(grid)
    fun widgetHeightDp(grid: String): Float = widgetWidthDp(grid) * rows(grid) / columns(grid)

    /** Export bucket that matches the panel's real width. */
    fun exportResolution(): Int = when {
        widthPx >= 1500 -> 2048
        widthPx >= 700 -> 1024
        else -> 512
    }
}

val registeredPanels = listOf(
    PanelMetrics("Fold 6 inner", 1856, 2160, 420),
    PanelMetrics("Fold 6 cover", 968, 2376, 420),
    PanelMetrics("Slab", 1080, 2400, 440)
)

object WidgetEngine {

    /** Metrics of the panel the lab is running on, matched to a registered panel. */
    fun panelMetrics(context: Context): PanelMetrics {
        val dm = context.resources.displayMetrics
        return registeredPanels.firstOrNull { it.densityDpi == dm.densityDpi && it.widthPx == dm.widthPixels }
            ?: registeredPanels.firstOrNull { it.densityDpi == dm.densityDpi }
            ?: PanelMetrics("This panel", dm.widthPixels, dm.heightPixels, dm.densityDpi)
    }

    val starterPresets = listOf(
        KustomWidgetPreset(
            title = "Root Health",
            gridSize = "4x2",
            bgColor = 0xFF07110E.toInt(),
            bgAlpha = 0.94f,
            borderColor = 0xFF22C55E.toInt(),
            cornerRadius = 20f,
            layers = listOf(
                KustomLayer("rh1", "Health Score", KustomLayerType.TEXT, "95", 0.20f, 0.34f, 0.28f, 54f, 28f, true, 0xFF4ADE80.toInt()),
                KustomLayer("rh2", "Health Grade", KustomLayerType.TEXT, "95 EXCELLENT • ROOT HEALTH", 0.62f, 0.28f, 0.62f, 28f, 12f, true, 0xFFF8FAFC.toInt()),
                KustomLayer("rh3", "Backend & SELinux", KustomLayerType.TEXT, "KernelSU-Next • SELinux Enforcing", 0.62f, 0.48f, 0.66f, 26f, 10f, false, 0xFF94A3B8.toInt()),
                KustomLayer("rh4", "Checks Summary", KustomLayerType.TEXT, "Zygisk • Verified Boot • Tamper OK", 0.50f, 0.76f, 0.88f, 28f, 10f, true, 0xFF38BDF8.toInt())
            )
        ),
        KustomWidgetPreset(
            title = "Modules & Xposed",
            gridSize = "4x1",
            bgColor = 0xFF0A0D18.toInt(),
            bgAlpha = 0.93f,
            borderColor = 0xFF8550E4.toInt(),
            cornerRadius = 18f,
            layers = listOf(
                KustomLayer("mx1", "Bolt", KustomLayerType.BOLT, "", 0.11f, 0.50f, 0.14f, 32f, 14f, true, 0xFF22C55E.toInt()),
                KustomLayer("mx2", "Active Modules", KustomLayerType.TEXT, "11 MODULES ENABLED • KSU-NEXT", 0.44f, 0.38f, 0.52f, 26f, 13f, true, 0xFFF8FAFC.toInt()),
                KustomLayer("mx3", "Xposed Modules", KustomLayerType.TEXT, "XPOSED / VECTOR READY", 0.46f, 0.66f, 0.56f, 22f, 10f, true, 0xFFC084FC.toInt()),
                KustomLayer("mx4", "Battery Pill", KustomLayerType.TEXT, "${"$"}bi(level)$%", 0.86f, 0.50f, 0.22f, 28f, 13f, true, 0xFF10B981.toInt())
            )
        ),
        KustomWidgetPreset(
            title = "Hub Channel",
            gridSize = "4x1",
            bgColor = 0xFF0B0E1A.toInt(),
            bgAlpha = 0.92f,
            borderColor = 0xFF10B981.toInt(),
            cornerRadius = 18f,
            layers = listOf(
                KustomLayer("h1", "Bolt", KustomLayerType.BOLT, "", 0.12f, 0.50f, 0.14f, 32f, 14f, true, 0xFF10B981.toInt()),
                KustomLayer("h2", "Clock", KustomLayerType.TEXT, "${"$"}df(h:mm a)$", 0.42f, 0.48f, 0.40f, 32f, 22f, true, 0xFFF8FAFC.toInt()),
                KustomLayer("h3", "Release Tag", KustomLayerType.TEXT, "UNBOLT ONE • ${"$"}bi(level)$%", 0.78f, 0.50f, 0.36f, 24f, 11f, true, 0xFF38BDF8.toInt())
            )
        ),
        KustomWidgetPreset(
            title = "Manager Guard",
            gridSize = "2x2",
            bgColor = 0xFF0B0E1A.toInt(),
            bgAlpha = 0.94f,
            borderColor = 0xFFF39C12.toInt(),
            cornerRadius = 22f,
            layers = listOf(
                KustomLayer("mg1", "Header", KustomLayerType.TEXT, "GUARD • ${"$"}bi(level)$%", 0.50f, 0.22f, 0.84f, 22f, 11f, true, 0xFFF39C12.toInt()),
                KustomLayer("mg2", "Charge Bar", KustomLayerType.PROGRESS, "${"$"}bi(level)$", 0.50f, 0.48f, 0.78f, 12f, 10f, false, 0xFF10B981.toInt(), progressValue = 0.74f),
                KustomLayer("mg3", "Root State", KustomLayerType.TEXT, "${"$"}ub(root)$ • ${"$"}bi(temp)$°C", 0.50f, 0.74f, 0.84f, 22f, 11f, true, 0xFFF8FAFC.toInt())
            )
        ),
        KustomWidgetPreset(
            title = "Home Date Strip",
            gridSize = "4x1",
            bgColor = 0xFF0B0E1A.toInt(),
            bgAlpha = 0.90f,
            borderColor = 0xFF38BDF8.toInt(),
            cornerRadius = 18f,
            layers = listOf(
                KustomLayer("hm1", "Date", KustomLayerType.TEXT, "${"$"}df(EEE, dd MMM)$", 0.34f, 0.50f, 0.52f, 28f, 15f, true, 0xFFF8FAFC.toInt()),
                KustomLayer("hm2", "Model", KustomLayerType.TEXT, "${"$"}si(model)$", 0.76f, 0.50f, 0.38f, 24f, 11f, true, 0xFF38BDF8.toInt())
            )
        ),
        KustomWidgetPreset(
            title = "PolyQon Palette",
            gridSize = "2x2",
            bgColor = 0xFF0B0E1A.toInt(),
            bgAlpha = 0.94f,
            borderColor = 0xFFA855F7.toInt(),
            cornerRadius = 22f,
            layers = listOf(
                KustomLayer("pq1", "Theme Tag", KustomLayerType.TEXT, "POLYQON • 13 MODULES", 0.50f, 0.24f, 0.84f, 22f, 11f, true, 0xFFA855F7.toInt()),
                KustomLayer("pq2", "Accent Bar", KustomLayerType.PROGRESS, "${"$"}rm(memused)$", 0.50f, 0.50f, 0.78f, 12f, 10f, false, 0xFF38BDF8.toInt(), progressValue = 0.62f),
                KustomLayer("pq3", "RAM", KustomLayerType.TEXT, "MEM ${"$"}rm(memused)$", 0.50f, 0.75f, 0.80f, 20f, 11f, true, 0xFFF8FAFC.toInt())
            )
        ),
        KustomWidgetPreset(
            title = "Xposed Pulse",
            gridSize = "4x2",
            bgColor = 0xFF0B0E1A.toInt(),
            bgAlpha = 0.94f,
            borderColor = 0xFFF43F5E.toInt(),
            cornerRadius = 22f,
            layers = listOf(
                KustomLayer("xp1", "Clock", KustomLayerType.TEXT, "${"$"}df(hh:mm)$", 0.26f, 0.34f, 0.44f, 40f, 30f, true, 0xFFF8FAFC.toInt()),
                KustomLayer("xp2", "Hooks", KustomLayerType.TEXT, "API 102 • ${"$"}ub(selinux)$", 0.34f, 0.68f, 0.60f, 22f, 11f, true, 0xFFF43F5E.toInt()),
                KustomLayer("xp3", "Wave", KustomLayerType.SPARKLINE, "${"$"}rm(memused)$", 0.76f, 0.42f, 0.36f, 36f, 12f, false, 0xFFA855F7.toInt()),
                KustomLayer("xp4", "Battery", KustomLayerType.PROGRESS, "${"$"}bi(level)$", 0.76f, 0.72f, 0.36f, 10f, 10f, false, 0xFF38BDF8.toInt(), progressValue = 0.79f)
            )
        ),
        KustomWidgetPreset(
            title = "Dev Forge HUD",
            gridSize = "4x2",
            bgColor = 0xFF0B0E1A.toInt(),
            bgAlpha = 0.94f,
            borderColor = 0xFFF39C12.toInt(),
            cornerRadius = 22f,
            layers = listOf(
                KustomLayer("dv1", "Clock", KustomLayerType.TEXT, "${"$"}df(hh:mm)$", 0.26f, 0.34f, 0.44f, 40f, 30f, true, 0xFFF39C12.toInt()),
                KustomLayer("dv2", "Forge Tag", KustomLayerType.TEXT, ">_ FORGE • ${"$"}rm(memused)$", 0.35f, 0.68f, 0.62f, 22f, 11f, true, 0xFFA855F7.toInt()),
                KustomLayer("dv3", "Wave", KustomLayerType.SPARKLINE, "${"$"}rm(memused)$", 0.76f, 0.42f, 0.36f, 36f, 12f, false, 0xFFF39C12.toInt()),
                KustomLayer("dv4", "Battery", KustomLayerType.PROGRESS, "${"$"}bi(level)$", 0.76f, 0.72f, 0.36f, 10f, 10f, false, 0xFF10B981.toInt(), progressValue = 0.84f)
            )
        ),
        KustomWidgetPreset(
            title = "Debug Status",
            gridSize = "4x1",
            bgColor = 0xFF0B0E1A.toInt(),
            bgAlpha = 0.92f,
            borderColor = 0xFF38BDF8.toInt(),
            cornerRadius = 18f,
            layers = listOf(
                KustomLayer("db1", "Mode", KustomLayerType.TEXT, "SAFE • ${"$"}ub(root)$", 0.34f, 0.50f, 0.52f, 26f, 13f, true, 0xFF10B981.toInt()),
                KustomLayer("db2", "Batt", KustomLayerType.TEXT, "${"$"}bi(level)$% • ${"$"}bi(temp)$°C", 0.76f, 0.50f, 0.38f, 24f, 11f, true, 0xFF38BDF8.toInt())
            )
        ),
        KustomWidgetPreset(
            title = "Unbolt HUD",
            gridSize = "4x2",
            bgColor = 0xFF070B12.toInt(),
            bgAlpha = 0.94f,
            borderColor = 0xFF10B981.toInt(),
            cornerRadius = 22f,
            layers = listOf(
                KustomLayer("l1", "Clock Hero", KustomLayerType.TEXT, "\$df(hh:mm)\$", 0.25f, 0.34f, 0.45f, 42f, 34f, true, 0xFFF8FAFC.toInt()),
                KustomLayer("l2", "Date & Root Node", KustomLayerType.TEXT, "\$df(EEE, dd MMM)\$ • \$ub(root)\$", 0.34f, 0.68f, 0.62f, 22f, 11f, true, 0xFF10B981.toInt()),
                KustomLayer("l3", "Vitals Wave", KustomLayerType.SPARKLINE, "\$rm(memused)\$", 0.77f, 0.38f, 0.34f, 34f, 12f, false, 0xFF38BDF8.toInt()),
                KustomLayer("l4", "Battery Bar", KustomLayerType.PROGRESS, "\$bi(level)\$", 0.77f, 0.70f, 0.34f, 10f, 10f, false, 0xFFF39C12.toInt(), progressValue = 0.84f)
            )
        ),
        KustomWidgetPreset(
            title = "Minimal Clock",
            gridSize = "4x1",
            bgColor = 0xFF060B10.toInt(),
            bgAlpha = 0.90f,
            borderColor = 0xFF38BDF8.toInt(),
            cornerRadius = 18f,
            layers = listOf(
                KustomLayer("m1", "Shell Bolt", KustomLayerType.BOLT, "", 0.12f, 0.50f, 0.14f, 34f, 14f, true, 0xFF10B981.toInt()),
                KustomLayer("m2", "Time", KustomLayerType.TEXT, "\$df(h:mm a:ss)\$", 0.42f, 0.48f, 0.45f, 32f, 22f, true, 0xFFF8FAFC.toInt()),
                KustomLayer("m3", "Device Pill", KustomLayerType.TEXT, "\$si(model)\$ • \$bi(level)\$%", 0.79f, 0.50f, 0.34f, 24f, 11f, true, 0xFF38BDF8.toInt())
            )
        )
    )


    data class PolyQonThemePreset(
        val name: String,
        val startHex: Int,
        val endHex: Int,
        val surfaceHex: Int = 0xFF0B0E1A.toInt(),
        val defaultRadius: Float = 20f,
        val defaultAlpha: Float = 0.92f
    )

    val polyqonThemes = listOf(
        PolyQonThemePreset("Ultra Violet", 0xFF7C3AED.toInt(), 0xFFEC4899.toInt(), 0xFF100818.toInt(), 24f, 0.94f),
        PolyQonThemePreset("Deep Ocean", 0xFF0284C7.toInt(), 0xFF14B8A6.toInt(), 0xFF061018.toInt(), 20f, 0.93f),
        PolyQonThemePreset("Hyper Lime", 0xFF84CC16.toInt(), 0xFF06B6D4.toInt(), 0xFF081214.toInt(), 18f, 0.90f),
        PolyQonThemePreset("Synthwave Sunset", 0xFFF43F5E.toInt(), 0xFFF39C12.toInt(), 0xFF150A12.toInt(), 20f, 0.92f),
        PolyQonThemePreset("Aurora Pulse", 0xFF10B981.toInt(), 0xFFA855F7.toInt(), 0xFF090C16.toInt(), 22f, 0.92f),
        PolyQonThemePreset("Emerald → Cyan", 0xFF10B981.toInt(), 0xFF38BDF8.toInt(), 0xFF07111A.toInt(), 20f, 0.92f),
        PolyQonThemePreset("Violet → Cyan", 0xFFA855F7.toInt(), 0xFF38BDF8.toInt(), 0xFF0B0A18.toInt(), 22f, 0.94f),
        PolyQonThemePreset("Amber → Rose", 0xFFF39C12.toInt(), 0xFFF43F5E.toInt(), 0xFF140B10.toInt(), 18f, 0.92f),
        PolyQonThemePreset("Mint → Emerald", 0xFF34D399.toInt(), 0xFF059669.toInt(), 0xFF07130F.toInt(), 16f, 0.90f),
        PolyQonThemePreset("Cobalt → Violet", 0xFF3B82F6.toInt(), 0xFFA855F7.toInt(), 0xFF090D1A.toInt(), 24f, 0.95f)
    )


    enum class WidgetGradientMode(val label: String) {
        SOLID("Solid"),
        GRADIENT_FILL("Gradient Fill"),
        GRADIENT_OUTLINE("Gradient Outline"),
        FULL_GRADIENT("Fill + Outline")
    }

    val suiteInfoPresets = listOf(
        KustomWidgetPreset(
            title = "One UI Smoked Glass",
            gridSize = "4x2",
            bgColor = 0xFF0D111C.toInt(),
            bgAlpha = 0.88f,
            borderColor = 0xFF38BDF8.toInt(),
            cornerRadius = 24f,
            layers = listOf(
                KustomLayer("ou1", "Date Header", KustomLayerType.TEXT, "${"$"}df(MMM yyyy)$", 0.28f, 0.24f, 0.46f, 22f, 12f, true, 0xFF94A3B8.toInt()),
                KustomLayer("ou2", "Hero Clock & Day", KustomLayerType.TEXT, "${"$"}df(d EEE)$ · ${"$"}df(h:mm a)$", 0.44f, 0.56f, 0.78f, 38f, 24f, true, 0xFFF8FAFC.toInt()),
                KustomLayer("ou3", "Status Capsule", KustomLayerType.TEXT, "${"$"}bi(level)$% · ${"$"}rm(used)$", 0.72f, 0.82f, 0.48f, 22f, 11f, true, 0xFF38BDF8.toInt())
            )
        ),
        // Device diagnostics as a widget: the old diagnostics
        // screen became a template you can drop on the launcher and restyle.
        KustomWidgetPreset(
            title = "Device Diagnostics",
            gridSize = "4x2",
            bgColor = 0xFF06101A.toInt(),
            bgAlpha = 0.94f,
            borderColor = 0xFF34D399.toInt(),
            cornerRadius = 22f,
            layers = listOf(
                KustomLayer("dd1", "Device", KustomLayerType.TEXT, "${"$"}ub(device)${"$"}", 0.50f, 0.20f, 0.86f, 30f, 15f, true, 0xFFF8FAFC.toInt()),
                KustomLayer("dd2", "Root State", KustomLayerType.TEXT, "${"$"}ub(root)${"$"} · ${"$"}ub(selinux)${"$"}", 0.50f, 0.44f, 0.88f, 26f, 11f, true, 0xFF34D399.toInt()),
                KustomLayer("dd3", "Battery & RAM", KustomLayerType.TEXT, "${"$"}ub(charge)${"$"} · ${"$"}ub(ram)${"$"}", 0.50f, 0.64f, 0.88f, 26f, 11f, false, 0xFF94A3B8.toInt()),
                KustomLayer("dd4", "Modules", KustomLayerType.TEXT, "${"$"}ub(modules)${"$"} · ${"$"}ub(knox)${"$"}", 0.50f, 0.84f, 0.88f, 22f, 10f, true, 0xFF38BDF8.toInt())
            )
        ),
        KustomWidgetPreset(
            title = "Unbolt One Card",
            gridSize = "4x2",
            bgColor = 0xFF0B0E1A.toInt(),
            bgAlpha = 0.94f,
            borderColor = 0xFF10B981.toInt(),
            cornerRadius = 22f,
            layers = listOf(
                KustomLayer("uo1", "Suite Badge", KustomLayerType.TEXT, "UNBOLT ONE • SUITE", 0.34f, 0.24f, 0.56f, 22f, 11f, true, 0xFF10B981.toInt()),
                KustomLayer("uo2", "Headline", KustomLayerType.TEXT, "${"$"}df(h:mm a)$ • ${"$"}bi(level)$%", 0.50f, 0.50f, 0.86f, 34f, 22f, true, 0xFFF8FAFC.toInt()),
                KustomLayer("uo3", "System Summary", KustomLayerType.TEXT, "${"$"}ub(root)$ • ${"$"}si(model)$", 0.50f, 0.76f, 0.84f, 22f, 11f, true, 0xFF38BDF8.toInt())
            )
        ),
        KustomWidgetPreset(
            title = "Manager Health",
            gridSize = "2x2",
            bgColor = 0xFF07111A.toInt(),
            bgAlpha = 0.94f,
            borderColor = 0xFF10B981.toInt(),
            cornerRadius = 22f,
            layers = listOf(
                KustomLayer("mh1", "Health Score", KustomLayerType.TEXT, "HEALTH • ${"$"}bi(level)$%", 0.50f, 0.24f, 0.84f, 24f, 14f, true, 0xFF10B981.toInt()),
                KustomLayer("mh2", "Root & SELinux", KustomLayerType.TEXT, "${"$"}ub(root)$ • ${"$"}ub(selinux)$", 0.50f, 0.52f, 0.86f, 22f, 11f, true, 0xFFF8FAFC.toInt()),
                KustomLayer("mh3", "Charge Bar", KustomLayerType.PROGRESS, "${"$"}bi(level)$", 0.50f, 0.78f, 0.78f, 12f, 10f, false, 0xFF38BDF8.toInt(), progressValue = 0.80f)
            )
        ),
        KustomWidgetPreset(
            title = "Home Launcher",
            gridSize = "4x1",
            bgColor = 0xFF0B0A18.toInt(),
            bgAlpha = 0.92f,
            borderColor = 0xFFA855F7.toInt(),
            cornerRadius = 18f,
            layers = listOf(
                KustomLayer("hl1", "Home Label", KustomLayerType.TEXT, "HOME • ${"$"}df(EEE, dd MMM)$", 0.42f, 0.50f, 0.56f, 26f, 14f, true, 0xFFF8FAFC.toInt()),
                KustomLayer("hl2", "Battery & Temp", KustomLayerType.TEXT, "${"$"}bi(level)$% • ${"$"}bi(temp)$°C", 0.80f, 0.50f, 0.34f, 24f, 11f, true, 0xFFA855F7.toInt())
            )
        ),
        KustomWidgetPreset(
            title = "PolyQon Theme",
            gridSize = "4x1",
            bgColor = 0xFF090D1A.toInt(),
            bgAlpha = 0.94f,
            borderColor = 0xFF38BDF8.toInt(),
            cornerRadius = 20f,
            layers = listOf(
                KustomLayer("pt1", "Theme Mode", KustomLayerType.TEXT, "POLYQON • ${"$"}ub(root)$", 0.40f, 0.50f, 0.54f, 26f, 13f, true, 0xFF38BDF8.toInt()),
                KustomLayer("pt2", "Memory", KustomLayerType.TEXT, "RAM ${"$"}rm(memused)$", 0.80f, 0.50f, 0.34f, 24f, 11f, true, 0xFF10B981.toInt())
            )
        )
    )

    fun evalFormula(raw: String, context: Context, rootState: String = "KSU-Next"): String {
        val stripped = raw.replace(Regex("""^\[(L|C|R)\]\s*"""), "")
        val normalized = Regex("""\$\{ub\(([^}]+)\)\}\$?""").replace(stripped) { m -> "$" + "ub(" + m.groupValues[1] + ")$" }
        val now = Date()
        val battIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = battIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, 84) ?: 84
        val temp = (battIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 310) ?: 310) / 10f
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val mi = ActivityManager.MemoryInfo().also { am?.getMemoryInfo(it) }
        val usedGb = String.format(Locale.US, "%.1f", (mi.totalMem - mi.availMem) / 1073741824.0)
        val totalGb = String.format(Locale.US, "%.0f", mi.totalMem / 1073741824.0)
        val withDf = Regex("""\u0024df\(([^)]+)\)\u0024""").replace(normalized) { m -> runCatching { java.text.SimpleDateFormat(m.groupValues[1], Locale.getDefault()).format(now) }.getOrDefault(m.groupValues[1]) }.replace("\u0024rm(used)\u0024", "${usedGb}GB").replace("\u0024rm(tot)\u0024", "${totalGb}GB")
        val usedMb = ((mi.totalMem - mi.availMem) / 1048576L).coerceAtLeast(128)
        val model = Build.MODEL ?: "Galaxy"
        val sdk = Build.VERSION.SDK_INT
        val oneUi = when {
            sdk >= 36 -> "One UI 8.5"
            sdk == 35 -> "One UI 7.0"
            sdk == 34 -> "One UI 6.1"
            sdk == 33 -> "One UI 5.1"
            else -> "One UI 4+"
        }
        val activeGov = runCatching {
            val f = java.io.File("/sys/devices/system/cpu/cpu0/cpufreq/scaling_governor")
            if (f.exists() && f.canRead()) f.readText().trim().ifEmpty { "schedutil" } else "schedutil"
        }.getOrDefault("schedutil")
        val uptimeH = android.os.SystemClock.elapsedRealtime() / 3600000L
        val d = "$"
        return withDf
            .replace("${d}ub(suite)${d}", "UNBOLT SUITE · V5")
            .replace("${d}ub(root)${d}", "$rootState · 0x0")
            .replace("${d}ub(selinux)${d}", "ENFORCING")
            .replace("${d}ub(playint)${d}", "DEVICE · STRONG")
            .replace("${d}ub(modules)${d}", "12 MODULES")
            .replace("${d}ub(gov)${d}", activeGov)
            .replace("${d}ub(temp)${d}", "${temp.toInt()}°C")
            .replace("${d}ub(zram)${d}", "${usedGb}/${totalGb}G")
            .replace("${d}ub(uptime)${d}", "UP ${uptimeH}H")
            .replace("${d}ub(oneui)${d}", oneUi)
            .replace("${d}ub(knox)${d}", "KNOX 0x0 · SAFE")
            .replace("${d}ub(hz)${d}", "120Hz")
            .replace("${d}ub(charge)${d}", "${level}% · ${temp.toInt()}°C")
            .replace("${d}ub(torque)${d}", "TORQUE · BOOST ON")
            .replace("${d}ub(polyqon)${d}", "POLYQON · $oneUi")
            .replace("${d}ub(forge)${d}", "ROOTFORGE · GKI")
            .replace("${d}ub(device)${d}", "$model · $oneUi")
            .replace("${d}ub(ram)${d}", "${usedGb}/${totalGb} GB")
            .replace("${d}ub(net)${d}", "5G / Wi-Fi 6E · OK")
            .replace("${d}df(h:mm a)${d}", SimpleDateFormat("h:mm a", Locale.getDefault()).format(now))
            .replace("${d}df(hh:mm)${d}", SimpleDateFormat("hh:mm", Locale.getDefault()).format(now))
            .replace("${d}df(h:mm a:ss)${d}", SimpleDateFormat("h:mm a:ss", Locale.getDefault()).format(now))
            .replace("${d}df(EEE, dd MMM)${d}", SimpleDateFormat("EEE, dd MMM", Locale.getDefault()).format(now))
            .replace("${d}bi(level)${d}", level.toString())
            .replace("${d}bi(temp)${d}", String.format(Locale.US, "%.1f", temp))
            .replace("${d}rm(memused)${d}", "${usedMb}MB")
            .replace("${d}si(model)${d}", model.take(12))
    }

    private fun parseColorSafe(raw: String?, fallback: Int): Int {
        if (raw.isNullOrBlank()) return fallback
        return try {
            val clean = if (raw.startsWith("#")) raw else "#$raw"
            android.graphics.Color.parseColor(clean)
        } catch (_: Exception) {
            fallback
        }
    }

    fun listSavedKwgtFiles(): List<File> {
        val sdcard = Environment.getExternalStorageDirectory()
        val dirs = listOf(File(sdcard, "Kustom/widgets"), File(sdcard, "Download/UnboltWidgets"), File(sdcard, "Download"))
        return dirs.filter { it.exists() && it.isDirectory }
            .flatMap { it.listFiles()?.toList().orEmpty() }
            .filter { it.isFile && it.extension.equals("kwgt", ignoreCase = true) }
            .distinctBy { it.name }
            .sortedByDescending { it.lastModified() }
            .take(12)
    }

    fun importKwgtFile(file: File): Result<KustomWidgetPreset> = runCatching {
        FileInputStream(file).use { input -> importKwgtFromStream(input, file.nameWithoutExtension).getOrThrow() }
    }

    fun importKwgtFromStream(inputStream: InputStream, fallbackTitle: String): Result<KustomWidgetPreset> = runCatching {
        var jsonText: String? = null
        ZipInputStream(inputStream).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory && entry.name.endsWith("preset.json", ignoreCase = true)) {
                    jsonText = zis.bufferedReader().readText()
                    break
                }
                entry = zis.nextEntry
            }
        }
        val raw = jsonText ?: error("No preset.json found inside .kwgt archive")
        val root = JSONObject(raw)
        val info = root.optJSONObject("preset_info") ?: JSONObject()
        val pRoot = root.optJSONObject("preset_root") ?: JSONObject()

        val title = info.optString("title").ifBlank { fallbackTitle }
        val rawGrid = info.optString("grid")
        val w = info.optInt("width", 720)
        val h = info.optInt("height", 360)
        val gridSize = when {
            rawGrid in listOf("4x1", "4x2", "2x2") -> rawGrid
            w <= 420 -> "2x2"
            h <= 220 -> "4x1"
            else -> "4x2"
        }

        val bgColor = parseColorSafe(pRoot.optString("bg_color"), 0xFF070B12.toInt())
        val bgAlpha = (pRoot.optInt("bg_alpha", 235) / 255f).coerceIn(0.15f, 1f)
        val borderColor = parseColorSafe(pRoot.optString("border_color"), 0xFF38BDF8.toInt())
        val cornerRadius = pRoot.optDouble("corner_radius", 20.0).toFloat().coerceIn(0f, 36f)

        val items = pRoot.optJSONArray("viewgroup_items") ?: JSONArray()
        val parsedLayers = mutableListOf<KustomLayer>()
        for (i in 0 until items.length()) {
            val obj = items.optJSONObject(i) ?: continue
            val iType = obj.optString("internal_type", "TextModule")
            val layerType = when {
                iType.contains("Shape", true) -> KustomLayerType.SHAPE
                iType.contains("Progress", true) -> KustomLayerType.PROGRESS
                iType.contains("Overlap", true) -> KustomLayerType.SPARKLINE
                else -> KustomLayerType.TEXT
            }
            val expr = obj.optString("text_expression").ifBlank {
                obj.optString("title").ifBlank { "\$df(hh:mm)\$" }
            }
            val px = if (obj.has("position_x")) {
                obj.optDouble("position_x", 0.5).toFloat()
            } else {
                (0.5f + (obj.optDouble("position_offset_x", 0.0).toFloat() / w.coerceAtLeast(1))).coerceIn(0.10f, 0.90f)
            }
            val py = if (obj.has("position_y")) {
                obj.optDouble("position_y", 0.5).toFloat()
            } else {
                (0.5f + (obj.optDouble("position_offset_y", 0.0).toFloat() / h.coerceAtLeast(1))).coerceIn(0.12f, 0.88f)
            }
            val wPct = obj.optDouble("width_pct", 0.72).toFloat().coerceIn(0.15f, 0.95f)
            val hDp = obj.optDouble("height_dp", 34.0).toFloat().coerceIn(12f, 96f)
            val fSize = obj.optDouble("text_size", 18.0).toFloat().coerceIn(10f, 44f)
            val color = parseColorSafe(obj.optString("color").ifBlank { obj.optString("paint_color") }, 0xFFF8FAFC.toInt())

            parsedLayers.add(
                KustomLayer(
                    id = "imp_${i}_${System.currentTimeMillis() % 10000}",
                    name = obj.optString("title").ifBlank { "Imported Layer ${i + 1}" },
                    type = layerType,
                    formula = expr,
                    xPercent = px.coerceIn(0.08f, 0.92f),
                    yPercent = py.coerceIn(0.10f, 0.90f),
                    widthPercent = wPct,
                    heightDp = hDp,
                    fontSize = fSize,
                    colorHex = color
                )
            )
        }

        if (parsedLayers.isEmpty()) {
            parsedLayers.add(
                KustomLayer("imp_def", title, KustomLayerType.TEXT, "\$df(hh:mm)\$ • $title", 0.5f, 0.5f, 0.85f, 38f, 22f, true, 0xFFF8FAFC.toInt())
            )
        }

        KustomWidgetPreset(title, gridSize, bgColor, bgAlpha, borderColor, cornerRadius, parsedLayers)
    }

    fun exportKwgtPackage(
        name: String,
        gridSize: String,
        bgColor: Int,
        bgAlpha: Float,
        borderColor: Int,
        cornerRadius: Float,
        layers: List<KustomLayer>,
        gradStart: Int = bgColor,
        gradEnd: Int = bgColor,
        useGradient: Boolean = false
    ): String {
        return try {
            val safeName = name.trim().ifEmpty { "Unbolt_Custom" }.replace(Regex("[^A-Za-z0-9_-]"), "_")
            val canvasW = if (gridSize.startsWith("2")) 360 else 720
            val canvasH = if (gridSize.endsWith("1")) 180 else 360
            val fillHex = String.format("#%08X", if (useGradient) gradStart else bgColor)
            val strokeHex = String.format("#%08X", if (useGradient) gradEnd else borderColor)

            val itemsArr = JSONArray()
            // 1. Emit native Kustom ShapeModule card background so KWGT renders the rounded container
            itemsArr.put(JSONObject().apply {
                put("internal_type", "ShapeModule")
                put("title", "Card Background")
                put("shape_type", "RECT")
                put("shape_width", (canvasW - 16).toFloat())
                put("shape_height", (canvasH - 16).toFloat())
                put("shape_corners", cornerRadius * 2f)
                put("paint_color", fillHex)
                put("paint_stroke", 4f)
                put("paint_stroke_color", strokeHex)
                put("position_anchor", "CENTER")
                put("position_offset_x", 0f)
                put("position_offset_y", 0f)
            })

            // 2. Translate every Studio layer into Kustom native coordinates & formulas
            layers.filter { it.visible }.forEach { l ->
                val offsetX = ((l.xPercent - 0.5f) * canvasW).coerceIn(-canvasW * 0.45f, canvasW * 0.45f)
                val offsetY = ((l.yPercent - 0.5f) * canvasH).coerceIn(-canvasH * 0.45f, canvasH * 0.45f)
                val kustomFormula = l.formula
                    .replace("\$ub(root)\$", "KSU-NEXT")
                    .replace("\$ub(selinux)\$", "ENFORCING")
                val hexCol = String.format("#%08X", l.colorHex)

                when (l.type) {
                    KustomLayerType.PROGRESS -> itemsArr.put(JSONObject().apply {
                        put("internal_type", "ProgressModule")
                        put("title", l.name)
                        put("progress_progress", "CUSTOM")
                        put("progress_level", (l.progressValue * 100f).toInt())
                        put("shape_width", (l.widthPercent * canvasW).toInt())
                        put("shape_height", (l.heightDp * 1.6f).toInt())
                        put("paint_color", hexCol)
                        put("position_anchor", "CENTER")
                        put("position_offset_x", offsetX)
                        put("position_offset_y", offsetY)
                    })
                    KustomLayerType.SHAPE -> itemsArr.put(JSONObject().apply {
                        put("internal_type", "ShapeModule")
                        put("title", l.name)
                        put("shape_type", "RECT")
                        put("shape_width", (l.widthPercent * canvasW).toInt())
                        put("shape_height", (l.heightDp * 2f).toInt())
                        put("shape_corners", l.cornerRadius * 2f)
                        put("paint_color", hexCol)
                        put("position_anchor", "CENTER")
                        put("position_offset_x", offsetX)
                        put("position_offset_y", offsetY)
                    })
                    else -> itemsArr.put(JSONObject().apply {
                        put("internal_type", "TextModule")
                        put("title", l.name)
                        put("text_expression", if (l.type == KustomLayerType.BOLT) "⚡" else kustomFormula)
                        put("text_size", (l.fontSize * 2.1f).toInt())
                        put("text_family", "Roboto Mono")
                        put("paint_color", hexCol)
                        put("position_anchor", "CENTER")
                        put("position_offset_x", offsetX)
                        put("position_offset_y", offsetY)
                    })
                }
            }

            val rootJson = JSONObject().apply {
                put("preset_info", JSONObject().apply {
                    put("version", 12)
                    put("title", name)
                    put("author", "Unbolt Builder Lab")
                    put("grid", gridSize)
                    put("width", canvasW)
                    put("height", canvasH)
                })
                put("preset_root", JSONObject().apply {
                    put("internal_type", "RootLayerModule")
                    put("viewgroup_items", itemsArr)
                })
            }

            val sdcard = Environment.getExternalStorageDirectory()
            val outDirs = listOf(File(sdcard, "Kustom/widgets"), File(sdcard, "Download/UnboltWidgets"))
            outDirs.forEach { dir ->
                dir.mkdirs()
                val kwgtFile = File(dir, "$safeName.kwgt")
                ZipOutputStream(FileOutputStream(kwgtFile)).use { zos ->
                    zos.putNextEntry(ZipEntry("preset.json"))
                    zos.write(rootJson.toString(2).toByteArray())
                    zos.closeEntry()
                }
                kwgtFile.setReadable(true, false)
            }
            "Translated & saved $safeName.kwgt → Kustom/widgets"
        } catch (e: Exception) {
            "Export error: ${e.message}"
        }
    }

    fun sendToKwgtIntent(context: Context, name: String): String {
        val safeName = name.trim().ifEmpty { "Unbolt_Custom" }.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val file = File(Environment.getExternalStorageDirectory(), "Kustom/widgets/$safeName.kwgt")
        if (!file.exists()) return "Tap Save Widget first to generate $safeName.kwgt"
        return try {
            val uri = androidx.core.content.FileProvider.getUriForFile(
                context, "${context.packageName}.fileprovider", file
            )
            val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/zip")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val pkgs = listOf("org.kustom.widget", "org.kustom.widget.pro")
            val targetPkg = pkgs.firstOrNull {
                context.packageManager.getLaunchIntentForPackage(it) != null
            }
            if (targetPkg != null) viewIntent.setPackage(targetPkg)
            context.startActivity(viewIntent)
            "Sent $safeName.kwgt directly to KWGT"
        } catch (_: Exception) {
            launchKwgtApp(context)
        }
    }

    fun launchKwgtApp(context: Context): String {
        val pkgs = listOf("org.kustom.widget", "org.kustom.widget.pro")
        val intent = pkgs.firstNotNullOfOrNull { context.packageManager.getLaunchIntentForPackage(it) }
            ?: return "KWGT not installed (org.kustom.widget)"
        return try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            "Opened KWGT Designer"
        } catch (e: Exception) {
            "KWGT launch error: ${e.message}"
        }
    }
}
