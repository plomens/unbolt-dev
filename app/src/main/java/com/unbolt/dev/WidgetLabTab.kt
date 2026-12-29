package com.unbolt.dev

import android.Manifest
import android.app.WallpaperManager
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import java.io.File

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.Image
import android.graphics.BitmapFactory
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Collections

private fun extractSwatches(bmp: android.graphics.Bitmap?): List<Int> {
    if (bmp == null) return listOf(0xFF10B981.toInt(), 0xFF38BDF8.toInt(), 0xFFA855F7.toInt(), 0xFFF39C12.toInt())
    val scaled = android.graphics.Bitmap.createScaledBitmap(bmp, 24, 24, true)
    val buckets = mutableListOf<Int>()
    val stepX = (scaled.width / 4).coerceAtLeast(1)
    val stepY = (scaled.height / 4).coerceAtLeast(1)
    for (y in 0 until scaled.height step stepY) {
        for (x in 0 until scaled.width step stepX) {
            val px = scaled.getPixel(x, y)
            val r = android.graphics.Color.red(px)
            val g = android.graphics.Color.green(px)
            val b = android.graphics.Color.blue(px)
            val lum = (0.299 * r + 0.587 * g + 0.114 * b)
            if (lum in 35.0..235.0) {
                val c = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                if (buckets.none { existing ->
                    val er = android.graphics.Color.red(existing)
                    val eg = android.graphics.Color.green(existing)
                    val eb = android.graphics.Color.blue(existing)
                    (kotlin.math.abs(er - r) + kotlin.math.abs(eg - g) + kotlin.math.abs(eb - b)) < 55
                }) {
                    buckets.add(c)
                }
            }
            if (buckets.size >= 6) break
        }
        if (buckets.size >= 6) break
    }
    return if (buckets.isNotEmpty()) buckets else listOf(0xFF10B981.toInt(), 0xFF38BDF8.toInt(), 0xFFA855F7.toInt(), 0xFFF39C12.toInt())
}


private fun readDeviceWallpaper(ctx: Context, runRoot: (String) -> String, coverScreen: Boolean = false): ImageBitmap? {
    val opts = android.graphics.BitmapFactory.Options().apply {
        inSampleSize = 2
        inPreferredConfig = android.graphics.Bitmap.Config.ARGB_8888
    }
    val tmp = "/data/local/tmp/unbolt_wall_export.img"
    // 1. Universal root path discovery across One UI 4 / 5 / 6 / 7 / 8.5 (Inner & Cover displays)
    val rootPaths = if (coverScreen) {
        listOf(
            "/data/system/users/0/wallpaper_display_1/wallpaper",
            "/data/system/users/0/wallpaper_display_1/wallpaper_orig",
            "/data/system/users/0/wallpaper_sub_display",
            "/data/system/users/0/wallpaper_sub_display_orig",
            "/data/system/users/0/wallpaper_display_0/wallpaper",
            "/data/system/users/0/wallpaper",
            "/data/system/users/0/wallpaper_orig"
        )
    } else {
        listOf(
            "/data/system/users/0/wallpaper_display_0/wallpaper",
            "/data/system/users/0/wallpaper_display_0/wallpaper_orig",
            "/data/system/users/0/wallpaper",
            "/data/system/users/0/wallpaper_orig",
            "/data/system/users/0/wallpaper_lock"
        )
    }
    runCatching {
        val findCmd = "rm -f $tmp; for f in ${rootPaths.joinToString(" ")}; do if [ -s \"\$f\" ]; then cp \"\$f\" $tmp && chmod 666 $tmp && break; fi; done; if [ ! -s $tmp ]; then f=\$(find /data/system/users/0 -maxdepth 3 -iname '*wallpaper*' -type f -size +20k 2>/dev/null | head -n 1); [ -n \"\$f\" ] && cp \"\$f\" $tmp && chmod 666 $tmp; fi"
        runRoot(findCmd)
        val tmpFile = File(tmp)
        if (!tmpFile.exists() || tmpFile.length() == 0L) {
            Runtime.getRuntime().exec(arrayOf("su", "-c", findCmd)).waitFor()
        }
        if (tmpFile.exists() && tmpFile.length() > 0L) {
            val out = File(ctx.cacheDir, if (coverScreen) "wall_cover_ok.img" else "wall_main_ok.img")
            tmpFile.inputStream().use { i -> out.outputStream().use { o -> i.copyTo(o) } }
            val bmp = android.graphics.BitmapFactory.decodeFile(out.absolutePath, opts)
            if (bmp != null) return bmp.asImageBitmap()
        }
    }
    // 2. Fallback for non-root devices via WallpaperManager
    return runCatching {
        val wm = WallpaperManager.getInstance(ctx)
        val pfd = if (android.os.Build.VERSION.SDK_INT >= 24) wm.getWallpaperFile(WallpaperManager.FLAG_SYSTEM) else null
        if (pfd != null) {
            val bmp = pfd.use { android.graphics.BitmapFactory.decodeFileDescriptor(it.fileDescriptor, null, opts) }
            if (bmp != null) return bmp.asImageBitmap()
        }
        val dr = wm.drawable ?: return null
        val w = dr.intrinsicWidth.coerceIn(1, 1080)
        val h = dr.intrinsicHeight.coerceIn(1, 2340)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        dr.setBounds(0, 0, cv.width, cv.height)
        dr.draw(cv)
        bmp.asImageBitmap()
    }.getOrNull()
}



private fun resolveWidgetFont(fontName: String): FontFamily = when (fontName) {
    "Samsung One" -> FontFamily(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL))
    "One UI Display" -> FontFamily(android.graphics.Typeface.create("sans-serif-black", android.graphics.Typeface.NORMAL))
    "Google Sans" -> FontFamily(android.graphics.Typeface.create("google-sans", android.graphics.Typeface.NORMAL))
    "Clean Sans" -> FontFamily.SansSerif
    "Editorial Serif" -> FontFamily.Serif
    else -> FontFamily.Monospace
}


private fun angledGradient(startHex: Int, endHex: Int, angleDeg: Float, reverse: Boolean, alpha: Float = 1f): Brush {
    val c1 = Color(if (reverse) endHex else startHex).copy(alpha = alpha)
    val c2 = Color(if (reverse) startHex else endHex).copy(alpha = alpha)
    val rad = Math.toRadians(angleDeg.toDouble())
    val dx = kotlin.math.cos(rad).toFloat()
    val dy = kotlin.math.sin(rad).toFloat()
    return Brush.linearGradient(
        colors = listOf(c1, c2),
        start = Offset(if (dx >= 0f) 0f else 600f, if (dy >= 0f) 0f else 300f),
        end = Offset(if (dx >= 0f) 600f * dx.coerceAtLeast(0.15f) else 0f, if (dy >= 0f) 300f * dy.coerceAtLeast(0.15f) else 0f)
    )
}


@Composable
private fun StandardColourPalette(label: String, selectedHex: Int, onPick: (Int) -> Unit) {
    val swatches = listOf(
        "AMOLED" to 0xFF000000.toInt(),
        "One UI Dark" to 0xFF0D111C.toInt(),
        "Obsidian" to 0xFF0A101D.toInt(),
        "Slate" to 0xFF1E293B.toInt(),
        "Pure White" to 0xFFF8FAFC.toInt(),
        "Sky Blue" to 0xFF38BDF8.toInt(),
        "Cobalt" to 0xFF3B82F6.toInt(),
        "Emerald" to 0xFF10B981.toInt(),
        "Mint" to 0xFF34D399.toInt(),
        "Lime" to 0xFF84CC16.toInt(),
        "Purple" to 0xFF8550E4.toInt(),
        "Violet" to 0xFFA855F7.toInt(),
        "Pink" to 0xFFEC4899.toInt(),
        "Amber" to 0xFFF59E0B.toInt()
    )
    Text(label, color = DevColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    swatches.chunked(7).forEach { row ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            row.forEach { (name, hex) ->
                val sel = selectedHex == hex
                Box(
                    Modifier.weight(1f).height(28.dp).clip(RoundedCornerShape(8.dp))
                        .background(Color(hex))
                        .border(if (sel) 2.dp else 1.dp, if (sel) Color.White else Color.White.copy(0.22f), RoundedCornerShape(8.dp))
                        .oneUiPressScale()
                                .snappyClick { onPick(hex) },
                    contentAlignment = Alignment.Center
                ) {
                    if (sel) Box(Modifier.size(7.dp).clip(CircleShape).background(if (hex == 0xFFF8FAFC.toInt()) Color.Black else Color.White))
                }
            }
        }
    }
}

private fun resolveBoxCorner(shapeMode: String): androidx.compose.ui.unit.Dp = when (shapeMode) {
    "Pill" -> 50.dp
    "Squircle" -> 16.dp
    "Rounded" -> 10.dp
    else -> 3.dp
}

private fun resolveBoxBrush(fillMode: String, bStart: Int, bEnd: Int, angle: Float, rev: Boolean, solidHex: Int = 0xFF0D111C.toInt()): Brush = when (fillMode) {
    "Solid Colour" -> Brush.horizontalGradient(listOf(Color(solidHex).copy(alpha = 0.46f), Color(solidHex).copy(alpha = 0.46f)))
    "One UI Glass" -> Brush.verticalGradient(listOf(Color(0xFF161C2E).copy(alpha = 0.34f), Color(0xFF0B0E18).copy(alpha = 0.44f)))
    "Solid Card" -> Brush.verticalGradient(listOf(Color(0xFF141B2D).copy(alpha = 0.48f), Color(0xFF0F1524).copy(alpha = 0.56f)))
    "Gradient" -> angledGradient(bStart, bEnd, angle, rev, 0.42f)
    "Frosted Glass" -> Brush.verticalGradient(listOf(Color(0xFF111827).copy(alpha = 0.28f), Color(0xFF090D16).copy(alpha = 0.38f)))
    "Transparent" -> Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
    else -> Brush.verticalGradient(listOf(Color(0xFF0B0F1A).copy(alpha = 0.36f), Color(0xFF070A12).copy(alpha = 0.46f)))
}

private fun ensureReadableText(fg: Color, bg: Color, autoContrast: Boolean): Color {
    if (!autoContrast) return Color(0xFFF8FAFC)
    val fgLum = 0.299f * fg.red + 0.587f * fg.green + 0.114f * fg.blue
    val bgLum = 0.299f * bg.red + 0.587f * bg.green + 0.114f * bg.blue
    if (bgLum <= 0.45f && fgLum < 0.16f) {
        return Color(0xFFF8FAFC)
    }
    if (bgLum > 0.55f && fgLum > 0.55f) {
        return Color(0xFF070B14)
    }
    return if (kotlin.math.abs(fgLum - bgLum) < 0.42f) {
        if (bgLum > 0.5f) Color(0xFF070B14) else Color(0xFFF8FAFC)
    } else fg
}

@Composable
@Suppress("ProduceStateDoesNotAssignValue")
fun WidgetLabTab(runRoot: (String) -> String = { "" }, reloadKey: Int = 0) {
    val context = LocalContext.current
    // Real panel metrics (): preview size and export bucket
    // follow this device's density instead of a fixed 2048 px / Fold-only scale.
    val panel = remember { WidgetEngine.panelMetrics(context) }
    val presets = remember { mutableStateListOf<KustomWidgetPreset>().apply { addAll(WidgetEngine.suiteInfoPresets); addAll(WidgetEngine.starterPresets) } }
    var presetIdx by remember { mutableIntStateOf(0) }
    var widgetTitle by remember { mutableStateOf(presets[0].title) }
    var widgetResPx by remember { mutableIntStateOf(panel.exportResolution()) }
    var matchWallpaper by remember { mutableStateOf(false) }
    var wallPermTick by remember { mutableIntStateOf(0) }
    val wallPerm = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_IMAGES else Manifest.permission.READ_EXTERNAL_STORAGE
    val wallPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        wallPermTick++
        if (granted) {
            matchWallpaper = true
        } else {
            matchWallpaper = true
        }
    }
    fun toggleWallpaperWithPermission() {
        if (matchWallpaper) {
            matchWallpaper = false
            return
        }
        val granted = ContextCompat.checkSelfPermission(context, wallPerm) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            matchWallpaper = true
        } else {
            wallPermLauncher.launch(wallPerm)
        }
    }

    var autoContrast by remember { mutableStateOf(true) }
    var foldCoverMode by remember { mutableStateOf(false) }
    var wallScrimAlpha by remember { mutableFloatStateOf(0.36f) }
    var wallBlurDp by remember { mutableFloatStateOf(6f) }
    var textBoxStyle by remember { mutableStateOf("Badge & CTA") }
    var boxOutlineMode by remember { mutableStateOf("Glow Neon") }
    var boxShapeMode by remember { mutableStateOf("Pill") }
    var boxPaddingMode by remember { mutableStateOf("Standard") }
    var boxGradStart by remember { mutableIntStateOf(0xFF8550E4.toInt()) }
    var boxGradEnd by remember { mutableIntStateOf(0xFFEC4899.toInt()) }
    var boxBorderColor by remember { mutableIntStateOf(0xFF38BDF8.toInt()) }
    var boxSolidFillHex by remember { mutableIntStateOf(0xFF0D111C.toInt()) }
    var boxSwatchTarget by remember { mutableIntStateOf(0) }
    var boxGradientAngle by remember { mutableFloatStateOf(135f) }
    var boxGradientReverse by remember { mutableStateOf(false) }
    var cardGradientAngle by remember { mutableFloatStateOf(135f) }
    var cardGradientReverse by remember { mutableStateOf(false) }
    var cardBorderAlpha by remember { mutableFloatStateOf(0.90f) }
    var textFontStyle by remember { mutableStateOf("Samsung One") }
    var selectedCardPreset by remember { mutableStateOf("Pill") }
    var textBoxGlow by remember { mutableStateOf(true) }
    var gridSize by remember { mutableStateOf(presets[0].gridSize) }
    var bgColor by remember { mutableIntStateOf(presets[0].bgColor) }
    var bgAlpha by remember { mutableFloatStateOf(presets[0].bgAlpha) }
    var borderColor by remember { mutableIntStateOf(presets[0].borderColor) }
    var cornerRadius by remember { mutableFloatStateOf(presets[0].cornerRadius) }
    var gradientMode by remember { mutableStateOf(WidgetEngine.WidgetGradientMode.FULL_GRADIENT) }
    var gradStart by remember { mutableIntStateOf(0xFF10B981.toInt()) }
    var gradEnd by remember { mutableIntStateOf(0xFF38BDF8.toInt()) }
    var bgImageUri by remember { mutableStateOf<Uri?>(null) }
    var bgImageAlpha by remember { mutableFloatStateOf(0.55f) }
    var detectedSwatches by remember { mutableStateOf<List<Int>>(listOf(0xFF10B981.toInt(), 0xFF38BDF8.toInt(), 0xFFA855F7.toInt(), 0xFFF39C12.toInt())) }
    val bgBitmap by produceState<android.graphics.Bitmap?>(initialValue = null, bgImageUri) {
        val u = bgImageUri
        val loaded = if (u == null) {
            withContext(Dispatchers.IO) {
                runCatching {
                    val wm = android.app.WallpaperManager.getInstance(context)
                    wm.drawable?.let { dr ->
                        if (dr is android.graphics.drawable.BitmapDrawable) dr.bitmap else null
                    }
                }.getOrNull()
            }
        } else {
            withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(u)?.use { stream ->
                        BitmapFactory.decodeStream(stream)
                    }
                }.getOrNull()
            }
        }
        detectedSwatches = withContext(Dispatchers.Default) { extractSwatches(loaded) }
        value = if (u == null) null else loaded
    }
    var blurStrength by remember { mutableFloatStateOf(0.22f) }
    var showGuide by remember { mutableStateOf(false) }
    var guideStep by remember { mutableIntStateOf(0) }
    val wGuide = listOf(
        "STEP 1 · TEMPLATE OR .KWGT IMPORT" to "Pick a template (including One UI Smoked Glass) or import an existing .kwgt file.",
        "STEP 2 · CONTENT BOXES" to "Open Content Boxes to style pill fill (One UI Glass, Solid Dark, Gradient, Frosted), neon border, shape & padding independently from the outer card.",
        "STEP 3 · COLOURS, FONT & SYNC" to "Open Colours for Standard Swatches, PolyQon gradients, angle, reverse & opacity, or Text & Font for Samsung One / Google Sans, then Save & Sync.",
        "ONE UI 4–8.5 & FOLD TIPS" to "Use 4x2 or 5x2 grids for One UI 7–8.5 main Home pages, and 2x2 or 4x1 for Fold 6 cover screens. One UI Glass and Solid Dark box fills keep text sharp over bright wallpapers.",
        "SUITE WORKFLOWS (1 OF 2)" to "1. Studio: Create custom app icons and home screen widgets.\n2. Reports: Compose prompt drafts with logs and workspace state.",
        "SUITE WORKFLOWS (2 OF 2)" to "3. Reports & Device: Inspect incoming debug bundles, root status, and modules.\n4. Mesh (Tailscale): Link both Fold 6 phones + ASUS PC via 100.x.y.z Tailnet IPs, ping peers, and connect wireless ADB (:5555)."
    )
    val layers = remember { mutableStateListOf<KustomLayer>().apply { addAll(presets[0].layers) } }
    var selectedId by remember { mutableStateOf(layers.firstOrNull()?.id ?: "") }
    var inspectorTab by remember { mutableIntStateOf(0) }
    var cardShape by remember { mutableStateOf("Squircle") }
    var widgetDisplayStyle by remember { mutableStateOf("Hero + Icon Well") }
    var widgetBadgeIcon by remember { mutableStateOf("Bolt") }
    var statusMsg by remember { mutableStateOf("Drag layers on canvas or import any .kwgt file") }

    // Re-read a widget the Device widget card seeded into the studio. The card writes
    // "unbolt_native_widget_prefs" with pending_studio_load=true and bumps reloadKey,
    // so this runs after the write and loads it once.
    LaunchedEffect(reloadKey) {
        val np = context.getSharedPreferences("unbolt_native_widget_prefs", 0)
        if (np.getBoolean("pending_studio_load", false)) {
            widgetTitle = np.getString("title", widgetTitle) ?: widgetTitle
            gridSize = np.getString("gridSize", gridSize) ?: gridSize
            cornerRadius = np.getFloat("cornerRadius", cornerRadius)
            bgAlpha = np.getFloat("bgAlpha", bgAlpha)
            bgColor = np.getInt("bgColor", bgColor)
            borderColor = np.getInt("borderColor", borderColor)
            gradStart = np.getInt("gradStart", gradStart)
            gradEnd = np.getInt("gradEnd", gradEnd)
            np.getString("layersJson", null)?.let { raw ->
                runCatching {
                    val arr = org.json.JSONArray(raw)
                    if (arr.length() > 0) {
                        layers.clear()
                        for (i in 0 until arr.length()) {
                            val o = arr.getJSONObject(i)
                            layers.add(
                                KustomLayer(
                                    id = o.optString("id", "l_$i"),
                                    name = o.optString("name", "Layer $i"),
                                    type = runCatching { KustomLayerType.valueOf(o.optString("type")) }
                                        .getOrDefault(KustomLayerType.TEXT),
                                    formula = o.optString("formula", ""),
                                    xPercent = o.optDouble("xPercent", 0.5).toFloat(),
                                    yPercent = o.optDouble("yPercent", 0.5).toFloat(),
                                    widthPercent = o.optDouble("widthPercent", 0.8).toFloat(),
                                    heightDp = o.optDouble("heightDp", 36.0).toFloat(),
                                    fontSize = o.optDouble("fontSize", 16.0).toFloat(),
                                    bold = o.optBoolean("bold", true),
                                    colorHex = o.optInt("colorHex", -460036),
                                    bgAlpha = o.optDouble("bgAlpha", 0.16).toFloat(),
                                    cornerRadius = o.optDouble("cornerRadius", 14.0).toFloat(),
                                    progressValue = o.optDouble("progressValue", 0.75).toFloat(),
                                    visible = o.optBoolean("visible", true),
                                )
                            )
                        }
                    }
                }
            }
            np.edit().putBoolean("pending_studio_load", false).apply()
            statusMsg = "Loaded '$widgetTitle' ($gridSize) into HUD"
        }
    }
    var showWidgetWallPermDialog by remember { mutableStateOf(false) }
    val widgetWallPermLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { granted ->
        val extracted = OneUiCompatibility.extractWallpaperPalette(context)
        bgColor = extracted.fillDarkHex
        gradStart = extracted.primaryHex
        gradEnd = extracted.secondaryHex
        borderColor = extracted.primaryHex
        bgAlpha = 0.88f
        statusMsg = if (granted) "Matched full wallpaper (${extracted.sourceLabel})" else "Applied One UI dynamic Monet tokens"
    }
    var savedFiles by remember { mutableStateOf<List<java.io.File>>(emptyList()) }
    LaunchedEffect(Unit) { savedFiles = withContext(Dispatchers.IO) { WidgetEngine.listSavedKwgtFiles() } }
    LaunchedEffect(Unit) { val np = context.getSharedPreferences("unbolt_native_widget_prefs", android.content.Context.MODE_PRIVATE); if (np.getBoolean("pending_studio_load", false)) {
            widgetTitle = np.getString("title", widgetTitle) ?: widgetTitle
            gridSize = np.getString("gridSize", gridSize) ?: gridSize
            cornerRadius = np.getFloat("cornerRadius", cornerRadius)
            bgAlpha = np.getFloat("bgAlpha", bgAlpha)
            bgColor = np.getInt("bgColor", bgColor)
            borderColor = np.getInt("borderColor", borderColor)
            gradStart = np.getInt("gradStart", gradStart)
            gradEnd = np.getInt("gradEnd", gradEnd)
            np.getString("layersJson", null)?.let { raw ->
                runCatching {
                    val arr = org.json.JSONArray(raw)
                    if (arr.length() > 0) {
                        layers.clear()
                        for (i in 0 until arr.length()) {
                            val o = arr.getJSONObject(i)
                            layers.add(KustomLayer(
                                id = o.optString("id", "l_$i"),
                                name = o.optString("name", "Layer $i"),
                                type = runCatching { KustomLayerType.valueOf(o.optString("type")) }.getOrDefault(KustomLayerType.TEXT),
                                formula = o.optString("formula", ""),
                                xPercent = o.optDouble("xPercent", 0.5).toFloat(),
                                yPercent = o.optDouble("yPercent", 0.5).toFloat(),
                                widthPercent = o.optDouble("widthPercent", 0.8).toFloat(),
                                heightDp = o.optDouble("heightDp", 36.0).toFloat(),
                                fontSize = o.optDouble("fontSize", 16.0).toFloat(),
                                bold = o.optBoolean("bold", true),
                                colorHex = o.optInt("colorHex", 0xFFF8FAFC.toInt()),
                                bgAlpha = o.optDouble("bgAlpha", 0.16).toFloat(),
                                cornerRadius = o.optDouble("cornerRadius", 14.0).toFloat(),
                                progressValue = o.optDouble("progressValue", 0.75).toFloat(),
                                visible = o.optBoolean("visible", true)
                            ))
                        }
                    }
                }
            }
            np.edit().putBoolean("pending_studio_load", false).apply()
            statusMsg = "Loaded '$widgetTitle' ($gridSize) into HUD"
        } }
    var tick by remember { mutableIntStateOf(0) }
    var rootBadge by remember { mutableStateOf("CHECKING") }
    LaunchedEffect(Unit) {
        rootBadge = withContext(Dispatchers.IO) {
            val uid = runCatching { runRoot("id -u 2>/dev/null").trim() }.getOrDefault("")
            when {
                uid == "0" -> "TEMP / FULL ROOT"
                else -> "USER / NON-ROOT"
            }
        }
    }


    fun autoAlignLayersForGrid(targetGrid: String) {
        val visibleCount = layers.count { it.visible }.coerceAtLeast(1)
        val isCompactH = targetGrid in listOf("2x1", "4x1")
        val isNarrowW = targetGrid in listOf("2x1", "2x2")
        val ySlots = when {
            visibleCount == 1 -> listOf(0.50f)
            visibleCount == 2 -> listOf(0.32f, 0.68f)
            isCompactH -> listOf(0.20f, 0.52f, 0.82f)
            else -> listOf(0.21f, 0.51f, 0.80f)
        }
        val sizeMult = when (targetGrid) {
            "2x1" -> 0.74f
            "2x2" -> 0.80f
            "4x1" -> 0.82f
            "3x2" -> 0.92f
            "5x2", "4x3" -> 1.10f
            else -> 1.0f
        }
        var visIdx = 0
        for (i in layers.indices) {
            val cur = layers[i]
            if (!cur.visible) continue
            val slot = visIdx.coerceAtMost(ySlots.lastIndex)
            val baseFont = when (slot) {
                0 -> 11.5f
                1 -> if (isNarrowW) 17f else 21f
                else -> 12.5f
            }
            layers[i] = cur.copy(
                xPercent = 0.06f,
                yPercent = ySlots[slot],
                widthPercent = 0.88f,
                fontSize = (baseFont * sizeMult).coerceIn(10f, 26f)
            )
            visIdx++
        }
    }

    fun applyPreset(p: KustomWidgetPreset, idx: Int) {
        presetIdx = idx
        widgetTitle = p.title
        gridSize = p.gridSize
        bgColor = p.bgColor
        bgAlpha = p.bgAlpha
        borderColor = p.borderColor
        cornerRadius = p.cornerRadius
        layers.clear()
        layers.addAll(p.layers)
        autoAlignLayersForGrid(p.gridSize)
        selectedId = p.layers.firstOrNull()?.id ?: ""
    }

    val bgImagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            bgImageUri = uri
            statusMsg = "Applied custom background image to widget preview"
        }
    }
    val kwgtPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            val fileName = uri.lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.') ?: "Imported_KWGT"
            val result = runCatching {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    WidgetEngine.importKwgtFromStream(stream, fileName).getOrThrow()
                } ?: error("Unable to open selected file")
            }
            result.onSuccess { imported ->
                presets.add(0, imported)
                applyPreset(imported, 0)
                statusMsg = "Imported '${imported.title}' (${imported.layers.size} layers)"
            }.onFailure { err ->
                statusMsg = "Import failed: ${err.message}"
            }
        }
    }

    LaunchedEffect(Unit) { while (true) { delay(1000); tick++ } }
    val selIndex = layers.indexOfFirst { it.id == selectedId }.let { if (it < 0 && layers.isNotEmpty()) 0 else it }
    val activeLayer = layers.getOrNull(selIndex)



    fun buildSyncedExportLayers(): List<KustomLayer> { val vis = layers.filter { it.visible }; val out = mutableListOf<KustomLayer>(); vis.getOrNull(0)?.let { l -> out.add(l.copy(formula = if (l.formula.startsWith("[")) l.formula else "[L]${l.formula}", xPercent = 0.14f, yPercent = 0.22f, fontSize = 11f, bgAlpha = 0.24f, cornerRadius = 14f)) }; vis.getOrNull(1)?.let { l -> out.add(l.copy(formula = if (l.formula.startsWith("[")) l.formula else "[L]${l.formula}", xPercent = 0.14f, yPercent = 0.54f, fontSize = 21f, bold = true, bgAlpha = 0f)) }; vis.getOrNull(2)?.let { l -> out.add(l.copy(formula = if (l.formula.startsWith("[")) l.formula else "[L]${l.formula}", xPercent = 0.14f, yPercent = 0.81f, fontSize = 11.5f, bgAlpha = if (textBoxStyle in listOf("Transparent", "Badge & CTA")) 0f else 0.24f, cornerRadius = 14f)) }; vis.drop(3).forEach { out.add(it) }; val bx = when { cardShape == "Pill" -> 0.82f; gridSize in listOf("2x1", "2x2") -> 0.80f; else -> 0.86f }; val by = if (gridSize in listOf("2x1", "4x1")) 0.50f else 0.72f; out.add(KustomLayer("sync_badge_bg", "Badge", KustomLayerType.SHAPE, "", bx, by, 0.14f, 38f, 12f, true, 0xFF0A101D.toInt(), 0.90f, 28f)); val bTxt = when (widgetBadgeIcon) { "Shield" -> "S"; "Cpu" -> "C"; "Layers" -> "L"; "Terminal" -> ">_"; else -> "" }; if (bTxt.isEmpty()) out.add(KustomLayer("sync_badge_bolt", "Bolt", KustomLayerType.BOLT, "", bx, by, 0.10f, 24f, 12f, true, 0xFFFACC15.toInt(), 1.0f, 0f)) else out.add(KustomLayer("sync_badge_txt", "Icon", KustomLayerType.TEXT, "[C]$bTxt", bx, by, 0.12f, 24f, 13f, true, borderColor, 0f, 0f)); return out }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        WorkspaceSectionCard(accentColor = DevColors.TelemetryCyan) { Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) { Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) { Text("STUDIO · UNBOLT WIDGET", color = DevColors.TelemetryCyan, fontSize = 9.5.sp, fontWeight = FontWeight.Bold); Text("Live Widget Designer", color = DevColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold) }; Text("$gridSize · ${OneUiCompatibility.detectOneUiLabel()}", color = DevColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Medium) } }
        WorkspaceSectionCard(accentColor = DevColors.TelemetryCyan) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Live preview", color = DevColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Box(Modifier.clip(CircleShape).background(DevColors.TelemetryCyan.copy(0.16f)).padding(horizontal = 7.dp, vertical = 2.dp)) {
                        Text("PINNED", color = DevColors.TelemetryCyan, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Text("$gridSize · ${panel.densityDpi}dpi · ${widgetResPx}px · ${layers.size}L", color = DevColors.TelemetryCyan, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Monospace)
            }
            // Preview at the running panel's real density: width is the widget's true
            // share of the screen, and the tuned height table is scaled from the
            // 420 dpi Fold reference so a 440 dpi phone is not mis-sized.
            val densityScale = panel.densityDpi / 420f
            val stageHeight = (when (gridSize) { "2x1", "5x1" -> 76.dp; "4x1" -> 80.dp; "2x2" -> 110.dp; "5x2", "4x3", "4x4" -> 118.dp; else -> 106.dp }) * densityScale
            val stageWidthFrac = ((panel.widgetWidthDp(gridSize) / panel.widthDp) * if (foldCoverMode) 0.54f else 1f).coerceIn(0.35f, 1f)
            Box(Modifier.fillMaxWidth().height(126.dp).clip(RoundedCornerShape(18.dp)).background(Color(0xFF070C14)).border(1.dp, DevColors.BorderSubtle, RoundedCornerShape(18.dp)), contentAlignment = Alignment.Center) {
                var wallBmp by remember { mutableStateOf<ImageBitmap?>(null) }
                LaunchedEffect(matchWallpaper, foldCoverMode, wallPermTick) {
                    wallBmp = if (matchWallpaper) {
                        withContext(Dispatchers.IO) { readDeviceWallpaper(context, runRoot, foldCoverMode) }
                    } else null
                }
                if (matchWallpaper) {
                    val wb = wallBmp
                    if (wb != null) {
                        Image(bitmap = wb, contentDescription = "Wallpaper", contentScale = ContentScale.Crop, alpha = 0.88f, modifier = Modifier.fillMaxSize().blur(wallBlurDp.dp))
                    } else {
                        Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF1E103A), Color(0xFF0B192C), Color(0xFF102A24)))))
                    }
                    Box(Modifier.fillMaxSize().background(Color.Black.copy(wallScrimAlpha)))
                }
                Canvas(Modifier.fillMaxSize()) {
                    val cell = 14.dp.toPx(); var r = 0; var y = 0f
                    while (y < size.height) {
                        var c = 0; var x = 0f
                        while (x < size.width) {
                            if ((r + c) % 2 == 0) drawRect(Color.White.copy(0.03f), Offset(x, y), Size(cell, cell))
                            x += cell; c++
                        }
                        y += cell; r++
                    }
                    drawLine(DevColors.TelemetryCyan.copy(0.14f), Offset(size.width / 2f, 0f), Offset(size.width / 2f, size.height), 1f)
                    drawLine(DevColors.TelemetryCyan.copy(0.14f), Offset(0f, size.height / 2f), Offset(size.width, size.height / 2f), 1f)
                }
                val fillBrush = remember(gradientMode, gradStart, gradEnd, bgColor, bgAlpha, cardGradientAngle, cardGradientReverse) {
                    if (gradientMode == WidgetEngine.WidgetGradientMode.GRADIENT_FILL || gradientMode == WidgetEngine.WidgetGradientMode.FULL_GRADIENT)
                        angledGradient(gradStart, gradEnd, cardGradientAngle, cardGradientReverse, bgAlpha)
                    else Brush.horizontalGradient(listOf(Color(bgColor).copy(alpha = bgAlpha), Color(bgColor).copy(alpha = bgAlpha)))
                }
                val borderBrush = remember(gradientMode, gradStart, gradEnd, borderColor, cardGradientAngle, cardGradientReverse, cardBorderAlpha) {
                    if (gradientMode == WidgetEngine.WidgetGradientMode.GRADIENT_OUTLINE || gradientMode == WidgetEngine.WidgetGradientMode.FULL_GRADIENT)
                        angledGradient(gradStart, gradEnd, cardGradientAngle, cardGradientReverse, cardBorderAlpha)
                    else Brush.horizontalGradient(listOf(Color(borderColor).copy(alpha = cardBorderAlpha), Color(borderColor).copy(alpha = cardBorderAlpha)))
                }
                BoxWithConstraints(Modifier.fillMaxWidth(stageWidthFrac).height(stageHeight).padding(horizontal = 14.dp).clip(RoundedCornerShape(cornerRadius.dp)).background(fillBrush).border(2.dp, borderBrush, RoundedCornerShape(cornerRadius.dp))) {
                    bgBitmap?.let { bmp -> Image(bitmap = bmp.asImageBitmap(), contentDescription = "Widget Background", contentScale = ContentScale.Crop, alpha = bgImageAlpha, modifier = Modifier.fillMaxSize()) }
                    if (blurStrength > 0.02f) Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = (blurStrength * 0.22f).coerceIn(0f, 0.35f))))
                    val boxW = maxWidth; val boxH = maxHeight
                        // SafeAreaOverlay
                        Canvas(Modifier.fillMaxSize()) {
                            val inset = 7.dp.toPx()
                            drawRoundRect(
                                color = (if (foldCoverMode) DevColors.TelemetryCyan else DevColors.ForgeEmerald).copy(alpha = 0.45f),
                                topLeft = Offset(inset, inset),
                                size = Size((size.width - inset * 2f).coerceAtLeast(1f), (size.height - inset * 2f).coerceAtLeast(1f)),
                                cornerRadius = androidx.compose.ui.geometry.CornerRadius((cornerRadius - 6f).coerceAtLeast(4f).dp.toPx()),
                                style = Stroke(width = 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(9f, 7f), 0f))
                            )
                        }
                    val visibleLayers = layers.filter { it.visible }
                    val bGlyph = when (widgetBadgeIcon) { "Shield" -> "🛡"; "Cpu" -> "⚙"; "Layers" -> "❖"; "Terminal" -> ">_"; else -> "⚡" }
                    val shortDockLabel = when (widgetBadgeIcon) { "Terminal" -> "Term"; "Layers" -> "Hook"; else -> widgetBadgeIcon }
                    val shapePad = when (cardShape) { "Pill" -> 22.dp; "Scallop", "Blob" -> 17.dp; "Leaf" -> 15.dp; "Sharp" -> 9.dp; else -> 12.dp }
                    val isNarrowCard = boxW < 210.dp || gridSize in listOf("2x1", "2x2")
                    val isShortCard = boxH < 105.dp || gridSize in listOf("2x1", "4x1")

                    fun compactForWidth(raw: String, maxChars: Int): String {
                        if (raw.length <= maxChars) return raw
                        return raw
                            .replace("KSU-NEXT · KNOX 0x0", "KSU · 0x0")
                            .replace("TRICKY STORE · YURIKEY", "TRICKY · YURI")
                            .replace("LSPOSED · VECTOR", "LSP · VECTOR")
                            .replace("12 Modules · SELinux Enforcing", "12 Mods · Enforcing")
                            .replace("Valid Keybox · Bootloader Locked", "Keybox OK · Locked")
                            .replace("SystemUI · Settings · AOD · Home", "SysUI · AOD · Home")
                            .replace("DEVICE · STRONG", "STRONG 3/3")
                            .replace("STRONG · 3/3 PASS", "STRONG 3/3")
                    }

                    val evalTexts = visibleLayers.map { layer ->
                        val t = remember(layer.formula, tick / 2) {
                            WidgetEngine.evalFormula(layer.formula, context)
                                .replace(Regex("""^\[(L|C|R)\]\s*"""), "")
                        }
                        layer to t
                    }
                    val t0 = evalTexts.getOrNull(0)?.second ?: "KSU-NEXT · KNOX 0x0"
                    val t1 = evalTexts.getOrNull(1)?.second ?: "DEVICE · STRONG"
                    val t2 = evalTexts.getOrNull(2)?.second ?: "12 Modules · SELinux Enforcing"

                    fun fitSp(txt: String, availDp: Float, minSp: Float, maxSp: Float): Float {
                        val safeLen = txt.length.coerceAtLeast(4).toFloat()
                        return ((availDp / safeLen) * 1.52f).coerceIn(minSp, maxSp)
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = shapePad, vertical = if (isShortCard) 8.dp else 11.dp)
                    ) {
                        when (widgetDisplayStyle) {
                            "Editorial Card" -> {
                                Column(
                                    modifier = Modifier.fillMaxSize(),
                                    verticalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(22.dp)
                                                .clip(CircleShape)
                                                .background(Color(0xFF070C18).copy(0.86f))
                                                .border(1.dp, Color(borderColor), CircleShape),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(bGlyph, color = Color(borderColor), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                        }

                                    }
                                    val subTop = compactForWidth(t0, if (isNarrowCard) 14 else 24)
                                    val heroTxt = compactForWidth(t1, if (isNarrowCard) 13 else 20)
                                    val footTxt = compactForWidth(t2, if (isNarrowCard) 18 else 30)
                                    val innerW = (boxW.value - shapePad.value * 2).coerceAtLeast(72f)
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = subTop,
                                            color = Color(borderColor),
                                            fontSize = fitSp(subTop, innerW, 8.5f, 11f).sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = heroTxt,
                                            color = Color.White,
                                            fontSize = fitSp(heroTxt, innerW, 12f, 18.5f).sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis,
                                            style = TextStyle(fontFeatureSettings = "tnum", shadow = Shadow(Color.Black.copy(0.65f), Offset(0f, 1f), 4f))
                                        )
                                    }
                                    Text(
                                        text = footTxt,
                                        color = Color.White.copy(0.92f),
                                        fontSize = fitSp(footTxt, innerW, 8.5f, 11.5f).sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            "Quick Dock" -> {
                                Column(
                                    modifier = Modifier.fillMaxSize(),
                                    verticalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(if (isShortCard) 28.dp else 34.dp)
                                                .clip(CircleShape)
                                                .background(Color(0xFF070C18).copy(0.86f))
                                                .border(1.2.dp, Color(borderColor), CircleShape),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(bGlyph, color = Color(borderColor), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                        val rowW = (boxW.value - shapePad.value * 2 - 38f).coerceAtLeast(64f)
                                        val topTag = compactForWidth(t0, if (isNarrowCard) 11 else 22)
                                        val mainLine = compactForWidth(t1, if (isNarrowCard) 12 else 20)
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                            Text(
                                                text = topTag,
                                                color = Color(borderColor),
                                                fontSize = fitSp(topTag, rowW, 8f, 10.5f).sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = mainLine,
                                                color = Color.White,
                                                fontSize = fitSp(mainLine, rowW, 11f, 16f).sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis,
                                                style = TextStyle(fontFeatureSettings = "tnum")
                                            )
                                        }
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        val slot3 = (if (widgetBadgeIcon == "Layers") "⚡" else "❖") to (if (widgetBadgeIcon == "Layers") "KSU" else "Hook")
                                        val dockItems = if (isNarrowCard) listOf(bGlyph to shortDockLabel, "🛡" to "Play", ">_" to "ADB")
                                        else listOf(bGlyph to shortDockLabel, "🛡" to "Play", slot3, ">_" to "ADB")
                                        dockItems.forEachIndexed { dIdx, (ic, lbl) ->
                                            val hi = dIdx == 0
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(CircleShape)
                                                    .background(if (hi) Color(borderColor).copy(0.26f) else Color(0xFF070C18).copy(0.82f))
                                                    .border(1.dp, if (hi) Color(borderColor) else Color(borderColor).copy(0.38f), CircleShape)
                                                    .padding(vertical = if (isShortCard) 3.dp else 5.dp, horizontal = 3.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text("$ic $lbl", color = Color.White.copy(0.95f), fontSize = if (isNarrowCard) 8.sp else 9.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false, overflow = TextOverflow.Clip)
                                            }
                                        }
                                    }
                                }
                            }
                            "Pill + Circle" -> {
                                Row(
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(if (isShortCard) 34.dp else 40.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFF070C18).copy(0.86f))
                                            .border(1.5.dp, Color(borderColor), CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(bGlyph, color = Color(borderColor), fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                    }
                                    val textW = (boxW.value - shapePad.value * 2 - 48f).coerceAtLeast(60f)
                                    val lineA = compactForWidth(t1, if (isNarrowCard) 11 else 20)
                                    val lineB = compactForWidth(t0, if (isNarrowCard) 13 else 24)
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = lineA,
                                            color = Color.White,
                                            fontSize = fitSp(lineA, textW, 11f, 18f).sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis,
                                            style = TextStyle(fontFeatureSettings = "tnum")
                                        )
                                        Text(
                                            text = lineB,
                                            color = Color.White.copy(0.88f),
                                            fontSize = fitSp(lineB, textW, 8.5f, 11.5f).sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            "Telemetry List" -> {
                                val rowW = (boxW.value - shapePad.value * 2 - 24f).coerceAtLeast(64f)
                                val rows = listOf(t0, t1, t2).take(if (isShortCard) 2 else 3)
                                Column(
                                    modifier = Modifier.fillMaxSize(),
                                    verticalArrangement = Arrangement.spacedBy(if (isShortCard) 4.dp else 5.dp, Alignment.CenterVertically)
                                ) {
                                    rows.forEachIndexed { rIdx, rawRow ->
                                        val txt = compactForWidth(rawRow, if (isNarrowCard) 15 else 28)
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .weight(1f)
                                                .clip(CircleShape)
                                                .background(Color(0xFF070C18).copy(0.80f))
                                                .border(1.dp, if (rIdx == 1) Color(borderColor).copy(0.75f) else Color.White.copy(0.14f), CircleShape)
                                                .padding(horizontal = 9.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = txt,
                                                color = if (rIdx == 0) Color(borderColor) else Color.White,
                                                fontSize = fitSp(txt, rowW, 8.5f, if (rIdx == 1) 13.5f else 11f).sp,
                                                fontWeight = if (rIdx == 1) FontWeight.Bold else FontWeight.SemiBold,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            if (rIdx == 0) {
                                                Text(bGlyph, color = Color(borderColor), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            } else {
                                                Box(Modifier.size(5.dp).clip(CircleShape).background(if (rIdx == 1) Color(borderColor) else Color.White.copy(0.45f)))
                                            }
                                        }
                                    }
                                }
                            }
                            else -> {
                                // Hero + Icon Well
                                val wellSize = if (isNarrowCard || isShortCard) 32.dp else 40.dp
                                val availW = (boxW.value - shapePad.value * 2 - wellSize.value - 8f).coerceAtLeast(64f)
                                val badgeTxt = compactForWidth(t0, if (isNarrowCard) 12 else 22)
                                val heroTxt = compactForWidth(t1, if (isNarrowCard) 12 else 20)
                                val footTxt = compactForWidth(t2, if (isNarrowCard) 15 else 28)
                                Box(Modifier.fillMaxSize()) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxHeight()
                                            .padding(end = wellSize + 6.dp),
                                        verticalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(Color(0xFF070C18).copy(0.80f))
                                                .border(1.dp, Color(borderColor).copy(0.65f), CircleShape)
                                                .padding(horizontal = if (isNarrowCard) 6.dp else 9.dp, vertical = 2.5.dp)
                                        ) {
                                            Text(
                                                text = badgeTxt,
                                                color = Color(borderColor),
                                                fontSize = fitSp(badgeTxt, availW, 8f, 10.5f).sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Text(
                                            text = heroTxt,
                                            color = Color.White,
                                            fontSize = fitSp(heroTxt, availW, 12f, 20f).sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis,
                                            style = TextStyle(fontFeatureSettings = "tnum", shadow = Shadow(Color.Black.copy(0.7f), Offset(0f, 1f), 4f))
                                        )
                                        if (!isShortCard) {
                                            Text(
                                                text = footTxt,
                                                color = Color.White.copy(0.90f),
                                                fontSize = fitSp(footTxt, availW, 8.5f, 11.5f).sp,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .size(wellSize)
                                            .clip(CircleShape)
                                            .background(Color(0xFF070C18).copy(0.86f))
                                            .border(1.5.dp, Color(borderColor), CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(bGlyph, color = Color(borderColor), fontSize = if (isNarrowCard) 13.sp else 16.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }



                }
            }
            WorkspacePreviewFooter("corner ${cornerRadius.toInt()} · grid $gridSize · alpha ${(bgAlpha * 100).toInt()}% · ${layers.size} layers")
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(DevColors.BgVoid).border(1.dp, DevColors.BorderSubtle, RoundedCornerShape(12.dp)).padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(512, 1024, 2048).forEach { px ->
                        val sel = widgetResPx == px
                        Box(
                            Modifier.weight(1f).clip(RoundedCornerShape(9.dp))
                                .background(if (sel) DevColors.TelemetryCyan.copy(0.20f) else Color.Transparent)
                                .oneUiPressScale()
                                .snappyClick { widgetResPx = px }.padding(vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("${px}px", color = if (sel) DevColors.TelemetryCyan else DevColors.TextSecondary, fontSize = 11.sp, fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                            .background(if (matchWallpaper) DevColors.ForgeEmerald.copy(0.18f) else DevColors.BgVoid)
                            .border(1.dp, if (matchWallpaper) DevColors.ForgeEmerald else DevColors.BorderSubtle, RoundedCornerShape(10.dp))
                            .oneUiPressScale()
                                .snappyClick { toggleWallpaperWithPermission() }.padding(vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(if (matchWallpaper) "Wall: ON" else "Wallpaper", color = if (matchWallpaper) DevColors.ForgeEmerald else DevColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                    if (matchWallpaper) {
                        Box(
                            Modifier.weight(0.95f).clip(RoundedCornerShape(10.dp))
                                .background(DevColors.TelemetryCyan.copy(0.16f))
                                .border(1.dp, DevColors.TelemetryCyan, RoundedCornerShape(10.dp))
                                .oneUiPressScale()
                                .snappyClick {
                                    wallBlurDp = when {
                                        wallBlurDp < 4f -> 8f
                                        wallBlurDp < 12f -> 16f
                                        wallBlurDp < 20f -> 24f
                                        else -> 0f
                                    }
                                }.padding(vertical = 7.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Blur ${wallBlurDp.toInt()}dp", color = DevColors.TelemetryCyan, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                    }
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                            .background(if (autoContrast) DevColors.BuilderAmber.copy(0.18f) else DevColors.BgVoid)
                            .border(1.dp, if (autoContrast) DevColors.BuilderAmber else DevColors.BorderSubtle, RoundedCornerShape(10.dp))
                            .oneUiPressScale()
                                .snappyClick { autoContrast = !autoContrast }.padding(vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(if (autoContrast) "Auto Text" else "Raw Text", color = if (autoContrast) DevColors.BuilderAmber else DevColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                            .background(if (foldCoverMode) DevColors.TelemetryCyan.copy(0.18f) else DevColors.BgVoid)
                            .border(1.dp, if (foldCoverMode) DevColors.TelemetryCyan else DevColors.BorderSubtle, RoundedCornerShape(10.dp))
                            .oneUiPressScale()
                                .snappyClick { foldCoverMode = !foldCoverMode }.padding(vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(if (foldCoverMode) "Fold" else "Unfolded", color = if (foldCoverMode) DevColors.TelemetryCyan else DevColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                }
            }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // 1. Compact Active Template Header
        WorkspaceSectionCard(accentColor = DevColors.BuilderAmber, title = widgetTitle, subtitle = "${layers.size} elements · $gridSize grid · $rootBadge") {}

        // 2. Clean 5-Category Navigation Bar
        val studioCategories = listOf("Presets & Layers", "Style & Colours", "Shape & Layout", "Grid & Pin")
        if (inspectorTab !in studioCategories.indices) inspectorTab = 0
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            studioCategories.forEachIndexed { idx, label ->
                val sel = inspectorTab == idx
                Box(
                    Modifier.clip(CircleShape)
                        .background(if (sel) DevColors.BuilderAmber.copy(0.20f) else DevColors.CardSurface)
                        .border(1.dp, if (sel) DevColors.BuilderAmber else DevColors.BorderSubtle, CircleShape)
                        .oneUiPressScale()
                                .snappyClick { inspectorTab = idx }.padding(horizontal = 14.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(label, color = if (sel) DevColors.BuilderAmber else DevColors.TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            }
        }

        // 3. Dedicated Category Card
        var innerPadDp by remember { mutableFloatStateOf(16f) }
        var widgetOneUiTarget by remember { mutableStateOf("Auto") }
        when (inspectorTab) {
                        2 -> WorkspaceSectionCard(accentColor = DevColors.ForgeEmerald, title = "Shape, Geometry & Layout", subtitle = "Outer shape, corner radius, padding, alignment & One UI target") {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                    Text("Widget Outer Shape", color = DevColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text(cardShape, color = DevColors.ForgeEmerald, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                listOf("Squircle", "Pill", "Leaf", "Scallop", "Blob", "Rounded").chunked(3).forEach { rowShapes ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        rowShapes.forEach { shp ->
                            val sel = cardShape == shp
                            Box(Modifier.weight(1f).clip(CircleShape).background(if (sel) DevColors.ForgeEmerald.copy(0.20f) else DevColors.BgVoid).border(1.dp, if (sel) DevColors.ForgeEmerald else DevColors.BorderSubtle, CircleShape).oneUiPressScale().snappyClick {
                                cardShape = shp
                                cornerRadius = when (shp) { "Pill" -> 44f; "Leaf" -> 32f; "Scallop", "Blob" -> 28f; "Squircle" -> 24f; "Rounded" -> 16f; else -> 4f }; autoAlignLayersForGrid(gridSize)
                            }.padding(horizontal = 10.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
                                Text(shp, color = if (sel) DevColors.ForgeEmerald else DevColors.TextSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                    Text("Global Corner Radius", color = DevColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text("${cornerRadius.toInt()} dp", color = DevColors.TelemetryCyan, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                Slider(value = cornerRadius, onValueChange = { cornerRadius = it }, valueRange = 0f..48f)
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                    Text("Inner Padding", color = DevColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text("${innerPadDp.toInt()} dp", color = DevColors.TelemetryCyan, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                Slider(value = innerPadDp, onValueChange = { innerPadDp = it }, valueRange = 8f..28f)
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                    Text("One UI Target", color = DevColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text(if (widgetOneUiTarget == "Auto") "Auto (${OneUiCompatibility.detectOneUiLabel()})" else widgetOneUiTarget, color = DevColors.BuilderAmber, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Auto", "One UI 5.1", "One UI 6.1", "One UI 7", "One UI 8", "One UI 8.5", "One UI 9").forEach { ver ->
                        val sel = widgetOneUiTarget == ver
                        val lbl = if (ver == "Auto") "Auto (${OneUiCompatibility.detectOneUiLabel()})" else ver
                        Box(Modifier.clip(CircleShape).background(if (sel) DevColors.BuilderAmber.copy(0.16f) else DevColors.BgVoid).border(1.dp, if (sel) DevColors.BuilderAmber else DevColors.BorderSubtle, CircleShape).oneUiPressScale().snappyClick {
                            widgetOneUiTarget = ver
                            val spec = OneUiCompatibility.resolveTargetSpec(ver)
                            cornerRadius = spec.defaultCornerDp
                            innerPadDp = spec.innerPaddingDp
                            if (!spec.supportsBackdropBlur && bgAlpha < spec.minSafeAlpha) bgAlpha = spec.minSafeAlpha
                        }.padding(horizontal = 13.dp, vertical = 7.dp)) {
                            Text(lbl, color = if (sel) DevColors.BuilderAmber else DevColors.TextSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                    }
                }
                HorizontalDivider(color = DevColors.BorderSubtle)
                Text("Rooted Community & One UI Telemetry Chips", color = DevColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                listOf(
                    listOf(
                        "Root Backend" to "${"$"}{ub(root)}$",
                        "SELinux" to "${"$"}{ub(selinux)}$",
                        "Play Integrity" to "${"$"}{ub(playint)}$",
                        "Modules" to "${"$"}{ub(modules)}$"
                    ),
                    listOf(
                        "CPU Gov" to "${"$"}{ub(gov)}$",
                        "SoC Temp" to "${"$"}{ub(temp)}$",
                        "ZRAM / RAM" to "${"$"}{ub(zram)}$",
                        "Uptime" to "${"$"}{ub(uptime)}$"
                    ),
                    listOf(
                        "One UI Ver" to "${"$"}{ub(oneui)}$",
                        "Knox Bit" to "${"$"}{ub(knox)}$",
                        "Refresh Hz" to "${"$"}{ub(hz)}$",
                        "Charge / Batt" to "${"$"}{ub(charge)}$"
                    )
                ).forEach { chipRow ->
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        chipRow.forEach { (chipName, formulaCode) ->
                            Box(
                                Modifier.weight(1f).clip(CircleShape)
                                    .background(DevColors.ForgeEmerald.copy(0.14f))
                                    .border(1.dp, DevColors.ForgeEmerald.copy(0.55f), CircleShape)
                                    .oneUiPressScale()
                                .snappyClick {
                                        if (layers.isNotEmpty()) {
                                            val targetIdx = layers.indexOfFirst { it.id == selectedId }.takeIf { it >= 0 } ?: 0; if (layers.isNotEmpty()) { val updated = layers[targetIdx].copy(formula = formulaCode); layers[targetIdx] = updated }
                                        }
                                    }.padding(horizontal = 11.dp, vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(chipName, color = DevColors.ForgeEmerald, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }

                Text("Text Font", color = DevColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                @OptIn(ExperimentalLayoutApi::class)
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Samsung One", "Google Sans", "Clean Sans", "Tech Mono", "Editorial Serif").forEach { fn ->
                        val sel = textFontStyle == fn
                        Box(
                            Modifier.clip(RoundedCornerShape(10.dp))
                                .background(if (sel) DevColors.TelemetryCyan.copy(0.20f) else DevColors.BgVoid)
                                .border(1.dp, if (sel) DevColors.TelemetryCyan else DevColors.BorderSubtle, RoundedCornerShape(10.dp))
                                .oneUiPressScale()
                                .snappyClick { textFontStyle = fn }.padding(horizontal = 11.dp, vertical = 7.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(fn, color = if (sel) DevColors.TelemetryCyan else DevColors.TextSecondary, fontSize = 11.sp, fontWeight = if (sel) FontWeight.Bold else FontWeight.SemiBold, maxLines = 1)
                        }
                    }
                }

                HorizontalDivider(color = DevColors.BorderSubtle)
                Text("Box Fill", color = DevColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                @OptIn(ExperimentalLayoutApi::class)
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("One UI Glass", "Solid Colour", "Gradient", "Frosted Glass", "Transparent").forEach { mode ->
                        val sel = textBoxStyle == mode
                        Box(
                            Modifier.clip(RoundedCornerShape(10.dp))
                                .background(if (sel) DevColors.TelemetryCyan.copy(0.20f) else DevColors.BgVoid)
                                .border(1.dp, if (sel) DevColors.TelemetryCyan else DevColors.BorderSubtle, RoundedCornerShape(10.dp))
                                .oneUiPressScale()
                                .snappyClick { textBoxStyle = mode }.padding(horizontal = 11.dp, vertical = 7.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(mode, color = if (sel) DevColors.TelemetryCyan else DevColors.TextSecondary, fontSize = 11.sp, fontWeight = if (sel) FontWeight.Bold else FontWeight.SemiBold, maxLines = 1)
                        }
                    }
                }

                Text("Box Outline", color = DevColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Glow Neon", "Crisp Solid", "None").forEach { outMode ->
                        val sel = boxOutlineMode == outMode
                        Box(
                            Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                                .background(if (sel) DevColors.ForgeEmerald.copy(0.18f) else DevColors.BgVoid)
                                .border(1.dp, if (sel) DevColors.ForgeEmerald else DevColors.BorderSubtle, RoundedCornerShape(10.dp))
                                .oneUiPressScale()
                                .snappyClick {
                                    boxOutlineMode = outMode
                                    textBoxGlow = outMode != "None"
                                }.padding(vertical = 7.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(outMode, color = if (sel) DevColors.ForgeEmerald else DevColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                    }
                }

                Text("Box Corner Shape", color = DevColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Pill", "Squircle", "Rounded", "Sharp").forEach { shp ->
                        val sel = boxShapeMode == shp
                        Box(
                            Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                                .background(if (sel) DevColors.BuilderAmber.copy(0.18f) else DevColors.BgVoid)
                                .border(1.dp, if (sel) DevColors.BuilderAmber else DevColors.BorderSubtle, RoundedCornerShape(10.dp))
                                .oneUiPressScale()
                                .snappyClick { boxShapeMode = shp }.padding(vertical = 7.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(shp, color = if (sel) DevColors.BuilderAmber else DevColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                    }
                }

                Text("Inner Box Padding", color = DevColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Compact", "Standard", "Spacious").forEach { st ->
                        val sel = boxPaddingMode == st
                        Box(
                            Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                                .background(if (sel) DevColors.TelemetryCyan.copy(0.18f) else DevColors.BgVoid)
                                .border(1.dp, if (sel) DevColors.TelemetryCyan else DevColors.BorderSubtle, RoundedCornerShape(10.dp))
                                .oneUiPressScale()
                                .snappyClick { boxPaddingMode = st }.padding(vertical = 7.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(st, color = if (sel) DevColors.TelemetryCyan else DevColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                    }
                }

                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(DevColors.BgVoid).border(1.dp, DevColors.BorderSubtle, RoundedCornerShape(10.dp)).padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf("Box Fill", "Box Outline", "Text Colour").forEachIndexed { idx, lbl ->
                        val sel = boxSwatchTarget == idx
                        Box(
                            Modifier.weight(1f).clip(RoundedCornerShape(8.dp))
                                .background(if (sel) DevColors.TelemetryCyan.copy(0.20f) else Color.Transparent)
                                .oneUiPressScale()
                                .snappyClick { boxSwatchTarget = idx }.padding(vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(lbl, color = if (sel) DevColors.TelemetryCyan else DevColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                val activeLayerColor = layers.getOrNull(selIndex)?.colorHex ?: 0xFFF8FAFC.toInt()
                StandardColourPalette(
                    when (boxSwatchTarget) {
                        0 -> "Solid Box Fill Colour"
                        1 -> "Box Outline & Glow Colour"
                        else -> "Content Box Text Colour"
                    },
                    when (boxSwatchTarget) {
                        0 -> boxSolidFillHex
                        1 -> boxBorderColor
                        else -> activeLayerColor
                    }
                ) { hex ->
                    when (boxSwatchTarget) {
                        0 -> {
                            boxSolidFillHex = hex
                            if (textBoxStyle != "Gradient") textBoxStyle = "Solid Colour"
                        }
                        1 -> {
                            boxBorderColor = hex
                            boxGradStart = hex
                        }
                        else -> {
                            if (layers.isNotEmpty()) {
                                val targetIdx = selIndex.coerceIn(0, layers.lastIndex)
                                layers[targetIdx] = layers[targetIdx].copy(colorHex = hex)
                            }
                        }
                    }
                }
            }
                        0 -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                WorkspaceSectionCard(accentColor = DevColors.TelemetryCyan, title = "Suite Widget Presets", subtitle = "Real telemetry cards from Manager, PolyQon & Integrity", trailingBadge = "3 presets") {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.weight(1f).clip(CircleShape).background(DevColors.ForgeEmerald.copy(0.18f)).border(1.dp, DevColors.ForgeEmerald, CircleShape).oneUiPressScale().snappyClick {
                        widgetTitle = "Root & Integrity Pulse"
                        bgColor = 0xE60B121E.toInt(); bgAlpha = 0.92f; gradStart = 0xFF10B981.toInt(); gradEnd = 0xFF0EA5E9.toInt()
                        cornerRadius = 24f; textBoxStyle = "Badge & CTA"
                        layers.clear()
                        layers.addAll(listOf(
                            KustomLayer(id = "r1", name = "KSU Badge", type = KustomLayerType.TEXT, formula = "[L]KSU-NEXT · KNOX 0x0", xPercent = 0.24f, yPercent = 0.22f, fontSize = 11f, bold = true, bgAlpha = 0.22f),
                            KustomLayer(id = "r2", name = "Integrity Verdict", type = KustomLayerType.TEXT, formula = "[L]DEVICE · STRONG", xPercent = 0.46f, yPercent = 0.52f, fontSize = 22f, bold = true, bgAlpha = 0f),
                            KustomLayer(id = "r3", name = "Modules & SELinux", type = KustomLayerType.TEXT, formula = "[L]12 Modules · SELinux Enforcing", xPercent = 0.46f, yPercent = 0.80f, fontSize = 12f, bold = false, bgAlpha = 0f)
                        ))
                        selectedId = "r2"
                    }.padding(vertical = 7.dp), contentAlignment = Alignment.Center) {
                        Text("Root Pulse", color = DevColors.ForgeEmerald, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    Box(Modifier.weight(1f).clip(CircleShape).background(DevColors.SignalPurple.copy(0.18f)).border(1.dp, DevColors.SignalPurple, CircleShape).oneUiPressScale().snappyClick {
                        widgetTitle = "PolyQon Hook Monitor"
                        bgColor = 0xE6110D22.toInt(); bgAlpha = 0.92f; gradStart = 0xFF8550E4.toInt(); gradEnd = 0xFFEC4899.toInt()
                        cornerRadius = 24f; textBoxStyle = "Badge & CTA"
                        layers.clear()
                        layers.addAll(listOf(
                            KustomLayer(id = "p1", name = "Framework Badge", type = KustomLayerType.TEXT, formula = "[L]LSPOSED · VECTOR", xPercent = 0.24f, yPercent = 0.22f, fontSize = 11f, bold = true, bgAlpha = 0.22f),
                            KustomLayer(id = "p2", name = "Active Scopes", type = KustomLayerType.TEXT, formula = "[L]7 Active Scopes", xPercent = 0.46f, yPercent = 0.52f, fontSize = 22f, bold = true, bgAlpha = 0f),
                            KustomLayer(id = "p3", name = "Hooked Targets", type = KustomLayerType.TEXT, formula = "[L]SystemUI · Settings · AOD · Home", xPercent = 0.46f, yPercent = 0.80f, fontSize = 11.5f, bold = false, bgAlpha = 0f)
                        ))
                        selectedId = "p2"
                    }.padding(vertical = 7.dp), contentAlignment = Alignment.Center) {
                        Text("PolyQon", color = Color(0xFFC4B5FD), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    Box(Modifier.weight(1f).clip(CircleShape).background(DevColors.TelemetryCyan.copy(0.18f)).border(1.dp, DevColors.TelemetryCyan, CircleShape).oneUiPressScale().snappyClick {
                        widgetTitle = "Play Integrity & Keybox"
                        bgColor = 0xE609131E.toInt(); bgAlpha = 0.92f; gradStart = 0xFF22D3EE.toInt(); gradEnd = 0xFF6366F1.toInt()
                        cornerRadius = 24f; textBoxStyle = "Badge & CTA"
                        layers.clear()
                        layers.addAll(listOf(
                            KustomLayer(id = "m1", name = "Integrity Badge", type = KustomLayerType.TEXT, formula = "TRICKY STORE · YURIKEY", xPercent = 0.26f, yPercent = 0.22f, fontSize = 11f, bold = true, bgAlpha = 0.22f),
                            KustomLayer(id = "m2", name = "Battery & Thermal", type = KustomLayerType.TEXT, formula = "[L]\${ub(charge)}% · \${ub(temp)}°C", xPercent = 0.46f, yPercent = 0.52f, fontSize = 22f, bold = true, bgAlpha = 0f),
                            KustomLayer(id = "m3", name = "Bridge & Modules", type = KustomLayerType.TEXT, formula = "Valid Keybox · Bootloader Locked", xPercent = 0.46f, yPercent = 0.80f, fontSize = 11.5f, bold = false, bgAlpha = 0f)
                        ))
                        selectedId = "m2"
                    }.padding(vertical = 7.dp), contentAlignment = Alignment.Center) {
                        Text("Integrity", color = DevColors.TelemetryCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
                }
                WorkspaceSectionCard(accentColor = DevColors.BuilderAmber, title = "Layers & Elements", subtitle = "Tap any slot to reorder, show/hide, or edit text", trailingBadge = "${layers.size} layers") {
                layers.forEachIndexed { idx, lyr ->
                    val isActiveLayer = lyr.id == selectedId
                    Column(
                        Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isActiveLayer) DevColors.BuilderAmber.copy(0.16f) else DevColors.CardElevated)
                            .border(1.dp, if (isActiveLayer) DevColors.BuilderAmber else DevColors.BorderSubtle, RoundedCornerShape(12.dp))
                            .oneUiPressScale()
                            .snappyClick { selectedId = lyr.id }
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "${idx + 1}. ${lyr.name}${if (isActiveLayer) " · EDITING" else ""}",
                                color = if (isActiveLayer) DevColors.BuilderAmber else DevColors.TextPrimary,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                if (lyr.visible) "Visible" else "Hidden",
                                color = if (lyr.visible) DevColors.ForgeEmerald else DevColors.AlertRose,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        if (isActiveLayer) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Box(
                                    Modifier.weight(1f).clip(CircleShape)
                                        .background(DevColors.BgVoid)
                                        .border(1.dp, DevColors.BorderSubtle, CircleShape)
                                        .snappyClick {
                                            if (idx > 0) {
                                                val item = layers.removeAt(idx)
                                                layers.add(idx - 1, item)
                                            }
                                        }.padding(vertical = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("Move Up", color = DevColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                }
                                Box(
                                    Modifier.weight(1f).clip(CircleShape)
                                        .background(DevColors.BgVoid)
                                        .border(1.dp, DevColors.BorderSubtle, CircleShape)
                                        .snappyClick {
                                            if (idx < layers.lastIndex) {
                                                val item = layers.removeAt(idx)
                                                layers.add(idx + 1, item)
                                            }
                                        }.padding(vertical = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("Move Down", color = DevColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                }
                                Box(
                                    Modifier.weight(1f).clip(CircleShape)
                                        .background(if (lyr.visible) DevColors.AlertRose.copy(0.16f) else DevColors.ForgeEmerald.copy(0.16f))
                                        .border(1.dp, if (lyr.visible) DevColors.AlertRose else DevColors.ForgeEmerald, CircleShape)
                                        .snappyClick {
                                            layers[idx] = lyr.copy(visible = !lyr.visible)
                                        }.padding(vertical = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(if (lyr.visible) "Hide Layer" else "Show Layer", color = if (lyr.visible) DevColors.AlertRose else DevColors.ForgeEmerald, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
                val editingIdx = layers.indexOfFirst { it.id == selectedId }.takeIf { it >= 0 } ?: 0
                val editingLayer = layers.getOrNull(editingIdx)
                if (editingLayer != null) {
                    OutlinedTextField(
                        value = editingLayer.formula,
                        onValueChange = { layers[editingIdx] = editingLayer.copy(formula = it) },
                        label = { Text("Override ${editingLayer.name} Text / Formula") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            }
            1 -> WorkspaceSectionCard(accentColor = DevColors.SignalPurple, title = "Suite Palettes · Style & Colours", subtitle = "Card gradient presets, surface colour, corner & opacity") {
                Text("PolyQon Theme Swatches", color = DevColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                val suitePals = listOf(
                    Triple("Orbit Ice", 0xFF0E1525.toInt(), 0xFF6C8CFF.toInt()),
                    Triple("Obsidian", 0xFF0B0F17.toInt(), 0xFF10B981.toInt()),
                    Triple("Paper", 0xFF1C1A15.toInt(), 0xFFA5B4FC.toInt()),
                    Triple("Phosphor", 0xFF09160E.toInt(), 0xFF22C55E.toInt()),
                    Triple("Sakura", 0xFF1E101B.toInt(), 0xFFF472B6.toInt()),
                    Triple("Abyss", 0xFF0B1824.toInt(), 0xFF38BDF8.toInt())
                )
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    suitePals.forEach { (pName, surfHex, accHex) ->
                        Box(
                            Modifier.clip(CircleShape).background(Color(surfHex)).border(1.dp, Color(accHex), CircleShape)
                                .oneUiPressScale().snappyClick { bgColor = surfHex; borderColor = accHex; gradStart = accHex }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) { Text(pName, color = Color(accHex), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) }
                    }
                }
                Box(Modifier.fillMaxWidth().clip(CircleShape).background(DevColors.SignalPurple.copy(0.20f)).border(1.dp, DevColors.SignalPurple, CircleShape).oneUiPressScale().snappyClick {
                    val extracted = OneUiCompatibility.extractWallpaperPalette(context)
                    bgColor = extracted.fillDarkHex
                    gradStart = extracted.primaryHex
                    gradEnd = extracted.secondaryHex
                    borderColor = extracted.primaryHex
                    bgAlpha = 0.88f
                    statusMsg = "Matched ${extracted.sourceLabel}"
                    if (extracted.needsPermission) showWidgetWallPermDialog = true
                }.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                    Text("Match Active Wallpaper & One UI Accent", color = androidx.compose.ui.graphics.Color(0xFFC4B5FD), fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                }
                var wlSwatchTarget by remember { mutableStateOf("All") }
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Text("Apply Colours & Themes To", color = DevColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text(wlSwatchTarget, color = DevColors.TelemetryCyan, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Fill", "Outline", "Text", "All").forEach { tgt ->
                        val sel = wlSwatchTarget == tgt
                        Box(Modifier.weight(1f).clip(CircleShape).background(if (sel) DevColors.TelemetryCyan.copy(0.20f) else DevColors.BgVoid).border(1.dp, if (sel) DevColors.TelemetryCyan else DevColors.BorderSubtle, CircleShape).oneUiPressScale().snappyClick { wlSwatchTarget = tgt }.padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                            Text(tgt, color = if (sel) DevColors.TelemetryCyan else DevColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                }
                WidgetEngine.polyqonThemes.chunked(2).forEach { pair ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { th ->
                            val sel = gradStart == th.startHex && gradEnd == th.endHex
                            Box(
                                Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                                    .background(Brush.horizontalGradient(listOf(Color(th.startHex), Color(th.endHex))))
                                    .border(if (sel) 2.dp else 1.dp, if (sel) Color.White else Color.White.copy(0.24f), RoundedCornerShape(12.dp))
                                    .oneUiPressScale()
                                .snappyClick {
                                        if (wlSwatchTarget in listOf("Fill", "All")) {
                                            bgColor = th.surfaceHex; gradStart = th.startHex; gradEnd = th.endHex
                                            cornerRadius = th.defaultRadius; bgAlpha = th.defaultAlpha
                                            gradientMode = WidgetEngine.WidgetGradientMode.FULL_GRADIENT
                                        }
                                        if (wlSwatchTarget in listOf("Outline", "All")) { borderColor = th.startHex }
                                        if (wlSwatchTarget in listOf("Text", "All")) {
                                            for (i in layers.indices) layers[i] = layers[i].copy(colorHex = if (wlSwatchTarget == "All") 0xFFF8FAFC.toInt() else th.startHex)
                                        }
                                    }.padding(vertical = 9.dp, horizontal = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(th.name, color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                        }
                    }
                }
                Text("All-Layer Text Colour & Auto-Contrast", color = DevColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    listOf("Auto" to 0, "White" to 0xFFF8FAFC.toInt(), "Cyan" to 0xFF38BDF8.toInt(), "Mint" to 0xFF34D399.toInt(), "Amber" to 0xFFFBBF24.toInt(), "Violet" to 0xFFC4B5FD.toInt(), "Dark" to 0xFF090D16.toInt()).forEach { (tLbl, tHex) ->
                        Box(Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).background(if (tHex == 0) DevColors.TelemetryCyan.copy(0.16f) else Color(tHex).copy(0.22f)).border(1.dp, if (tHex == 0) DevColors.TelemetryCyan else DevColors.BorderSubtle, RoundedCornerShape(8.dp)).oneUiPressScale().snappyClick {
                            val lum = (0.299 * android.graphics.Color.red(gradStart) + 0.587 * android.graphics.Color.green(gradStart) + 0.114 * android.graphics.Color.blue(gradStart))
                            val resolved = if (tHex == 0) (if (lum > 145.0) 0xFF090D16.toInt() else 0xFFF8FAFC.toInt()) else tHex
                            for (i in layers.indices) layers[i] = layers[i].copy(colorHex = resolved)
                        }.padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                            Text(tLbl, color = if (tHex == 0) DevColors.TelemetryCyan else if (tHex == 0xFF090D16.toInt()) Color(0xFFCBD5E1) else Color(tHex), fontSize = 9.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val gradOn = gradientMode != WidgetEngine.WidgetGradientMode.SOLID
                    Box(
                        Modifier.weight(1f).clip(CircleShape)
                            .background(if (gradOn) DevColors.TelemetryCyan.copy(0.18f) else DevColors.BgVoid)
                            .border(1.dp, if (gradOn) DevColors.TelemetryCyan else DevColors.BorderSubtle, CircleShape)
                            .oneUiPressScale()
                                .snappyClick {
                                gradientMode = if (gradOn) WidgetEngine.WidgetGradientMode.SOLID else WidgetEngine.WidgetGradientMode.FULL_GRADIENT
                            }.padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(if (gradOn) "Gradient on" else "Gradient off", color = if (gradOn) DevColors.TelemetryCyan else DevColors.TextSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Box(
                        Modifier.weight(1f).clip(CircleShape)
                            .background(if (cardGradientReverse) DevColors.SignalPurple.copy(0.20f) else DevColors.BgVoid)
                            .border(1.dp, if (cardGradientReverse) DevColors.SignalPurple else DevColors.BorderSubtle, CircleShape)
                            .oneUiPressScale()
                                .snappyClick { cardGradientReverse = !cardGradientReverse }.padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Reverse", color = if (cardGradientReverse) Color(0xFFC4B5FD) else DevColors.TextSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                StandardColourPalette("Widget Surface Fill Swatch", bgColor) { hex -> bgColor = hex; gradStart = hex }
                StandardColourPalette("Widget Outline & Gradient End Swatch", borderColor) { hex -> borderColor = hex; gradEnd = hex }
                var wlCardShape by remember { mutableStateOf("Squircle") }
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                    Text("Widget Outer Shape", color = DevColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text(wlCardShape, color = DevColors.TelemetryCyan, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                listOf("Squircle", "Pill", "Leaf", "Scallop", "Blob", "Rounded").chunked(3).forEach { rowShapes ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        rowShapes.forEach { shp ->
                            val sel = wlCardShape == shp
                            Box(Modifier.weight(1f).clip(CircleShape).background(if (sel) DevColors.TelemetryCyan.copy(0.18f) else DevColors.BgVoid).border(1.dp, if (sel) DevColors.TelemetryCyan else DevColors.BorderSubtle, CircleShape).oneUiPressScale().snappyClick {
                                wlCardShape = shp
                                cornerRadius = when (shp) { "Pill" -> 48f; "Sharp" -> 4f; "Rounded" -> 14f; else -> 24f }
                                boxShapeMode = if (shp == "Sharp") "Sharp" else if (shp == "Pill") "Pill" else "Squircle"
                                for (i in layers.indices) {
                                    val l = layers[i]
                                    val adaptedX = when {
                                        shp == "Pill" && l.yPercent in 0.34f..0.66f -> 0.50f
                                        shp == "Pill" -> l.xPercent.coerceIn(0.28f, 0.72f)
                                        shp == "Sharp" -> l.xPercent.coerceIn(0.10f, 0.90f)
                                        else -> l.xPercent.coerceIn(0.14f, 0.86f)
                                    }
                                    layers[i] = l.copy(xPercent = adaptedX)
                                }
                            }.padding(horizontal = 10.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
                                Text(shp, color = if (sel) DevColors.TelemetryCyan else DevColors.TextSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
                                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Content Display Style", color = DevColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    Text(widgetDisplayStyle, color = DevColors.TelemetryCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    listOf("Hero + Icon Well", "Pill + Circle", "Telemetry List", "Quick Dock", "Editorial Card").chunked(3).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            row.forEach { ds ->
                                val act = widgetDisplayStyle == ds
                                Box(
                                    Modifier
                                        .weight(1f)
                                        .height(32.dp)
                                        .clip(CircleShape)
                                        .background(if (act) DevColors.TelemetryCyan.copy(0.18f) else DevColors.CardElevated)
                                        .border(if (act) 1.2.dp else 1.dp, if (act) DevColors.TelemetryCyan else DevColors.BorderSubtle, CircleShape)
                                        .oneUiPressScale()
                                        .snappyClick {
                                            widgetDisplayStyle = ds
                                            val g = when (ds) { "Pill + Circle" -> "2x1"; "Telemetry List" -> "3x2"; "Quick Dock" -> "4x1"; "Editorial Card" -> "2x2"; else -> "4x2" }
                                            gridSize = g; autoAlignLayersForGrid(g); statusMsg = "One UI '$ds' ($g)"
                                        }
                                        .padding(horizontal = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(ds, color = if (act) DevColors.TelemetryCyan else DevColors.TextSecondary, fontSize = 10.sp, fontWeight = if (act) FontWeight.Bold else FontWeight.Medium, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Leading Icon Badge", color = DevColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    Text(widgetBadgeIcon, color = DevColors.TelemetryCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Bolt" to "⚡", "Shield" to "🛡", "Cpu" to "⚙", "Layers" to "❖", "Terminal" to ">_").forEach { (ic, gl) ->
                        val act = widgetBadgeIcon == ic
                        Box(
                            Modifier
                                .weight(1f)
                                .height(34.dp)
                                .clip(CircleShape)
                                .background(if (act) DevColors.TelemetryCyan.copy(0.18f) else DevColors.CardElevated)
                                .border(if (act) 1.2.dp else 1.dp, if (act) DevColors.TelemetryCyan else DevColors.BorderSubtle, CircleShape)
                                .oneUiPressScale()
                                .snappyClick { widgetBadgeIcon = ic }
                                .padding(horizontal = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("$gl $ic", color = if (act) DevColors.TelemetryCyan else DevColors.TextSecondary, fontSize = 9.5.sp, fontWeight = if (act) FontWeight.Bold else FontWeight.Medium, maxLines = 1, softWrap = false, overflow = TextOverflow.Clip)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Card Corner Radius", color = DevColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text("${cornerRadius.toInt()}dp", color = DevColors.TextSecondary, fontSize = 12.sp)
                }
                Slider(value = cornerRadius, onValueChange = { cornerRadius = it }, valueRange = 0f..36f)
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                    Text("Card Background Opacity", color = DevColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text("${(bgAlpha * 100).toInt()}%", color = DevColors.TextSecondary, fontSize = 12.sp)
                }
                Slider(value = bgAlpha, onValueChange = { bgAlpha = it }, valueRange = 0.1f..1f)
            }
            else -> WorkspaceSectionCard(accentColor = DevColors.ForgeEmerald, title = "Grid & Pin", subtitle = "Sync widget to One UI Home or export .kwgt") {
                var exportStatus by remember { mutableStateOf("Ready to apply or export") }
                val grids = listOf("2x2", "3x2", "4x1", "4x2", "5x2")

                Text("One UI 7+ Widget Grid", color = DevColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                var saveMode by remember { mutableStateOf<String?>(null) }
                var saveName by remember { mutableStateOf("") }
                if (saveMode != null) {
                    androidx.compose.material3.AlertDialog(
                        onDismissRequest = { saveMode = null },
                        title = { Text(if (saveMode == "kwgt") "Name KWGT Export" else "Name Unbolt Widget (.ubw)", fontWeight = FontWeight.Bold) },
                        text = { androidx.compose.material3.OutlinedTextField(value = saveName, onValueChange = { saveName = it }, singleLine = true, label = { Text("Widget name") }) },
                        confirmButton = {
                            androidx.compose.material3.TextButton(onClick = {
                                val base = saveName.trim().replace(Regex("[^A-Za-z0-9_-]"), "_").ifEmpty { "unbolt_${gridSize.replace('x', '_')}" }
                                val dl = android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS)
                                val lArr = org.json.JSONArray().apply {
                                    layers.forEach { l ->
                                        put(org.json.JSONObject().put("id", l.id).put("name", l.name).put("type", l.type.name).put("formula", l.formula).put("xPercent", l.xPercent.toDouble()).put("yPercent", l.yPercent.toDouble()).put("widthPercent", l.widthPercent.toDouble()).put("heightDp", l.heightDp.toDouble()).put("fontSize", l.fontSize.toDouble()).put("bold", l.bold).put("colorHex", l.colorHex).put("bgAlpha", l.bgAlpha.toDouble()).put("cornerRadius", l.cornerRadius.toDouble()).put("progressValue", l.progressValue.toDouble()).put("visible", l.visible))
                                    }
                                }
                                if (saveMode == "kwgt") {
                                    val f = java.io.File(java.io.File(dl, "UnboltWidgets").apply { mkdirs() }, "$base.kwgt")
                                    f.writeText(org.json.JSONObject().put("title", saveName).put("grid", gridSize).put("corner_radius", cornerRadius).put("opacity", bgAlpha).toString(2))
                                    context.packageManager.getLaunchIntentForPackage("org.kustom.widget")?.let { it.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK); context.startActivity(it) }
                                    exportStatus = "Exported ${f.name}"
                                } else {
                                    val f = java.io.File(java.io.File(dl, "UnboltWidgets").apply { mkdirs() }, "$base.ubw")
                                    f.writeText(org.json.JSONObject().put("format", "unbolt.widget.v1").put("title", saveName.trim().ifEmpty { widgetTitle }).put("grid", gridSize).put("cornerRadius", cornerRadius).put("bgAlpha", bgAlpha).put("bgColor", bgColor).put("borderColor", borderColor).put("gradStart", gradStart).put("gradEnd", gradEnd).put("layersJson", lArr.toString()).toString(2))
                                    exportStatus = "Saved ${f.name}"
                                }
                                android.widget.Toast.makeText(context, exportStatus, android.widget.Toast.LENGTH_SHORT).show()
                                saveMode = null
                            }) { Text("Save") }
                        },
                        dismissButton = { androidx.compose.material3.TextButton(onClick = { saveMode = null }) { Text("Cancel") } }
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("2x2", "3x2", "4x1", "4x2", "5x2").forEach { g ->
                        val activeGrid = gridSize == g
                        Box(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(if (activeGrid) DevColors.TelemetryCyan.copy(0.20f) else DevColors.CardElevated).border(1.dp, if (activeGrid) DevColors.TelemetryCyan else DevColors.BorderSubtle, RoundedCornerShape(10.dp)).oneUiPressScale().snappyClick { gridSize = g; autoAlignLayersForGrid(g); exportStatus = "Grid & text aligned to $g" }.padding(vertical = 7.dp), contentAlignment = Alignment.Center) {
                            Text(g, color = if (activeGrid) DevColors.TelemetryCyan else DevColors.TextSecondary, fontSize = 11.sp, fontWeight = if (activeGrid) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
                        }
                    }
                }
                val activeWlWidgets = remember(exportStatus) { UnboltNativeWidget.getActiveWidgetIds(context) }
                val inferredShape = when { cornerRadius >= 40f -> "Pill"; cornerRadius <= 6f -> "Sharp"; cornerRadius <= 16f -> "Rounded"; else -> "Squircle" }
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(DevColors.ForgeEmerald.copy(0.20f)).border(1.dp, DevColors.ForgeEmerald, RoundedCornerShape(12.dp)).oneUiPressScale().snappyClick {
                    runCatching {
                        UnboltNativeWidget.saveStudioState(context, widgetTitle, gridSize, bgColor, bgAlpha, borderColor, cornerRadius, gradientMode.name, (if (cardGradientReverse) gradEnd else gradStart), (if (cardGradientReverse) gradStart else gradEnd), buildSyncedExportLayers(), if (textBoxStyle == "Solid Colour") "Solid Colour:${boxSolidFillHex}" else textBoxStyle, boxOutlineMode, boxShapeMode, boxPaddingMode, textFontStyle, gradientAngle = cardGradientAngle, outlineGradStart = if (cardGradientReverse) gradEnd else gradStart, outlineGradEnd = if (cardGradientReverse) gradStart else gradEnd, outlineWidthDp = if (cardBorderAlpha <= 0.02f) 0f else 1.8f, cardShape = inferredShape)
                        exportStatus = UnboltNativeWidget.pinToHomeScreen(context, gridSize)
                        android.widget.Toast.makeText(context, exportStatus, android.widget.Toast.LENGTH_SHORT).show()
                    }.onFailure { exportStatus = "Apply error: ${it.message}" }
                }.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                    Text("Pin New Widget to Home", color = DevColors.ForgeEmerald, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                if (activeWlWidgets.isNotEmpty()) {
                    Text("Active Home Widgets (Tap to Update Individually)", color = DevColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    activeWlWidgets.forEach { (wId, wLabel) ->
                        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(DevColors.BgVoid).border(1.dp, DevColors.TelemetryCyan.copy(0.55f), RoundedCornerShape(10.dp)).oneUiPressScale().snappyClick {
                            runCatching {
                                UnboltNativeWidget.saveStudioState(context, widgetTitle, gridSize, bgColor, bgAlpha, borderColor, cornerRadius, gradientMode.name, (if (cardGradientReverse) gradEnd else gradStart), (if (cardGradientReverse) gradStart else gradEnd), buildSyncedExportLayers(), if (textBoxStyle == "Solid Colour") "Solid Colour:${boxSolidFillHex}" else textBoxStyle, boxOutlineMode, boxShapeMode, boxPaddingMode, textFontStyle, gradientAngle = cardGradientAngle, outlineGradStart = if (cardGradientReverse) gradEnd else gradStart, outlineGradEnd = if (cardGradientReverse) gradStart else gradEnd, outlineWidthDp = if (cardBorderAlpha <= 0.02f) 0f else 1.8f, cardShape = inferredShape, targetWidgetId = wId)
                                exportStatus = "Updated $wLabel"
                                android.widget.Toast.makeText(context, exportStatus, android.widget.Toast.LENGTH_SHORT).show()
                            }.onFailure { exportStatus = "Update error: ${it.message}" }
                        }.padding(horizontal = 12.dp, vertical = 8.dp)) {
                            Text("Update → $wLabel", color = DevColors.TelemetryCyan, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(DevColors.TelemetryCyan.copy(0.16f)).border(1.dp, DevColors.TelemetryCyan, RoundedCornerShape(10.dp)).oneUiPressScale().snappyClick { saveName = "${widgetTitle.replace(' ', '_')}_${gridSize.replace('x', '_')}"; saveMode = "json" }.padding(vertical = 9.dp), contentAlignment = Alignment.Center) {
                        Text("Download / Save", color = DevColors.TelemetryCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                    Box(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(DevColors.BuilderAmber.copy(0.18f)).border(1.dp, DevColors.BuilderAmber, RoundedCornerShape(10.dp)).oneUiPressScale().snappyClick {
                        val hubDir = java.io.File(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS), "UnboltCommunityHub").also { it.mkdirs() }
                        val bundle = java.io.File(hubDir, "community_widget_${gridSize.replace('x', '_')}.ubpack.json")
                        val arr = org.json.JSONArray().apply { layers.forEach { l -> put(org.json.JSONObject().put("id", l.id).put("name", l.name).put("formula", l.formula)) } }
                        val manifest = org.json.JSONObject().put("format", "unbolt.community.widget.v1").put("title", widgetTitle).put("grid", gridSize).put("cornerRadius", cornerRadius).put("bgAlpha", bgAlpha).put("layers", arr)
                        bundle.writeText(manifest.toString(2))
                        context.startActivity(android.content.Intent.createChooser(android.content.Intent(android.content.Intent.ACTION_SEND).setType("application/json").putExtra(android.content.Intent.EXTRA_TEXT, manifest.toString(2)), "Share to Community Hub").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                        exportStatus = "Exported Community Hub pack"
                    }.padding(vertical = 9.dp), contentAlignment = Alignment.Center) {
                        Text("Share Hub Pack", color = DevColors.BuilderAmber, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(DevColors.SignalPurple.copy(0.20f)).border(1.dp, DevColors.SignalPurple, RoundedCornerShape(12.dp)).oneUiPressScale().snappyClick { saveName = "${widgetTitle.replace(' ', '_')}_${gridSize.replace('x', '_')}"; saveMode = "kwgt" }.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                    Text("Convert to .kwgt / Open in KWGT", color = androidx.compose.ui.graphics.Color(0xFFC4B5FD), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                Text(exportStatus, color = DevColors.TextSecondary, fontSize = 11.sp)
            }
        }
    }
}


    if (showGuide) {
        val guideItem = wGuide[guideStep.coerceIn(0, wGuide.lastIndex)]
        AlertDialog(
            onDismissRequest = { showGuide = false },
            containerColor = Color(0xFF0B0F1A),
            title = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("${guideStep + 1} OF ${wGuide.size}", color = DevColors.TelemetryCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Text(guideItem.first, color = DevColors.TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                }
            },
            text = { Text(guideItem.second, color = DevColors.TextSecondary, fontSize = 13.sp) },
            dismissButton = { TextButton(onClick = { showGuide = false }) { Text("Close", color = DevColors.TextSecondary) } },
            confirmButton = { Button(onClick = { if (guideStep < wGuide.lastIndex) guideStep++ else showGuide = false }) { Text(if (guideStep < wGuide.lastIndex) "Next" else "Done") } }
        )
    }
    if (showWidgetWallPermDialog) {
        AlertDialog(
            onDismissRequest = { showWidgetWallPermDialog = false },
            containerColor = DevColors.CardSurface,
            title = { Text("Allow Wallpaper Colour Access", color = DevColors.TextPrimary, fontWeight = FontWeight.Bold) },
            text = { Text("To extract the full high-precision colour palette from your active Samsung One UI wallpaper across One UI 5.1–9, allow Photos & Media access.", color = DevColors.TextSecondary, fontSize = 13.sp) },
            confirmButton = {
                TextButton(onClick = {
                    showWidgetWallPermDialog = false
                    val perm = if (android.os.Build.VERSION.SDK_INT >= 33) android.Manifest.permission.READ_MEDIA_IMAGES else android.Manifest.permission.READ_EXTERNAL_STORAGE
                    widgetWallPermLauncher.launch(perm)
                }) { Text("Allow Access", color = DevColors.TelemetryCyan, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showWidgetWallPermDialog = false }) { Text("Keep Dynamic Accent", color = DevColors.TextSecondary) }
            }
        )
    }
}
