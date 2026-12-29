package com.unbolt.dev

import androidx.compose.ui.text.font.FontFamily

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.os.Environment
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import android.app.WallpaperManager
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Collections

private data class SuitePalette(val name: String, val bg: Color, val surface: Color, val surfaceAlt: Color, val line: Color, val primary: Color)

private val SuitePalettes = listOf(
    SuitePalette("Orbit Ice", Color(0xFF070B14), Color(0xFF0E1525), Color(0xFF162138), Color(0xFF283A5E), Color(0xFF6C8CFF)),
    SuitePalette("Obsidian", Color(0xFF05070B), Color(0xFF0B0F17), Color(0xFF131926), Color(0xFF222C3F), Color(0xFF10B981)),
    SuitePalette("Paper", Color(0xFF12110E), Color(0xFF1C1A15), Color(0xFF27241D), Color(0xFF3E392E), Color(0xFFA5B4FC)),
    SuitePalette("Phosphor", Color(0xFF040A06), Color(0xFF09160E), Color(0xFF102418), Color(0xFF1D402B), Color(0xFF22C55E)),
    SuitePalette("Sakura", Color(0xFF120910), Color(0xFF1E101B), Color(0xFF2B1727), Color(0xFF472640), Color(0xFFF472B6)),
    SuitePalette("Abyss", Color(0xFF050C12), Color(0xFF0B1824), Color(0xFF122536), Color(0xFF1F3E59), Color(0xFF38BDF8))
)

private data class WsPreset(
    val chip: String, val appTag: String, val objId: String, val host: String,
    val badge: String, val pTitle: String, val pVal: String, val pMeta: String, val pAct: String,
    val palette: String, val corner: Float, val pad: Float, val gap: Float, val blur: Float
)

private val WsPresets = listOf(
    WsPreset("Manager Status", "UNBOLT MANAGER", "Object unbolt.manager.status", "unbolt-manager", "ROOT HEALTH", "Excellent · 11 modules", "95%", "KernelSU-Next · SELinux Enforcing", "Refresh root state", "Obsidian", 24f, 16f, 10f, 12f),
    WsPreset("Manager Modules", "UNBOLT MANAGER", "Object unbolt.manager.modules", "unbolt-manager", "MODULES · 12/12", "bindhosts · Zygisk · Tricky Store", "11 ON", "Everything installed via root app", "Install from file", "Phosphor", 24f, 16f, 10f, 12f),
    WsPreset("Temp Root Gate", "UNBOLT MANAGER", "Object unbolt.manager.temproot", "unbolt-manager", "SM-F956B · KERNEL 6.1", "GhostLock Exploit & Auto Re-Root", "Ready", "Tracefs ADB loopback · no cable", "Run GhostLock exploit", "Paper", 24f, 16f, 10f, 10f),
    WsPreset("Xposed Scope", "UNBOLT MANAGER", "Object unbolt.manager.xposed", "unbolt-manager", "LSPOSED · VECTOR", "Unbolt's Own Module (com.polyqon)", "7 Apps", "SystemUI · Settings · AOD · Home", "Manage scope", "Orbit Ice", 24f, 16f, 10f, 14f),
    WsPreset("Superuser Grants", "UNBOLT MANAGER", "Object unbolt.manager.super", "unbolt-manager", "SUPERUSER ALLOWLIST", "Per-App Root & Module Visibility", "Active", "KernelSU-Next allowlist & DenyList", "Search packages", "Obsidian", 24f, 16f, 10f, 12f),
    WsPreset("Hub Release", "UNBOLT HUB", "Object unbolt.hub.hero", "unbolt-hub", "UNBOLT ONE", "One suite. Six apps. Synced.", "v5.0", "Home · Hub · Manager · PolyQon", "See what changed →", "Orbit Ice", 24f, 18f, 10f, 14f),
    WsPreset("PolyQon Module", "POLYQON", "Object polyqon.oneui.module", "polyqon-app", "MAKE UP · 13 MODULES", "One UI 7 & 8.5 Pipeline", "Active", "SystemUI & Framework layers ready", "Configure", "Abyss", 22f, 16f, 8f, 16f),
    WsPreset("Home Grid", "UNBOLT HOME", "Object unbolt.home.module", "unbolt-home", "MAKE UP · 6 MODULES", "Home Grid, Dock & Spaces", "5×6", "Cover & Unfolded layouts unlocked", "Open module", "Phosphor", 24f, 16f, 10f, 10f),
    WsPreset("SystemUI Tile", "SYSTEMUI", "Object polyqon.sysui.panel", "polyqon-systemui", "QUICK PANEL", "Separated Pill Containers", "ON", "Zygisk Next · Xposed scope active", "Toggle", "Sakura", 26f, 14f, 8f, 18f)
)

private data class WsSnap(
    val pal: String, val fill: String, val corner: Float, val border: String, val bAlpha: Float,
    val pad: Float, val gap: Float, val blur: Float, val elev: Float, val align: String, val motion: String, val order: List<String>
)

@Composable
fun WorkspacesTab(runRoot: (String) -> String = { "" }, onOpenIconStudio: () -> Unit = {}, onOpenWidgetStudio: () -> Unit = {}) {
    val ctx = LocalContext.current
    var subTab by remember { mutableIntStateOf(0) }
    val detectedOneUi = remember { OneUiCompatibility.detectOneUiLabel() }
    val sysFontScale = remember { android.provider.Settings.System.getFloat(ctx.contentResolver, android.provider.Settings.System.FONT_SCALE, 1.0f).coerceIn(0.85f, 1.35f) }
    val sysBoldText = remember { android.provider.Settings.Secure.getInt(ctx.contentResolver, "bold_text", 0) == 1 || android.provider.Settings.System.getInt(ctx.contentResolver, "bold_text", 0) == 1 }
    val reduceTrans = remember { android.provider.Settings.Global.getInt(ctx.contentResolver, "accessibility_reduce_transparency", 0) == 1 }
    val reduceAnim = remember { android.provider.Settings.Global.getFloat(ctx.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
    val autoFold = remember { if (ctx.resources.displayMetrics.widthPixels < 1100 && android.os.Build.MODEL.contains("F9", true)) "Cover" else "Unfolded" }
    var oneUi by remember { mutableStateOf("Auto") }
    val effectiveOneUi = if (oneUi == "Auto") detectedOneUi else oneUi
    var foldMode by remember { mutableStateOf(autoFold) }
    var showWall by remember { mutableStateOf(false) }
    val wallBmp: ImageBitmap? = remember(showWall, foldMode) {
        if (!showWall) null else runCatching {
            val tmp = "/data/local/tmp/unbolt_ws_wall.img"
            val p = if (foldMode == "Cover") "/data/system/users/0/wallpaper_display_1/wallpaper" else "/data/system/users/0/wallpaper_display_0/wallpaper"
            runRoot("cp $p $tmp 2>/dev/null || cp /data/system/users/0/wallpaper $tmp 2>/dev/null; chmod 666 $tmp 2>/dev/null")
            val f = File(tmp)
            if (f.exists() && f.length() > 0L) BitmapFactory.decodeFile(f.absolutePath, BitmapFactory.Options().apply { inSampleSize = 2 })?.asImageBitmap()
            else WallpaperManager.getInstance(ctx).getWallpaperFile(WallpaperManager.FLAG_SYSTEM)?.use { BitmapFactory.decodeFileDescriptor(it.fileDescriptor)?.asImageBitmap() }
        }.getOrNull()
    }
    var pIdx by remember { mutableIntStateOf(0) }
    var palName by remember { mutableStateOf("Obsidian") }
    var fillTok by remember { mutableStateOf("surface") }
    var corner by remember { mutableFloatStateOf(24f) }
    var borderTok by remember { mutableStateOf("primary") }
    var borderAlpha by remember { mutableFloatStateOf(0.32f) }
    var padding by remember { mutableFloatStateOf(16f) }
    var gap by remember { mutableFloatStateOf(10f) }
    var blurRadius by remember { mutableFloatStateOf(if (reduceTrans) 0f else 12f) }
    var elevation by remember { mutableFloatStateOf(4f) }
    var labelAlign by remember { mutableStateOf("start") }
    var motionProfile by remember { mutableStateOf(if (reduceAnim) "Reduced Motion" else "Snappy One UI") }
    var customTextColor by remember { mutableStateOf<Int?>(null) }
    var fillStyleMode by remember { mutableStateOf("Linear") }
    var outlineStyleMode by remember { mutableStateOf("Gradient Rim") }
    var swatchTarget by remember { mutableStateOf("Both") }
    var customFillStart by remember { mutableStateOf<Int?>(null) }
    var customFillEnd by remember { mutableStateOf<Int?>(null) }
    var customOutlineStart by remember { mutableStateOf<Int?>(null) }
    var customOutlineEnd by remember { mutableStateOf<Int?>(null) }
    var gradAngle by remember { mutableFloatStateOf(135f) }
    var outlineWidthDp by remember { mutableFloatStateOf(1.4f) }
    var wsFont by remember { mutableStateOf("Samsung One") }
    var cardShape by remember { mutableStateOf("Squircle") }
    var selectedSlot by remember { mutableStateOf("value") }
    var splitBarsMode by remember { mutableStateOf(false) }
    val slotOverrides = remember { mutableStateMapOf<String, String>() }
    val hiddenSlots = remember { mutableStateListOf<String>() }
    val order = remember { mutableStateListOf("icon", "title", "value", "meta", "action") }
    var sigLabel by remember { mutableStateOf("unsigned (local pack)") }
    var keyUri by remember { mutableStateOf<Uri?>(null) }
    var status by remember { mutableStateOf("Ready to export .ubpack for PolyQon & Unbolt Home.") }
    val undo = remember { mutableStateListOf<WsSnap>() }
    var showGuide by remember { mutableStateOf(false) }
    var guideStep by remember { mutableIntStateOf(0) }
    val wsGuide = listOf(
        "STEP 1 · ONE UI TARGET TOKENS" to "Choose Target One UI version (Auto, One UI 5.1, 6.1, 7, 8.5) to load verified corner, padding & blur tokens.",
        "STEP 2 · POLYQON & SYSTEMUI VIEW" to "Switch between PolyQon app (WebView) and PolyQon module (SystemUI) to inspect live card geometry.",
        "STEP 3 · GRADIENTS, SWATCHES & SYNC" to "Adjust gradient angle, reverse, border opacity, and Standard Colour Swatches, then sync to your suite repo.",
        "ONE UI 4–8.5 & FOLD TIPS" to "One UI 8 / 8.5 SystemUI cards use 24dp–28dp radius and 12dp–16dp live background blur; One UI 5.1 / 6.1 use 18dp–22dp radius and 85%+ opacity for smooth 120Hz scrolling.",
        "SUITE WORKFLOWS (1 OF 2)" to "1. Studio: Create custom app icons and home screen widgets.\n2. Reports: Compose prompt drafts with logs and workspace state.",
        "SUITE WORKFLOWS (2 OF 2)" to "3. Reports & Device: Inspect incoming debug bundles, root status, and modules.\n4. Mesh (Tailscale): Link both Fold 6 phones + ASUS PC via 100.x.y.z Tailnet IPs, ping peers, and connect wireless ADB (:5555)."
    )
    val pal = SuitePalettes.firstOrNull { it.name == palName } ?: SuitePalettes[0]
    fun tokColor(t: String): Color = when (t) {
        "bg" -> pal.bg; "surface" -> pal.surface; "surface_alt" -> pal.surfaceAlt; "line" -> pal.line; "primary" -> pal.primary; else -> pal.surface
    }
    fun pushUndo() {
        undo.add(WsSnap(palName, fillTok, corner, borderTok, borderAlpha, padding, gap, blurRadius, elevation, labelAlign, motionProfile, order.toList()))
        if (undo.size > 25) undo.removeAt(0)
    }
    /**
     * Builds the pack off the UI thread: zip + ECDSA + a storage write on the main
     * thread froze Dev long enough to raise "Unbolt Dev isn't responding" on
     * 2026-12-07. The share intent goes back to the main thread once the file exists.
     */
    fun exportPack(signed: Boolean) {
        val t = WsPresets[pIdx]
        val json = JSONObject().apply {
            put("schema", "unbolt.ubpack.v2"); put("oneUiTarget", oneUi); put("foldViewport", foldMode)
            put("palette", palName); put("motionProfile", motionProfile); put("hostLayer", t.host); put("objectId", t.objId)
            put("signature", if (signed) sigLabel else "unsigned (local pack)")
            put("props", JSONObject().apply {
                put("fill", "@$fillTok"); put("corner", corner.toInt()); put("borderColor", "@$borderTok")
                put("borderAlpha", "%.2f".format(borderAlpha)); put("padding", padding.toInt()); put("gap", gap.toInt())
                put("blurRadius", blurRadius.toInt()); put("elevation", elevation.toInt()); put("labelAlign", labelAlign)
                put("coverColumns", 4); put("mainColumns", 6); put("order", JSONArray(order.toList()))
            })
        }
        val uri = keyUri
        status = "Building pack…"
        CoroutineScope(Dispatchers.Main + SupervisorJob()).launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    val keyFile = uri?.let {
                        val tmp = File(ctx.cacheDir, "dev-pack-key.der")
                        ctx.contentResolver.openInputStream(it)?.use { input -> tmp.outputStream().use { o -> input.copyTo(o) } }
                        tmp
                    }
                    PackWriter.write(ctx, json, keyFile)
                }
            }
            result.onSuccess { written ->
                status = "Pack written: Downloads/UnboltPacks/${written.file.name}" +
                    (written.keyId?.let { " · signed $it" } ?: " · unsigned")
                runCatching { PackWriter.share(ctx, written) }
                    .onFailure { status = "Pack written, share failed: ${it.message}" }
            }.onFailure { status = "Export failed: ${it.message}" }
        }
    }
    val ubPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) runCatching {
            val raw = ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: error("Empty file")
            val obj = JSONObject(raw); val p = obj.getJSONObject("props"); pushUndo()
            palName = obj.optString("palette", palName); motionProfile = obj.optString("motionProfile", motionProfile)
            fillTok = p.optString("fill", "@surface").removePrefix("@"); corner = p.optDouble("corner", 24.0).toFloat()
            borderTok = p.optString("borderColor", "@primary").removePrefix("@"); borderAlpha = p.optDouble("borderAlpha", 0.32).toFloat()
            padding = p.optDouble("padding", 16.0).toFloat(); gap = p.optDouble("gap", 10.0).toFloat()
            blurRadius = p.optDouble("blurRadius", 12.0).toFloat(); elevation = p.optDouble("elevation", 4.0).toFloat()
            labelAlign = p.optString("labelAlign", "start")
            p.optJSONArray("order")?.let { arr -> order.clear(); for (i in 0 until arr.length()) order.add(arr.getString(i)) }
            status = "Loaded .ubpack (${obj.optString("objectId", "suite")})"
        }.onFailure { status = "Invalid .ubpack: ${it.message}" }
    }
    val keyPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            keyUri = uri
            sigLabel = "signed (${uri.lastPathSegment?.substringAfterLast('/') ?: "key"})"
            status = "Signing key attached"
        }
    }
    val shapeFontMult = when { cardShape == "Pill" && foldMode == "Cover" -> 0.84f; cardShape == "Pill" -> 0.90f; foldMode == "Cover" -> 0.92f; else -> 1.0f }
    val target = WsPresets[pIdx]
    fun applyWorkspaceAsWidget(targetId: Int = android.appwidget.AppWidgetManager.INVALID_APPWIDGET_ID) {
        runCatching {
            val grid = when { foldMode == "Flex Mode" -> "4x3"; else -> "4x2" }
            val alignTag = when (labelAlign) { "center" -> "[C]"; "end" -> "[R]"; else -> "[L]" }
            val pillEdge = if (cardShape == "Pill") 0.20f else 0.10f; val alignX = when (labelAlign) { "center" -> 0.5f; "end" -> 1f - pillEdge; else -> pillEdge }
            val fStart = customFillStart ?: tokColor(fillTok).toArgb()
            val fEnd = if (fillStyleMode == "Solid") fStart else (customFillEnd ?: pal.bg.toArgb())
            val oStart = customOutlineStart ?: tokColor(borderTok).copy(alpha = borderAlpha.coerceIn(0.24f, 0.95f)).toArgb()
            val oEnd = customOutlineEnd ?: pal.primary.copy(alpha = borderAlpha.coerceIn(0.20f, 0.90f)).toArgb()
            val primaryInt = customTextColor ?: customOutlineStart ?: pal.primary.toArgb()
            val titleTextInt = customTextColor ?: 0xFFF8FAFC.toInt()
            val metaTextInt = customTextColor?.let { androidx.core.graphics.ColorUtils.setAlphaComponent(it, 215) } ?: 0xFFCBD5E1.toInt()
            val gradModeWire = when {
                fillStyleMode == "Radial" -> "RADIAL_GLOW"
                fillStyleMode == "Linear" && outlineStyleMode == "Gradient Rim" -> "FULL_GRADIENT"
                fillStyleMode == "Linear" -> "GRADIENT_FILL"
                outlineStyleMode == "Gradient Rim" -> "GRADIENT_OUTLINE"
                else -> "SOLID_DARK"
            }
            val wsLayers = listOf(
                KustomLayer("ws_badge", "Badge", KustomLayerType.TEXT, "$alignTag${(if ("Badge" in hiddenSlots) "" else (slotOverrides["Badge"] ?: target.badge))} || ${target.appTag}", alignX, 0.17f, 0.88f, 24f, 10.5f, true, primaryInt, 0.20f, 12f),
                KustomLayer("ws_title", "Title", KustomLayerType.TEXT, "$alignTag${(if ("Title" in hiddenSlots) "" else (slotOverrides["Title"] ?: target.pTitle))}", alignX, 0.36f, 0.90f, 28f, 15.5f * (sysFontScale * shapeFontMult), true, titleTextInt, 0f, 10f),
                KustomLayer("ws_val", "Value", KustomLayerType.TEXT, "$alignTag${(if ("Value" in hiddenSlots) "" else (slotOverrides["Value"] ?: target.pVal))}", alignX, 0.55f, 0.90f, 36f, 23f * (sysFontScale * shapeFontMult), true, primaryInt, 0f, 10f),
                KustomLayer("ws_meta", "Meta", KustomLayerType.TEXT, "$alignTag${(if ("Meta" in hiddenSlots) "" else (slotOverrides["Meta"] ?: target.pMeta))}", alignX, 0.72f, 0.90f, 22f, 11.5f * (sysFontScale * shapeFontMult), sysBoldText, metaTextInt, 0f, 10f),
                KustomLayer("ws_cta", "CTA Pill", KustomLayerType.TEXT, "$alignTag${(if ("CTA Pill" in hiddenSlots) "" else (slotOverrides["CTA Pill"] ?: target.pAct))}", alignX, 0.88f, 0.60f, 24f, 11f, true, primaryInt, 0.22f, 14f)
            )
            val exportLayers = wsLayers
            UnboltNativeWidget.saveStudioState(
                ctx, "${target.chip} ($palName)", grid, fStart, if (showWall || fillStyleMode == "Glass") (1f - (blurRadius / 42f)).coerceIn(0.68f, 0.90f) else 0.98f,
                oStart, when (cardShape) { "Pill" -> 99f; "Sharp" -> 4f; else -> corner.coerceIn(8f, 36f) }, gradModeWire, fStart, fEnd, exportLayers,
                if (fillStyleMode == "Glass") "Frosted Glass" else "Solid Dark",
                if (outlineStyleMode == "None") "None" else "Glow Neon", "Pill", "Standard", wsFont,
                gradAngle, oStart, oEnd, if (outlineStyleMode == "None") 0f else outlineWidthDp,
                cardShape, targetId
            )
            status = if (targetId == android.appwidget.AppWidgetManager.INVALID_APPWIDGET_ID) UnboltNativeWidget.pinToHomeScreen(ctx, grid) else "Updated widget #$targetId ($grid · ${target.chip})"
            android.widget.Toast.makeText(ctx, status, android.widget.Toast.LENGTH_SHORT).show()
        }.onFailure {
            status = "Widget error: ${it.message}"
        }
    }
    val hAlign = when (labelAlign) { "center" -> Alignment.CenterHorizontally; "End", "end" -> Alignment.End; else -> Alignment.Start }
    val shapeExtraH = when (cardShape) { "Pill" -> 18f; "Sharp" -> -2f; else -> 2f }; val effPad = PaddingValues(horizontal = ((if (foldMode == "Cover") padding * 0.88f else padding) + shapeExtraH).dp, vertical = (if (foldMode == "Cover") padding * 0.82f else padding).dp)

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        WorkspaceSectionCard(accentColor = DevColors.SignalPurple) { Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) { Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) { Text("STUDIO · WORKSPACES", color = DevColors.SignalPurple, fontSize = 9.5.sp, fontWeight = FontWeight.Bold); Text("Suite Cards & Foldable Rules", color = DevColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold) }; Text("$palName · $oneUi", color = DevColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Medium) } }
        WorkspaceSectionCard(accentColor = pal.primary) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Live preview", color = DevColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Box(Modifier.clip(CircleShape).background(pal.primary.copy(0.18f)).padding(horizontal = 7.dp, vertical = 2.dp)) { Text("PINNED", color = pal.primary, fontSize = 9.5.sp, fontWeight = FontWeight.Bold) }
                }
                Text("$palName · $effectiveOneUi · $foldMode", color = DevColors.TextSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(corner.dp))) {
                if (showWall) {
                    if (wallBmp != null) {
                        Image(bitmap = wallBmp, contentDescription = null, modifier = Modifier.matchParentSize(), contentScale = ContentScale.Crop)
                    } else {
                        Box(Modifier.matchParentSize().background(Brush.linearGradient(listOf(Color(0xFF1E103A), Color(0xFF0B192C), Color(0xFF102A24)))))
                    }
                    Box(Modifier.matchParentSize().background(Color.Black.copy(0.35f)))
                }
                val cardAlpha = if (showWall || fillStyleMode == "Glass") (1f - (blurRadius / 42f)).coerceIn(0.68f, 0.90f) else 0.96f
                val prevFill1 = (customFillStart?.let { Color(it) } ?: tokColor(fillTok)).copy(cardAlpha)
                val prevFill2 = (if (fillStyleMode == "Solid") (customFillStart?.let { Color(it) } ?: tokColor(fillTok)) else (customFillEnd?.let { Color(it) } ?: pal.bg)).copy(cardAlpha)
                val prevOut1 = (customOutlineStart?.let { Color(it) } ?: tokColor(borderTok)).copy(borderAlpha.coerceIn(0f, 1f))
                val prevOut2 = (if (outlineStyleMode == "Gradient Rim") (customOutlineEnd?.let { Color(it) } ?: pal.primary) else (customOutlineStart?.let { Color(it) } ?: tokColor(borderTok))).copy(borderAlpha.coerceIn(0f, 1f))
                val fLum = (0.299f * prevFill1.red + 0.587f * prevFill1.green + 0.114f * prevFill1.blue)
                val isBrightFill = fLum > 0.36f
                val prevAccent = customTextColor?.let { Color(it) } ?: if (isBrightFill) Color(0xFFF8FAFC) else (customOutlineStart?.let { Color(it) } ?: pal.primary)
                val prevPillBg = if (isBrightFill) Color(0xFF090D16).copy(0.55f) else prevAccent.copy(0.20f)
                val prevTitleCol = customTextColor?.let { Color(it) } ?: Color(0xFFF8FAFC)
                val prevMetaCol = customTextColor?.let { Color(it).copy(0.88f) } ?: Color(0xFFE2E8F0)
                val prevFont = when (wsFont) {
                    "JetBrains Mono" -> FontFamily.Monospace
                    "Editorial Serif" -> FontFamily.Serif
                    "Clean Sans" -> FontFamily.Default
                    else -> FontFamily.SansSerif
                }
                val prevWeight = when {
                    sysBoldText || wsFont == "One UI Display" -> FontWeight.Black
                    wsFont == "Google Sans" -> FontWeight.Bold
                    wsFont == "Clean Sans" -> FontWeight.Medium
                    else -> FontWeight.SemiBold
                }
                val prevSpacing = when (wsFont) {
                    "JetBrains Mono" -> 0.6.sp
                    "One UI Display" -> (-0.5).sp
                    "Editorial Serif" -> 0.3.sp
                    else -> 0.sp
                }
                val prevBorderW = if (outlineStyleMode == "None") 0.dp else outlineWidthDp.dp
                val prevShape = when (cardShape) { "Pill" -> CircleShape; "Sharp" -> RoundedCornerShape(4.dp); else -> RoundedCornerShape(corner.dp) }
                Box(Modifier.fillMaxWidth().shadow(if (showWall) 0.dp else elevation.dp, prevShape).clip(prevShape).background(run {
                    val rad = Math.toRadians(gradAngle.toDouble())
                    val dx = kotlin.math.cos(rad).toFloat()
                    val dy = kotlin.math.sin(rad).toFloat()
                    if (fillStyleMode == "Radial") Brush.radialGradient(listOf(prevFill1, prevFill2))
                    else Brush.linearGradient(
                        listOf(prevFill1, prevFill2),
                        start = androidx.compose.ui.geometry.Offset(if (dx >= 0f) 0f else 800f, if (dy >= 0f) 0f else 400f),
                        end = androidx.compose.ui.geometry.Offset(if (dx >= 0f) 800f * dx.coerceAtLeast(0.2f) else 0f, if (dy >= 0f) 400f * dy.coerceAtLeast(0.2f) else 0f)
                    )
                }).border(prevBorderW, Brush.linearGradient(listOf(prevOut1, prevOut2)), prevShape).padding(effPad)) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = hAlign, verticalArrangement = Arrangement.spacedBy(gap.dp)) {
                    order.forEach { slot ->
                        when (slot) {
                            "icon" -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Box(Modifier.clip(CircleShape).background(prevPillBg).padding(horizontal = 9.dp, vertical = 3.5.dp)) { Text((if ("Badge" in hiddenSlots) "" else (slotOverrides["Badge"] ?: target.badge)), color = prevAccent, fontSize = (10f * (sysFontScale * shapeFontMult)).sp, fontWeight = FontWeight.Bold, fontFamily = prevFont, letterSpacing = prevSpacing) }
                                Text(target.appTag, color = prevMetaCol.copy(0.75f), fontSize = (10f * (sysFontScale * shapeFontMult)).sp, fontWeight = FontWeight.SemiBold, fontFamily = prevFont)
                            }
                            "title" -> Text((if ("Title" in hiddenSlots) "" else (slotOverrides["Title"] ?: target.pTitle)), color = prevTitleCol, fontSize = (15f * (sysFontScale * shapeFontMult)).sp, fontWeight = prevWeight, fontFamily = prevFont, letterSpacing = prevSpacing)
                            "value" -> Text((if ("Value" in hiddenSlots) "" else (slotOverrides["Value"] ?: target.pVal)), color = prevAccent, fontSize = (26f * (sysFontScale * shapeFontMult)).sp, fontWeight = if (wsFont == "Clean Sans") FontWeight.Bold else FontWeight.Black, fontFamily = prevFont, letterSpacing = prevSpacing)
                            "meta" -> Text((if ("Meta" in hiddenSlots) "" else (slotOverrides["Meta"] ?: target.pMeta)), color = prevMetaCol, fontSize = (11.5f * (sysFontScale * shapeFontMult)).sp, fontWeight = if (sysBoldText) FontWeight.SemiBold else FontWeight.Normal, fontFamily = prevFont)
                            "action" -> Box(Modifier.clip(CircleShape).background(prevPillBg).border(1.dp, prevAccent.copy(0.55f), CircleShape).padding(horizontal = 13.dp, vertical = 5.5.dp)) { Text((if ("CTA Pill" in hiddenSlots) "" else (slotOverrides["CTA Pill"] ?: target.pAct)), color = prevTitleCol, fontSize = (11f * (sysFontScale * shapeFontMult)).sp, fontWeight = FontWeight.SemiBold, fontFamily = prevFont) }
                        }
                    }
                }
            }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.clip(RoundedCornerShape(9.dp)).background(if (showWall) DevColors.TelemetryCyan.copy(0.18f) else DevColors.BgVoid).border(1.dp, if (showWall) DevColors.TelemetryCyan else DevColors.BorderSubtle, RoundedCornerShape(9.dp)).oneUiPressScale().snappyClick { showWall = !showWall }.padding(horizontal = 10.dp, vertical = 6.dp), contentAlignment = Alignment.Center) {
                    Text(if (showWall) "Wallpaper: ON" else "Wallpaper", color = if (showWall) DevColors.TelemetryCyan else DevColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
                listOf("Cover", "Unfolded", "Flex Mode").forEach { fm ->
                    val sel = foldMode == fm
                    Box(Modifier.weight(1f).clip(RoundedCornerShape(9.dp)).background(if (sel) pal.primary.copy(0.18f) else DevColors.BgVoid).border(1.dp, if (sel) pal.primary else DevColors.BorderSubtle, RoundedCornerShape(9.dp)).oneUiPressScale().snappyClick { foldMode = fm }.padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                        Text(fm, color = if (sel) pal.primary else DevColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Presets & Layers", "Style & Colours", "Shape & Layout", "Grid & Pin").forEachIndexed { idx, lbl ->
                val sel = subTab == idx
                Box(Modifier.clip(CircleShape).background(if (sel) DevColors.SignalPurple.copy(0.20f) else DevColors.BgVoid).border(1.dp, if (sel) DevColors.SignalPurple else DevColors.BorderSubtle, CircleShape).oneUiPressScale().snappyClick { subTab = idx }.padding(horizontal = 12.dp, vertical = 7.dp)) {
                    Text(lbl, color = if (sel) Color(0xFFC4B5FD) else DevColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (subTab == 0) {
                WorkspaceSectionCard(accentColor = DevColors.SignalPurple) {
                    Text("STUDIO · WORKSPACES", color = DevColors.SignalPurple, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                    Text("Suite Cards, Tokens & Foldable Rules", color = DevColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                    Text("Customize shared card layouts, semantic palettes, and One UI / foldable rules across Manager, Hub, PolyQon, and Home.", color = DevColors.TextSecondary, fontSize = 12.sp)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.weight(1f).clip(CircleShape).background(DevColors.BuilderAmber.copy(0.14f)).border(1.dp, DevColors.BuilderAmber.copy(0.65f), CircleShape).oneUiPressScale().snappyClick { onOpenIconStudio() }.padding(vertical = 7.dp), contentAlignment = Alignment.Center) { Text("Edit Icons →", color = DevColors.BuilderAmber, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold) }
                        Box(Modifier.weight(1f).clip(CircleShape).background(DevColors.TelemetryCyan.copy(0.14f)).border(1.dp, DevColors.TelemetryCyan.copy(0.65f), CircleShape).oneUiPressScale().snappyClick { onOpenWidgetStudio() }.padding(vertical = 7.dp), contentAlignment = Alignment.Center) { Text("Edit Widget →", color = DevColors.TelemetryCyan, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold) }
                    }
                    // Export lives at the top of the tab, not at the end of a long scroll: it
                    // is the hand-off to Unpaq and the one action a user comes here for.
                    Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.weight(1f).clip(CircleShape).background(DevColors.ForgeEmerald.copy(0.18f)).border(1.dp, DevColors.ForgeEmerald, CircleShape).oneUiPressScale().snappyClick { exportPack(keyUri != null) }.padding(vertical = 9.dp), contentAlignment = Alignment.Center) {
                            Text("Export .ubpack", color = DevColors.ForgeEmerald, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                        }
                        Box(Modifier.weight(1f).clip(CircleShape).background(DevColors.SignalPurple.copy(0.16f)).border(1.dp, DevColors.SignalPurple, CircleShape).oneUiPressScale().snappyClick { keyPicker.launch("*/*") }.padding(vertical = 9.dp), contentAlignment = Alignment.Center) {
                            Text("Signing key…", color = Color(0xFFA5B4FC), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    // The receipt Unpaq announces after a successful import (suite_receipts).
                    // Until now the event was recorded and never shown, so the hand-off had no
                    // visible confirmation on this side (2026-12-07).
                    run {
                        val receipts = remember { ctx.getSharedPreferences("suite_receipts", Context.MODE_PRIVATE) }
                        val installedId = receipts.getString("last_pack_installed_id", null)
                        val installedAt = receipts.getLong("last_pack_installed_at", 0L)
                        val ago = if (installedAt > 0L) {
                            val mins = ((System.currentTimeMillis() - installedAt) / 60000).coerceAtLeast(0)
                            when {
                                mins < 1 -> "just now"
                                mins < 60 -> "$mins min ago"
                                else -> "${mins / 60} h ago"
                            }
                        } else ""
                        Text(
                            if (installedId.isNullOrBlank()) "No install receipt from Unpaq yet"
                            else "Unpaq installed $installedId" + if (ago.isNotEmpty()) " · $ago" else "",
                            color = if (installedId.isNullOrBlank()) DevColors.TextSecondary else DevColors.ForgeEmerald,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                }
                WorkspaceSectionCard(accentColor = DevColors.BuilderAmber, title = "Suite Card Presets", subtitle = "Real cards from Manager, Hub, PolyQon & Home") {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        WsPresets.forEachIndexed { idx, pr ->
                            val sel = pIdx == idx
                            Box(Modifier.clip(CircleShape).background(if (sel) DevColors.TelemetryCyan.copy(0.18f) else DevColors.BgVoid).border(1.dp, if (sel) DevColors.TelemetryCyan else DevColors.BorderSubtle, CircleShape).oneUiPressScale().snappyClick {
                                pushUndo(); pIdx = idx; palName = pr.palette; corner = pr.corner; padding = pr.pad; gap = pr.gap; blurRadius = pr.blur; status = "Loaded ${pr.chip} preset"
                            }.padding(horizontal = 14.dp, vertical = 8.dp)) { Text(pr.chip, color = if (sel) DevColors.TelemetryCyan else DevColors.TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Text("One UI Target", color = DevColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold); Text(if (oneUi == "Auto") "Auto ($detectedOneUi)" else oneUi, color = DevColors.BuilderAmber, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
                    Text("Device Sync: $detectedOneUi · $autoFold · Font ${((sysFontScale * shapeFontMult) * 100).toInt()}%${if (sysBoldText) " Bold" else ""}${if (reduceTrans) " · Solid Glass" else ""}", color = DevColors.TextSecondary, fontSize = 11.sp)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Auto", "One UI 5.1", "One UI 6.1", "One UI 7", "One UI 8", "One UI 8.5", "One UI 9").forEach { ver ->
                            val sel = oneUi == ver
                            val lbl = if (ver == "Auto") "Auto ($detectedOneUi)" else ver
                            Box(Modifier.clip(CircleShape).background(if (sel) DevColors.BuilderAmber.copy(0.16f) else DevColors.BgVoid).border(1.dp, if (sel) DevColors.BuilderAmber else DevColors.BorderSubtle, CircleShape).oneUiPressScale().snappyClick {
                                oneUi = ver
                                val targetVer = if (ver == "Auto") detectedOneUi else ver
                                corner = when { targetVer.contains("5.1") -> 18f; targetVer.contains("6.1") -> 20f; targetVer.contains("7") -> 24f; else -> 26f }
                                blurRadius = if (reduceTrans || targetVer.contains("5.1") || targetVer.contains("6.1")) 0f else 14f
                                status = "Synced geometry to $targetVer"
                            }.padding(horizontal = 13.dp, vertical = 7.dp)) { Text(lbl, color = if (sel) DevColors.BuilderAmber else DevColors.TextSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) }
                        }
                    }
                }
                WorkspaceSectionCard(accentColor = DevColors.BuilderAmber, title = "Layers & Elements", subtitle = "Tap any slot to reorder, show/hide, or edit text", trailingBadge = "${order.size} layers") {
                    order.forEachIndexed { idx, slotName ->
                        val isSelSlot = selectedSlot == slotName
                        val isHidden = slotName in hiddenSlots
                        Column(
                            Modifier.fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isSelSlot) DevColors.BuilderAmber.copy(0.16f) else DevColors.CardElevated)
                                .border(1.dp, if (isSelSlot) DevColors.BuilderAmber else DevColors.BorderSubtle, RoundedCornerShape(12.dp))
                                .oneUiPressScale()
                                .snappyClick { selectedSlot = slotName }
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                                Text(
                                    "${idx + 1}. ${slotName.replaceFirstChar { it.uppercase() }}${if (isSelSlot) " · EDITING" else ""}",
                                    color = if (isSelSlot) DevColors.BuilderAmber else DevColors.TextPrimary,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(if (isHidden) "Hidden" else "Visible", color = if (isHidden) DevColors.AlertRose else DevColors.ForgeEmerald, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            }
                            if (isSelSlot) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Box(Modifier.weight(1f).clip(CircleShape).background(DevColors.BgVoid).border(1.dp, DevColors.BorderSubtle, CircleShape).snappyClick { if (idx > 0) { pushUndo(); Collections.swap(order, idx, idx - 1) } }.padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                                        Text("Move Up", color = DevColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                    Box(Modifier.weight(1f).clip(CircleShape).background(DevColors.BgVoid).border(1.dp, DevColors.BorderSubtle, CircleShape).snappyClick { if (idx < order.lastIndex) { pushUndo(); Collections.swap(order, idx, idx + 1) } }.padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                                        Text("Move Down", color = DevColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                    Box(Modifier.weight(1f).clip(CircleShape).background(if (isHidden) DevColors.ForgeEmerald.copy(0.16f) else DevColors.AlertRose.copy(0.16f)).border(1.dp, if (isHidden) DevColors.ForgeEmerald else DevColors.AlertRose, CircleShape).snappyClick { if (isHidden) hiddenSlots.remove(slotName) else hiddenSlots.add(slotName) }.padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                                        Text(if (isHidden) "Show Layer" else "Hide Layer", color = if (isHidden) DevColors.ForgeEmerald else DevColors.AlertRose, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                    val curVal = slotOverrides[selectedSlot].orEmpty()
                    OutlinedTextField(
                        value = curVal,
                        onValueChange = { if (it.isEmpty()) slotOverrides.remove(selectedSlot) else slotOverrides[selectedSlot] = it },
                        label = { Text("Override $selectedSlot Text (Blank = Preset)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            if (subTab == 1) {
                WorkspaceSectionCard(accentColor = DevColors.TelemetryCyan, title = "Suite Palettes · Style & Colours", subtitle = "Synced across Home, PolyQon, Hub & Manager") {
                    SuitePalettes.chunked(3).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { sp ->
                                val sel = palName == sp.name && customFillStart == null
                                Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(sp.surface).border(if (sel) 1.5.dp else 1.dp, if (sel) sp.primary else sp.line, RoundedCornerShape(14.dp)).oneUiPressScale().snappyClick {
                                    pushUndo(); palName = sp.name; customFillStart = null; customFillEnd = null; customOutlineStart = null; customOutlineEnd = null; customTextColor = null
                                }.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { listOf(sp.primary, sp.line, sp.surfaceAlt).forEach { c -> Box(Modifier.size(9.dp).clip(CircleShape).background(c)) } }
                                    Text(sp.name, color = Color(0xFFF8FAFC), fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                }
                            }
                        }
                    }
                    HorizontalDivider(color = DevColors.BorderSubtle)
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                        Text("Apply Colours & Gradients To", color = DevColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Text(swatchTarget, color = DevColors.TelemetryCyan, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Fill", "Outline", "Text", "All").forEach { tgt ->
                            val sel = swatchTarget == tgt
                            Box(Modifier.weight(1f).clip(CircleShape).background(if (sel) DevColors.TelemetryCyan.copy(0.20f) else DevColors.BgVoid).border(1.dp, if (sel) DevColors.TelemetryCyan else DevColors.BorderSubtle, CircleShape).oneUiPressScale().snappyClick { swatchTarget = tgt }.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                                Text(tgt, color = if (sel) DevColors.TelemetryCyan else DevColors.TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Text("Card Fill Style", color = DevColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold); Text(fillStyleMode, color = Color(0xFFC4B5FD), fontSize = 12.sp) }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Solid", "Linear", "Radial", "Glass").forEach { fm ->
                            val sel = fillStyleMode == fm
                            Box(Modifier.weight(1f).clip(CircleShape).background(if (sel) DevColors.SignalPurple.copy(0.20f) else DevColors.BgVoid).border(1.dp, if (sel) DevColors.SignalPurple else DevColors.BorderSubtle, CircleShape).oneUiPressScale().snappyClick { pushUndo(); fillStyleMode = fm }.padding(vertical = 7.dp), contentAlignment = Alignment.Center) {
                                Text(fm, color = if (sel) Color(0xFFC4B5FD) else DevColors.TextSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Text("Card Outline Style", color = DevColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold); Text(outlineStyleMode, color = DevColors.BuilderAmber, fontSize = 12.sp) }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("None", "Hairline", "Solid", "Gradient Rim").forEach { om ->
                            val sel = outlineStyleMode == om
                            Box(Modifier.weight(1f).clip(CircleShape).background(if (sel) DevColors.BuilderAmber.copy(0.18f) else DevColors.BgVoid).border(1.dp, if (sel) DevColors.BuilderAmber else DevColors.BorderSubtle, CircleShape).oneUiPressScale().snappyClick { pushUndo(); outlineStyleMode = om; if (om != "None" && borderAlpha < 0.35f) borderAlpha = 0.72f }.padding(vertical = 7.dp), contentAlignment = Alignment.Center) {
                                Text(om, color = if (sel) DevColors.BuilderAmber else DevColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Text("Outline Opacity", color = DevColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold); Text("${(borderAlpha * 100).toInt()}%", color = DevColors.TextSecondary, fontSize = 12.sp) }
                    Slider(value = borderAlpha, onValueChange = { borderAlpha = it }, valueRange = 0f..1f)
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Text("Outline Width & Gradient Angle", color = DevColors.TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold); Text("${"%.1f".format(outlineWidthDp)}dp · ${gradAngle.toInt()}°", color = DevColors.TextSecondary, fontSize = 11.5.sp) }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("1.0dp" to 1.0f, "1.5dp" to 1.5f, "2.2dp" to 2.2f).forEach { (lbl, wVal) ->
                            val sel = kotlin.math.abs(outlineWidthDp - wVal) < 0.2f
                            Box(Modifier.weight(1f).clip(CircleShape).background(if (sel) DevColors.TelemetryCyan.copy(0.16f) else DevColors.BgVoid).border(1.dp, if (sel) DevColors.TelemetryCyan else DevColors.BorderSubtle, CircleShape).oneUiPressScale().snappyClick { outlineWidthDp = wVal }.padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                                Text(lbl, color = if (sel) DevColors.TelemetryCyan else DevColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        listOf("45°" to 45f, "135°" to 135f, "180°" to 180f).forEach { (lbl, aVal) ->
                            val sel = kotlin.math.abs(gradAngle - aVal) < 5f
                            Box(Modifier.weight(1f).clip(CircleShape).background(if (sel) DevColors.SignalPurple.copy(0.18f) else DevColors.BgVoid).border(1.dp, if (sel) DevColors.SignalPurple else DevColors.BorderSubtle, CircleShape).oneUiPressScale().snappyClick { gradAngle = aVal }.padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                                Text(lbl, color = if (sel) Color(0xFFC4B5FD) else DevColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    Text("PolyQon Gradient Swatches (Tap to Apply to $swatchTarget)", color = DevColors.TextSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                    val polyGrads = listOf(
                        Triple("Aurora", 0xFF10B981.toInt(), 0xFF38BDF8.toInt()),
                        Triple("Neon Dusk", 0xFF8550E4.toInt(), 0xFFEC4899.toInt()),
                        Triple("Solar Flare", 0xFFF59E0B.toInt(), 0xFFEF4444.toInt()),
                        Triple("Cyber Ice", 0xFF38BDF8.toInt(), 0xFF6366F1.toInt()),
                        Triple("Deep Space", 0xFF1E1B4B.toInt(), 0xFF0F172A.toInt()),
                        Triple("Emerald Night", 0xFF064E3B.toInt(), 0xFF022C22.toInt())
                    )
                    polyGrads.chunked(2).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { (gName, c1, c2) ->
                                Box(Modifier.weight(1f).clip(RoundedCornerShape(11.dp)).background(Brush.horizontalGradient(listOf(Color(c1), Color(c2)))).border(1.dp, Color.White.copy(0.28f), RoundedCornerShape(11.dp)).oneUiPressScale().snappyClick {
                                    pushUndo()
                                    if (swatchTarget in listOf("Fill", "Both", "All")) { customFillStart = c1; customFillEnd = c2; if (fillStyleMode == "Solid" || fillStyleMode == "Glass") fillStyleMode = "Linear" }
                                    if (swatchTarget in listOf("Outline", "Both", "All")) { customOutlineStart = c1; customOutlineEnd = c2; outlineStyleMode = "Gradient Rim"; borderAlpha = 0.85f }
                                    if (swatchTarget in listOf("Text", "All")) { customTextColor = c1 }
                                    status = "Applied $gName gradient to $swatchTarget"
                                }.padding(vertical = 8.dp, horizontal = 10.dp), contentAlignment = Alignment.Center) {
                                    Text(gName, color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                }
                            }
                        }
                    }
                    Text("Standard Colour Swatches (Tap to Apply to $swatchTarget)", color = DevColors.TextSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                    val stdSwatches = listOf(0xFF070B14.toInt(), 0xFF0F172A.toInt(), 0xFF1E1B4B.toInt(), 0xFFF8FAFC.toInt(), 0xFF38BDF8.toInt(), 0xFF10B981.toInt(), 0xFF8550E4.toInt(), 0xFFEC4899.toInt(), 0xFFF59E0B.toInt())
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        stdSwatches.forEach { hex ->
                            Box(Modifier.weight(1f).height(28.dp).clip(RoundedCornerShape(8.dp)).background(Color(hex)).border(1.dp, Color.White.copy(0.32f), RoundedCornerShape(8.dp)).oneUiPressScale().snappyClick {
                                pushUndo()
                                if (swatchTarget in listOf("Fill", "Both", "All")) { customFillStart = hex; customFillEnd = hex; fillStyleMode = "Solid" }
                                if (swatchTarget in listOf("Outline", "Both", "All")) { customOutlineStart = hex; customOutlineEnd = hex; outlineStyleMode = "Solid"; borderAlpha = 0.88f }
                                if (swatchTarget in listOf("Text", "All")) { customTextColor = hex }
                                status = "Applied #${Integer.toHexString(hex).uppercase().takeLast(6)} to $swatchTarget"
                            })
                        }
                    }
                    HorizontalDivider(color = DevColors.BorderSubtle)
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                        Text("Text Colour", color = DevColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Text(customTextColor?.let { "#${Integer.toHexString(it).uppercase().takeLast(6)}" } ?: "Auto (Palette)", color = DevColors.TelemetryCyan, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Auto" to null, "White" to 0xFFF8FAFC.toInt(), "Cyan" to 0xFF38BDF8.toInt(), "Mint" to 0xFF34D399.toInt(), "Amber" to 0xFFFBBF24.toInt(), "Violet" to 0xFFC4B5FD.toInt(), "Rose" to 0xFFF472B6.toInt(), "Dark" to 0xFF090D16.toInt()).forEach { (tLbl, tHex) ->
                            val sel = customTextColor == tHex
                            Box(Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).background(tHex?.let { Color(it).copy(0.22f) } ?: DevColors.BgVoid).border(if (sel) 1.5.dp else 1.dp, if (sel) DevColors.TelemetryCyan else DevColors.BorderSubtle, RoundedCornerShape(8.dp)).oneUiPressScale().snappyClick {
                                pushUndo(); customTextColor = tHex; status = "Text colour: $tLbl"
                            }.padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                                Text(tLbl, color = tHex?.let { if (it == 0xFF090D16.toInt()) Color(0xFFCBD5E1) else Color(it) } ?: DevColors.TextSecondary, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Text("Card Typography / Font", color = DevColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold); Text(wsFont, color = DevColors.ForgeEmerald, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Samsung One", "One UI Display", "Google Sans", "Clean Sans", "JetBrains Mono", "Editorial Serif").forEach { fName ->
                            val sel = wsFont == fName
                            Box(Modifier.clip(CircleShape).background(if (sel) DevColors.ForgeEmerald.copy(0.20f) else DevColors.BgVoid).border(1.dp, if (sel) DevColors.ForgeEmerald else DevColors.BorderSubtle, CircleShape).oneUiPressScale().snappyClick { pushUndo(); wsFont = fName; status = "Font set to $fName" }.padding(horizontal = 13.dp, vertical = 7.dp)) {
                                Text(fName, color = if (sel) DevColors.ForgeEmerald else DevColors.TextSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            }
                        }
                    }
                }
            }
            if (subTab == 2) {
                WorkspaceSectionCard(accentColor = DevColors.ForgeEmerald, title = "Card Geometry, Motion & Slot Order") {
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Text("Widget Outer Shape", color = DevColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold); Text(cardShape, color = DevColors.ForgeEmerald, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Squircle", "Pill", "Rounded", "Sharp").forEach { shp ->
                            val sel = cardShape == shp
                            Box(Modifier.weight(1f).clip(CircleShape).background(if (sel) DevColors.ForgeEmerald.copy(0.20f) else DevColors.BgVoid).border(1.dp, if (sel) DevColors.ForgeEmerald else DevColors.BorderSubtle, CircleShape).oneUiPressScale().snappyClick {
                                pushUndo(); cardShape = shp; corner = when (shp) { "Pill" -> 48f; "Sharp" -> 4f; "Rounded" -> 14f; else -> 24f }
                            }.padding(vertical = 7.dp), contentAlignment = Alignment.Center) {
                                Text(shp, color = if (sel) DevColors.ForgeEmerald else DevColors.TextSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Text("Global Corner Radius", color = DevColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold); Text("${corner.toInt()} dp", color = DevColors.TextSecondary, fontSize = 12.sp) }
                    Slider(value = corner, onValueChange = { corner = it }, valueRange = 0f..32f)
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Text("Inner Padding", color = DevColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold); Text("${padding.toInt()} dp", color = DevColors.TextSecondary, fontSize = 12.sp) }
                    Slider(value = padding, onValueChange = { padding = it }, valueRange = 8f..28f)
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Text("Slot Gap", color = DevColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold); Text("${gap.toInt()} dp", color = DevColors.TextSecondary, fontSize = 12.sp) }
                    Slider(value = gap, onValueChange = { gap = it }, valueRange = 4f..20f)
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Text("Panel Blur", color = DevColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold); Text("${blurRadius.toInt()} dp", color = DevColors.TextSecondary, fontSize = 12.sp) }
                    Slider(value = blurRadius, onValueChange = { blurRadius = it }, valueRange = 0f..28f)
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Text("Motion Profile", color = DevColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold); Text(motionProfile, color = DevColors.ForgeEmerald, fontSize = 12.sp) }
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Snappy One UI", "Spring Glass", "Reduced Motion").forEach { mp ->
                            val sel = motionProfile == mp
                            Box(Modifier.clip(CircleShape).background(if (sel) DevColors.ForgeEmerald.copy(0.18f) else DevColors.BgVoid).border(1.dp, if (sel) DevColors.ForgeEmerald else DevColors.BorderSubtle, CircleShape).oneUiPressScale().snappyClick { motionProfile = mp }.padding(horizontal = 12.dp, vertical = 7.dp)) { Text(mp, color = if (sel) DevColors.ForgeEmerald else DevColors.TextSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold) }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Text("Alignment", color = DevColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold); Text(labelAlign, color = DevColors.TextSecondary, fontSize = 12.sp) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Start", "Center", "End").forEach { opt ->
                            val sel = labelAlign == opt
                            Box(Modifier.clip(RoundedCornerShape(10.dp)).background(if (sel) DevColors.TelemetryCyan.copy(0.16f) else DevColors.BgVoid).border(1.dp, if (sel) DevColors.TelemetryCyan else DevColors.BorderSubtle, RoundedCornerShape(10.dp)).oneUiPressScale().snappyClick { pushUndo(); labelAlign = opt }.padding(horizontal = 14.dp, vertical = 7.dp)) { Text(opt, color = if (sel) DevColors.TelemetryCyan else DevColors.TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
                        }
                    }

                }
            }
            if (subTab == 3) {
                WorkspaceSectionCard(accentColor = DevColors.ForgeEmerald, title = "Pack & Community Shared Look", subtitle = "Exports .ubpack v2 for PolyQon & Unbolt Home") {
                    Text(status, color = DevColors.TextSecondary, fontSize = 12.sp)
                    Text("Signature: $sigLabel", color = DevColors.TextSecondary, fontSize = 11.5.sp)
                    val liveWidgets = remember(status) { UnboltNativeWidget.getActiveWidgetIds(ctx) }
                    Box(Modifier.fillMaxWidth().clip(CircleShape).background(DevColors.ForgeEmerald.copy(0.20f)).border(1.dp, DevColors.ForgeEmerald, CircleShape).oneUiPressScale().snappyClick { applyWorkspaceAsWidget() }.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                        Text("Pin New Widget to Home", color = DevColors.ForgeEmerald, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    if (liveWidgets.isNotEmpty()) {
                        Text("Active Home Widgets (Tap to Update Individually)", color = DevColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        liveWidgets.forEach { (wId, wLabel) ->
                            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(DevColors.BgVoid).border(1.dp, DevColors.TelemetryCyan.copy(0.55f), RoundedCornerShape(10.dp)).oneUiPressScale().snappyClick { applyWorkspaceAsWidget(wId) }.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                Text("Update → $wLabel", color = DevColors.TelemetryCyan, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.weight(1f).clip(CircleShape).background(DevColors.BgVoid).border(1.dp, DevColors.BorderSubtle, CircleShape).oneUiPressScale().snappyClick {
                            val p = undo.removeLastOrNull()
                            if (p != null) { palName = p.pal; fillTok = p.fill; corner = p.corner; borderTok = p.border; borderAlpha = p.bAlpha; padding = p.pad; gap = p.gap; blurRadius = p.blur; elevation = p.elev; labelAlign = p.align; motionProfile = p.motion; order.clear(); order.addAll(p.order); status = "Reverted change." } else status = "Nothing to undo."
                        }.padding(vertical = 10.dp), contentAlignment = Alignment.Center) { Text("Undo", color = DevColors.TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold) }
                        Box(Modifier.weight(1f).clip(CircleShape).background(DevColors.BgVoid).border(1.dp, DevColors.BorderSubtle, CircleShape).oneUiPressScale().snappyClick {
                            pushUndo(); palName = "Obsidian"; fillTok = "surface"; corner = 24f; borderTok = "primary"; borderAlpha = 0.32f; padding = 16f; gap = 10f; blurRadius = 12f; elevation = 4f; labelAlign = "start"; motionProfile = "Snappy One UI"; order.clear(); order.addAll(listOf("icon", "title", "value", "meta", "action")); status = "Reset to Obsidian defaults."
                        }.padding(vertical = 10.dp), contentAlignment = Alignment.Center) { Text("Reset", color = DevColors.TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold) }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.weight(1f).clip(CircleShape).background(DevColors.TelemetryCyan.copy(0.16f)).border(1.dp, DevColors.TelemetryCyan, CircleShape).oneUiPressScale().snappyClick { ubPicker.launch("*/*") }.padding(vertical = 10.dp), contentAlignment = Alignment.Center) { Text("Import .ubpack", color = DevColors.TelemetryCyan, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold) }
                        Box(Modifier.weight(1f).clip(CircleShape).background(DevColors.ForgeEmerald.copy(0.18f)).border(1.dp, DevColors.ForgeEmerald, CircleShape).oneUiPressScale().snappyClick { exportPack(false) }.padding(vertical = 10.dp), contentAlignment = Alignment.Center) { Text("Export .ubpack", color = DevColors.ForgeEmerald, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold) }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.weight(1f).clip(CircleShape).background(DevColors.SignalPurple.copy(0.16f)).border(1.dp, DevColors.SignalPurple, CircleShape).oneUiPressScale().snappyClick { keyPicker.launch("*/*") }.padding(vertical = 10.dp), contentAlignment = Alignment.Center) { Text("Signing key...", color = Color(0xFFA5B4FC), fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
                        Box(Modifier.weight(1f).clip(CircleShape).background(DevColors.SignalPurple.copy(0.22f)).border(1.dp, DevColors.SignalPurple, CircleShape).oneUiPressScale().snappyClick { exportPack(true) }.padding(vertical = 10.dp), contentAlignment = Alignment.Center) { Text("Sign & Export", color = Color(0xFFA5B4FC), fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold) }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }

    if (showGuide) {
        val (gTitle, gBody) = wsGuide[guideStep.coerceIn(0, wsGuide.lastIndex)]
        AlertDialog(
            onDismissRequest = { showGuide = false },
            containerColor = Color(0xFF0B0F1A),
            title = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("${guideStep + 1} OF ${wsGuide.size}", color = DevColors.SignalPurple, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Text(gTitle, color = DevColors.TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                }
            },
            text = { Text(gBody, color = DevColors.TextSecondary, fontSize = 13.sp) },
            dismissButton = { TextButton(onClick = { showGuide = false }) { Text("Close", color = DevColors.TextSecondary) } },
            confirmButton = { Button(onClick = { if (guideStep < wsGuide.lastIndex) guideStep++ else showGuide = false }) { Text(if (guideStep < wsGuide.lastIndex) "Next" else "Done") } }
        )
    }
}
