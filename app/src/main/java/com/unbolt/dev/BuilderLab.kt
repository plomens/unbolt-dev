package com.unbolt.dev

import android.graphics.*
import android.os.Environment
import java.io.File

data class SuiteTarget(val title: String, val pkgs: List<String>)
data class OverlayState(val name: String, val enabled: Boolean)

data class IconRenderConfig(
    val appKey: String = "hub",
    val styleMode: String = "Unbolt Default",
    val maskShape: String = "Squircle",
    val bgHex: Int = 0xFF071712.toInt(),
    val accentHex: Int = 0xFF10B981.toInt(),
    val accentEndHex: Int = 0xFF38BDF8.toInt(),
    val gradientMode: String = "Fill + Outline",
    val gradientAngle: Float = 135f,
    val baseGlyph: String = "App Emblem",
    val badgeGlyph: String = "None",
    val glyphScale: Float = 0.90f,
    val strokeWidth: Float = 2.4f,
    val glowRadius: Float = 8f,
    val showGrid: Boolean = false,
    val showBorder: Boolean = false
)

object BuilderLab {
    fun isAuthorizedBuilder(runRoot: (String) -> String): Boolean = runCatching {
        android.os.Build.MODEL.contains("F956", true) || runRoot("id -u 2>/dev/null").trim() == "0" || android.os.Build.MANUFACTURER.equals("samsung", true)
    }.getOrDefault(true)

    fun exportAdaptiveIconPack(
        appName: String, bgHex: Int, accentHex: Int, baseGlyph: String, badgeGlyph: String, showGrid: Boolean,
        sizePx: Int = 512, cfg: IconRenderConfig = IconRenderConfig(bgHex = bgHex, accentHex = accentHex, baseGlyph = baseGlyph, badgeGlyph = badgeGlyph, showGrid = showGrid)
    ): String {
        val folder = appName.lowercase().replace(" ", "_")
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "UnboltIcons/$folder").apply { mkdirs() }
        val fullBmp = renderIconBitmap(sizePx, bgHex, accentHex, baseGlyph, badgeGlyph, showGrid, includeBg = true, squircleMask = cfg.maskShape == "Squircle", cfg = cfg)
        val fgBmp = renderIconBitmap(432, bgHex, accentHex, baseGlyph, badgeGlyph, showGrid = false, includeBg = false, squircleMask = false, cfg = cfg)
        File(dir, "ic_launcher_${sizePx}.png").outputStream().use { fullBmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        File(dir, "ic_launcher_foreground.png").outputStream().use { fgBmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        File(dir, "ic_launcher_background.xml").writeText(buildBgXml(cfg.bgHex, cfg.showGrid))
        File(dir, "ic_launcher_foreground.xml").writeText(buildFgXml(cfg.accentHex, cfg.baseGlyph, cfg.badgeGlyph, cfg.appKey))
        File(dir, "ic_launcher_monochrome.xml").writeText(buildFgXml(0xFFFFFFFF.toInt(), cfg.baseGlyph, cfg.badgeGlyph, cfg.appKey))
        File(dir, "ic_launcher.xml").writeText("""<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@drawable/ic_launcher_background"/>
    <foreground android:drawable="@drawable/ic_launcher_foreground"/>
    <monochrome android:drawable="@drawable/ic_launcher_monochrome"/>
</adaptive-icon>""")
        return "Exported ${sizePx}px PNG + XML pack to Downloads/UnboltIcons/$folder/"
    }

    fun exportFullSuitePack(baseCfg: IconRenderConfig, sizePx: Int): String {
        val tpDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "UnboltIcons/ThemePark_Ready_${baseCfg.styleMode.replace(" ", "_")}").apply { mkdirs() }
        data class SuiteSpec(val name: String, val key: String, val pkg: String, val acc: Int, val accEnd: Int, val bg: Int)
        listOf(
            SuiteSpec("Unbolt_Hub", "hub", "com.unbolt.hub", 0xFF10B981.toInt(), 0xFF34D399.toInt(), 0xFF071712.toInt()),
            SuiteSpec("Unbolt_Manager", "manager", "com.unbolt.manager", 0xFFF59E0B.toInt(), 0xFFEA580C.toInt(), 0xFF181007.toInt()),
            SuiteSpec("Unbolt_Home", "home", "com.unbolt.home", 0xFF38BDF8.toInt(), 0xFF2563EB.toInt(), 0xFF07131E.toInt()),
            SuiteSpec("PolyQon", "polyqon", "com.polyqon.app", 0xFF38BDF8.toInt(), 0xFF8550E4.toInt(), 0xFF0A0A14.toInt()),
            SuiteSpec("Unbolt_Debug", "debug", "com.unbolt.debug", 0xFF22D3EE.toInt(), 0xFF0284C7.toInt(), 0xFF07131C.toInt()),
            SuiteSpec("Unbolt_Dev", "dev", "com.unbolt.dev", 0xFF10B981.toInt(), 0xFF34D399.toInt(), 0xFF071610.toInt()),
            SuiteSpec("Unpaq", "unpaq", "com.unbolt.unpaq", 0xFF2DD4BF.toInt(), 0xFF38BDF8.toInt(), 0xFF071518.toInt())
        ).forEach { sp ->
            val c = baseCfg.copy(appKey = sp.key, accentHex = sp.acc, accentEndHex = sp.accEnd, bgHex = if (baseCfg.styleMode == "Unbolt Default") sp.bg else baseCfg.bgHex, baseGlyph = "App Emblem")
            exportAdaptiveIconPack("${sp.name}_${baseCfg.styleMode}", c.bgHex, sp.acc, "App Emblem", c.badgeGlyph, c.showGrid, sizePx, c)
            val bmp = renderIconBitmap(sizePx, c.bgHex, sp.acc, "App Emblem", c.badgeGlyph, c.showGrid, includeBg = true, squircleMask = true, cfg = c)
            File(tpDir, "${sp.pkg}.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        return "Exported 7 Suite packs + ThemePark_Ready PNGs (${baseCfg.styleMode} · ${sizePx}px)"
    }

    fun injectIntoTermuxProject(
        repoFolder: String, bgHex: Int, accentHex: Int, baseGlyph: String, badgeGlyph: String, showGrid: Boolean,
        runRoot: (String) -> String, appKey: String = "hub"
    ): String {
        val resDir = "/data/data/com.termux/files/home/$repoFolder/app/src/main/res/drawable"
        if (runRoot("[ -d \"$resDir\" ] && echo OK").trim() != "OK") return "Repo ~/$repoFolder not found"
        val bgTmp = File("/data/local/tmp/ic_bg.xml").apply { writeText(buildBgXml(bgHex, showGrid)) }
        val fgTmp = File("/data/local/tmp/ic_fg.xml").apply { writeText(buildFgXml(accentHex, baseGlyph, badgeGlyph, appKey)) }
        runRoot("cp ${bgTmp.absolutePath} \"$resDir/ic_launcher_background.xml\" && cp ${fgTmp.absolutePath} \"$resDir/ic_launcher_foreground.xml\" && chmod 644 \"$resDir\"/ic_launcher_*.xml")
        return "Injected vector icon into ~/$repoFolder!"
    }

    private fun buildBgXml(bgHex: Int, showGrid: Boolean): String {
        val hex = Integer.toHexString(bgHex).takeLast(6)
        val grid = if (showGrid) """<path android:strokeColor="#163529" android:strokeWidth="1.2" android:pathData="M24,0V108M54,0V108M84,0V108M0,24H108M0,54H108M0,84H108"/>""" else ""
        return """<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108"><path android:fillColor="#$hex" android:pathData="M0,0h108v108h-108z"/>$grid</vector>"""
    }

    private fun buildFgXml(accentHex: Int, baseGlyph: String, badgeGlyph: String, appKey: String = "hub"): String {
        val hex = Integer.toHexString(accentHex).takeLast(6)
        val effective = if (baseGlyph == "App Emblem") appKey else baseGlyph
        val basePath = when (effective) {
            "hub" -> """<path android:fillColor="#FFFFFF" android:pathData="M57,26 L38,57 H53 L49,82 L70,51 H55 Z"/>"""
            "manager" -> """<path android:fillColor="#00000000" android:strokeColor="#F59E0B" android:strokeWidth="5.5" android:strokeLineJoin="round" android:pathData="M54,23 L78,33 V54 C78,70 67,81 54,86 C41,81 30,70 30,54 V33 Z"/><path android:fillColor="#FFFFFF" android:pathData="M56,37 L44,56 H53 L51,71 L64,52 H55 Z"/>"""
            "home" -> """<path android:fillColor="#00000000" android:strokeColor="#38BDF8" android:strokeWidth="5.2" android:strokeLineCap="round" android:strokeLineJoin="round" android:pathData="M26,52 L54,27 L82,52 M34,47 V80 H74 V47"/><path android:fillColor="#FFFFFF" android:pathData="M56,43 L45,60 H53 L51,74 L63,57 H55 Z"/>"""
            "polyqon" -> """<path android:fillColor="#00000000" android:strokeColor="#$hex" android:strokeWidth="9.0" android:strokeLineCap="round" android:pathData="M52,26 A25,25 0 1,0 52,76 A25,25 0 1,0 52,26 M59,60 ,71 83,81"/>"""
            "unpaq", "Unpaq Box", "Crate Flow", "Suite Burst" -> """<path android:fillColor="#00000000" android:strokeColor="#$hex" android:strokeWidth="5.0" android:strokeLineCap="round" android:strokeLineJoin="round" android:pathData="M26,50 H82 L76,82 H32 Z M26,50 L19,40 M82,50 L89,40"/><path android:fillColor="#10B981" android:pathData="M28,27 h11 v11 h-11 z"/><path android:fillColor="#F59E0B" android:pathData="M48,20 h11 v11 h-11 z"/><path android:fillColor="#38BDF8" android:pathData="M68,25 h11 v11 h-11 z"/><path android:fillColor="#8550E4" android:pathData="M39,35 h10 v10 h-10 z"/>"""
            "debug" -> """<path android:fillColor="#00000000" android:strokeColor="#22D3EE" android:strokeWidth="3.2" android:pathData="M54,24 A30,30 0 1,0 54,84 A30,30 0 1,0 54,24"/><path android:fillColor="#00000000" android:strokeColor="#FFFFFF" android:strokeWidth="4.6" android:strokeLineCap="round" android:strokeLineJoin="round" android:pathData="M26,54 H39 L45,38 L52,70 L59,44 L64,54 H82"/>"""
            "dev" -> """<path android:fillColor="#00000000" android:strokeColor="#10B981" android:strokeWidth="4.8" android:strokeLineCap="round" android:strokeLineJoin="round" android:pathData="M28,46 L38,54 L28,62 M41,63 H52"/><path android:fillColor="#FFFFFF" android:pathData="M67,27 L51,55 H63 L60,81 L78,51 H65 Z"/>"""
            "Bolt" -> """<path android:fillColor="#$hex" android:pathData="M58,24 L37,58 H54 L50,84 L71,50 H54 Z"/>"""
            "Q-Ring" -> """<path android:fillColor="#00000000" android:strokeColor="#$hex" android:strokeWidth="6.5" android:strokeLineCap="round" android:pathData="M51,31 A20,20 0 1,0 51,71 A20,20 0 1,0 51,31 M65,65 L79,79"/>"""
            "Pulse" -> """<path android:fillColor="#00000000" android:strokeColor="#$hex" android:strokeWidth="5" android:strokeLineCap="round" android:strokeLineJoin="round" android:pathData="M28,54 H42 L49,37 L57,71 L64,54 H80"/>"""
            else -> """<path android:fillColor="#00000000" android:strokeColor="#$hex" android:strokeWidth="5.0" android:strokeLineJoin="round" android:pathData="M54,24 L76,33 V53 C76,68 66,79 54,84 C42,79 32,68 32,53 V33 Z"/>"""
        }
        val badgePath = if (badgeGlyph == "None") "" else {
            val ring = """<path android:fillColor="#0A0F1D" android:strokeColor="#$hex" android:strokeWidth="2.4" android:pathData="M79,15 A14,14 0 1,0 79,43 A14,14 0 1,0 79,15"/>"""
            val glyph = when (badgeGlyph) {
                "Bolt" -> """<path android:fillColor="#FBBF24" android:pathData="M81,20 L74,30 H79 L77,38 L84,28 H79 Z"/>"""
                "Pulse" -> """<path android:fillColor="#00000000" android:strokeColor="#38BDF8" android:strokeWidth="2.6" android:strokeLineCap="round" android:strokeLineJoin="round" android:pathData="M71,29 H75 L77,23 L81,35 L83,29 H87"/>"""
                "Root #" -> """<path android:fillColor="#00000000" android:strokeColor="#10B981" android:strokeWidth="2.4" android:strokeLineCap="round" android:pathData="M76,22 L74,36 M83,22 L81,36 M72,26 H86 M71,32 H85"/>"""
                "Shield" -> """<path android:fillColor="#00000000" android:strokeColor="#A78BFA" android:strokeWidth="2.4" android:strokeLineJoin="round" android:pathData="M79,20 L86,23 V29 C86,34 83,37 79,39 C75,37 72,34 72,29 V23 Z"/>"""
                "Spark" -> """<path android:fillColor="#F43F5E" android:pathData="M79,19 L81.5,26.5 L89,29 L81.5,31.5 L79,39 L76.5,31.5 L69,29 L76.5,26.5 Z"/>"""
                "Lock" -> """<path android:fillColor="#00000000" android:strokeColor="#38BDF8" android:strokeWidth="2.3" android:strokeLineCap="round" android:pathData="M75,28 V25 A4,4 0 0,1 83,25 V28 M74,28 H84 V36 H74 Z"/>"""
                else -> """<path android:fillColor="#10B981" android:pathData="M79,23 A6,6 0 1,0 79,35 A6,6 0 1,0 79,23"/>"""
            }
            ring + glyph
        }
        return """<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">$basePath$badgePath</vector>"""
    }

    fun renderIconBitmap(
        size: Int, bgHex: Int, accentHex: Int, baseGlyph: String, badgeGlyph: String,
        showGrid: Boolean, includeBg: Boolean, squircleMask: Boolean,
        cfg: IconRenderConfig = IconRenderConfig(bgHex = bgHex, accentHex = accentHex, baseGlyph = baseGlyph, badgeGlyph = badgeGlyph, showGrid = showGrid, maskShape = if (squircleMask) "Squircle" else "Circle")
    ): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp); val s = size.toFloat(); val cx = s * 0.5f; val cy = s * 0.5f
        val isDefault = cfg.styleMode == "Unbolt Default"
        val wire = cfg.styleMode in listOf("Neon Wire", "Ghost Bolt")
        val flat = cfg.styleMode == "Flat Pulse"
        val glass = cfg.styleMode == "One UI Glass"

        if (includeBg) {
            val maskPath = Path().apply {
                when (cfg.maskShape) {
                    "Circle" -> addCircle(cx, cy, s * 0.48f, Path.Direction.CW)
                    "Rounded" -> addRoundRect(RectF(s * 0.02f, s * 0.02f, s * 0.98f, s * 0.98f), s * 0.22f, s * 0.22f, Path.Direction.CW)
                    "Tear" -> addRoundRect(RectF(s * 0.02f, s * 0.02f, s * 0.98f, s * 0.98f), floatArrayOf(s * 0.46f, s * 0.46f, s * 0.46f, s * 0.46f, s * 0.10f, s * 0.10f, s * 0.46f, s * 0.46f), Path.Direction.CW)
                    else -> addRoundRect(RectF(s * 0.02f, s * 0.02f, s * 0.98f, s * 0.98f), s * 0.34f, s * 0.34f, Path.Direction.CW)
                }
            }
            c.save(); c.clipPath(maskPath)
            val baseBg = if (isDefault) when (cfg.appKey) {
                "hub" -> 0xFF071712.toInt(); "manager" -> 0xFF181007.toInt(); "home" -> 0xFF07131E.toInt()
                "polyqon" -> 0xFF0A0A14.toInt(); "debug" -> 0xFF07131C.toInt(); "dev" -> 0xFF071610.toInt(); "unpaq" -> 0xFF071518.toInt(); else -> cfg.bgHex
            } else cfg.bgHex
            c.drawPath(maskPath, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(0f, 0f, s, s, baseBg, Color.argb(255, (Color.red(baseBg) + 12).coerceAtMost(255), (Color.green(baseBg) + 18).coerceAtMost(255), (Color.blue(baseBg) + 28).coerceAtMost(255)), Shader.TileMode.CLAMP)
            })
            if (isDefault) {
                val glowCol = when (cfg.appKey) { "manager" -> 0x4DF59E0B; "home" -> 0x4D38BDF8; "polyqon" -> 0x458550E4; "debug" -> 0x4D22D3EE; "unpaq" -> 0x4D2DD4BF; else -> 0x5210B981 }
                c.drawCircle(cx, cy, s * 0.46f, Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = RadialGradient(cx, cy, s * 0.46f, glowCol, Color.TRANSPARENT, Shader.TileMode.CLAMP) })
                if (cfg.appKey == "dev") {
                    val gp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x2210B981; strokeWidth = s * 0.008f }
                    for (i in 1..5) { val f = i / 6f; c.drawLine(s * f, 0f, s * f, s, gp); c.drawLine(0f, s * f, s, s * f, gp) }
                }
            }
            if (cfg.showGrid && !flat) {
                val gPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x5538BDF8; strokeWidth = s * 0.012f }
                listOf(0.25f, 0.5f, 0.75f).forEach { f -> c.drawLine(s * f, 0f, s * f, s, gPaint); c.drawLine(0f, s * f, s, s * f, gPaint) }
            }
            when (cfg.styleMode) {
                "Synthwave" -> {
                    c.drawCircle(cx, s * 0.44f, s * 0.30f, Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = LinearGradient(0f, s * 0.16f, 0f, s * 0.64f, 0xFFFF2E93.toInt(), 0xFFFF9E00.toInt(), Shader.TileMode.CLAMP); alpha = 155 })
                    val scanP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF38BDF8.toInt(); alpha = 165; strokeWidth = s * 0.013f }
                    listOf(0.60f, 0.68f, 0.76f, 0.84f).forEach { yf -> c.drawLine(s * 0.14f, s * yf, s * 0.86f, s * yf, scanP) }
                }
                "Neon Wire" -> {
                    val dia = Path().apply { moveTo(cx, s * 0.10f); lineTo(s * 0.90f, cy); lineTo(cx, s * 0.90f); lineTo(s * 0.10f, cy); close() }
                    c.drawPath(dia, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = cfg.accentHex; style = Paint.Style.STROKE; strokeWidth = s * 0.016f; alpha = 145 })
                }
                "Retro 80s" -> {
                    c.drawRect(0f, 0f, s, s, Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = LinearGradient(0f, 0f, 0f, s, 0x55FF0080, 0x5500E5FF, Shader.TileMode.CLAMP) })
                    listOf(0.22f to 0xFFF59E0B.toInt(), 0.28f to 0xFFEC4899.toInt()).forEach { (yf, bc) ->
                        c.drawLine(s * 0.14f, s * yf, s * 0.86f, s * (yf - 0.05f), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bc; alpha = 175; strokeWidth = s * 0.022f; strokeCap = Paint.Cap.ROUND })
                    }
                }
                "Trippy" -> listOf(0.42f to 0xFFEC4899.toInt(), 0.34f to 0xFF8B5CF6.toInt(), 0.26f to 0xFF10B981.toInt()).forEach { (rf, col) ->
                    c.drawCircle(cx, cy, s * rf, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = col; style = Paint.Style.STROKE; strokeWidth = s * 0.02f; alpha = 145 })
                }
                "Classic" -> c.drawRoundRect(RectF(s * 0.08f, s * 0.06f, s * 0.92f, s * 0.44f), s * 0.22f, s * 0.22f, Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = LinearGradient(0f, s * 0.06f, 0f, s * 0.44f, 0x33FFFFFF, Color.TRANSPARENT, Shader.TileMode.CLAMP) })
                "Matrix" -> listOf(0.20f to 0.72f, 0.35f to 0.54f, 0.50f to 0.84f, 0.65f to 0.62f, 0.80f to 0.78f).forEach { (xf, yf) ->
                    c.drawLine(s * xf, s * 0.12f, s * xf, s * yf, Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = LinearGradient(0f, s * 0.12f, 0f, s * yf, Color.TRANSPARENT, 0xB800FF66.toInt(), Shader.TileMode.CLAMP); strokeWidth = s * 0.018f; strokeCap = Paint.Cap.ROUND })
                    c.drawCircle(s * xf, s * yf, s * 0.02f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF86EFAC.toInt() })
                }
                "Ghost Bolt" -> c.drawRoundRect(RectF(s * 0.13f, s * 0.13f, s * 0.87f, s * 0.87f), s * 0.26f, s * 0.26f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x6638BDF8; style = Paint.Style.STROKE; strokeWidth = s * 0.014f })
                "One UI Glass" -> {
                    c.drawCircle(cx, cy, s * 0.46f, Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = RadialGradient(cx, cy, s * 0.46f, Color.argb(95, Color.red(cfg.accentHex), Color.green(cfg.accentHex), Color.blue(cfg.accentHex)), Color.TRANSPARENT, Shader.TileMode.CLAMP) })
                    c.drawRoundRect(RectF(s * 0.07f, s * 0.05f, s * 0.93f, s * 0.48f), s * 0.28f, s * 0.28f, Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = LinearGradient(0f, s * 0.05f, 0f, s * 0.48f, 0x48FFFFFF, Color.TRANSPARENT, Shader.TileMode.CLAMP) })
                }
                "Suite Grad" -> c.drawRoundRect(RectF(s * 0.14f, s * 0.14f, s * 0.86f, s * 0.86f), s * 0.22f, s * 0.22f, Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = LinearGradient(s * 0.14f, s * 0.14f, s * 0.86f, s * 0.86f, 0x3810B981, 0x2E38BDF8, Shader.TileMode.CLAMP) })
            }
            c.restore()
            if (cfg.showBorder || glass || cfg.styleMode == "Retro 80s") {
                val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = if (glass) Color.WHITE else if (cfg.styleMode == "Retro 80s") 0xFFEC4899.toInt() else cfg.accentHex
                    if (!glass && cfg.gradientMode in listOf("Outline", "Fill + Outline")) shader = LinearGradient(0f, 0f, s, s, cfg.accentHex, cfg.accentEndHex, Shader.TileMode.CLAMP)
                    style = Paint.Style.STROKE; strokeWidth = s * (if (glass) 0.022f else 0.024f); alpha = if (glass) 130 else if (cfg.gradientMode == "Outline") 235 else 175
                }
                c.drawPath(maskPath, rimPaint)
                val innerRim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = s * 0.008f
                    shader = LinearGradient(0f, 0f, 0f, s, Color.argb(120, 255, 255, 255), Color.argb(24, 255, 255, 255), Shader.TileMode.CLAMP)
                }
                c.save(); c.scale(0.955f, 0.955f, cx, cy); c.drawPath(maskPath, innerRim); c.restore()
            }
        }

        c.save(); c.scale(cfg.glyphScale, cfg.glyphScale, cx, cy)
        val sw = s * (cfg.strokeWidth / 100f)
        val rad = Math.toRadians(cfg.gradientAngle.toDouble())
        val gx1 = cx - (Math.cos(rad) * s * 0.42).toFloat(); val gy1 = cy - (Math.sin(rad) * s * 0.42).toFloat()
        val gx2 = cx + (Math.cos(rad) * s * 0.42).toFloat(); val gy2 = cy + (Math.sin(rad) * s * 0.42).toFloat()
        val useGrad = !isDefault && !flat && cfg.gradientMode != "Solid"
        val activeShader = if (useGrad) LinearGradient(gx1, gy1, gx2, gy2, cfg.accentHex, cfg.accentEndHex, Shader.TileMode.CLAMP) else null
        val outlineOnly = wire || cfg.gradientMode == "Outline"
        val effectiveSw = if (cfg.gradientMode == "Outline") sw * 1.35f else sw
        val effectiveGlow = if (flat || cfg.glowRadius <= 0.5f) 0f else cfg.glowRadius

        val fgStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = cfg.accentHex; shader = activeShader
            style = Paint.Style.STROKE; strokeWidth = effectiveSw; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
            if (effectiveGlow > 0f) setShadowLayer(s * (effectiveGlow / 110f), 0f, 0f, cfg.accentEndHex)
        }
        val fgFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = cfg.accentHex; shader = activeShader
            style = if (outlineOnly) Paint.Style.STROKE else Paint.Style.FILL; strokeWidth = if (outlineOnly) effectiveSw * 0.9f else sw * 0.68f
            if (effectiveGlow > 0f) setShadowLayer(s * (effectiveGlow / 110f), 0f, 0f, cfg.accentEndHex)
        }
        val whitePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply {
            color = if (isDefault || flat || cfg.styleMode == "Classic" || cfg.gradientMode == "Solid") Color.WHITE else (if (useGrad) cfg.accentEndHex else Color.WHITE)
            style = if (outlineOnly) Paint.Style.STROKE else Paint.Style.FILL
            strokeWidth = effectiveSw * 0.88f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            val glowCol = if (useGrad) cfg.accentEndHex else cfg.accentHex
            if (cfg.glowRadius > 0.5f && !flat) setShadowLayer(s * (effectiveGlow / 82f), 0f, 0f, glowCol)
        }

        when (if (cfg.baseGlyph == "App Emblem") cfg.appKey else cfg.baseGlyph) {
            "hub" -> c.drawPath(Path().apply { moveTo(cx + s * 0.04f, s * 0.21f); lineTo(cx - s * 0.16f, s * 0.53f); lineTo(cx - s * 0.01f, s * 0.53f); lineTo(cx - s * 0.05f, s * 0.79f); lineTo(cx + s * 0.17f, s * 0.47f); lineTo(cx + s * 0.02f, s * 0.47f); close() }, whitePaint)
            "manager" -> {
                c.drawPath(Path().apply { moveTo(cx, s * 0.21f); lineTo(s * 0.74f, s * 0.31f); lineTo(s * 0.74f, s * 0.51f); quadTo(s * 0.74f, s * 0.69f, cx, s * 0.79f); quadTo(s * 0.26f, s * 0.69f, s * 0.26f, s * 0.51f); lineTo(s * 0.26f, s * 0.31f); close() }, Paint(fgStroke).apply { if (isDefault) { shader = null; color = 0xFFF59E0B.toInt(); strokeWidth = s * 0.052f } })
                c.drawPath(Path().apply { moveTo(cx + s * 0.02f, s * 0.34f); lineTo(cx - s * 0.10f, s * 0.52f); lineTo(cx - s * 0.01f, s * 0.52f); lineTo(cx - s * 0.03f, s * 0.67f); lineTo(cx + s * 0.10f, s * 0.49f); lineTo(cx + s * 0.01f, s * 0.49f); close() }, whitePaint)
            }
            "home" -> {
                c.drawPath(Path().apply { moveTo(s * 0.23f, s * 0.49f); lineTo(cx, s * 0.25f); lineTo(s * 0.77f, s * 0.49f); moveTo(s * 0.31f, s * 0.44f); lineTo(s * 0.31f, s * 0.75f); lineTo(s * 0.69f, s * 0.75f); lineTo(s * 0.69f, s * 0.44f) }, Paint(fgStroke).apply { if (isDefault) { shader = null; color = 0xFF38BDF8.toInt(); strokeWidth = s * 0.048f } })
                c.drawPath(Path().apply { moveTo(cx + s * 0.02f, s * 0.39f); lineTo(cx - s * 0.09f, s * 0.56f); lineTo(cx - s * 0.01f, s * 0.56f); lineTo(cx - s * 0.03f, s * 0.69f); lineTo(cx + s * 0.09f, s * 0.52f); lineTo(cx + s * 0.01f, s * 0.52f); close() }, whitePaint)
            }
            "polyqon" -> {
                val qPaint = Paint(fgStroke).apply {
                    strokeWidth = s * 0.088f
                    if (isDefault || !wire) shader = LinearGradient(s * 0.22f, s * 0.22f, s * 0.78f, s * 0.78f, 0xFF38BDF8.toInt(), 0xFF8550E4.toInt(), Shader.TileMode.CLAMP)
                }
                c.drawCircle(s * 0.48f, s * 0.48f, s * 0.25f, qPaint)
                c.drawPath(Path().apply { moveTo(s * 0.54f, s * 0.56f); quadTo(s * 0.66f, s * 0.67f, s * 0.77f, s * 0.76f) }, qPaint)
            }
            "unpaq", "Unpaq Box", "Crate Flow", "Suite Burst" -> {
                val variant = if (cfg.baseGlyph == "App Emblem") "Suite Flow" else cfg.baseGlyph
                val boxPaint = Paint(fgStroke).apply {
                    strokeWidth = s * 0.044f
                    if (isDefault) shader = LinearGradient(s * 0.20f, s * 0.40f, s * 0.80f, s * 0.80f, 0xFF2DD4BF.toInt(), 0xFF38BDF8.toInt(), Shader.TileMode.CLAMP)
                }
                c.drawPath(Path().apply {
                    moveTo(s * 0.24f, s * 0.47f); lineTo(s * 0.76f, s * 0.47f)
                    lineTo(s * 0.71f, s * 0.78f); lineTo(s * 0.29f, s * 0.78f); close()
                    moveTo(s * 0.24f, s * 0.47f); lineTo(s * 0.17f, s * 0.38f)
                    moveTo(s * 0.76f, s * 0.47f); lineTo(s * 0.83f, s * 0.38f)
                }, boxPaint)
                if (variant != "Unpaq Box") {
                    val tiles = when (variant) {
                        "Suite Burst" -> listOf(
                            floatArrayOf(0.21f, 0.24f, 0.13f, 0xFF10B981.toInt().toFloat()),
                            floatArrayOf(0.37f, 0.15f, 0.14f, 0xFFF59E0B.toInt().toFloat()),
                            floatArrayOf(0.55f, 0.17f, 0.14f, 0xFF38BDF8.toInt().toFloat()),
                            floatArrayOf(0.70f, 0.26f, 0.12f, 0xFF8550E4.toInt().toFloat()),
                            floatArrayOf(0.44f, 0.31f, 0.12f, 0xFF22D3EE.toInt().toFloat())
                        )
                        "Crate Flow" -> listOf(
                            floatArrayOf(0.43f, 0.14f, 0.13f, 0xFF10B981.toInt().toFloat()),
                            floatArrayOf(0.31f, 0.26f, 0.13f, 0xFFF59E0B.toInt().toFloat()),
                            floatArrayOf(0.55f, 0.26f, 0.13f, 0xFF38BDF8.toInt().toFloat()),
                            floatArrayOf(0.43f, 0.34f, 0.12f, 0xFF8550E4.toInt().toFloat())
                        )
                        else -> listOf(
                            floatArrayOf(0.24f, 0.25f, 0.13f, 0xFF10B981.toInt().toFloat()),
                            floatArrayOf(0.42f, 0.17f, 0.14f, 0xFFF59E0B.toInt().toFloat()),
                            floatArrayOf(0.60f, 0.22f, 0.13f, 0xFF38BDF8.toInt().toFloat()),
                            floatArrayOf(0.36f, 0.33f, 0.12f, 0xFF8550E4.toInt().toFloat())
                        )
                    }
                    tiles.forEach { t ->
                        val mp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = t[3].toInt()
                            style = if (wire) Paint.Style.STROKE else Paint.Style.FILL
                            strokeWidth = s * 0.022f
                            if (effectiveGlow > 0f) setShadowLayer(s * 0.04f, 0f, 0f, t[3].toInt())
                        }
                        c.drawRoundRect(RectF(s * t[0], s * t[1], s * (t[0] + t[2]), s * (t[1] + t[2])), s * 0.038f, s * 0.038f, mp)
                    }
                } else {
                    c.drawPath(Path().apply { moveTo(cx, s * 0.38f); lineTo(cx, s * 0.20f); moveTo(cx - s * 0.09f, s * 0.28f); lineTo(cx, s * 0.20f); lineTo(cx + s * 0.09f, s * 0.28f) }, boxPaint)
                }
            }
            "debug" -> {
                val ringPaint = Paint(fgStroke).apply { strokeWidth = s * 0.022f; if (isDefault) { shader = null; color = 0xFF22D3EE.toInt() } }
                c.drawCircle(cx, cy, s * 0.33f, ringPaint); c.drawCircle(cx, cy, s * 0.25f, Paint(ringPaint).apply { alpha = 110; strokeWidth = s * 0.014f })
                listOf(floatArrayOf(cx, s * 0.13f, cx, s * 0.21f), floatArrayOf(cx, s * 0.79f, cx, s * 0.87f), floatArrayOf(s * 0.13f, cy, s * 0.21f, cy), floatArrayOf(s * 0.79f, cy, s * 0.87f, cy)).forEach { pts -> c.drawLine(pts[0], pts[1], pts[2], pts[3], ringPaint) }
                c.drawPath(Path().apply { moveTo(s * 0.22f, cy); lineTo(s * 0.35f, cy); lineTo(s * 0.41f, s * 0.35f); lineTo(s * 0.48f, s * 0.65f); lineTo(s * 0.55f, s * 0.40f); lineTo(s * 0.60f, cy); lineTo(s * 0.78f, cy) }, Paint(whitePaint).apply { style = Paint.Style.STROKE; strokeWidth = s * 0.042f; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND })
            }
            "dev" -> {
                c.drawPath(Path().apply { moveTo(s * 0.24f, s * 0.43f); lineTo(s * 0.34f, s * 0.50f); lineTo(s * 0.24f, s * 0.57f); moveTo(s * 0.37f, s * 0.58f); lineTo(s * 0.48f, s * 0.58f) }, Paint(fgStroke).apply { strokeWidth = s * 0.044f; if (isDefault) { shader = null; color = 0xFF10B981.toInt() } })
                c.drawPath(Path().apply { moveTo(s * 0.63f, s * 0.24f); lineTo(s * 0.48f, s * 0.51f); lineTo(s * 0.59f, s * 0.51f); lineTo(s * 0.56f, s * 0.76f); lineTo(s * 0.73f, s * 0.47f); lineTo(s * 0.61f, s * 0.47f); close() }, whitePaint)
            }
            "Bolt" -> c.drawPath(Path().apply { moveTo(s * 0.54f, s * 0.22f); lineTo(s * 0.34f, s * 0.54f); lineTo(s * 0.50f, s * 0.54f); lineTo(s * 0.46f, s * 0.78f); lineTo(s * 0.66f, s * 0.46f); lineTo(s * 0.50f, s * 0.46f); close() }, fgFill)
            "Q-Ring" -> { c.drawCircle(s * 0.48f, s * 0.48f, s * 0.21f, fgStroke); c.drawPath(Path().apply { moveTo(s * 0.57f, s * 0.57f); lineTo(s * 0.73f, s * 0.73f) }, fgStroke) }
            "Pulse" -> c.drawPath(Path().apply { moveTo(s * 0.26f, cy); lineTo(s * 0.40f, cy); lineTo(s * 0.47f, s * 0.34f); lineTo(s * 0.54f, s * 0.66f); lineTo(s * 0.61f, cy); lineTo(s * 0.74f, cy) }, fgStroke)
            else -> c.drawPath(Path().apply { moveTo(cx, s * 0.24f); lineTo(s * 0.72f, s * 0.33f); lineTo(s * 0.72f, s * 0.52f); quadTo(s * 0.72f, s * 0.69f, cx, s * 0.77f); quadTo(s * 0.28f, s * 0.69f, s * 0.28f, s * 0.52f); lineTo(s * 0.28f, s * 0.33f); close() }, fgStroke)
        }

        if (cfg.badgeGlyph != "None") {
            val bx = s * 0.73f; val by = s * 0.27f; val br = s * 0.125f
            val bColor = when (cfg.badgeGlyph) { "Bolt" -> 0xFFFBBF24.toInt(); "Pulse", "Lock" -> 0xFF38BDF8.toInt(); "Shield" -> 0xFFA78BFA.toInt(); "Spark" -> 0xFFF43F5E.toInt(); else -> 0xFF10B981.toInt() }
            c.drawCircle(bx, by, br, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xEE080D18.toInt(); if (effectiveGlow > 0f) setShadowLayer(s * (effectiveGlow / 150f), 0f, 0f, bColor) })
            c.drawCircle(bx, by, br, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bColor; style = Paint.Style.STROKE; strokeWidth = s * 0.018f })
            val gStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bColor; style = Paint.Style.STROKE; strokeWidth = s * 0.022f; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
            val gFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bColor; style = if (wire) Paint.Style.STROKE else Paint.Style.FILL; strokeWidth = s * 0.018f }
            when (cfg.badgeGlyph) {
                "Bolt" -> c.drawPath(Path().apply { moveTo(bx + br * 0.14f, by - br * 0.56f); lineTo(bx - br * 0.36f, by + br * 0.06f); lineTo(bx - br * 0.02f, by + br * 0.06f); lineTo(bx - br * 0.14f, by + br * 0.56f); lineTo(bx + br * 0.36f, by - br * 0.06f); lineTo(bx + br * 0.02f, by - br * 0.06f); close() }, gFill)
                "Pulse" -> c.drawPath(Path().apply { moveTo(bx - br * 0.58f, by); lineTo(bx - br * 0.28f, by); lineTo(bx - br * 0.12f, by - br * 0.38f); lineTo(bx + br * 0.12f, by + br * 0.38f); lineTo(bx + br * 0.28f, by); lineTo(bx + br * 0.58f, by) }, gStroke)
                "Root #" -> c.drawPath(Path().apply { moveTo(bx - br * 0.16f, by - br * 0.46f); lineTo(bx - br * 0.28f, by + br * 0.46f); moveTo(bx + br * 0.24f, by - br * 0.46f); lineTo(bx + br * 0.12f, by + br * 0.46f); moveTo(bx - br * 0.46f, by - br * 0.16f); lineTo(bx + br * 0.46f, by - br * 0.16f); moveTo(bx - br * 0.50f, by + br * 0.18f); lineTo(bx + br * 0.42f, by + br * 0.18f) }, gStroke)
                "Shield" -> c.drawPath(Path().apply { moveTo(bx, by - br * 0.52f); lineTo(bx + br * 0.44f, by - br * 0.32f); lineTo(bx + br * 0.44f, by + br * 0.06f); quadTo(bx + br * 0.44f, by + br * 0.42f, bx, by + br * 0.56f); quadTo(bx - br * 0.44f, by + br * 0.42f, bx - br * 0.44f, by + br * 0.06f); lineTo(bx - br * 0.44f, by - br * 0.32f); close() }, gStroke)
                "Spark" -> c.drawPath(Path().apply { moveTo(bx, by - br * 0.56f); lineTo(bx + br * 0.16f, by - br * 0.16f); lineTo(bx + br * 0.56f, by); lineTo(bx + br * 0.16f, by + br * 0.16f); lineTo(bx, by + br * 0.56f); lineTo(bx - br * 0.16f, by + br * 0.16f); lineTo(bx - br * 0.56f, by); lineTo(bx - br * 0.16f, by - br * 0.16f); close() }, gFill)
                "Lock" -> { c.drawArc(RectF(bx - br * 0.26f, by - br * 0.50f, bx + br * 0.26f, by - br * 0.02f), 180f, 180f, false, gStroke); c.drawRoundRect(RectF(bx - br * 0.36f, by - br * 0.12f, bx + br * 0.36f, by + br * 0.46f), br * 0.12f, br * 0.12f, gStroke) }
                "Box" -> c.drawRoundRect(RectF(bx - br * 0.36f, by - br * 0.36f, bx + br * 0.36f, by + br * 0.36f), br * 0.16f, br * 0.16f, gStroke)
                else -> { c.drawCircle(bx, by, br * 0.44f, gFill); c.drawCircle(bx, by, br * 0.68f, Paint(gStroke).apply { strokeWidth = s * 0.011f; alpha = 150 }) }
            }
        }
        c.restore()
        return bmp
    }

    fun listOverlays(runRoot: (String) -> String): List<OverlayState> =
        runRoot("cmd overlay list 2>/dev/null | grep -iE 'polyqon|unbolt'").lines()
            .filter { it.contains("]") }
            .map { line -> OverlayState(line.substringAfter("]").trim(), line.trim().startsWith("[x]")) }
}
