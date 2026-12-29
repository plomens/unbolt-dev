@file:OptIn(ExperimentalLayoutApi::class)
package com.unbolt.dev

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

private data class DiagSnapshot(
    val model: String, val codename: String, val rootType: String, val rootVersion: String,
    val rootState: String, val selinux: String, val zygiskProvider: String,
    val moduleCount: Int, val moduleNames: List<String>, val xposedState: String,
    val integrityStack: String, val ramShort: String, val ramSub: String, val ramFraction: Float,
    val storageShort: String, val storageSub: String, val storageFraction: Float,
    val batShort: String, val batSub: String, val batFraction: Float,
    val uptimeText: String, val cpuGov: String, val androidOneUi: String,
    val cscRegion: String, val socAbi: String, val bootloaderBit: String,
    val baseband: String, val slot: String, val verifiedBoot: String,
    val knoxFlag: String, val kernel: String, val fingerprint: String
) {
    fun toPlainText(): String = listOf(
        "Device" to "$model ($codename)",
        "Root" to "$rootType ($rootVersion) • $rootState",
        "SELinux" to selinux,
        "Zygisk / Xposed" to "$zygiskProvider • $xposedState",
        "Integrity Stack" to integrityStack,
        "Modules ($moduleCount)" to moduleNames.joinToString(", ").ifBlank { "None" },
        "RAM / Storage" to "$ramShort ($ramSub) • $storageShort ($storageSub)",
        "Battery / Uptime" to "$batShort ($batSub) • $uptimeText ($cpuGov)",
        "OS & One UI" to androidOneUi,
        "CSC / Slot" to "$cscRegion • $slot",
        "SoC / ABI" to socAbi,
        "Bootloader / Baseband" to "$bootloaderBit • $baseband",
        "Verified Boot / Knox" to "$verifiedBoot • $knoxFlag",
        "Kernel" to kernel,
        "Fingerprint" to fingerprint
    ).joinToString("\n") { "${it.first}: ${it.second}" }
}

private fun cmdOut(vararg args: String): String = try {
    val p = ProcessBuilder(*args).redirectErrorStream(true).start()
    val out = p.inputStream.bufferedReader().readText().trim()
    p.waitFor()
    if (out.isBlank() || out.contains("Permission denied", ignoreCase = true)) "" else out
} catch (_: Throwable) { "" }

private fun formatUptime(): String {
    val s = SystemClock.elapsedRealtime() / 1000L
    val d = s / 86400L; val h = (s % 86400L) / 3600L; val m = (s % 3600L) / 60L
    return if (d > 0) "${d}d ${h}h ${m}m" else "${h}h ${m}m"
}

private fun decodeOneUi(): String {
    val sep = cmdOut("getprop", "ro.build.version.sep").toIntOrNull() ?: return ""
    return if (sep < 90000) "" else "One UI ${(sep / 10000) - 9}.${(sep % 10000) / 100}"
}

private fun parseBlBit(bl: String): String {
    if (bl.length < 5 || bl == "N/A") return bl
    val c = bl[bl.length - 5]
    return if (c.isDigit()) "$bl (Bit $c)" else bl
}

private fun readMemTriple(): Triple<String, String, Float> = try {
    var total = 0L; var avail = 0L
    File("/proc/meminfo").forEachLine { line ->
        when {
            line.startsWith("MemTotal:") -> total = line.filter { it.isDigit() }.toLongOrNull() ?: 0L
            line.startsWith("MemAvailable:") -> avail = line.filter { it.isDigit() }.toLongOrNull() ?: 0L
        }
    }
    if (total > 0L) {
        val frac = ((total - avail).toFloat() / total.toFloat()).coerceIn(0f, 1f)
        Triple("${(frac * 100).toInt()}%", String.format(Locale.US, "%.1f/%.1fG", (total - avail) / 1048576.0, total / 1048576.0), frac)
    } else Triple("N/A", "", 0f)
} catch (_: Throwable) { Triple("N/A", "", 0f) }

private fun readStorageTriple(): Triple<String, String, Float> = try {
    val st = StatFs(Environment.getDataDirectory().path)
    val total = st.blockCountLong * st.blockSizeLong
    val avail = st.availableBlocksLong * st.blockSizeLong
    val frac = if (total > 0L) ((total - avail).toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
    Triple("${(frac * 100).toInt()}%", String.format(Locale.US, "%.0fG free", avail / 1_073_741_824.0), frac)
} catch (_: Throwable) { Triple("N/A", "", 0f) }

private fun readBatteryTriple(context: Context): Triple<String, String, Float> = try {
    val i = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val lvl = i?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = i?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
    val temp = (i?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10.0
    val src = when (i?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) {
        BatteryManager.BATTERY_PLUGGED_AC -> "AC"
        BatteryManager.BATTERY_PLUGGED_USB -> "USB"
        BatteryManager.BATTERY_PLUGGED_WIRELESS -> "WL"
        else -> "BAT"
    }
    if (lvl >= 0 && scale > 0) {
        val pct = (lvl * 100) / scale
        Triple("$pct%", String.format(Locale.US, "%s • %.1f°C", src, temp), (pct / 100f).coerceIn(0f, 1f))
    } else Triple("N/A", "", 0f)
} catch (_: Throwable) { Triple("N/A", "", 0f) }

private fun buildSnapshot(context: Context, runRoot: (String) -> String): DiagSnapshot {
    val hasRoot = try { runRoot("id").contains("uid=0") } catch (_: Throwable) { false }
    val probe = if (hasRoot) try {
        runRoot("sh -c 'echo KSU=\$([ -e /proc/kernelsu -o -d /data/adb/ksu ] && echo 1 || echo 0); echo KSU_VER=\$(/data/adb/ksu/bin/ksud -V 2>/dev/null || su -v 2>/dev/null); echo APATCH=\$([ -e /proc/apatch -o -d /data/adb/ap ] && echo 1 || echo 0); echo MAGISK=\$([ -d /data/adb/magisk ] && echo 1 || echo 0); echo SELINUX=\$(getenforce 2>/dev/null); for d in /data/adb/modules/*; do [ -d \"\$d\" ] && [ ! -e \"\$d/disable\" ] && { id=\$(basename \"\$d\"); nm=\$(grep -m1 \"^name=\" \"\$d/module.prop\" 2>/dev/null | cut -d= -f2-); echo \"MOD=\$id|\${nm:-\$id}\"; }; done'")
    } catch (_: Throwable) { "" } else ""

    val lines = probe.lines()
    val hasKsu = lines.any { it == "KSU=1" } || File("/proc/kernelsu").exists()
    val hasApatch = lines.any { it == "APATCH=1" } || File("/proc/apatch").exists()
    val hasMagisk = lines.any { it == "MAGISK=1" }
    val ksuVer = lines.firstOrNull { it.startsWith("KSU_VER=") }?.removePrefix("KSU_VER=")?.trim().orEmpty()
    val flashLocked = cmdOut("getprop", "ro.boot.flash.locked")
    val lockedBl = flashLocked == "1"

    val rootType = when {
        hasKsu && lockedBl -> "KernelSU-Next (Per-Boot)"
        hasKsu -> "KernelSU-Next"
        hasApatch -> "APatch"
        hasMagisk -> "Magisk"
        hasRoot && lockedBl -> "Temp-Root (Locked BL)"
        hasRoot -> "Rooted (su)"
        else -> "Stock / Unrooted"
    }
    val selinux = lines.firstOrNull { it.startsWith("SELINUX=") }?.removePrefix("SELINUX=")?.trim()?.takeIf { it.isNotBlank() }
        ?: cmdOut("getenforce").ifBlank { "Protected" }

    val mods = lines.filter { it.startsWith("MOD=") }.map { it.removePrefix("MOD=") }
    val modIds = mods.map { it.substringBefore("|").lowercase(Locale.US) }
    val modNames = mods.map { it.substringAfter("|").trim() }

    val zygisk = when {
        modIds.any { it.contains("rezygisk") } -> "ReZygisk"
        modIds.any { it.contains("neozygisk") } -> "NeoZygisk"
        modIds.any { it.contains("zygisksu") || it.contains("zygisk_next") } -> "Zygisk Next"
        hasMagisk -> "Magisk Zygisk"
        hasRoot -> "None / Built-in"
        else -> "Restricted"
    }
    val xposed = when {
        modIds.any { it.contains("vector") } -> "Vector (LSPosed)"
        modIds.any { it.contains("lsposed") || it.contains("lspd") } -> "LSPosed Active"
        hasRoot -> "Not Loaded"
        else -> "Restricted"
    }
    val integrity = buildList {
        if (modIds.any { it.contains("tricky") }) add("TrickyStore")
        if (modIds.any { it.contains("yurikey") }) add("Yurikey")
        if (modIds.any { it.contains("playintegrity") || it.contains("pif") }) add("PIF")
        if (modIds.any { it.contains("shamiko") }) add("Shamiko")
        if (modIds.any { it.contains("bindhosts") }) add("bindhosts")
    }.joinToString(" • ").ifBlank { if (hasRoot) "Standard" else "Restricted" }

    val (ramS, ramSub, ramF) = readMemTriple()
    val (stoS, stoSub, stoF) = readStorageTriple()
    val (batS, batSub, batF) = readBatteryTriple(context)
    val oneUi = decodeOneUi()
    val osStr = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})" +
        (if (oneUi.isNotBlank()) " • $oneUi" else "") + " • Patch ${Build.VERSION.SECURITY_PATCH}"
    val csc = cmdOut("getprop", "ro.csc.sales_code").ifBlank { cmdOut("getprop", "persist.sys.csc.sales_code").ifBlank { "N/A" } }
    val kernel = try { File("/proc/version").readText().substringBefore(" (").trim() } catch (_: Throwable) { cmdOut("uname", "-r").ifBlank { "N/A" } }
    val slot = cmdOut("getprop", "ro.boot.slot_suffix").ifBlank { "Non-A/B" }
    val vb = cmdOut("getprop", "ro.boot.verifiedbootstate").ifBlank { "N/A" }
    val lockTxt = when (flashLocked) { "0" -> "BL Unlocked"; "1" -> "BL Locked"; else -> "vbmeta: ${cmdOut("getprop", "ro.boot.vbmeta.device_state").ifBlank { "N/A" }}" }
    val knox = cmdOut("getprop", "ro.boot.warranty_bit").ifBlank { cmdOut("getprop", "ro.config.knox").ifBlank { "N/A" } }
    val gov = try { File("/sys/devices/system/cpu/cpu0/cpufreq/scaling_governor").readText().trim().ifBlank { "N/A" } } catch (_: Throwable) { "N/A" }
    val brand = Build.MANUFACTURER.replaceFirstChar { it.uppercaseChar() }

    return DiagSnapshot(
        model = "$brand ${Build.MODEL}", codename = Build.DEVICE, rootType = rootType,
        rootVersion = ksuVer.ifBlank { if (hasRoot) "uid=0 active" else "Not active" },
        rootState = if (hasRoot) "ACTIVE" else "INACTIVE", selinux = selinux,
        zygiskProvider = zygisk, moduleCount = modNames.size, moduleNames = modNames,
        xposedState = xposed, integrityStack = integrity,
        ramShort = ramS, ramSub = ramSub, ramFraction = ramF,
        storageShort = stoS, storageSub = stoSub, storageFraction = stoF,
        batShort = batS, batSub = batSub, batFraction = batF,
        uptimeText = formatUptime(), cpuGov = gov, androidOneUi = osStr, cscRegion = csc,
        socAbi = "${Build.HARDWARE} • ${Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64"}",
        bootloaderBit = parseBlBit(cmdOut("getprop", "ro.bootloader").ifBlank { "N/A" }),
        baseband = cmdOut("getprop", "gsm.version.baseband").substringBefore(",").ifBlank { "N/A" },
        slot = slot, verifiedBoot = "$vb • $lockTxt",
        knoxFlag = if (knox == "0") "0x0 (Intact)" else if (knox == "1") "0x1 (Tripped)" else knox,
        kernel = kernel, fingerprint = Build.FINGERPRINT
    )
}

@Composable
private fun StatusBadge(label: String, accent: Color) {
    Row(
        modifier = Modifier.clip(CircleShape).background(accent.copy(0.14f)).border(1.dp, accent.copy(0.65f), CircleShape).padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(accent))
        Text(label, color = accent, fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, maxLines = 1, softWrap = false)
    }
}

@Composable
private fun RingGaugeTile(label: String, centerText: String, subText: String, fraction: Float, accent: Color, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.clip(RoundedCornerShape(16.dp)).background(DevColors.BgVoid.copy(0.80f)).border(1.dp, accent.copy(0.35f), RoundedCornerShape(16.dp)).padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(Modifier.size(68.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val stroke = 7.dp.toPx()
                val inset = stroke / 2f
                val arcSize = Size(size.width - stroke, size.height - stroke)
                drawArc(accent.copy(alpha = 0.16f), -90f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
                drawArc(accent, -90f, 360f * fraction.coerceIn(0.03f, 1f), false, Offset(inset, inset), arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
            }
            Text(centerText, color = DevColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
        }
        Text(label, color = DevColors.TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        Text(subText, color = DevColors.TextSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun CopyTile(title: String, value: String, accent: Color, onCopy: (String, String) -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.clip(RoundedCornerShape(14.dp)).background(DevColors.BgVoid.copy(0.78f)).border(1.dp, accent.copy(0.35f), RoundedCornerShape(14.dp))
            .clickable { onCopy(title, value) }.padding(11.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text(title, color = DevColors.TextSecondary, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
            Text("COPY", color = accent.copy(0.8f), fontSize = 8.5.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
        }
        Text(value, color = DevColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun DeviceDiagTab(runRoot: (String) -> String, onSendToPrompt: (String, String) -> Unit) {
    val context = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    var subTab by remember { mutableIntStateOf(0) }
    var statusBanner by remember { mutableStateOf("Tap any tile to copy • Live telemetry") }
    var snap by remember { mutableStateOf<DiagSnapshot?>(null) }
    LaunchedEffect(tick) { snap = withContext(Dispatchers.IO) { buildSnapshot(context, runRoot) } }
    val s = snap ?: return

    val copyField: (String, String) -> Unit = { label, value ->
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, value))
        statusBanner = "Copied $label"
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(DevColors.CardSurface.copy(0.92f))
                .border(1.dp, Brush.linearGradient(listOf(DevColors.ForgeEmerald.copy(0.75f), DevColors.TelemetryCyan.copy(0.65f), DevColors.SignalPurple.copy(0.65f))), RoundedCornerShape(20.dp))
                .padding(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(s.model, color = DevColors.TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Text("Codename ${s.codename} • ${s.rootVersion}", color = DevColors.TextSecondary, fontSize = 11.5.sp)
                    }
                    StatusBadge(if (s.rootState == "ACTIVE") "ROOT ACTIVE" else s.rootState, if (s.rootState == "ACTIVE") DevColors.ForgeEmerald else DevColors.BuilderAmber)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusBadge(s.rootType, DevColors.TelemetryCyan)
                    StatusBadge("SELinux: ${s.selinux}", if (s.selinux.equals("Enforcing", true)) DevColors.ForgeEmerald else DevColors.BuilderAmber)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(DevColors.ForgeEmerald.copy(0.18f)).border(1.dp, DevColors.ForgeEmerald, RoundedCornerShape(10.dp)).oneUiPressScale()
                                .snappyClick { tick++; statusBanner = "Refreshed (#$tick)" }.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                        Text("Refresh", color = DevColors.ForgeEmerald, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    }
                    Box(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(DevColors.TelemetryCyan.copy(0.18f)).border(1.dp, DevColors.TelemetryCyan, RoundedCornerShape(10.dp)).oneUiPressScale()
                                .snappyClick { copyField("Full Diagnostics", s.toPlainText()) }.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                        Text("Copy All", color = DevColors.TelemetryCyan, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    }
                    Box(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(DevColors.SignalPurple.copy(0.18f)).border(1.dp, DevColors.SignalPurple, RoundedCornerShape(10.dp)).oneUiPressScale()
                                .snappyClick { onSendToPrompt("Device Diagnostics", s.toPlainText()) }.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                        Text("Prompt", color = DevColors.SignalPurple, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    }
                }
                Text(statusBanner, color = DevColors.BuilderAmber, fontSize = 10.5.sp, fontFamily = FontFamily.Monospace, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
            }
        }

        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(DevColors.CardSurface.copy(0.85f)).border(1.dp, DevColors.SignalPurple.copy(0.35f), RoundedCornerShape(14.dp)).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf("Overview", "Root (${s.moduleCount})", "Firmware").forEachIndexed { idx, label ->
                val sel = subTab == idx
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(if (sel) DevColors.SignalPurple.copy(0.28f) else Color.Transparent)
                        .border(1.dp, if (sel) DevColors.TelemetryCyan.copy(0.75f) else Color.Transparent, RoundedCornerShape(10.dp))
                        .clickable { subTab = idx }.padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(label, color = if (sel) DevColors.TextPrimary else DevColors.TextSecondary, fontSize = 11.5.sp, fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                }
            }
        }

        when (subTab) {
            0 -> Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(DevColors.CardSurface.copy(0.90f)).border(1.dp, DevColors.ForgeEmerald.copy(0.42f), RoundedCornerShape(20.dp)).padding(14.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Live System Vitals", color = DevColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        RingGaugeTile("Memory", s.ramShort, s.ramSub, s.ramFraction, DevColors.TelemetryCyan, Modifier.weight(1f))
                        RingGaugeTile("Storage", s.storageShort, s.storageSub, s.storageFraction, DevColors.ForgeEmerald, Modifier.weight(1f))
                        RingGaugeTile("Battery", s.batShort, s.batSub, s.batFraction, DevColors.BuilderAmber, Modifier.weight(1f))
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CopyTile("Uptime • CPU Gov", "${s.uptimeText} • ${s.cpuGov}", DevColors.SignalPurple, copyField, Modifier.weight(1f))
                        CopyTile("OS & One UI", s.androidOneUi, DevColors.TelemetryCyan, copyField, Modifier.weight(1f))
                    }
                }
            }
            1 -> Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(DevColors.CardSurface.copy(0.90f)).border(1.dp, DevColors.SignalPurple.copy(0.45f), RoundedCornerShape(20.dp)).padding(14.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Root Stack & Active Modules", color = DevColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CopyTile("Zygisk Provider", s.zygiskProvider, DevColors.TelemetryCyan, copyField, Modifier.weight(1f))
                        CopyTile("Xposed / Hooks", s.xposedState, DevColors.SignalPurple, copyField, Modifier.weight(1f))
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CopyTile("Verified Boot & BL", s.verifiedBoot, DevColors.ForgeEmerald, copyField, Modifier.weight(1f))
                        CopyTile("Knox / Warranty", s.knoxFlag, DevColors.BuilderAmber, copyField, Modifier.weight(1f))
                    }
                    CopyTile("Integrity & Hiding Stack", s.integrityStack, DevColors.TelemetryCyan, copyField, Modifier.fillMaxWidth())
                    if (s.moduleNames.isNotEmpty()) {
                        Text("Active Modules (${s.moduleCount})", color = DevColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            s.moduleNames.forEach { mod ->
                                Box(
                                    Modifier.clip(CircleShape).background(DevColors.ForgeEmerald.copy(0.14f)).border(1.dp, DevColors.ForgeEmerald.copy(0.55f), CircleShape)
                                        .clickable { copyField("Module", mod) }.padding(horizontal = 10.dp, vertical = 5.dp)
                                ) {
                                    Text(mod, color = DevColors.TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
            else -> Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(DevColors.CardSurface.copy(0.90f)).border(1.dp, DevColors.TelemetryCyan.copy(0.40f), RoundedCornerShape(20.dp)).padding(14.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Platform, Firmware & Kernel", color = DevColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CopyTile("Hardware / ABI", s.socAbi, DevColors.ForgeEmerald, copyField, Modifier.weight(1f))
                        CopyTile("CSC / Slot", "${s.cscRegion} • ${s.slot}", DevColors.BuilderAmber, copyField, Modifier.weight(1f))
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CopyTile("Bootloader & Bit", s.bootloaderBit, DevColors.SignalPurple, copyField, Modifier.weight(1f))
                        CopyTile("Baseband", s.baseband, DevColors.TelemetryCyan, copyField, Modifier.weight(1f))
                    }
                    CopyTile("Kernel", s.kernel, DevColors.ForgeEmerald, copyField, Modifier.fillMaxWidth())
                    CopyTile("Build Fingerprint", s.fingerprint, DevColors.SignalPurple, copyField, Modifier.fillMaxWidth())
                }
            }
        }
    }
}
