package com.unbolt.dev

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.ui.graphics.lerp
import androidx.compose.animation.core.spring
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.*
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private fun pageGuideContent(dockTab: Int, sub: Int): Pair<String, String> = when {
    dockTab == 0 ->
        "Icons — Quick Guide" to
        "1. Pick a suite app (Hub, Manager, PolyQon, Xposed, Home, Dev) and a preset style.\n" +
        "2. Use the top HUD for Wallpaper blur, Safe Grid, Outer Rim and 192/512/1024px export size.\n" +
        "3. Filter by Shape | Sizing | Colour | Pack, pick a swatch or PolyQon gradient, then export PNG + adaptive XMLs.\n\n" +
        "Tips (One UI 4-8.5 & Fold):\n" +
        "• One UI 6-8.5 Home: export at 1024px with the One UI Squircle mask for Theme Park and Icon Pack Studio.\n" +
        "• Fold cover screen: keep emblem size 82%-90% so glows stay inside the narrow rim."
    dockTab == 1 && sub == 0 ->
        "Unbolt Widget — Quick Guide" to
        "1. Pick a template (One UI Smoked Glass, Device Diagnostics, Root Health, Hub Channel) or import a .kwgt file.\n" +
        "2. Content Boxes style the pill fill, neon border, shape and padding separately from the outer card.\n" +
        "3. Colours gives swatches, PolyQon gradients, angle, reverse and opacity; Text & Font picks the typeface. Then Save & Sync.\n\n" +
        "Tips (One UI 4-8.5 & Fold):\n" +
        "• Use 4x2 or 5x2 on the inner screen, 2x2 or 4x1 on the cover screen.\n" +
        "• One UI Glass and Solid Dark keep text sharp over bright wallpapers."
    dockTab == 1 && sub == 1 ->
        "App Widgets — Quick Guide" to
        "1. Every suite widget (Manager stats, Hub pages, Dev telemetry) is built from the same layers as your own widgets.\n" +
        "2. Placed widgets show as LIVE here; Refresh Widgets repaints them after a change.\n" +
        "3. Edit jumps straight back into the widget studio with that layout loaded.\n\n" +
        "Tips (One UI 4-8.5 & Fold):\n" +
        "• One UI 8 rounded SystemUI cards use 24-28dp radius; One UI 5.1-6.1 use 18-22dp."
    dockTab == 3 ->
        "Packs — Quick Guide" to
        "1. Every export lands here as a signed .ubpack, newest first.\n" +
        "2. Send to Unpaq hands the pack over directly; Share sends the file anywhere; Delete asks nothing because it only touches this list.\n" +
        "3. Recent widget saves reopen in the widget studio with one tap.\n\n" +
        "Tips:\n" +
        "• Unpaq is the pack source. Dev only builds and hands over; nothing is uploaded."
    dockTab == 2 ->
        "Boot — Quick Guide" to
        "1. Choose a video or GIF; the cover screen is 968x2376 and the inner screen 1856x2160.\n" +
        "2. Pick a motion, set the length (12 fps, 99 frames per part) and watch the preview at real boot speed.\n" +
        "3. Encode: Dev writes bootsamsung.qmg / bootsamsungloop.qmg and decodes them back through the phone's own Qmage library to prove they play.\n\n" +
        "Tips (One UI 4-8.5 & Fold):\n" +
        "• Always export a loop part - a boot animation that ends can leave the panel on a still frame.\n" +
        "• Hand the pack to Unpaq/PolyQon, which installs it systemlessly and keeps a backup of the stock files."
    dockTab == 4 && sub == 0 ->
        "Appearance — Quick Guide" to
        "1. Pick the accent, card style and motion preset used across Dev.\n" +
        "2. Light and dark are separate: the pill in the header flips them live.\n\n" +
        "Tips:\n" +
        "• Accent changes flow into exported icons and widget layers, so pick it before exporting."
    dockTab == 4 && sub == 1 ->
        "Reports — Quick Guide" to
        "1. Send a bug, crash or idea straight to the maintainers: no account, no email app.\n" +
        "2. Attach build details (version, Android, model, One UI) — never a serial or a path.\n" +
        "3. Hand the same text to the prompt composer when you want a working prompt instead of a report.\n\n" +
        "Tips:\n" +
        "• Clear resolved debug bundles after a clean build so the list stays short."
    else ->
        "Dev — Quick Guide" to
        "Five tabs: Icons, Widgets, Packs, Boot, More.\n" +
        "More holds appearance, reports and the tour; device diagnostics is a widget you can add."
}

/**
 * The device diagnostics card that replaced the More-tab entry.
 *
 * It answers two questions in one row — how is this phone right now, and can I put that
 * on my launcher — so the old read-only screen is still reachable but never a dock tab.
 */
@androidx.compose.runtime.Composable
private fun DeviceWidgetCard(
    runRoot: (String) -> String,
    onAddAsWidget: () -> Unit,
    onFullTelemetry: () -> Unit,
) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val oneUi = androidx.compose.runtime.remember { OneUiCompatibility.detectOneUiLabel() }
    val rootMode = androidx.compose.runtime.remember { OneUiCompatibility.detectRootMode() }
    val battery = androidx.compose.runtime.remember {
        val i = ctx.registerReceiver(
            null,
            android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED),
        )
        val level = i?.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val temp = (i?.getIntExtra(android.os.BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10f
        "$level% · ${temp.toInt()}°C"
    }
    DevGlassCard(accentStart = DevColors.ForgeEmerald, accentEnd = DevColors.TelemetryCyan) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Device diagnostics", color = DevColors.TextPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        "${android.os.Build.MODEL} · $oneUi · $rootMode",
                        color = DevColors.TextSecondary, fontSize = 11.sp, maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "Battery $battery · SELinux ${if (oneUi.isNotEmpty()) "live" else "—"}",
                        color = DevColors.TextMuted, fontSize = 10.5.sp,
                    )
                }
                Box(Modifier.size(8.dp))
                Box(
                    Modifier.clip(RoundedCornerShape(10.dp))
                        .background(DevColors.ForgeEmerald.copy(0.14f))
                        .border(1.dp, DevColors.ForgeEmerald.copy(0.45f), RoundedCornerShape(10.dp))
                        .clickable { onAddAsWidget() }
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                ) { Text("Add as widget", color = DevColors.ForgeEmerald, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) }
            }
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                    .background(DevColors.TelemetryCyan.copy(0.10f))
                    .border(1.dp, DevColors.TelemetryCyan.copy(0.35f), RoundedCornerShape(10.dp))
                    .clickable { onFullTelemetry() }
                    .padding(vertical = 7.dp),
                contentAlignment = Alignment.Center,
            ) { Text("Full telemetry", color = DevColors.TelemetryCyan, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) }
        }
    }
    // keep the shell honest about which root backend it is reporting through
    androidx.compose.runtime.LaunchedEffect(Unit) { runCatching { runRoot("id -u") } }
}

/** Seeds the studio with the Device Diagnostics preset so "Add as widget" actually lands. */
private fun seedDeviceWidget(ctx: android.content.Context) {
    val preset = WidgetEngine.suiteInfoPresets.firstOrNull { it.title == "Device Diagnostics" } ?: return
    val arr = org.json.JSONArray()
    preset.layers.forEach { l ->
        arr.put(
            org.json.JSONObject()
                .put("id", l.id)
                .put("name", l.name)
                .put("type", l.type.name)
                .put("formula", l.formula)
                .put("xPercent", l.xPercent.toDouble())
                .put("yPercent", l.yPercent.toDouble())
                .put("widthPercent", l.widthPercent.toDouble())
                .put("heightDp", l.heightDp.toDouble())
                .put("fontSize", l.fontSize.toDouble())
                .put("bold", l.bold)
                .put("colorHex", l.colorHex)
                .put("bgAlpha", l.bgAlpha.toDouble())
                .put("cornerRadius", l.cornerRadius.toDouble())
                .put("progressValue", l.progressValue.toDouble())
                .put("visible", l.visible)
        )
    }
    ctx.getSharedPreferences("unbolt_native_widget_prefs", android.content.Context.MODE_PRIVATE)
        .edit()
        .putString("title", preset.title)
        .putString("gridSize", preset.gridSize)
        .putFloat("cornerRadius", preset.cornerRadius)
        .putFloat("bgAlpha", preset.bgAlpha)
        .putInt("bgColor", preset.bgColor)
        .putInt("borderColor", preset.borderColor)
        .putString("layersJson", arr.toString())
        .putBoolean("pending_studio_load", true)
        .apply()
}

/** True while the IME is on screen — back then belongs to the keyboard, not the dock. */
@androidx.compose.runtime.Composable
@kotlin.OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
private fun keyboardUp(): Boolean = androidx.compose.foundation.layout.WindowInsets.isImeVisible

private data class DevNavItem(val label: String, val icon: ImageVector, val tint: Color)
class MainActivity : ComponentActivity() {
    private var liveIntentTick by mutableIntStateOf(0)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleIncomingDebugReport(intent)
        DevAppearance.load(this)
        if (savedInstanceState == null) launchSplash()
        setContent {
            DevAppearance.systemDark = androidx.compose.foundation.isSystemInDarkTheme()
            val darkTheme = DevAppearance.isDark
            var dockTab by remember { mutableIntStateOf(if (intent?.action == Intent.ACTION_SEND) 2 else 0) }
            var reportTick by remember { mutableIntStateOf(0) }
            LaunchedEffect(liveIntentTick) { if (liveIntentTick > 0) { reportTick++; dockTab = 2 } }
            var showDevGuide by remember { mutableStateOf(false) }
            var studioSubTab by remember { mutableIntStateOf(0) }
            var moreSub by remember { mutableIntStateOf(0) }
            var morePage by remember { mutableIntStateOf(0) }
            var deviceWidgetTick by remember { mutableIntStateOf(0) }
            var showDiag by remember { mutableStateOf(false) }
            var showTutorial by remember { mutableStateOf(false) }
            // First install only: the tour shows itself once, then lives under More.
            androidx.compose.runtime.LaunchedEffect(Unit) {
                if (!DevTutorial.seen(this@MainActivity)) showTutorial = true
            }
            var promptTitle by remember { mutableStateOf("PolyQon One UI 7 Fix") }
            var promptPayload by remember { mutableStateOf("") }
            var authorized by remember { mutableStateOf(true) }
            var nodeState by remember { mutableStateOf(Fold6NodeCompat.NodeState("FOLD6 STUDIO", "One UI", false, false)) }

            // System back walks the app home instead of dropping out: More sub-page, then dock.
            // With the keyboard up, back belongs to the keyboard first (reports, prompts).
            val imeUp = keyboardUp()
            androidx.activity.compose.BackHandler(enabled = !imeUp && showTutorial) {
                DevTutorial.markSeen(this@MainActivity)
                showTutorial = false
            }
            androidx.activity.compose.BackHandler(enabled = !imeUp && !showTutorial && showDiag) { showDiag = false }
            androidx.activity.compose.BackHandler(enabled = !imeUp && !showDiag && showDevGuide) { showDevGuide = false }
            androidx.activity.compose.BackHandler(enabled = !imeUp && !showDiag && !showDevGuide && dockTab == 4 && moreSub != 0) { moreSub = 0 }
            androidx.activity.compose.BackHandler(enabled = !imeUp && !showDiag && !showDevGuide && dockTab != 0 && !(dockTab == 4 && moreSub != 0)) { dockTab = 0 }

            val canvasBg = if (darkTheme) Color(0xFF070A10) else Color(0xFFF3F6FB)
            val titleColor = if (darkTheme) DevColors.TextPrimary else Color(0xFF0F172A)
            val subColor = if (darkTheme) DevColors.TextSecondary else Color(0xFF475569)
            val pillSurface = if (darkTheme) Color(0xFF121829) else Color(0xFFFFFFFF)
            val borderCol = if (darkTheme) Color.White.copy(alpha = 0.09f) else Color(0xFFCBD5E1)

            // Dock restructure: Studio became Icons-only, widgets and
            // the app-widget workspaces share one dual-page tab, packs get their own tab,
            // and Appearance + Reports moved into More to keep the bar calm.
            val navItems = listOf(
                DevNavItem("Icons", Icons.Outlined.Create, DevColors.SignalPurple),
                DevNavItem("Widgets", Icons.Outlined.Widgets, DevColors.TelemetryCyan),
                DevNavItem("Boot", Icons.Outlined.Movie, DevColors.TelemetryCyan),
                DevNavItem("Packs", Icons.Outlined.Inventory2, DevColors.ForgeEmerald),
                DevNavItem("More", Icons.Outlined.Menu, DevColors.BuilderAmber)
            )

            LaunchedEffect(Unit) {
                authorized = withContext(Dispatchers.IO) { BuilderLab.isAuthorizedBuilder(::runRoot) }
                nodeState = withContext(Dispatchers.IO) { Fold6NodeCompat.inspect(::runRoot) }
            }

            if (!authorized) {
                Box(Modifier.fillMaxSize().background(canvasBg), contentAlignment = Alignment.Center) {
                    Text("Private Builder Lab — Unauthorized Node", color = DevColors.AlertRose, fontWeight = FontWeight.Bold)
                }
                return@setContent
            }

            CompositionLocalProvider(LocalUnboltDark provides darkTheme) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(canvasBg)
                        .drawWithCache {
                            val step = 34.dp.toPx()
                            val gridCol = if (darkTheme) Color.White.copy(alpha = 0.015f) else Color(0xFF0F172A).copy(alpha = 0.035f)
                            val violetBrush = Brush.radialGradient(
                                listOf(DevColors.SignalPurple.copy(alpha = if (darkTheme) 0.06f else 0.04f), Color.Transparent),
                                Offset(size.width * 0.85f, size.height * 0.12f),
                                size.width * 0.78f
                            )
                            val indigoBrush = Brush.radialGradient(
                                listOf(Color(0xFF6366F1).copy(alpha = if (darkTheme) 0.05f else 0.03f), Color.Transparent),
                                Offset(size.width * 0.14f, size.height * 0.82f),
                                size.width * 0.75f
                            )
                            onDrawBehind {
                                var x = 0f
                                while (x < size.width) { drawLine(gridCol, Offset(x, 0f), Offset(x, size.height), 1f); x += step }
                                var y = 0f
                                while (y < size.height) { drawLine(gridCol, Offset(0f, y), Offset(size.width, y), 1f); y += step }
                                drawCircle(violetBrush, size.width * 0.78f, Offset(size.width * 0.85f, size.height * 0.12f))
                                drawCircle(indigoBrush, size.width * 0.75f, Offset(size.width * 0.14f, size.height * 0.82f))
                            }
                        }
                ) {
                    Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 12.dp, vertical = 12.dp)) {
                        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                            // The family mark: Unpaq's little U, tinted with this app's
                            // own accent.
                            androidx.compose.foundation.layout.Row(
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                androidx.compose.foundation.layout.Box(
                                    Modifier
                                        .size(34.dp)
                                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp))
                                        .background(DevColors.SignalPurple.copy(alpha = 0.14f))
                                        .border(
                                            1.dp,
                                            DevColors.SignalPurple.copy(alpha = 0.28f),
                                            androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        "U",
                                        color = DevColors.SignalPurple,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                                androidx.compose.foundation.layout.Box(Modifier.size(12.dp))
                                Column {
                                Text("Unbolt Dev", color = titleColor, style = UnboltType.AppTitle)
                                Spacer(Modifier.height(4.dp))
                                Box(Modifier.width(42.dp).height(3.dp).clip(CircleShape).background(DevColors.SignalPurple))
                                }
                            }
                            // The phase is read only inside the draw lambda below, so the
                            // pulsing pill never recomposes the header (120 fps fix).
                            val rootPhase = rememberInfiniteTransition(label = "rootPulse")
                                .animateFloat(
                                    initialValue = 0f,
                                    targetValue = 1f,
                                    animationSpec = infiniteRepeatable(
                                        animation = tween(1200, easing = FastOutSlowInEasing),
                                        repeatMode = RepeatMode.Reverse,
                                    ),
                                    label = "rootPhase",
                                )
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .drawBehind {
                                            val phase = rootPhase.value
                                            val tint = lerp(DevColors.ForgeEmerald, DevColors.TelemetryCyan, phase)
                                            // The dot runs the opposite leg of the same loop,
                                            // so the pill reads as a pulsing pair.
                                            val dot = lerp(DevColors.TelemetryCyan, DevColors.ForgeEmerald, phase)
                                            val radius = size.height / 2
                                            drawRoundRect(
                                                color = tint.copy(alpha = if (darkTheme) 0.16f else 0.12f),
                                                cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius),
                                            )
                                            drawRoundRect(
                                                color = tint.copy(0.6f),
                                                cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius),
                                                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx()),
                                            )
                                            drawCircle(
                                                color = dot,
                                                radius = 3.5.dp.toPx(),
                                                center = Offset(x = 12.dp.toPx() + 3.5.dp.toPx(), y = radius),
                                            )
                                        }
                                        .padding(horizontal = 12.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(Modifier.size(7.dp))
                                    Text(
                                        if (nodeState.isTempRoot) "Temp Root" else "Root",
                                        color = if (darkTheme) DevColors.ForgeEmerald else Color(0xFF047857),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                // The family help chip: PolyQon's bordered 44 dp squircle
                                // with a text "?", identical in all five apps.
                                Box(
                                    modifier = Modifier.size(44.dp).clip(RoundedCornerShape(12.dp))
                                        .background(if (darkTheme) Color(0x0FFFFFFF) else Color(0x0D000000))
                                        .border(1.dp, if (darkTheme) Color(0xFF36415C) else Color(0xFFD9DCE3), RoundedCornerShape(12.dp))
                                        .clickable { showDevGuide = !showDevGuide }
                                        .semantics { contentDescription = "Guide" },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        "?",
                                        fontSize = 20.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (darkTheme) Color(0xFFE9EEFF) else Color(0xFF1B2438),
                                    )
                                }
                                PolyQonThemeButton(
                                    dark = darkTheme,
                                    mode = DevAppearance.mode,
                                    onClick = {
                                        val next = when (DevAppearance.mode) {
                                            "dark" -> "light"
                                            "light" -> "system"
                                            else -> "dark"
                                        }
                                        DevAppearance.setMode(this@MainActivity, next)
                                    },
                                )
                            }
                        }
                        if (dockTab == 1) {
                            Spacer(Modifier.height(10.dp))
                            // Both pages build widgets: one is your own widget, the other
                            // is the app widgets (Manager stats, Hub pages, …).
                            val subItems = listOf("Unbolt Widget", "App Widgets")
                            val activeSub = studioSubTab
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                subItems.forEachIndexed { idx, label ->
                                    val sel = activeSub == idx
                                    Box(
                                        Modifier.weight(1f).clip(CircleShape)
                                            .background(if (sel) DevColors.SignalPurple.copy(0.20f) else pillSurface.copy(0.88f))
                                            .border(1.dp, if (sel) DevColors.SignalPurple else borderCol, CircleShape)
                                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                                                studioSubTab = idx
                                            }
                                            .padding(horizontal = 6.dp, vertical = 9.dp),
                                        contentAlignment = Alignment.Center
                                    ) { Text(label, color = if (sel) DevColors.SignalPurple else subColor, fontSize = 11.sp,
                                            fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                            maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) }
                                }
                            }
                        }
                        if (dockTab == 4) {
                            Spacer(Modifier.height(10.dp))
                            // The card list is gone: More is just the two
                            // surfaces the dock gave up, with Prompt reached from Reports.
                            if (moreSub == 4) {
                                Box(
                                    Modifier.fillMaxWidth().clip(CircleShape)
                                        .background(DevColors.CardElevated)
                                        .border(1.dp, borderCol, CircleShape)
                                        .clickable { moreSub = 0 }
                                        .padding(vertical = 9.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("Back to Reports", color = subColor, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                }
                            } else {
                                val subItems = listOf("Appearance", "Reports", "Tutorial")
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    subItems.forEachIndexed { idx, label ->
                                        val sel = morePage == idx
                                        Box(
                                            Modifier.weight(1f).clip(CircleShape)
                                                .background(if (sel) DevColors.BuilderAmber.copy(0.20f) else pillSurface.copy(0.88f))
                                                .border(1.dp, if (sel) DevColors.BuilderAmber else borderCol, CircleShape)
                                                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                                                    morePage = idx
                                                }
                                                .padding(horizontal = 6.dp, vertical = 9.dp),
                                            contentAlignment = Alignment.Center
                                        ) { Text(label, color = if (sel) DevColors.BuilderAmber else subColor, fontSize = 11.sp,
                                                fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                                maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) }
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(12.dp))

                        Box(Modifier.weight(1f).padding(bottom = 108.dp)) {
                            // Family page motion: 180/220 ms in,
                            // 120/160 ms out, a 1/12 horizontal slide.
                            AnimatedContent(
                                targetState = dockTab,
                                transitionSpec = {
                                    (fadeIn(tween(180)) + slideInHorizontally(tween(220)) { it / 12 })
                                        .togetherWith(fadeOut(tween(120)) + slideOutHorizontally(tween(160)) { -it / 12 })
                                },
                                label = "devTabCrossfade"
                            ) { activeTab ->
                                when (activeTab) {
                                    // Icons: one job, one screen.
                                    0 -> IconLabTab(::runRoot)
                                    // Widgets: dual page, switcher above.
                                    1 -> if (studioSubTab == 0) Column(Modifier.fillMaxSize()) {
                                        DeviceWidgetCard(
                                            runRoot = ::runRoot,
                                            onAddAsWidget = {
                                                // Same hand-off the Recents screen used: prefs,
                                                // then the studio reloads on the next compose.
                                                seedDeviceWidget(this@MainActivity)
                                                deviceWidgetTick++
                                                studioSubTab = 0
                                            },
                                            onFullTelemetry = { showDiag = true },
                                        )
                                        Box(Modifier.fillMaxWidth().weight(1f)) {
                                            WidgetLabTab(::runRoot, reloadKey = deviceWidgetTick)
                                        }
                                    } else WorkspacesTab(runRoot = ::runRoot,
                                        onOpenIconStudio = { dockTab = 0 },
                                        onOpenWidgetStudio = { dockTab = 1; studioSubTab = 0 })
                                    // Boot: the animation studio. Sits in the middle of the dock
                                    // because it is Dev's main surface.
                                    2 -> BootAnimTab(onOpenPacks = { dockTab = 3 })
                                    // Packs: what Dev has exported, plus recent saves.
                                    3 -> PacksTab(
                                        onOpenWidgetStudio = { dockTab = 1; studioSubTab = 0 },
                                        onOpenIcons = { dockTab = 0 },
                                    )
                                    else -> when {
                                        moreSub == 4 -> PromptTab(promptTitle, promptPayload, ::runRoot)
                                        morePage == 0 -> AppearanceTab()
                                        morePage == 1 -> CommunityReportsTab(filesDir, reportTick) { title, payload ->
                                            promptTitle = title; promptPayload = payload; moreSub = 4
                                        }
                                        else -> TutorialPage(onShowTutorial = { showTutorial = true })
                                    }
                                }
                            }
                        }
                    }

                    val dockGradient = if (darkTheme) {
                        Brush.horizontalGradient(listOf(Color(0xF5111629), Color(0xF5161B33), Color(0xF5101D2E), Color(0xF50F1E28)))
                    } else {
                        Brush.horizontalGradient(listOf(Color(0xF7EEF2FF), Color(0xF7F5F3FF), Color(0xF7ECFEFF), Color(0xF7ECFDF5)))
                    }
                    val dockBorderGradient = Brush.horizontalGradient(
                        listOf(Color(0xFFA78BFA).copy(0.45f), Color(0xFF38BDF8).copy(0.45f), Color(0xFF34D399).copy(0.45f), Color(0xFFFBBF24).copy(0.45f))
                    )
                    Box(
                        modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding()
                            .padding(horizontal = 12.dp, vertical = 8.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp))
                            .background(dockGradient).border(1.dp, dockBorderGradient, RoundedCornerShape(24.dp))
                            .padding(horizontal = 6.dp, vertical = 6.dp)
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            navItems.forEachIndexed { idx, item ->
                                val sel = dockTab == idx
                                val scale by animateFloatAsState(
                                    targetValue = if (sel) 1.03f else 1f,
                                    animationSpec = spring(dampingRatio = 0.92f, stiffness = Spring.StiffnessHigh),
                                    label = "devTabScale"
                                )
                                val nextTint = navItems[(idx + 1) % navItems.size].tint
                                val pillBrush = if (sel) Brush.linearGradient(listOf(item.tint.copy(0.26f), nextTint.copy(0.16f)))
                                                else Brush.linearGradient(listOf(Color.Transparent, Color.Transparent))
                                Column(
                                    modifier = Modifier.weight(1f).graphicsLayer { scaleX = scale; scaleY = scale }
                                        .clip(RoundedCornerShape(16.dp)).background(pillBrush)
                                        .border(if (sel) 1.dp else 0.dp, if (sel) item.tint.copy(0.45f) else Color.Transparent, RoundedCornerShape(16.dp))
                                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { dockTab = idx }
                                        .padding(vertical = 8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(item.icon, contentDescription = item.label, tint = item.tint.copy(if (sel) 1f else 0.78f), modifier = Modifier.size(20.dp))
                                    Text(item.label, color = item.tint.copy(if (sel) 1f else 0.78f), fontSize = 11.sp, fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1)
                                }
                            }
                        }
                    }

                    if (showDevGuide) {
                        Box(
                            modifier = Modifier.fillMaxSize().background(Color.Black.copy(0.72f)).clickable { showDevGuide = false }.statusBarsPadding().padding(16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            DevGlassCard(modifier = Modifier.clickable(enabled = false) {}, accentStart = DevColors.SignalPurple, accentEnd = DevColors.TelemetryCyan) {
                                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                                    val (pageTitle, pageGuide) = pageGuideContent(
                                        dockTab,
                                        if (dockTab == 1) studioSubTab else if (dockTab == 4) morePage else 0,
                                    )
                                    DevSectionBar(DevColors.SignalPurple, pageTitle, pageGuide)
                                    Box(Modifier.clip(RoundedCornerShape(8.dp)).background(DevColors.CardElevated).clickable { showDevGuide = false }.padding(horizontal = 10.dp, vertical = 5.dp)) {
                                        Text("Close", color = DevColors.TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                                Text("1. Icons: custom app icons for every suite app, exported as PNG + adaptive XML.", color = DevColors.TextSecondary, fontSize = 12.sp, lineHeight = 17.sp)
                                Text("2. Widgets: build your own widget, or place the suite's app widgets.", color = DevColors.TextSecondary, fontSize = 12.sp, lineHeight = 17.sp)
                                Text("3. Packs: everything you exported, handed to Unpaq in one tap.", color = DevColors.TextSecondary, fontSize = 12.sp, lineHeight = 17.sp)
                                Text("4. Boot: turn a video into a Samsung QMG boot animation, encoded and verified on the phone.", color = DevColors.TextSecondary, fontSize = 12.sp, lineHeight = 17.sp)
                                Text("5. More: appearance, and reports that can go straight to the prompt composer.", color = DevColors.TextSecondary, fontSize = 12.sp, lineHeight = 17.sp)
                            }
                        }
                    }

                    // Device diagnostics as a widget source: the card sits in Widgets, the
                    // full telemetry sheet is one tap away and never a dock tab again.
                    if (showDiag) {
                        Box(
                            modifier = Modifier.fillMaxSize().background(Color.Black.copy(0.78f)).statusBarsPadding().padding(14.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(Modifier.fillMaxWidth()) {
                                Row(Modifier.fillMaxWidth(), Arrangement.End) {
                                    Box(Modifier.clip(RoundedCornerShape(8.dp)).background(DevColors.CardElevated).clickable { showDiag = false }.padding(horizontal = 12.dp, vertical = 6.dp)) {
                                        Text("Close", color = DevColors.TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                                Box(Modifier.fillMaxWidth().height(560.dp)) {
                                    DeviceDiagTab(::runRoot) { title, payload ->
                                        promptTitle = title; promptPayload = payload; showDiag = false; moreSub = 4; dockTab = 4
                                    }
                                }
                            }
                        }
                    }

                    if (showTutorial) {
                        DevTutorialOverlay(devTutorialSteps) {
                            DevTutorial.markSeen(this@MainActivity)
                            showTutorial = false
                        }
                    }

                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingDebugReport(intent)
        liveIntentTick++
    }

    private fun handleIncomingDebugReport(i: Intent?) {
        if (CommunityReportStore.ingestIntent(this, filesDir, i)) {
            val text = i?.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
            if (text.isNotBlank()) DevLab.addEntry(filesDir, "BUG", "Community", text.take(1200), "Suite", DevDiagnostics.fetchBatchedDiagnostics(::runRoot))
        }
    }

    private fun runRoot(cmd: String): String = runCatching {
        val p = ProcessBuilder("su", "-c", cmd).redirectErrorStream(true).start()
        if (!p.waitFor(4000, TimeUnit.MILLISECONDS)) { p.destroyForcibly(); return "" }
        p.inputStream.bufferedReader().readText().trim()
    }.getOrDefault("")

    /**
     * Family launch lockup, the same view Unbolt Home, Manager and Unpaq ship: bolt +
     * silver rim + UNBOLT INC + app name + accent rule + progress bar. Attached to the
     * decor so it covers the Compose tree from the first frame; removed when the
     * timeline ends or the user taps.
     */
    private fun launchSplash() {
        val parent = window?.decorView as? android.view.ViewGroup ?: return
        val splash = com.unbolt.dev.ui.BoltSplashView(this)
        parent.addView(
            splash,
            android.view.ViewGroup.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )
        splash.play { parent.removeView(splash) }
    }
}
