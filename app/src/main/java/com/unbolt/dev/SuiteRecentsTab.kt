package com.unbolt.dev

import android.Manifest
import android.appwidget.AppWidgetManager
import android.content.*
import android.content.pm.PackageManager
import android.os.*
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.core.content.ContextCompat
import kotlinx.coroutines.*
import org.json.JSONObject
import java.io.*
import java.util.zip.*

@Composable
fun SuiteRecentsTab(runRoot: (String) -> String = { "" }, onOpenWidgetStudio: () -> Unit = {}, onOpenIconStudio: () -> Unit = {}) {
    val context = LocalContext.current
    val mediaPerm = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_IMAGES else Manifest.permission.READ_EXTERNAL_STORAGE
    var hasPerm by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, mediaPerm) == PackageManager.PERMISSION_GRANTED) }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { hasPerm = it }
    var tick by remember { mutableIntStateOf(0) }
    var profile by remember { mutableStateOf(emptyMap<String, String>()) }
    var live by remember { mutableStateOf(emptyList<Pair<String, Int>>()) }
    var files by remember { mutableStateOf(emptyList<File>()) }
    var apps by remember { mutableStateOf(emptyList<Pair<String, String>>()) }
    var renFile by remember { mutableStateOf<File?>(null) }
    var renText by remember { mutableStateOf("") }

    fun loadToStudio(f: File) {
        runCatching {
            val j = JSONObject(f.readText())
            val ed = context.getSharedPreferences("unbolt_native_widget_prefs", Context.MODE_PRIVATE).edit()
                .putString("title", j.optString("title", f.nameWithoutExtension.replace('_', ' ')))
                .putString("gridSize", j.optString("grid", "4x2"))
                .putFloat("cornerRadius", j.optDouble("cornerRadius", j.optDouble("corner_radius", 22.0)).toFloat())
                .putFloat("bgAlpha", j.optDouble("bgAlpha", j.optDouble("opacity", 0.92)).toFloat())
                .putBoolean("pending_studio_load", true)
            if (j.has("bgColor")) ed.putInt("bgColor", j.getInt("bgColor"))
            if (j.has("borderColor")) ed.putInt("borderColor", j.getInt("borderColor"))
            if (j.has("gradStart")) ed.putInt("gradStart", j.getInt("gradStart"))
            if (j.has("gradEnd")) ed.putInt("gradEnd", j.getInt("gradEnd"))
            if (j.has("layersJson")) ed.putString("layersJson", j.getString("layersJson"))
            ed.apply()
            UnboltNativeWidget.refreshAll(context)
        }
        onOpenWidgetStudio()
    }

    LaunchedEffect(hasPerm, tick) {
        withContext(Dispatchers.IO) {
            val dm = context.resources.displayMetrics
            val cover = dm.widthPixels < 1100 && Build.MODEL.contains("F9", true)
            val pda = runCatching { Runtime.getRuntime().exec(arrayOf("getprop", "ro.build.PDA")).inputStream.bufferedReader().readText().trim().ifEmpty { Build.DISPLAY } }.getOrDefault(Build.DISPLAY)
            val bl = runCatching { Runtime.getRuntime().exec(arrayOf("getprop", "ro.boot.bootloader")).inputStream.bufferedReader().readText().trim().ifEmpty { Build.BOOTLOADER } }.getOrDefault(Build.BOOTLOADER)
            profile = linkedMapOf(
                "Device" to "${Build.MANUFACTURER.uppercase()} ${Build.MODEL}",
                "One UI / OS" to "${OneUiCompatibility.detectOneUiLabel()} (Android ${Build.VERSION.RELEASE})",
                "Root Mode" to OneUiCompatibility.detectRootMode(),
                "Display" to "${dm.widthPixels}x${dm.heightPixels} · ${if (cover) "Fold Cover" else "Unfolded"} · 120Hz",
                "Firmware PDA" to pda, "Bootloader" to bl
            )
            val mgr = AppWidgetManager.getInstance(context)
            live = listOf("2x1" to UnboltWidget2x1::class.java, "2x2" to UnboltWidget2x2::class.java, "4x1" to UnboltWidget4x1::class.java, "4x2" to UnboltWidget4x2::class.java, "4x3" to UnboltWidget4x3::class.java)
                .mapNotNull { (g, c) -> mgr.getAppWidgetIds(ComponentName(context, c)).size.let { if (it > 0) g to it else null } }
            val dl = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            files = listOf("UnboltWidgets", "UnboltCommunityHub").flatMap { File(dl, it).listFiles()?.toList().orEmpty() }.sortedByDescending { it.lastModified() }.take(15)
            apps = listOf("com.unbolt.home" to "Unbolt Home", "com.unbolt.hub" to "Unbolt Hub", "com.unbolt.manager" to "Unbolt Manager", "com.unbolt.torque" to "Unbolt Torque", "com.unbolt.polyqon" to "PolyQon", "com.unbolt.dev" to "Unbolt Dev", "org.kustom.widget" to "KWGT")
                .mapNotNull { (p, l) -> if (runCatching { context.packageManager.getPackageInfo(p, 0); true }.getOrDefault(false)) p to l else null }
        }
    }

    renFile?.let { f ->
        AlertDialog(
            onDismissRequest = { renFile = null },
            title = { Text("Rename Saved Widget", fontWeight = FontWeight.Bold) },
            text = { OutlinedTextField(value = renText, onValueChange = { renText = it }, singleLine = true, label = { Text("Filename") }) },
            confirmButton = {
                TextButton(onClick = {
                    val clean = renText.trim().replace(Regex("[^A-Za-z0-9._-]"), "_")
                    if (clean.isNotEmpty()) {
                        val name = if (f.extension.isNotEmpty() && !clean.endsWith(".${f.extension}")) "$clean.${f.extension}" else clean
                        if (f.renameTo(File(f.parentFile, name))) { tick++; Toast.makeText(context, "Renamed to $name", Toast.LENGTH_SHORT).show() }
                    }
                    renFile = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { renFile = null }) { Text("Cancel") } }
        )
    }

    val prefs = remember { context.getSharedPreferences("unbolt_native_widget_prefs", Context.MODE_PRIVATE) }
    val activeTitle = prefs.getString("title", "One UI Smoked Glass") ?: "One UI Smoked Glass"
    val activeGrid = prefs.getString("gridSize", "4x2") ?: "4x2"

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        WorkspaceSectionCard(accentColor = DevColors.ForgeEmerald) { Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) { Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) { Text("STUDIO · RECENTS", color = DevColors.ForgeEmerald, fontSize = 9.5.sp, fontWeight = FontWeight.Bold); Text("Saved Suites & Active Widgets", color = DevColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold) }; Text("${if (live.isEmpty()) "0 live" else "${live.sumOf { it.second }} live"} · ${OneUiCompatibility.detectOneUiLabel()}", color = DevColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Medium) } }
        WorkspaceSectionCard(accentColor = DevColors.ForgeEmerald, title = "Live on Device", subtitle = "Active One UI widgets & suite apps", trailingBadge = if (live.isEmpty()) "0 LIVE" else "${live.sumOf { it.second }} LIVE") {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(DevColors.CardElevated).border(1.dp, DevColors.ForgeEmerald.copy(0.45f), RoundedCornerShape(14.dp)).padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(activeTitle, color = DevColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(if (live.isEmpty()) "Grid $activeGrid · Ready to pin" else "Placed: " + live.joinToString { "${it.first} (${it.second})" }, color = DevColors.TelemetryCyan, fontSize = 11.sp, maxLines = 1)
                }
                Box(Modifier.clip(CircleShape).background(DevColors.ForgeEmerald.copy(0.22f)).border(1.dp, DevColors.ForgeEmerald, CircleShape).oneUiPressScale().snappyClick { prefs.edit().putBoolean("pending_studio_load", true).apply(); onOpenWidgetStudio() }.padding(horizontal = 16.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
                    Text("Edit", color = DevColors.ForgeEmerald, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                }
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (if (apps.isEmpty()) listOf("com.unbolt.dev" to "Unbolt Dev") else apps).forEach { (p, label) ->
                    Box(Modifier.clip(CircleShape).background(DevColors.TelemetryCyan.copy(0.15f)).border(1.dp, DevColors.TelemetryCyan.copy(0.55f), CircleShape).oneUiPressScale().snappyClick {
                        val i = context.packageManager.getLaunchIntentForPackage(p)
                        if (i != null && p != context.packageName) context.startActivity(i) else onOpenIconStudio()
                    }.padding(horizontal = 14.dp, vertical = 7.dp)) {
                        Text(label, color = DevColors.TelemetryCyan, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
        WorkspaceSectionCard(accentColor = DevColors.BuilderAmber, title = "Recents & Saved Suites", subtitle = "Edit in HUD, rename, apply or backup .zip", trailingBadge = "${files.size} saved") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f).clip(CircleShape).background(DevColors.TelemetryCyan.copy(0.16f)).border(1.dp, DevColors.TelemetryCyan, CircleShape).oneUiPressScale().snappyClick { UnboltNativeWidget.refreshAll(context); Toast.makeText(context, "Refreshed widgets", Toast.LENGTH_SHORT).show() }.padding(horizontal = 10.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
                    Text("Refresh Widgets", color = DevColors.TelemetryCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                }
                Box(Modifier.weight(1f).clip(CircleShape).background(DevColors.SignalPurple.copy(0.18f)).border(1.dp, DevColors.SignalPurple, CircleShape).oneUiPressScale().snappyClick {
                    runCatching {
                        val dl = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                        val zip = File(File(dl, "UnboltBackups").apply { mkdirs() }, "unbolt_backup_${System.currentTimeMillis() / 1000}.zip")
                        ZipOutputStream(FileOutputStream(zip)).use { z -> files.forEach { f -> if (f.isFile) { z.putNextEntry(ZipEntry("${f.parentFile?.name}/${f.name}")); z.write(f.readBytes()); z.closeEntry() } } }
                        Toast.makeText(context, "Saved ${zip.name}", Toast.LENGTH_SHORT).show()
                    }
                }.padding(horizontal = 10.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
                    Text("Backup Suite (.zip)", color = Color(0xFFC4B5FD), fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                }
            }
            files.forEach { file ->
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(DevColors.CardElevated).border(1.dp, DevColors.BorderSubtle, RoundedCornerShape(12.dp)).padding(11.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${file.name} · ${file.parentFile?.name}", color = DevColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.weight(1f).clip(CircleShape).background(DevColors.ForgeEmerald.copy(0.18f)).border(1.dp, DevColors.ForgeEmerald, CircleShape).oneUiPressScale().snappyClick { loadToStudio(file) }.padding(vertical = 6.dp), contentAlignment = Alignment.Center) { Text("Edit", color = DevColors.ForgeEmerald, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
                        Box(Modifier.weight(1f).clip(CircleShape).background(DevColors.TelemetryCyan.copy(0.16f)).border(1.dp, DevColors.TelemetryCyan, CircleShape).oneUiPressScale().snappyClick { renText = file.nameWithoutExtension; renFile = file }.padding(vertical = 6.dp), contentAlignment = Alignment.Center) { Text("Rename", color = DevColors.TelemetryCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
                        Box(Modifier.weight(1f).clip(CircleShape).background(DevColors.BuilderAmber.copy(0.18f)).border(1.dp, DevColors.BuilderAmber, CircleShape).oneUiPressScale().snappyClick { UnboltNativeWidget.refreshAll(context); Toast.makeText(context, "Applied ${file.name}", Toast.LENGTH_SHORT).show() }.padding(vertical = 6.dp), contentAlignment = Alignment.Center) { Text("Apply", color = DevColors.BuilderAmber, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
                    }
                }
            }
        }
        WorkspaceSectionCard(accentColor = DevColors.TelemetryCyan, title = "Device & Compatibility Auto-Sync", subtitle = "Tailors grids, cover screen & root hooks", trailingBadge = if (hasPerm) "SYNCED" else "GRANT PERM") {
            profile.forEach { (k, v) ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(DevColors.CardElevated).padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(k, color = DevColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Text(v, color = DevColors.TextPrimary, fontSize = 11.sp, fontFamily = FontFamily.Monospace, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f).clip(CircleShape).background(DevColors.SignalPurple.copy(0.20f)).border(1.dp, DevColors.SignalPurple, CircleShape).oneUiPressScale().snappyClick {
                    val pal = WallpaperAccentSync.extractCurrentPalette(context)
                    prefs.edit()
                        .putInt("bgColor", pal.surfaceHex)
                        .putInt("borderColor", pal.borderHex)
                        .putInt("gradStart", pal.primaryHex)
                        .putInt("gradEnd", pal.secondaryHex)
                        .putBoolean("pending_studio_load", true)
                        .apply()
                    UnboltNativeWidget.refreshAll(context)
                    Toast.makeText(context, "Matched ${pal.sourceLabel}", Toast.LENGTH_SHORT).show()
                    onOpenWidgetStudio()
                }.padding(horizontal = 12.dp, vertical = 9.dp), contentAlignment = Alignment.Center) {
                    Text("Match Wallpaper & One UI", color = Color(0xFFC4B5FD), fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                }
            }
            if (!hasPerm) {
                Box(Modifier.fillMaxWidth().clip(CircleShape).background(DevColors.ForgeEmerald.copy(0.20f)).border(1.dp, DevColors.ForgeEmerald, CircleShape).oneUiPressScale().snappyClick { permLauncher.launch(mediaPerm) }.padding(vertical = 9.dp), contentAlignment = Alignment.Center) {
                    Text("Grant Wallpaper & Media Access", color = DevColors.ForgeEmerald, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}
