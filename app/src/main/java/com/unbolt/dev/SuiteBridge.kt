package com.unbolt.dev

import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object SuiteBridge {
    val POLYQON_THEME_URI: Uri = Uri.parse("content://com.polyqon.app.theme/current")

    private val knownTraps = listOf(
        "su" to "Anti-pattern: Never run unbounded su commands — enforce the 4s timeout wrapper.",
        "zygote" to "Hard rule: Never restart zygote, system_server, or reboot without explicit approval.",
        "r2" to "Security rule: Keep R2 buckets Worker-proxied only — never expose raw R2 URLs.",
        "stats" to "Deploy rule: Purge HTML/assets only — never purge visit/day analytics.",
        "idmap" to "RRO rule: Verify targetPackage and overlays.xml to avoid STATE_NO_IDMAP."
    )

    fun checkAntiPatterns(text: String): List<String> {
        val lower = text.lowercase()
        return knownTraps.filter { (k, _) -> lower.contains(k) }.map { it.second }
    }

    fun readLivePolyQonAccent(context: Context): Color? = runCatching {
        context.contentResolver.query(POLYQON_THEME_URI, arrayOf("accent_hex"), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val hex = c.getString(0) ?: return@use null
                Color(android.graphics.Color.parseColor(if (hex.startsWith("#")) hex else "#$hex"))
            } else null
        }
    }.getOrNull()

    fun exportUnifiedSuitePack(
        packName: String,
        accentHex: Int,
        baseGlyph: String,
        badgeGlyph: String,
        showGrid: Boolean,
        widgetTitle: String,
        gridSize: String,
        layers: List<KustomLayer>
    ): String {
        return try {
            val safe = packName.trim().ifEmpty { "Unbolt_One_Bundle" }.replace(Regex("[^A-Za-z0-9_-]"), "_")
            val outDir = File(Environment.getExternalStorageDirectory(), "Download/UnboltSuiteBundles/$safe")
            outDir.mkdirs()
            val ts = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).format(Date())
            val accentStr = String.format("#%08X", accentHex)

            // 1. Write PolyQon .utheme manifest
            val utheme = """
                {
                  "schema": "unbolt-suite-bundle-v1",
                  "name": "$packName",
                  "created": "$ts",
                  "accent": "$accentStr",
                  "icon_spec": { "glyph": "$baseGlyph", "badge": "$badgeGlyph", "matrix_grid": $showGrid },
                  "widget_preset": "$safe.kwgt",
                  "targets": ["com.polyqon.app", "com.unbolt.home", "org.kustom.widget"]
                }
            """.trimIndent()
            File(outDir, "$safe.utheme.json").writeText(utheme)

            // 2. Export matching adaptive icon pack & .kwgt widget
            val iconRes = BuilderLab.exportAdaptiveIconPack(safe, 0xFF0B0E1A.toInt(), accentHex, baseGlyph, badgeGlyph, showGrid)
            val kwgtRes = WidgetEngine.exportKwgtPackage(widgetTitle.ifBlank { safe }, gridSize, 0xFF0B0E1A.toInt(), 0.94f, accentHex, 22f, layers)
            "Unified Bundle → Download/UnboltSuiteBundles/$safe/\n• $iconRes\n• $kwgtRes"
        } catch (e: Exception) {
            "Unified export error: ${e.message}"
        }
    }

    fun captureTempRootSnapshot(runRoot: (String) -> String): String {
        return try {
            val dir = File(Environment.getExternalStorageDirectory(), "Download/UnboltSuiteBundles")
            dir.mkdirs()
            val file = File(dir, "temp-root-baseline.txt")
            val overlays = runRoot("cmd overlay list 2>/dev/null | grep '\\[x\\]'")
            val modules = runRoot("ls -1 /data/adb/modules 2>/dev/null")
            val ksu = runRoot("ksud -V 2>/dev/null || echo 'no-su'")
            val ts = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
            val snap = buildString {
                appendLine("=== UNBOLT TEMP-ROOT BASELINE ($ts) ===")
                appendLine("Device: ${Build.MODEL} (${Build.DISPLAY})")
                appendLine("Root: $ksu")
                appendLine("\n[Modules]")
                appendLine(modules.ifBlank { "(none)" })
                appendLine("\n[Enabled Overlays]")
                appendLine(overlays.ifBlank { "(none)" })
            }
            val prev = if (file.exists()) file.readText() else ""
            file.writeText(snap)
            if (prev.isBlank()) {
                "Saved initial Temp-Root baseline → Download/UnboltSuiteBundles/temp-root-baseline.txt"
            } else {
                val prevLines = prev.lines().toSet()
                val curLines = snap.lines().toSet()
                val missing = (prevLines - curLines).filter { it.startsWith("[x]") || (!it.startsWith("===") && it.isNotBlank()) }
                if (missing.isEmpty()) "Baseline verified & updated: all previous overlays/modules are active."
                else "Baseline updated • Missing since last boot:\n${missing.take(6).joinToString("\n")}"
            }
        } catch (e: Exception) {
            "Snapshot error: ${e.message}"
        }
    }

    fun inspectRroAndIdmap(runRoot: (String) -> String): String {
        val list = runRoot("cmd overlay list 2>/dev/null | grep -iE 'polyqon|semwt|themepark|unbolt' | head -n 12")
        val targetPkg = list.lines().firstOrNull { it.contains("polyqon", true) || it.contains("semwt", true) }
            ?.replace("[x]", "")?.replace("[ ]", "")?.trim().orEmpty()
        val dump = if (targetPkg.isNotBlank()) runRoot("cmd overlay dump $targetPkg 2>/dev/null | head -n 18") else ""
        val idmaps = runRoot("ls -1 /data/resource-cache 2>/dev/null | grep -iE 'polyqon|semwt|systemui' | head -n 6")
        return buildString {
            appendLine("=== RRO & IDMAP2 DIAGNOSTIC ===")
            appendLine(list.ifBlank { "No custom PolyQon/SemWT overlays registered." })
            if (dump.isNotBlank()) {
                appendLine("\n--- cmd overlay dump $targetPkg ---")
                appendLine(dump)
            }
            appendLine("\n--- /data/resource-cache idmaps ---")
            appendLine(idmaps.ifBlank { "No matching @idmap entries in /data/resource-cache" })
        }
    }

    fun verifyApi102AndSystemUi(runRoot: (String) -> String): String {
        val modDir = runRoot("ls -d /data/adb/modules/*polyqon* /data/adb/modules/*vector* 2>/dev/null | head -n 4")
        val prop = runRoot("cat /data/adb/modules/*polyqon*/module.prop 2>/dev/null | head -n 10")
        val sysUi = runRoot("dumpsys package com.android.systemui | grep -E 'versionName|targetSdk' | head -n 4")
        return buildString {
            appendLine("=== LIBXPOSED API 102 & SYSTEMUI PROBE ===")
            appendLine("Active Module Paths:\n${modDir.ifBlank { "(none detected)" }}")
            if (prop.isNotBlank()) appendLine("\nmodule.prop:\n$prop")
            appendLine("\nSystemUI Target:\n${sysUi.ifBlank { "SystemUI query unavailable" }}")
        }
    }
}

@Composable
fun rememberPolyQonAccent(context: Context, fallback: Color = DevColors.ForgeEmerald): Color {
    var accent by remember { mutableStateOf(SuiteBridge.readLivePolyQonAccent(context) ?: fallback) }
    DisposableEffect(context) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                SuiteBridge.readLivePolyQonAccent(context)?.let { accent = it }
            }
        }
        runCatching {
            context.contentResolver.registerContentObserver(SuiteBridge.POLYQON_THEME_URI, true, observer)
        }
        onDispose {
            runCatching { context.contentResolver.unregisterContentObserver(observer) }
        }
    }
    return accent
}

@Composable
fun DevGlassCard(
    modifier: Modifier = Modifier,
    accentStart: Color = DevColors.BuilderAmber,
    accentEnd: Color = DevColors.SignalPurple,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(22.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (LocalUnboltDark.current) DevColors.CardSurface else Color.White)
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(listOf(accentStart.copy(0.28f), DevColors.BorderSubtle)),
                shape = shape
            )
            .padding(16.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
    }
}

@Composable
fun DevSectionBar(accent: Color, title: String, subtitle: String? = null) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.width(3.5.dp).height(20.dp).clip(CircleShape).background(accent))
        Column {
            Text(title, color = if (LocalUnboltDark.current) DevColors.TextPrimary else Color(0xFF0F172A), style = UnboltType.SectionHeading)
            if (subtitle != null) Text(subtitle, color = if (LocalUnboltDark.current) DevColors.TextSecondary else Color(0xFF475569), fontSize = 11.5.sp)
        }
    }
}

@Composable
fun CollapsibleLogDrawer(title: String, logText: String, accent: Color = DevColors.TelemetryCyan) {
    var expanded by remember { mutableStateOf(false) }
    val hasError = logText.contains("error", true) || logText.contains("failed", true) || logText.contains("STATE_NO_IDMAP", true)
    val badgeCol = if (hasError) DevColors.AlertRose else accent
    Column(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(DevColors.BgVoid.copy(0.85f))
            .border(1.dp, badgeCol.copy(0.55f), RoundedCornerShape(14.dp))
            .oneUiPressScale()
                                .snappyClick { expanded = !expanded }
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text(title, color = badgeCol, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
            Text(if (expanded) "HIDE LOG ▲" else "EXPAND LOG ▼", color = DevColors.TextSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
        }
        Text(
            text = logText,
            color = if (hasError) DevColors.AlertRose else DevColors.TextSecondary,
            style = UnboltType.Mono,
            maxLines = if (expanded) 40 else 2
        )
    }
}
