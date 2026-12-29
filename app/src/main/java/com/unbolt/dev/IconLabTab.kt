package com.unbolt.dev

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.blur
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import java.io.File
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*

private data class SuiteAppIcon(
    val label: String, val repo: String, val accent: Color, val accentInt: Int,
    val baseGlyph: String, val badgeGlyph: String, val key: String
)

private val SuiteApps = listOf(
    SuiteAppIcon("Hub", "unbolt-hub", Color(0xFF10B981), 0xFF10B981.toInt(), "App Emblem", "None", "hub"),
    SuiteAppIcon("Manager", "unbolt-manager", Color(0xFFF59E0B), 0xFFF59E0B.toInt(), "App Emblem", "None", "manager"),
    SuiteAppIcon("Home", "unbolt-home", Color(0xFF38BDF8), 0xFF38BDF8.toInt(), "App Emblem", "None", "home"),
    SuiteAppIcon("PolyQon", "polyqon", Color(0xFF8550E4), 0xFF8550E4.toInt(), "App Emblem", "None", "polyqon"),
    SuiteAppIcon("Debug", "unbolt-debug", Color(0xFF22D3EE), 0xFF22D3EE.toInt(), "App Emblem", "None", "debug"),
    SuiteAppIcon("Dev", "unbolt-dev", Color(0xFF10B981), 0xFF10B981.toInt(), "App Emblem", "None", "dev"),
    SuiteAppIcon("Unpaq", "unbolt-unpaq", Color(0xFF2DD4BF), 0xFF2DD4BF.toInt(), "App Emblem", "None", "unpaq")
)

private data class IconGradientTheme(val name: String, val startHex: Int, val endHex: Int)

private val IconGradThemes = listOf(
    IconGradientTheme("Ultra Violet", 0xFF8550E4.toInt(), 0xFFEC4899.toInt()),
    IconGradientTheme("Deep Ocean", 0xFF0284C7.toInt(), 0xFF10B981.toInt()),
    IconGradientTheme("Hyper Lime", 0xFF84CC16.toInt(), 0xFF10B981.toInt()),
    IconGradientTheme("One UI Cobalt", 0xFF3B82F6.toInt(), 0xFF38BDF8.toInt()),
    IconGradientTheme("Samsung Mint", 0xFF10B981.toInt(), 0xFF2DD4BF.toInt()),
    IconGradientTheme("Galaxy Violet", 0xFF8B5CF6.toInt(), 0xFFC084FC.toInt()),
    IconGradientTheme("Titanium Amber", 0xFFF59E0B.toInt(), 0xFFFBBF24.toInt()),
    IconGradientTheme("Sakura Coral", 0xFFF43F5E.toInt(), 0xFFFB7185.toInt())
)

@Composable
@Suppress("ProduceStateDoesNotAssignValue")
fun IconLabTab(runRoot: (String) -> String) {
    var exportSizePx by remember { mutableIntStateOf(2048) }
    var iconName by remember { mutableStateOf("Unbolt Hub") }
    var targetRepo by remember { mutableStateOf("unbolt-hub") }
    var baseGlyph by remember { mutableStateOf("App Emblem") }
    var badgeGlyph by remember { mutableStateOf("None") }
    var maskShape by remember { mutableStateOf("Squircle") }
    var bgHex by remember { mutableIntStateOf(0xFF071712.toInt()) }
    var glyphScale by remember { mutableFloatStateOf(0.90f) }
    var strokeWidth by remember { mutableFloatStateOf(3.0f) }
    var glowRadius by remember { mutableFloatStateOf(12f) }
    var showGrid by remember { mutableStateOf(false) }
    var showSafeZone by remember { mutableStateOf(false) }
    var showBorder by remember { mutableStateOf(true) }
    var iconAccent by remember { mutableIntStateOf(0xFF10B981.toInt()) }
    var iconAccentEnd by remember { mutableIntStateOf(0xFF38BDF8.toInt()) }
    var gradientMode by remember { mutableStateOf("Fill + Outline") }
    var gradientAngle by remember { mutableFloatStateOf(135f) }
    var activeTheme by remember { mutableStateOf("Deep Ocean") }
    var styleMode by remember { mutableStateOf("Unbolt Default") }
    var selectedKey by remember { mutableStateOf("hub") }
    var iconStatus by remember { mutableStateOf("Synced with Unbolt Default · Exports PNG + Theme Park Pack") }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var iconWallOn by remember { mutableStateOf(false) }
    var iconWallBlur by remember { mutableFloatStateOf(8f) }
    var iconSectionTab by remember { mutableIntStateOf(0) }
    var showWallPermDialog by remember { mutableStateOf(false) }
    var wallpaperSuggestions by remember { mutableStateOf(OneUiCompatibility.suggestLayerPalettes(context)) }
    val wallPermLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { granted ->
        val extracted = OneUiCompatibility.extractWallpaperPalette(context)
        wallpaperSuggestions = OneUiCompatibility.suggestLayerPalettes(context)
        val top = wallpaperSuggestions.first()
        bgHex = top.bgStart; iconAccent = top.rimStart; iconAccentEnd = top.rimEnd; showBorder = true; gradientMode = "Fill + Outline"
        iconStatus = if (granted) "Matched full wallpaper (${extracted.sourceLabel})" else "Applied One UI dynamic Monet tokens"
    }
    if (showWallPermDialog) {
        AlertDialog(
            onDismissRequest = { showWallPermDialog = false },
            containerColor = DevColors.CardSurface,
            title = { Text("Allow Wallpaper Colour Access", color = DevColors.TextPrimary, fontWeight = FontWeight.Bold) },
            text = { Text("To extract the full high-precision colour palette from your active Samsung One UI wallpaper (Cover & Unfolded) across One UI 5.1–9, allow Photos & Media access.", color = DevColors.TextSecondary, fontSize = 13.sp) },
            confirmButton = {
                TextButton(onClick = {
                    showWallPermDialog = false
                    val perm = if (android.os.Build.VERSION.SDK_INT >= 33) android.Manifest.permission.READ_MEDIA_IMAGES else android.Manifest.permission.READ_EXTERNAL_STORAGE
                    wallPermLauncher.launch(perm)
                }) { Text("Allow Access", color = DevColors.TelemetryCyan, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showWallPermDialog = false }) { Text("Keep Dynamic Accent", color = DevColors.TextSecondary) }
            }
        )
    }
    var selectedWallSuggestion by remember { mutableIntStateOf(0) }
    fun applySuggestionToLayer(sug: OneUiCompatibility.LayerPaletteSuggestion, layer: String) {
        when (layer) {
            "Background" -> { bgHex = sug.bgStart; iconAccentEnd = sug.bgEnd }
            "Rim" -> { iconAccent = sug.rimStart; iconAccentEnd = sug.rimEnd; showBorder = true }
            "Symbol" -> { iconAccent = sug.symbolColor; iconAccentEnd = sug.rimStart }
            "Badge" -> { iconAccentEnd = sug.badgeColor }
            else -> { bgHex = sug.bgStart; iconAccent = sug.rimStart; iconAccentEnd = sug.rimEnd; showBorder = true }
        }
        gradientMode = "Fill + Outline"
    }
    var activeIconLayer by remember { mutableStateOf("Symbol") }
    var iconWallBmp by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(iconWallOn) {
        iconWallBmp = if (iconWallOn) {
            withContext(Dispatchers.IO) {
                runCatching {
                    val tmp = "/data/local/tmp/unbolt_icon_wall.img"
                    val cmd = "rm -f $tmp; for f in /data/system/users/0/wallpaper_display_0/wallpaper /data/system/users/0/wallpaper /data/system/users/0/wallpaper_orig; do if [ -s \"\$f\" ]; then cp \"\$f\" $tmp && chmod 666 $tmp && break; fi; done"
                    runRoot(cmd)
                    val tf = File(tmp)
                    if (!tf.exists() || tf.length() == 0L) {
                        Runtime.getRuntime().exec(arrayOf("su", "-c", cmd)).waitFor()
                    }
                    if (tf.exists() && tf.length() > 0L) {
                        val out = File(context.cacheDir, "icon_wall_preview.img")
                        tf.inputStream().use { i -> out.outputStream().use { o -> i.copyTo(o) } }
                        val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = 4 }
                        android.graphics.BitmapFactory.decodeFile(out.absolutePath, opts)?.asImageBitmap()
                    } else null
                }.getOrNull()
            }
        } else null
    }

    val renderCfg = IconRenderConfig(
        appKey = selectedKey, styleMode = styleMode, maskShape = maskShape,
        bgHex = bgHex, accentHex = iconAccent, accentEndHex = iconAccentEnd,
        gradientMode = gradientMode, gradientAngle = gradientAngle,
        baseGlyph = baseGlyph, badgeGlyph = badgeGlyph,
        glyphScale = glyphScale, strokeWidth = strokeWidth, glowRadius = glowRadius,
        showGrid = showGrid, showBorder = showBorder
    )
    val previewBmp by produceState(
        initialValue = remember { BuilderLab.renderIconBitmap(512, bgHex, iconAccent, baseGlyph, badgeGlyph, showGrid, includeBg = true, squircleMask = true, cfg = renderCfg) },
        renderCfg
    ) {
        delay(45)
        value = withContext(Dispatchers.Default) {
            BuilderLab.renderIconBitmap(256, bgHex, iconAccent, baseGlyph, badgeGlyph, showGrid, includeBg = true, squircleMask = maskShape == "Squircle", cfg = renderCfg)
        }
    }

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                WorkspaceSectionCard(accentColor = DevColors.BuilderAmber) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("STUDIO · SUITE ICONS", color = DevColors.BuilderAmber, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                    Text("Suite Icon Designer", color = DevColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                }
                Text("7 apps · ${OneUiCompatibility.detectOneUiLabel()}", color = DevColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
            }
        }
        WorkspaceSectionCard(accentColor = DevColors.TelemetryCyan) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(Modifier.size(96.dp).clip(RoundedCornerShape(18.dp)).background(Color(0xFF070C14)).border(1.dp, DevColors.BorderSubtle, RoundedCornerShape(18.dp)), contentAlignment = Alignment.Center) {
                    val iwb = iconWallBmp
                    if (iwb != null) {
                        if (iconWallOn) {
                            if (iwb != null) {
                                Image(bitmap = iwb, contentDescription = "Wallpaper", contentScale = ContentScale.Crop, alpha = 0.88f, modifier = Modifier.fillMaxSize().blur(iconWallBlur.dp))
                            } else {
                                Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF1E103A), Color(0xFF0B192C), Color(0xFF102A24)))))
                            }
                        }
                        Box(Modifier.fillMaxSize().background(Color.Black.copy(0.22f)))
                    }
                    Image(bitmap = previewBmp.asImageBitmap(), contentDescription = "Icon Preview", modifier = Modifier.size(76.dp).clip(RoundedCornerShape(16.dp)).border(1.2.dp, Color(iconAccent).copy(0.55f), RoundedCornerShape(16.dp)))
                    if (styleMode == "Matrix") {
                        val accentCol = Color(iconAccent)
                        Canvas(Modifier.size(76.dp).clip(RoundedCornerShape(16.dp))) {
                            drawRect(
                                Brush.verticalGradient(
                                    listOf(
                                        accentCol.copy(alpha = 0.10f),
                                        Color(0xFF030B08).copy(alpha = 0.24f),
                                        Color.Transparent
                                    )
                                )
                            )
                            val glyphs = listOf("1", "0", "7", "A", "0", "F", "1", "X", "K", "0", "1", "9")
                            val cols = listOf(0.10f, 0.23f, 0.36f, 0.49f, 0.62f, 0.75f, 0.88f)
                            val paint = android.graphics.Paint().apply {
                                isAntiAlias = true
                                textAlign = android.graphics.Paint.Align.CENTER
                                typeface = android.graphics.Typeface.MONOSPACE
                                textSize = 7.2.sp.toPx()
                            }
                            val native = drawContext.canvas.nativeCanvas
                            cols.forEachIndexed { cIdx, xf ->
                                val x = size.width * xf
                                val headRow = (cIdx * 2 + 2) % 7
                                for (r in 0..6) {
                                    val y = size.height * (0.14f + r * 0.125f)
                                    val dist = kotlin.math.abs(r - headRow)
                                    val alpha = if (dist == 0) 0.72f else (0.48f - dist * 0.08f).coerceIn(0.11f, 0.48f)
                                    val ch = glyphs[(cIdx * 5 + r * 3) % glyphs.size]
                                    val tinted = if (dist == 0) androidx.compose.ui.graphics.lerp(accentCol, Color.White, 0.45f) else accentCol
                                    val base = tinted.copy(alpha = alpha)
                                    paint.color = android.graphics.Color.argb(
                                        (base.alpha * 255).toInt().coerceIn(0, 255),
                                        (base.red * 255).toInt().coerceIn(0, 255),
                                        (base.green * 255).toInt().coerceIn(0, 255),
                                        (base.blue * 255).toInt().coerceIn(0, 255)
                                    )
                                    native.drawText(ch, x, y, paint)
                                }
                            }
                        }
                    }
                    if (showGrid) Canvas(Modifier.size(76.dp)) {
                        val step = size.width / 4f
                        for (i in 1..3) {
                            drawLine(Color(0xFF38BDF8).copy(0.45f), Offset(step * i, 0f), Offset(step * i, size.height), 0.9.dp.toPx())
                            drawLine(Color(0xFF38BDF8).copy(0.45f), Offset(0f, step * i), Offset(size.width, step * i), 0.9.dp.toPx())
                        }
                        drawRect(Color(0xFF38BDF8).copy(0.35f), style = Stroke(1.dp.toPx()))
                    }
                    if (showSafeZone) Canvas(Modifier.size(76.dp)) { drawCircle(Color(0xFFFBBF24).copy(0.65f), radius = size.minDimension * 0.33f, style = Stroke(1.2.dp.toPx())) }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Live preview", color = DevColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Box(Modifier.clip(CircleShape).background(DevColors.TelemetryCyan.copy(0.16f)).padding(horizontal = 8.dp, vertical = 2.dp)) {
                            Text("PINNED", color = DevColors.TelemetryCyan, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    Text("$iconName · $styleMode", color = DevColors.TextSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    WorkspacePreviewFooter("${gradientMode.lowercase()} ·${maskShape.lowercase()} · ${(glyphScale * 100).toInt()}% ·${exportSizePx}px")
                }
            }
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(DevColors.BgVoid).border(1.dp, DevColors.BorderSubtle, RoundedCornerShape(12.dp)).padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf(512, 1024, 2048).forEach { sz ->
                    val sel = exportSizePx == sz
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(9.dp))
                            .background(if (sel) DevColors.TelemetryCyan.copy(0.18f) else Color.Transparent)
                            .oneUiPressScale()
                                .snappyClick { exportSizePx = sz }.padding(vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("${sz}px", color = if (sel) DevColors.TelemetryCyan else DevColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                        .background(if (iconWallOn) DevColors.ForgeEmerald.copy(0.18f) else DevColors.BgVoid)
                        .border(1.dp, if (iconWallOn) DevColors.ForgeEmerald else DevColors.BorderSubtle, RoundedCornerShape(10.dp))
                        .oneUiPressScale()
                                .snappyClick { iconWallOn = !iconWallOn }.padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(if (iconWallOn) "Wall: ON" else "Wallpaper", color = if (iconWallOn) DevColors.ForgeEmerald else DevColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
                if (iconWallOn) {
                    Box(
                        Modifier.weight(0.95f).clip(RoundedCornerShape(10.dp))
                            .background(DevColors.TelemetryCyan.copy(0.16f))
                            .border(1.dp, DevColors.TelemetryCyan, RoundedCornerShape(10.dp))
                            .oneUiPressScale()
                                .snappyClick { iconWallBlur = if (iconWallBlur < 6f) 10f else if (iconWallBlur < 14f) 18f else 0f }
                            .padding(vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Blur ${iconWallBlur.toInt()}dp", color = DevColors.TelemetryCyan, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                }
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                        .background(if (showGrid) DevColors.BuilderAmber.copy(0.16f) else DevColors.BgVoid)
                        .border(1.dp, if (showGrid) DevColors.BuilderAmber else DevColors.BorderSubtle, RoundedCornerShape(10.dp))
                        .oneUiPressScale()
                                .snappyClick { showGrid = !showGrid }.padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(if (showGrid) "Grid: ON" else "Grid: OFF", color = if (showGrid) DevColors.BuilderAmber else DevColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                        .background(if (showBorder) DevColors.SignalPurple.copy(0.18f) else DevColors.BgVoid)
                        .border(1.dp, if (showBorder) DevColors.SignalPurple else DevColors.BorderSubtle, RoundedCornerShape(10.dp))
                        .oneUiPressScale()
                                .snappyClick { showBorder = !showBorder }.padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(if (showBorder) "Rim: ON" else "Rim: OFF", color = if (showBorder) Color(0xFFA5B4FC) else DevColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
                Box(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(if (showSafeZone) Color(0xFFF43F5E).copy(0.18f) else DevColors.BgVoid).border(1.dp, if (showSafeZone) Color(0xFFF43F5E) else DevColors.BorderSubtle, RoundedCornerShape(10.dp)).oneUiPressScale().snappyClick { showSafeZone = !showSafeZone }.padding(vertical = 7.dp), contentAlignment = Alignment.Center) {
                    Text(if (showSafeZone) "Safe: ON" else "Safe Zone", color = if (showSafeZone) Color(0xFFFDA4AF) else DevColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            }
        }

        // Per-Layer Icon Customizer & Glow Control
        // Each row below is labelled with what it does: three identical pill rows in a
        // stack read as one confusing toolbar.
        Text("EDITING LAYER", color = DevColors.TextSecondary, fontSize = 9.5.sp, fontWeight = FontWeight.Bold,
            letterSpacing = 1.2.sp, modifier = Modifier.padding(start = 2.dp))
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(DevColors.CardSurface).border(1.dp, DevColors.BorderSubtle, RoundedCornerShape(12.dp)).padding(6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Background", "Rim", "Symbol", "Badge").forEach { lyr ->
                val sel = activeIconLayer == lyr
                Box(Modifier.weight(1f).clip(CircleShape).background(if (sel) DevColors.TelemetryCyan.copy(0.20f) else DevColors.BgVoid).border(1.dp, if (sel) DevColors.TelemetryCyan else DevColors.BorderSubtle, CircleShape).oneUiPressScale().snappyClick {
                    activeIconLayer = lyr
                    iconSectionTab = when (lyr) { "Background" -> 1; "Rim" -> 2; "Symbol" -> 1; else -> 0 }
                }.padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                    Text(lyr, color = if (sel) DevColors.TelemetryCyan else DevColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }
        Text("QUICK TOGGLES", color = DevColors.TextSecondary, fontSize = 9.5.sp, fontWeight = FontWeight.Bold,
            letterSpacing = 1.2.sp, modifier = Modifier.padding(start = 2.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.weight(1f).clip(CircleShape).background(if (glowRadius > 0.5f) DevColors.ForgeEmerald.copy(0.18f) else DevColors.BgVoid).border(1.dp, if (glowRadius > 0.5f) DevColors.ForgeEmerald else DevColors.BorderSubtle, CircleShape).oneUiPressScale().snappyClick { glowRadius = if (glowRadius > 0.5f) 0f else 12f }.padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                Text(if (glowRadius > 0.5f) "Symbol Glow: ON (${glowRadius.toInt()})" else "Symbol Glow: OFF", color = if (glowRadius > 0.5f) DevColors.ForgeEmerald else DevColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
            Box(Modifier.weight(1f).clip(CircleShape).background(DevColors.BgVoid).border(1.dp, DevColors.BorderSubtle, CircleShape).oneUiPressScale().snappyClick { bgHex = (iconAccent and 0x00FFFFFF) or (0x24 shl 24) }.padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                Text("Sync Card Fill to Accent", color = DevColors.TelemetryCyan, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        // Scrollable Style, Gradient, Inspector & Pack Controls
        Text("OPEN PANEL", color = DevColors.TextSecondary, fontSize = 9.5.sp, fontWeight = FontWeight.Bold,
            letterSpacing = 1.2.sp, modifier = Modifier.padding(start = 2.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            listOf("Presets", "Style", "Outline", "Export").forEachIndexed { idx, label ->
                val sel = iconSectionTab == idx
                Box(
                    Modifier.weight(1f).clip(CircleShape)
                        .background(if (sel) DevColors.BuilderAmber.copy(0.18f) else DevColors.BgVoid)
                        .border(1.dp, if (sel) DevColors.BuilderAmber else DevColors.BorderSubtle, CircleShape)
                        .oneUiPressScale()
                                .snappyClick { iconSectionTab = idx }.padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(label, color = if (sel) DevColors.BuilderAmber else DevColors.TextSecondary, fontSize = 11.sp, fontWeight = if (sel) FontWeight.Bold else FontWeight.SemiBold, maxLines = 1)
                }
            }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            WorkspaceSectionCard(accentColor = DevColors.BuilderAmber, title = "Suite Icon Styles", subtitle = "Mobile suite · 7 apps · live synced", trailingBadge = "11 presets") {
                val iconStyles = listOf("Unbolt Default", "Suite Grad", "One UI Glass", "Synthwave", "Neon Wire", "Retro 80s", "Trippy", "Classic", "Matrix", "Ghost Bolt", "Flat Pulse")
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    iconStyles.forEach { mode ->
                        val sel = styleMode == mode
                        Box(Modifier.clip(CircleShape).background(if (sel) DevColors.TelemetryCyan.copy(0.16f) else DevColors.BgVoid).border(1.dp, if (sel) DevColors.TelemetryCyan else DevColors.BorderSubtle, CircleShape).oneUiPressScale()
                                .snappyClick {
                            styleMode = mode
                            showGrid = mode in listOf("Neon Wire", "Suite Grad")
                            showBorder = mode !in listOf("Unbolt Default", "Flat Pulse")
                            glowRadius = if (mode in listOf("Synthwave", "Neon Wire", "Matrix", "Ghost Bolt")) 14f else if (mode in listOf("Classic", "Flat Pulse")) 0f else 8f
                            iconAccent = when (mode) {
                                "Matrix" -> 0xFF00FF66.toInt()
                                "Suite Grad" -> 0xFF10B981.toInt()
                                "One UI Glass" -> 0xFF38BDF8.toInt()
                                "Synthwave" -> 0xFFE879F9.toInt()
                                "Neon Wire" -> 0xFF22D3EE.toInt()
                                "Retro 80s" -> 0xFFF59E0B.toInt()
                                "Trippy" -> 0xFFA855F7.toInt()
                                "Classic" -> 0xFF3DDC84.toInt()
                                "Ghost Bolt" -> 0xFF7DD3FC.toInt()
                                "Flat Pulse" -> 0xFF14B8A6.toInt()
                                else -> when (selectedKey) { "manager" -> 0xFFF59E0B.toInt(); "home" -> 0xFF38BDF8.toInt(); "polyqon" -> 0xFFA855F7.toInt(); "debug" -> 0xFF22D3EE.toInt(); "unpaq" -> 0xFF2DD4BF.toInt(); else -> 0xFF10B981.toInt() }
                            }
                            bgHex = when (mode) {
                                "Matrix" -> 0xFF020906.toInt()
                                "Synthwave" -> 0xFF140724.toInt()
                                "Neon Wire" -> 0xFF04101C.toInt()
                                "Retro 80s" -> 0xFF1A0D06.toInt()
                                "Trippy" -> 0xFF120722.toInt()
                                "Ghost Bolt" -> 0xFF050B14.toInt()
                                "One UI Glass" -> 0xFF091526.toInt()
                                "Suite Grad" -> 0xFF051814.toInt()
                                "Flat Pulse" -> 0xFF0A1418.toInt()
                                else -> when (selectedKey) { "manager" -> 0xFF181007.toInt(); "home" -> 0xFF07131E.toInt(); "polyqon" -> 0xFF0A0A14.toInt(); "debug" -> 0xFF07131C.toInt(); "unpaq" -> 0xFF071518.toInt(); else -> 0xFF071712.toInt() }
                            }
                            iconStatus = "Applied $mode style"
                        }.padding(horizontal = 14.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
                            Text(mode, color = if (sel) DevColors.TelemetryCyan else DevColors.TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                    }
                }
                Text("Suite Palette", color = DevColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                val suitePals = listOf(
                    Triple("One UI Cobalt", 0xFF091326.toInt(), 0xFF3B82F6.toInt()),
                    Triple("Samsung Mint", 0xFF071915.toInt(), 0xFF10B981.toInt()),
                    Triple("Galaxy Violet", 0xFF130D24.toInt(), 0xFF8B5CF6.toInt()),
                    Triple("Bora Purple", 0xFF190E29.toInt(), 0xFFC084FC.toInt()),
                    Triple("Phantom Navy", 0xFF080F1E.toInt(), 0xFF38BDF8.toInt()),
                    Triple("Titanium Amber", 0xFF1A1308.toInt(), 0xFFF59E0B.toInt()),
                    Triple("Sakura Coral", 0xFF1F0D18.toInt(), 0xFFF43F5E.toInt()),
                    Triple("Graphite Matte", 0xFF11141C.toInt(), 0xFF94A3B8.toInt()),
                    Triple("Emerald Dusk", 0xFF061712.toInt(), 0xFF2DD4BF.toInt()),
                    Triple("Orbit Ice", 0xFF0E1525.toInt(), 0xFF6C8CFF.toInt()),
                    Triple("Obsidian", 0xFF0B0F17.toInt(), 0xFF22C55E.toInt()),
                    Triple("Abyss", 0xFF0B1824.toInt(), 0xFF0EA5E9.toInt())
                )
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    suitePals.forEach { (pName, surfHex, accHex) ->
                        val pSel = bgHex == surfHex && iconAccent == accHex
                        Box(
                            Modifier.clip(CircleShape)
                                .background(if (pSel) Color(accHex).copy(0.22f) else Color(surfHex))
                                .border(if (pSel) 1.5.dp else 1.dp, Color(accHex), CircleShape)
                                .oneUiPressScale()
                                .snappyClick {
                                    bgHex = surfHex
                                    iconAccent = accHex
                                    iconAccentEnd = accHex
                                    styleMode = "Suite Grad"
                                    showBorder = true
                                    iconStatus = "Applied $pName palette to $iconName"
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) { Text(pName, color = Color(accHex), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) }
                    }
                }
                SuiteApps.chunked(4).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                        row.forEach { app ->
                            val isSel = selectedKey == app.key
                            Column(
                                Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(if (isSel) app.accent.copy(0.12f) else Color.Transparent)
                                    .border(1.dp, if (isSel) app.accent.copy(0.55f) else Color.Transparent, RoundedCornerShape(16.dp))
                                    .oneUiPressScale()
                                .snappyClick {
                                        selectedKey = app.key; iconName = if (app.key in listOf("polyqon", "unpaq")) app.label else "Unbolt ${app.label}"; targetRepo = app.repo
                                        iconAccent = app.accentInt; baseGlyph = "App Emblem"; badgeGlyph = "None"
                                        iconStatus = "Loaded ${app.label} ($styleMode)"
                                    }.padding(vertical = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                SuiteTileCanvas(app, styleMode, isSel, if (isSel && styleMode == "Suite Grad") Color(iconAccent) else null)
                                Text(app.label, color = if (isSel) DevColors.TextPrimary else DevColors.TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }
            }

            WorkspaceSectionCard(accentColor = when (iconSectionTab) { 0 -> DevColors.BuilderAmber; 1 -> DevColors.SignalPurple; 2 -> DevColors.ForgeEmerald; else -> DevColors.TelemetryCyan }, title = when (iconSectionTab) { 0 -> "Shape & Emblem · $iconName"; 1 -> "Style & Colours · $iconName"; 2 -> "Outline & Depth · $iconName"; else -> "Grid & Export · $iconName" }, subtitle = "Object unbolt.icon.${selectedKey} · ${OneUiCompatibility.detectOneUiLabel()} · ${exportSizePx}px", trailingBadge = "14 props") {
                if (iconSectionTab == 0) {
                Text("Shape & Structure", color = DevColors.TelemetryCyan, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Text("Center Emblem", color = DevColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold); Text(baseGlyph, color = DevColors.TextSecondary, fontSize = 12.sp) }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("App Emblem", "Unpaq Box", "Crate Flow", "Suite Burst", "Shield", "Bolt", "Q-Ring", "Pulse").forEach { g ->
                        val sel = baseGlyph == g
                        Box(Modifier.clip(CircleShape).background(if (sel) DevColors.TelemetryCyan.copy(0.16f) else DevColors.BgVoid).border(1.dp, if (sel) DevColors.TelemetryCyan else DevColors.BorderSubtle, CircleShape).oneUiPressScale()
                                .snappyClick { baseGlyph = g }.padding(horizontal = 14.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
                            Text(g, color = if (sel) DevColors.TelemetryCyan else DevColors.TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                    }
                }
                if (selectedKey == "unpaq" || baseGlyph in listOf("Unpaq Box", "Crate Flow", "Suite Burst")) {
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Text("Unpaq Box Preset", color = Color(0xFF2DD4BF), fontSize = 13.sp, fontWeight = FontWeight.SemiBold); Text(if (baseGlyph == "App Emblem") "Suite Flow (Default)" else baseGlyph, color = DevColors.TextSecondary, fontSize = 12.sp) }
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Suite Flow" to "App Emblem", "Crate Burst" to "Suite Burst", "Open Parcel" to "Unpaq Box", "Cascade Stream" to "Crate Flow").forEach { (label, glyphVal) ->
                            val sel = baseGlyph == glyphVal
                            Box(Modifier.clip(CircleShape).background(if (sel) Color(0xFF2DD4BF).copy(0.18f) else DevColors.BgVoid).border(1.dp, if (sel) Color(0xFF2DD4BF) else DevColors.BorderSubtle, CircleShape).oneUiPressScale()
                                    .snappyClick { baseGlyph = glyphVal; iconStatus = "Applied Unpaq $label preset" }.padding(horizontal = 13.dp, vertical = 7.dp), contentAlignment = Alignment.Center) {
                                Text(label, color = if (sel) Color(0xFF2DD4BF) else DevColors.TextSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Text("Corner Badge", color = DevColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold); Text(badgeGlyph, color = DevColors.TextSecondary, fontSize = 12.sp) }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("None", "Bolt", "Box", "Dot", "Pulse", "Root #", "Shield", "Spark", "Lock").forEach { b ->
                        val sel = badgeGlyph == b
                        Box(Modifier.clip(CircleShape).background(if (sel) DevColors.SignalPurple.copy(0.18f) else DevColors.BgVoid).border(1.dp, if (sel) DevColors.SignalPurple else DevColors.BorderSubtle, CircleShape).oneUiPressScale()
                                .snappyClick { badgeGlyph = b }.padding(horizontal = 14.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
                            Text(b, color = if (sel) Color(0xFFA5B4FC) else DevColors.TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Text("Icon Frame Shape", color = DevColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold); Text(maskShape, color = DevColors.TextSecondary, fontSize = 12.sp) }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Squircle", "Circle", "Rounded", "Tear").forEach { m ->
                        val sel = maskShape == m
                        Box(Modifier.weight(1f).clip(CircleShape).background(if (sel) DevColors.SignalPurple.copy(0.18f) else DevColors.BgVoid).border(1.dp, if (sel) DevColors.SignalPurple else DevColors.BorderSubtle, CircleShape).oneUiPressScale()
                                .snappyClick { maskShape = m }.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                            Text(m, color = if (sel) Color(0xFFA5B4FC) else DevColors.TextSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                }
                if (iconSectionTab == 2) {
                HorizontalDivider(color = DevColors.BorderSubtle)
                Text("Size & Proportions", color = DevColors.BuilderAmber, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Text("Emblem Size", color = DevColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold); Text("${(glyphScale * 100).toInt()}%", color = DevColors.TextSecondary, fontSize = 12.sp) }
                Slider(value = glyphScale, onValueChange = { glyphScale = it }, valueRange = 0.55f..1.15f)
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Text("Line Thickness", color = DevColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold); Text("%.1fdp".format(strokeWidth), color = DevColors.TextSecondary, fontSize = 12.sp) }
                Slider(value = strokeWidth, onValueChange = { strokeWidth = it }, valueRange = 1.2f..4.0f)
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Text("Neon Glow", color = DevColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold); Text("${glowRadius.toInt()}", color = DevColors.TextSecondary, fontSize = 12.sp) }
                Slider(value = glowRadius, onValueChange = { glowRadius = it }, valueRange = 0f..24f)
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Text("Export Resolution", color = DevColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold); Text("${exportSizePx}px", color = DevColors.TextSecondary, fontSize = 12.sp) }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(192, 512, 1024).forEach { sz ->
                        val sel = exportSizePx == sz
                        Box(Modifier.weight(1f).clip(CircleShape).background(if (sel) DevColors.BuilderAmber.copy(0.16f) else DevColors.BgVoid).border(1.dp, if (sel) DevColors.BuilderAmber else DevColors.BorderSubtle, CircleShape).oneUiPressScale()
                                .snappyClick { exportSizePx = sz }.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                            Text("${sz}px", color = if (sel) DevColors.BuilderAmber else DevColors.TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                }
                if (iconSectionTab == 1) {
                HorizontalDivider(color = DevColors.BorderSubtle)
                Text("Colour & Gradient", color = Color(0xFFA78BFA), fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                Box(
                    Modifier.fillMaxWidth()
                        .clip(CircleShape)
                        .background(DevColors.TelemetryCyan.copy(0.16f))
                        .border(1.dp, DevColors.TelemetryCyan, CircleShape)
                        .oneUiPressScale()
                        .snappyClick {
                            val extracted = OneUiCompatibility.extractWallpaperPalette(context)
                            bgHex = extracted.fillDarkHex
                            iconAccent = extracted.primaryHex
                            iconAccentEnd = extracted.secondaryHex
                            gradientMode = "Fill + Outline"
                            iconStatus = "Matched ${extracted.sourceLabel}"
                            if (extracted.needsPermission) showWallPermDialog = true
                        }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Match Active Wallpaper & One UI Accent", color = DevColors.TelemetryCyan, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                }
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Text("PolyQon Theme", color = DevColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold); Text(activeTheme, color = DevColors.TextSecondary, fontSize = 12.sp) }
                    Spacer(Modifier.height(6.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        wallpaperSuggestions.forEachIndexed { sIdx, sug ->
                            val c1 = when (activeIconLayer) { "Background" -> sug.bgStart; "Symbol" -> sug.symbolColor; "Badge" -> sug.badgeColor; else -> sug.rimStart }
                            val c2 = when (activeIconLayer) { "Background" -> sug.bgEnd; "Symbol" -> sug.rimStart; else -> sug.rimEnd }
                            Box(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(Color(c1).copy(0.22f)).border(if (selectedWallSuggestion == sIdx) 1.5.dp else 1.dp, Color(c1), RoundedCornerShape(10.dp)).snappyClick {
                                selectedWallSuggestion = sIdx; applySuggestionToLayer(sug, activeIconLayer); iconStatus = "Applied ${sug.name} to $activeIconLayer"
                            }.padding(vertical = 6.dp, horizontal = 4.dp), contentAlignment = Alignment.Center) {
                                Text(sug.name, color = DevColors.TextPrimary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IconGradThemes.forEach { th ->
                        val sel = activeTheme == th.name
                        Box(
                            Modifier.clip(CircleShape)
                                .background(Brush.horizontalGradient(listOf(Color(th.startHex), Color(th.endHex))))
                                .border(if (sel) 2.dp else 1.dp, if (sel) Color.White else Color.White.copy(0.22f), CircleShape)
                                .oneUiPressScale()
                                .snappyClick { activeTheme = th.name; iconAccent = th.startHex; iconAccentEnd = th.endHex; if (gradientMode == "Solid") gradientMode = "Fill + Outline" }
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) { Text(th.name, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val iconGradOn = gradientMode != "Solid"
                    Box(
                        Modifier.weight(1f).clip(CircleShape)
                            .background(if (iconGradOn) DevColors.TelemetryCyan.copy(0.18f) else DevColors.BgVoid)
                            .border(1.dp, if (iconGradOn) DevColors.TelemetryCyan else DevColors.BorderSubtle, CircleShape)
                            .oneUiPressScale()
                                .snappyClick { gradientMode = if (iconGradOn) "Solid" else "Fill + Outline" }.padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(if (iconGradOn) "Gradient on" else "Gradient off", color = if (iconGradOn) DevColors.TelemetryCyan else DevColors.TextSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Box(
                        Modifier.weight(1f).clip(CircleShape)
                            .background(DevColors.SignalPurple.copy(0.18f))
                            .border(1.dp, DevColors.SignalPurple, CircleShape)
                            .oneUiPressScale()
                                .snappyClick {
                                val tmp = iconAccent; iconAccent = iconAccentEnd; iconAccentEnd = tmp
                            }.padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Reverse", color = Color(0xFFC4B5FD), fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Text("Gradient Style", color = DevColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold); Text(gradientMode, color = DevColors.TextSecondary, fontSize = 12.sp) }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Solid", "Fill", "Outline", "Fill + Outline").forEach { gm ->
                        val sel = gradientMode == gm
                        Box(Modifier.weight(1f).clip(CircleShape).background(if (sel) DevColors.TelemetryCyan.copy(0.16f) else DevColors.BgVoid).border(1.dp, if (sel) DevColors.TelemetryCyan else DevColors.BorderSubtle, CircleShape).oneUiPressScale()
                                .snappyClick { gradientMode = gm }.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                            Text(gm, color = if (sel) DevColors.TelemetryCyan else DevColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Text("Gradient Angle", color = DevColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold); Text("${gradientAngle.toInt()}°", color = DevColors.TextSecondary, fontSize = 12.sp) }
                Slider(value = gradientAngle, onValueChange = { gradientAngle = it }, valueRange = 0f..360f)
                Text("Standard Colour Swatch Palette", color = DevColors.TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                listOf(
                    listOf(0xFF000000.toInt(), 0xFF0D111C.toInt(), 0xFF1E293B.toInt(), 0xFFF8FAFC.toInt(), 0xFF38BDF8.toInt(), 0xFF3B82F6.toInt(), 0xFF10B981.toInt()),
                    listOf(0xFF34D399.toInt(), 0xFF84CC16.toInt(), 0xFF8550E4.toInt(), 0xFFA855F7.toInt(), 0xFFEC4899.toInt(), 0xFFF43F5E.toInt(), 0xFFF59E0B.toInt())
                ).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        row.forEach { hex ->
                            val sel = iconAccent == hex
                            Box(
                                Modifier.weight(1f).height(28.dp).clip(RoundedCornerShape(8.dp))
                                    .background(Color(hex))
                                    .border(if (sel) 2.dp else 1.dp, if (sel) Color.White else Color.White.copy(0.22f), RoundedCornerShape(8.dp))
                                    .oneUiPressScale()
                                .snappyClick { iconAccent = hex },
                                contentAlignment = Alignment.Center
                            ) {
                                if (sel) Box(Modifier.size(7.dp).clip(CircleShape).background(if (hex == 0xFFF8FAFC.toInt()) Color.Black else Color.White))
                            }
                        }
                    }
                }
                Text("Primary Accent", color = DevColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Emerald" to 0xFF10B981.toInt(), "Cyan" to 0xFF38BDF8.toInt(), "Amber" to 0xFFF39C12.toInt(), "Violet" to 0xFF8550E4.toInt(), "Rose" to 0xFFF43F5E.toInt(), "Mint" to 0xFF34D399.toInt()).forEach { (n, col) ->
                        val sel = iconAccent == col
                        Box(Modifier.weight(1f).clip(CircleShape).background(if (sel) Color(col).copy(0.18f) else DevColors.BgVoid).border(1.dp, if (sel) Color(col) else DevColors.BorderSubtle, CircleShape).oneUiPressScale()
                                .snappyClick { iconAccent = col }.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                            Text(n, color = if (sel) Color(col) else DevColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                    }
                }
                Text("Secondary Accent", color = DevColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Cyan" to 0xFF38BDF8.toInt(), "Violet" to 0xFF8550E4.toInt(), "Rose" to 0xFFF43F5E.toInt(), "Amber" to 0xFFF59E0B.toInt(), "Emerald" to 0xFF10B981.toInt(), "White" to 0xFFF8FAFC.toInt()).forEach { (n, col) ->
                        val sel = iconAccentEnd == col
                        Box(Modifier.weight(1f).clip(CircleShape).background(if (sel) Color(col).copy(0.18f) else DevColors.BgVoid).border(1.dp, if (sel) Color(col) else DevColors.BorderSubtle, CircleShape).oneUiPressScale()
                                .snappyClick { iconAccentEnd = col }.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                            Text(n, color = if (sel) Color(col) else DevColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                    }
                }
                }
            }

            if (iconSectionTab == 3) {
            WorkspaceSectionCard(accentColor = DevColors.ForgeEmerald, title = "Pack & Export · $iconName", subtitle = "Target ~/$targetRepo · Style $styleMode · ${exportSizePx}px") {
                OutlinedTextField(value = iconName, onValueChange = { iconName = it }, label = { Text("Export Folder Name", color = DevColors.TextSecondary, fontSize = 12.sp) }, modifier = Modifier.fillMaxWidth(), singleLine = true, shape = CircleShape, colors = OutlinedTextFieldDefaults.colors(focusedTextColor = DevColors.TextPrimary, unfocusedTextColor = DevColors.TextPrimary, focusedBorderColor = DevColors.TelemetryCyan, unfocusedBorderColor = DevColors.BorderSubtle))
                Text("Active Icon: $iconName ($baseGlyph) · Badge: $badgeGlyph", color = DevColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Text("Output: ${exportSizePx}px adaptive PNG + mipmap/drawable XMLs or full 7-app suite bundle.", color = DevColors.TextSecondary, fontSize = 11.5.sp)
                Text(iconStatus, color = DevColors.ForgeEmerald, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.weight(1f).clip(CircleShape).background(DevColors.TelemetryCyan.copy(0.16f)).border(1.dp, DevColors.TelemetryCyan, CircleShape).oneUiPressScale()
                                .snappyClick {
                        iconStatus = BuilderLab.exportAdaptiveIconPack("${iconName}_${styleMode}", bgHex, iconAccent, baseGlyph, badgeGlyph, showGrid, exportSizePx, renderCfg)
                    }.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                        Text("Export PNG+XML", color = DevColors.TelemetryCyan, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                    }
                    Box(Modifier.weight(1f).clip(CircleShape).background(DevColors.ForgeEmerald.copy(0.18f)).border(1.dp, DevColors.ForgeEmerald, CircleShape).oneUiPressScale()
                                .snappyClick {
                        scope.launch(Dispatchers.IO) {
                            val res = BuilderLab.injectIntoTermuxProject(targetRepo, bgHex, iconAccent, baseGlyph, badgeGlyph, showGrid, runRoot, selectedKey)
                            withContext(Dispatchers.Main) { iconStatus = res }
                        }
                    }.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                        Text("Inject to Repo", color = DevColors.ForgeEmerald, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.weight(1f).clip(CircleShape).background(DevColors.BuilderAmber.copy(0.16f)).border(1.dp, DevColors.BuilderAmber, CircleShape).oneUiPressScale()
                                .snappyClick {
                        iconStatus = BuilderLab.exportFullSuitePack(renderCfg, exportSizePx)
                    }.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                        Text("Export Suite (7)", color = DevColors.BuilderAmber, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                    }
                    Box(Modifier.weight(1f).clip(CircleShape).background(DevColors.SignalPurple.copy(0.18f)).border(1.dp, DevColors.SignalPurple, CircleShape).oneUiPressScale()
                                .snappyClick {
                        iconStatus = SuiteBridge.exportUnifiedSuitePack(iconName, iconAccent, baseGlyph, badgeGlyph, showGrid, iconName, "4x2", WidgetEngine.starterPresets[0].layers)
                    }.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                        Text("Save Theme Pack", color = Color(0xFFA5B4FC), fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                    }
                }
            }
            }
        }
    }
}

private fun presetAccentFor(style: String, fallback: Int): Int = when (style) {
    "Unbolt Default" -> fallback
    "Suite Grad" -> 0xFF10B981.toInt()
    "One UI Glass" -> 0xFF38BDF8.toInt()
    "Synthwave" -> 0xFFE879F9.toInt()
    "Neon Wire" -> 0xFF38BDF8.toInt()
    "Retro 80s" -> 0xFFF59E0B.toInt()
    "Trippy" -> 0xFFA855F7.toInt()
    "Classic", "Classic Droid" -> 0xFF3DDC84.toInt()
    "Matrix", "Matrix Hacker" -> 0xFF00FF66.toInt()
    "Ghost Bolt" -> 0xFF38BDF8.toInt()
    "Flat Pulse" -> 0xFF10B981.toInt()
    else -> fallback
}

@Composable
private fun SuiteTileCanvas(app: SuiteAppIcon, styleMode: String, selected: Boolean, overrideAccent: Color? = null) {
    val accent = overrideAccent ?: app.accent
    val isDefault = styleMode == "Unbolt Default"
    val wire = styleMode in listOf("Neon Wire", "Matrix", "Ghost Bolt")
    val flat = styleMode == "Flat Pulse"
    val glass = styleMode in listOf("One UI Glass", "Synthwave", "Trippy")
    val defaultBg = when (app.key) { "hub" -> Color(0xFF071712); "manager" -> Color(0xFF181007); "home" -> Color(0xFF07131E); "polyqon" -> Color(0xFF0A0A14); "debug" -> Color(0xFF07131C); "unpaq" -> Color(0xFF071518); else -> Color(0xFF071610) }
    val tileBg = when {
        isDefault -> Brush.verticalGradient(listOf(defaultBg, Color(0xFF05080D)))
        glass -> Brush.linearGradient(listOf(accent.copy(0.32f), Color(0xFF1E293B).copy(0.84f), Color(0xFF060911)))
        wire -> Brush.verticalGradient(listOf(Color(0xFF05070C), Color(0xFF090D16)))
        flat -> Brush.verticalGradient(listOf(Color(0xFF111827), Color(0xFF0F172A)))
        else -> Brush.verticalGradient(listOf(Color(0xFF0A0F1A), Color(0xFF070B12)))
    }
    val borderBrush = when {
        isDefault -> Brush.linearGradient(listOf(if (selected) accent else Color.Transparent, if (selected) accent.copy(0.75f) else Color.Transparent))
        glass -> Brush.linearGradient(listOf(Color.White.copy(if (selected) 0.85f else 0.45f), accent))
        wire -> Brush.linearGradient(listOf(accent, Color(0xFF38BDF8)))
        flat -> Brush.linearGradient(listOf(if (selected) accent else Color.White.copy(0.10f), if (selected) accent else Color.White.copy(0.10f)))
        else -> Brush.linearGradient(listOf(if (selected) accent else accent.copy(0.38f), if (selected) accent else accent.copy(0.38f)))
    }
    Canvas(Modifier.size(54.dp).clip(RoundedCornerShape(if (glass) 19.dp else 17.dp)).background(tileBg).border(if (isDefault && !selected) 0.dp else if (glass || wire) 1.5.dp else 1.dp, borderBrush, RoundedCornerShape(if (glass) 19.dp else 17.dp))) {
        val w = size.width; val h = size.height; val cx = w / 2f; val cy = h / 2f
        if (isDefault) {
            drawCircle(Brush.radialGradient(listOf(accent.copy(0.30f), Color.Transparent), Offset(cx, cy), w * 0.56f), w * 0.56f, Offset(cx, cy))
            if (app.key == "dev") for (i in 1..4) { val f = i / 5f; drawLine(Color(0xFF10B981).copy(0.14f), Offset(w * f, 0f), Offset(w * f, h), 0.8.dp.toPx()); drawLine(Color(0xFF10B981).copy(0.14f), Offset(0f, h * f), Offset(w, h * f), 0.8.dp.toPx()) }
        } else if (glass) {
            drawRoundRect(Brush.verticalGradient(listOf(Color.White.copy(0.26f), Color.Transparent)), Offset(w * 0.10f, h * 0.06f), Size(w * 0.80f, h * 0.36f), CornerRadius(w * 0.18f, w * 0.18f))
            drawCircle(Brush.radialGradient(listOf(accent.copy(0.42f), Color.Transparent), Offset(cx, cy), w * 0.58f), w * 0.58f, Offset(cx, cy))
        } else if (!flat) drawCircle(Brush.radialGradient(listOf(accent.copy(if (wire) 0.14f else 0.28f), Color.Transparent), Offset(cx, cy), w * 0.55f), w * 0.55f, Offset(cx, cy))

        when (styleMode) {
            "Synthwave" -> {
                drawCircle(Brush.verticalGradient(listOf(Color(0xFFE879F9).copy(0.40f), Color(0xFF38BDF8).copy(0.18f), Color.Transparent)), w * 0.34f, Offset(cx, cy * 0.92f))
                for (sy in listOf(0.66f, 0.73f, 0.80f)) drawLine(Color(0xFFE879F9).copy(0.55f), Offset(w * 0.18f, h * sy), Offset(w * 0.82f, h * sy), 1.5.dp.toPx())
            }
            "Neon Wire" -> drawPath(Path().apply { moveTo(cx, h * 0.14f); lineTo(w * 0.86f, cy); lineTo(cx, h * 0.86f); lineTo(w * 0.14f, cy); close() }, Color(0xFF38BDF8).copy(0.75f), style = Stroke(1.8.dp.toPx()))
            "Retro 80s" -> listOf(0.20f to Color(0xFFF59E0B), 0.27f to Color(0xFFEC4899)).forEach { (yf, bc) -> drawLine(bc.copy(0.70f), Offset(w * 0.15f, h * yf), Offset(w * 0.85f, h * (yf - 0.05f)), 2.2.dp.toPx(), cap = StrokeCap.Round) }
            "Trippy" -> listOf(0.42f, 0.31f, 0.21f).forEachIndexed { idx, radFrac -> drawCircle(when (idx) { 0 -> Color(0xFFA855F7).copy(0.48f); 1 -> Color(0xFF22D3EE).copy(0.45f); else -> Color(0xFFF43F5E).copy(0.42f) }, w * radFrac, Offset(cx + (idx - 1) * w * 0.03f, cy), style = Stroke(1.4.dp.toPx())) }
            "Classic" -> drawRoundRect(Brush.verticalGradient(listOf(Color.White.copy(0.20f), Color.Transparent)), Offset(w * 0.08f, h * 0.06f), Size(w * 0.84f, h * 0.38f), CornerRadius(w * 0.20f, w * 0.20f))
            "Matrix" -> {
                    val cols = listOf(0.18f to 0.76f, 0.34f to 0.62f, 0.50f to 0.86f, 0.66f to 0.68f, 0.82f to 0.80f)
                    cols.forEachIndexed { cIdx, (xf, endF) ->
                        val x = w * xf
                        val startY = h * 0.14f
                        val spanY = (h * endF) - startY
                        val steps = 6
                        for (k in 0..steps) {
                            val frac = k.toFloat() / steps
                            val y = startY + spanY * frac
                            val isHead = k == steps
                            val c = if (isHead) Color(0xFFBBF7D0) else Color(0xFF00FF66).copy(alpha = (0.18f + frac * 0.68f).coerceIn(0.18f, 0.90f))
                            val segLen = h * (if (isHead) 0.055f else 0.042f)
                            if ((cIdx + k) % 2 == 0) {
                                drawLine(c, Offset(x, y - segLen * 0.5f), Offset(x, y + segLen * 0.5f), if (isHead) 2.2.dp.toPx() else 1.7.dp.toPx(), cap = StrokeCap.Round)
                            } else {
                                drawLine(c, Offset(x - 2.dp.toPx(), y - 2.dp.toPx()), Offset(x + 2.dp.toPx(), y + 2.dp.toPx()), 1.5.dp.toPx(), cap = StrokeCap.Round)
                                drawLine(c.copy(alpha = c.alpha * 0.7f), Offset(x + 2.dp.toPx(), y - 2.dp.toPx()), Offset(x - 2.dp.toPx(), y + 2.dp.toPx()), 1.3.dp.toPx(), cap = StrokeCap.Round)
                            }
                        }
                    }
                }
            "Ghost Bolt" -> drawRoundRect(Color(0xFF38BDF8).copy(0.42f), Offset(w * 0.14f, h * 0.14f), Size(w * 0.72f, h * 0.72f), CornerRadius(w * 0.22f, w * 0.22f), style = Stroke(1.2.dp.toPx()))
            "Suite Grad" -> drawRoundRect(Brush.linearGradient(listOf(Color(0xFF10B981).copy(0.22f), Color(0xFF38BDF8).copy(0.18f))), Offset(w * 0.14f, h * 0.14f), Size(w * 0.72f, h * 0.72f), CornerRadius(w * 0.22f, w * 0.22f))
        }

        val sw = if (wire) 1.8.dp.toPx() else 2.6.dp.toPx()
        when (app.key) {
            "hub" -> { val b = Path().apply { moveTo(cx + w * 0.04f, h * 0.21f); lineTo(cx - w * 0.16f, h * 0.53f); lineTo(cx - w * 0.01f, h * 0.53f); lineTo(cx - w * 0.05f, h * 0.79f); lineTo(cx + w * 0.17f, h * 0.47f); lineTo(cx + w * 0.02f, h * 0.47f); close() }; if (wire) drawPath(b, Color.White, style = Stroke(1.4.dp.toPx())) else drawPath(b, Color.White) }
            "manager" -> { drawPath(Path().apply { moveTo(cx, h * 0.21f); lineTo(w * 0.74f, h * 0.31f); lineTo(w * 0.74f, h * 0.51f); quadraticTo(w * 0.74f, h * 0.69f, cx, h * 0.79f); quadraticTo(w * 0.26f, h * 0.69f, w * 0.26f, h * 0.51f); lineTo(w * 0.26f, h * 0.31f); close() }, Color(0xFFF59E0B), style = Stroke(sw, join = StrokeJoin.Round)); val b = Path().apply { moveTo(cx + w * 0.02f, h * 0.34f); lineTo(cx - w * 0.10f, h * 0.52f); lineTo(cx - w * 0.01f, h * 0.52f); lineTo(cx - w * 0.03f, h * 0.67f); lineTo(cx + w * 0.10f, h * 0.49f); lineTo(cx + w * 0.01f, h * 0.49f); close() }; if (wire) drawPath(b, Color.White, style = Stroke(1.3.dp.toPx())) else drawPath(b, Color.White) }
            "home" -> { drawPath(Path().apply { moveTo(w * 0.23f, h * 0.49f); lineTo(cx, h * 0.25f); lineTo(w * 0.77f, h * 0.49f); moveTo(w * 0.31f, h * 0.44f); lineTo(w * 0.31f, h * 0.75f); lineTo(w * 0.69f, h * 0.75f); lineTo(w * 0.69f, h * 0.44f) }, Color(0xFF38BDF8), style = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round)); val b = Path().apply { moveTo(cx + w * 0.02f, h * 0.39f); lineTo(cx - w * 0.09f, h * 0.56f); lineTo(cx - w * 0.01f, h * 0.56f); lineTo(cx - w * 0.03f, h * 0.69f); lineTo(cx + w * 0.09f, h * 0.52f); lineTo(cx + w * 0.01f, h * 0.52f); close() }; if (wire) drawPath(b, Color.White, style = Stroke(1.3.dp.toPx())) else drawPath(b, Color.White) }
            "polyqon" -> {
                val qb = Brush.linearGradient(listOf(Color(0xFF38BDF8), Color(0xFF8550E4)))
                val qSw = if (wire) 2.4.dp.toPx() else 4.2.dp.toPx()
                drawCircle(qb, w * 0.25f, Offset(w * 0.48f, h * 0.48f), style = Stroke(qSw))
                drawPath(Path().apply { moveTo(w * 0.54f, h * 0.56f); quadraticTo(w * 0.66f, h * 0.67f, w * 0.77f, h * 0.76f) }, qb, style = Stroke(qSw, cap = StrokeCap.Round))
            }
            "unpaq" -> {
                val boxBrush = Brush.linearGradient(listOf(Color(0xFF2DD4BF), Color(0xFF38BDF8)))
                val bSw = if (wire) 1.5.dp.toPx() else 2.2.dp.toPx()
                drawPath(Path().apply {
                    moveTo(w * 0.24f, h * 0.46f); lineTo(w * 0.76f, h * 0.46f)
                    lineTo(w * 0.71f, h * 0.77f); lineTo(w * 0.29f, h * 0.77f); close()
                    moveTo(w * 0.24f, h * 0.46f); lineTo(w * 0.17f, h * 0.37f)
                    moveTo(w * 0.76f, h * 0.46f); lineTo(w * 0.83f, h * 0.37f)
                }, boxBrush, style = Stroke(bSw, cap = StrokeCap.Round, join = StrokeJoin.Round))
                val miniApps = listOf(
                    Triple(0.24f, 0.24f, Color(0xFF10B981)),
                    Triple(0.42f, 0.17f, Color(0xFFF59E0B)),
                    Triple(0.60f, 0.21f, Color(0xFF38BDF8)),
                    Triple(0.35f, 0.32f, Color(0xFF8550E4))
                )
                miniApps.forEach { (mx, my, mc) ->
                    drawRoundRect(mc, Offset(w * mx, h * my), Size(w * 0.13f, h * 0.13f), CornerRadius(w * 0.035f, w * 0.035f), style = if (wire) Stroke(1.2.dp.toPx()) else Fill)
                }
            }
            "debug" -> { drawCircle(Color(0xFF22D3EE), w * 0.33f, Offset(cx, cy), style = Stroke(1.2.dp.toPx())); drawCircle(Color(0xFF22D3EE).copy(0.45f), w * 0.25f, Offset(cx, cy), style = Stroke(0.9.dp.toPx())); drawLine(Color(0xFF22D3EE), Offset(cx, h * 0.13f), Offset(cx, h * 0.21f), 1.2.dp.toPx()); drawLine(Color(0xFF22D3EE), Offset(cx, h * 0.79f), Offset(cx, h * 0.87f), 1.2.dp.toPx()); drawLine(Color(0xFF22D3EE), Offset(w * 0.13f, cy), Offset(w * 0.21f, cy), 1.2.dp.toPx()); drawLine(Color(0xFF22D3EE), Offset(w * 0.79f, cy), Offset(w * 0.87f, cy), 1.2.dp.toPx()); drawPath(Path().apply { moveTo(w * 0.22f, cy); lineTo(w * 0.35f, cy); lineTo(w * 0.41f, h * 0.35f); lineTo(w * 0.48f, h * 0.65f); lineTo(w * 0.55f, h * 0.40f); lineTo(w * 0.60f, cy); lineTo(w * 0.78f, cy) }, Color.White, style = Stroke(2.0.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)) }
            else -> { drawPath(Path().apply { moveTo(w * 0.24f, h * 0.43f); lineTo(w * 0.34f, h * 0.50f); lineTo(w * 0.24f, h * 0.57f); moveTo(w * 0.37f, h * 0.58f); lineTo(w * 0.48f, h * 0.58f) }, Color(0xFF10B981), style = Stroke(2.1.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)); val b = Path().apply { moveTo(w * 0.63f, h * 0.24f); lineTo(w * 0.48f, h * 0.51f); lineTo(w * 0.59f, h * 0.51f); lineTo(w * 0.56f, h * 0.76f); lineTo(w * 0.73f, h * 0.47f); lineTo(w * 0.61f, h * 0.47f); close() }; if (wire) drawPath(b, Color.White, style = Stroke(1.4.dp.toPx())) else drawPath(b, Color.White) }
        }
    }
}
