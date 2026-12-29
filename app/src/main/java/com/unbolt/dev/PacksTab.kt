// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright 2026, Unbolt Inc.

package com.unbolt.dev

import android.content.Context
import android.content.Intent
import android.os.Environment
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Packs — everything Dev has exported, plus the widget saves it used to keep in a
 * "Recents" chip inside Studio.
 *
 * Why it exists: exports landed silently in Downloads/UnboltPacks with the only trace
 * being a share sheet, and Recents was a fourth chip competing with the real tools.
 * The packs the user made are the point of the app, so they own a dock tab: newest
 * first, hand-off to Unpaq, delete that asks by doing it on the row, and the recent
 * widget saves underneath.
 */
@Composable
fun PacksTab(onOpenWidgetStudio: () -> Unit = {}, onOpenIcons: () -> Unit = {}) {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }

    val packs = remember(tick) {
        val dir = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            "UnboltPacks",
        )
        (dir.listFiles { f -> f.isFile && f.name.endsWith(".ubpack") } ?: emptyArray())
            .sortedByDescending { it.lastModified() }
    }
    val recents = remember(tick) {
        val dl = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        listOf("UnboltWidgets", "UnboltCommunityHub")
            .flatMap { File(dl, it).listFiles()?.toList().orEmpty() }
            .sortedByDescending { it.lastModified() }
            .take(8)
    }
    val unpaqInstalled = remember {
        runCatching { ctx.packageManager.getPackageInfo("com.unbolt.unpaq", 0); true }
            .getOrDefault(false)
    }
    val stamp = remember { SimpleDateFormat("d MMM HH:mm", Locale.getDefault()) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 2.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            DevGlassCard(accentStart = DevColors.ForgeEmerald, accentEnd = DevColors.SignalPurple) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DevSectionBar(
                        DevColors.ForgeEmerald,
                        if (packs.isEmpty()) "No packs yet"
                        else "${packs.size} saved pack${if (packs.size == 1) "" else "s"}",
                        if (packs.isEmpty()) "A pack is your icons or widgets, signed and ready to hand over."
                        else "Newest first. Hand one to Unpaq, or delete it. Nothing here is uploaded.",
                    )
                    Text(
                        if (unpaqInstalled) "Unpaq: ready to receive"
                        else "Unpaq: not installed — packs can still be shared as files",
                        color = if (unpaqInstalled) DevColors.ForgeEmerald else DevColors.AlertRose,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (packs.isEmpty()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PillButton("Build icons", DevColors.SignalPurple, onOpenIcons)
                            PillButton("Build a widget", DevColors.TelemetryCyan, onOpenWidgetStudio)
                        }
                        Text(
                            "Export in either studio and the signed .ubpack lands here.",
                            color = DevColors.TextMuted,
                            fontSize = 10.5.sp,
                        )
                    }
                }
            }
        }

        items(packs, key = { it.absolutePath + it.lastModified() }) { pack ->
            DevGlassCard(accentStart = DevColors.ForgeEmerald, accentEnd = DevColors.TelemetryCyan) {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        pack.name,
                        color = DevColors.TextPrimary,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        "${stamp.format(Date(pack.lastModified()))} · ${pack.length() / 1024} KB",
                        color = DevColors.TextSecondary,
                        fontSize = 11.sp,
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PillButton("Send to Unpaq", DevColors.ForgeEmerald) {
                            PackWriter.share(ctx, PackWriter.Written(pack, null, pack.length()))
                        }
                        PillButton("Share", DevColors.TelemetryCyan) {
                            runCatching {
                                val uri = androidx.core.content.FileProvider.getUriForFile(
                                    ctx, "${ctx.packageName}.fileprovider", pack,
                                )
                                val send = Intent(Intent.ACTION_SEND).apply {
                                    type = "application/zip"
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                ctx.startActivity(Intent.createChooser(send, "Share the pack"))
                            }
                        }
                        PillButton("Delete", DevColors.AlertRose) {
                            if (pack.delete()) {
                                Toast.makeText(ctx, "Deleted ${pack.name}", Toast.LENGTH_SHORT).show()
                                tick++
                            } else {
                                Toast.makeText(ctx, "Could not delete ${pack.name}", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                }
            }
        }

        // Recents: the widget saves that used to be a Studio chip. Loading one pushes it
        // into the widget studio exactly like the old screen did.
        item {
            DevGlassCard(accentStart = DevColors.BuilderAmber, accentEnd = DevColors.SignalPurple) {
                DevSectionBar(
                    DevColors.BuilderAmber,
                    "Recent widget saves",
                    if (recents.isEmpty()) "Nothing saved yet — save a widget and it appears here."
                    else "Tap one to reopen it in the widget studio.",
                )
            }
        }

        items(recents, key = { "r:" + it.absolutePath + it.lastModified() }) { file ->
            DevGlassCard(accentStart = DevColors.BuilderAmber, accentEnd = DevColors.SignalPurple) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            file.nameWithoutExtension.replace('_', ' '),
                            color = DevColors.TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            "${file.parentFile?.name ?: ""} · ${stamp.format(Date(file.lastModified()))} · ${file.length() / 1024} KB",
                            color = DevColors.TextSecondary,
                            fontSize = 10.5.sp,
                        )
                    }
                    PillButton("Open", DevColors.BuilderAmber) {
                        if (loadIntoStudio(ctx, file)) onOpenWidgetStudio()
                        else Toast.makeText(ctx, "Cannot read ${file.name}", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }

        item { Box(Modifier.size(4.dp)) }
    }
}

/** Same contract the old Recents screen used: prefs written, widget refreshed, studio opened. */
private fun loadIntoStudio(ctx: Context, f: File): Boolean = runCatching {
    val j = JSONObject(f.readText())
    val ed = ctx.getSharedPreferences("unbolt_native_widget_prefs", Context.MODE_PRIVATE).edit()
        .putString("title", j.optString("title", f.nameWithoutExtension.replace('_', ' ')))
        .putString("gridSize", j.optString("grid", "4x2"))
        .putFloat(
            "cornerRadius",
            j.optDouble("cornerRadius", j.optDouble("corner_radius", 22.0)).toFloat(),
        )
        .putFloat("bgAlpha", j.optDouble("bgAlpha", j.optDouble("opacity", 0.92)).toFloat())
        .putBoolean("pending_studio_load", true)
    if (j.has("bgColor")) ed.putInt("bgColor", j.getInt("bgColor"))
    if (j.has("borderColor")) ed.putInt("borderColor", j.getInt("borderColor"))
    if (j.has("gradStart")) ed.putInt("gradStart", j.getInt("gradStart"))
    if (j.has("gradEnd")) ed.putInt("gradEnd", j.getInt("gradEnd"))
    if (j.has("layersJson")) ed.putString("layersJson", j.getString("layersJson"))
    ed.apply()
    UnboltNativeWidget.refreshAll(ctx)
    true
}.getOrDefault(false)

@Composable
private fun PillButton(label: String, tint: androidx.compose.ui.graphics.Color, onClick: () -> Unit) {
    Box(
        Modifier
            .border(1.dp, tint.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
            .background(tint.copy(alpha = 0.12f), RoundedCornerShape(10.dp))
            .snappyClick(onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        Text(label, color = tint, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
}
