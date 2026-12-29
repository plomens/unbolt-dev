// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright 2026, Unbolt Inc.

package com.unbolt.dev

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Boot — a small animation studio plus a QMG encoder, in one tab.
 *
 * Two sources: draw a scene from shapes and motion, or bring a video/GIF. Both end in
 * the same place: [BootAnimEngine] writes Samsung QMG, and every file is decoded back
 * through the phone's own libQmageDecoder.so before the pack is called good.
 *
 * Memory model: previews work on small copies and the export streams one full-size
 * frame at a time, because a 968x2376 ARGB frame is 9.2 MB.
 */
@Composable
fun BootAnimTab(onOpenPacks: () -> Unit = {}) {
    val ctx = LocalContext.current
    val dark = DevAppearance.isDark

    var studio by remember { mutableStateOf(true) }
    var engineReady by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        engineReady = withContext(Dispatchers.IO) { BootAnimEngine.prepare(ctx) }
    }

    // ---- studio scene ----
    var scene by remember { mutableStateOf(BootStudio.PRESETS.first()) }
    var accent by remember { mutableStateOf(BootStudio.ACCENTS[1]) }
    var bg by remember { mutableStateOf(BootStudio.BG_PAIRS.first()) }

    // ---- video source ----
    var sourceName by remember { mutableStateOf("") }
    var sourceFile by remember { mutableStateOf<File?>(null) }
    var durationMs by remember { mutableStateOf(0L) }
    var motion by remember { mutableStateOf(Motion.CONTAIN) }
    var startFraction by remember { mutableStateOf(0f) }

    var panel by remember { mutableStateOf(BootAnimEngine.PANELS.first()) }
    var bothPanels by remember { mutableStateOf(true) }
    var seconds by remember { mutableStateOf(2.5f) }
    var loop by remember { mutableStateOf(true) }
    var seamless by remember { mutableStateOf(true) }

    var preview by remember { mutableStateOf<List<Bitmap>>(emptyList()) }
    var previewFrame by remember { mutableIntStateOf(0) }
    var encoding by remember { mutableStateOf(false) }
    var progress by remember { mutableIntStateOf(0) }
    var status by remember { mutableStateOf("") }
    var lastExport by remember { mutableStateOf<File?>(null) }
    var lastVerified by remember { mutableIntStateOf(0) }
    var proof by remember { mutableStateOf<Pair<Bitmap, Int>?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            sourceName = uri.lastPathSegment?.substringAfterLast('/') ?: "clip"
            sourceFile = runCatching {
                val f = File(ctx.cacheDir, "bootsrc.bin")
                ctx.contentResolver.openInputStream(uri)?.use { input -> f.outputStream().use { input.copyTo(it) } }
                f
            }.getOrNull()
            durationMs = sourceFile?.let { BootAnimEngine.durationMs(it) } ?: 0
            preview = emptyList()
            lastExport = null
            proof = null
            status = ""
        }
    }

    // Preview. Studio: render the scene small. Video: one full-size frame at a time.
    LaunchedEffect(studio, scene, accent, bg, sourceFile, motion, seconds, startFraction, panel, bothPanels) {
        val p = panel
        val count = BootAnimEngine.framesFor(seconds)
        preview = withContext(Dispatchers.IO) {
            val out = ArrayList<Bitmap>(count)
            if (studio) {
                val s = BootStudio.recolour(scene, accent.second, bg.second)
                for (i in 0 until count) {
                    val full = BootStudio.render(s, p.w, p.h, i / (count - 1f).coerceAtLeast(1f))
                    out.add(Bitmap.createScaledBitmap(full, 240, (240f * p.h / p.w).toInt(), true))
                    full.recycle()
                }
            } else {
                val file = sourceFile
                if (file != null) {
                    BootAnimEngine.frameSequence(
                        file, p.w, p.h, count,
                        startMs = (durationMs * startFraction).toLong(),
                        endMs = ((durationMs * startFraction) + seconds * 1000).toLong(),
                    ) { bmp, t ->
                        val rendered = motion.render(bmp, p.w, p.h, t)
                        val small = Bitmap.createScaledBitmap(rendered, 240, (240f * p.h / p.w).toInt(), true)
                        rendered.recycle()
                        small.also { out.add(it) }
                    }.count()
                }
            }
            out
        }
        previewFrame = 0
        status = when {
            preview.isEmpty() && !studio -> "No frames could be read from that file."
            else -> "${preview.size} frames · ${BootAnimEngine.PLAYBACK_FPS} fps playback"
        }
    }

    LaunchedEffect(preview) {
        while (preview.isNotEmpty()) {
            delay(1000L / BootAnimEngine.PLAYBACK_FPS)
            previewFrame = (previewFrame + 1) % preview.size
        }
    }

    val text = DevColors.TextPrimary
    val dim = DevColors.TextSecondary
    val card = DevColors.CardSurface
    val line = DevColors.BorderSubtle

    // The preview is pinned: it is the whole point of the tab, and scrolling it away to
    // reach a slider meant you tuned shapes you could not see.
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
            Spacer(Modifier.height(6.dp))
            Box(
                // A fixed height keeps the preview always visible without eating the
                // settings: at 46% of the column it filled the screen on its own
                //.
                Modifier.fillMaxWidth().height(300.dp).clip(RoundedCornerShape(14.dp))
                    .background(Color.Black).border(1.dp, line, RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center,
            ) {
                val bmp = preview.getOrNull(previewFrame)
                if (bmp != null) Image(bmp.asImageBitmap(), "Boot frame", Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                else Text(if (studio) "Rendering…" else "No clip yet", color = dim, fontSize = 12.sp)
            }
            Spacer(Modifier.height(6.dp))
        }

        LazyColumn(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Spacer(Modifier.height(2.dp)) }

        item {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(card)
                .border(1.dp, line, RoundedCornerShape(18.dp)).padding(16.dp)) {
                Text("BOOT ANIMATION STUDIO", color = dim, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                Spacer(Modifier.height(6.dp))
                Text("Design it, or bring your own", color = text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text(
                    if (engineReady) "Rendered on the phone, then decoded again to prove it plays."
                    else "libQmageDecoder.so is missing — exports are disabled on this build.",
                    color = if (engineReady) dim else DevColors.AlertRose,
                    fontSize = 12.sp, lineHeight = 17.sp,
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Chip("Studio", studio, dark) { studio = true }
                    Chip("Video / GIF", !studio, dark) { studio = false }
                }
            }
        }

        if (!studio) {
            item {
                Section(card, line) {
                    Label("SOURCE", dim)
                    Spacer(Modifier.height(10.dp))
                    BigButton(if (sourceName.isEmpty()) "Choose a video or GIF" else sourceName,
                        enabled = !encoding, dark = dark) {
                        picker.launch(arrayOf("video/*", "image/gif"))
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (durationMs > 0) "%.1f s clip · letterboxed, never cropped".format(durationMs / 1000f)
                        else "Any clip the gallery can play. It is letterboxed, never cropped.",
                        color = dim, fontSize = 11.sp,
                    )
                    if (durationMs > 1000) {
                        Spacer(Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("START", color = dim, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.width(10.dp))
                            Text("%.1f s".format(durationMs * startFraction / 1000f), color = text, fontSize = 12.sp)
                        }
                        Slider(startFraction, { startFraction = it }, valueRange = 0f..0.9f, enabled = !encoding)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text("MOTION", color = dim, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Motion.entries.chunked(3).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            row.forEach { m -> Chip(m.label, motion == m, dark) { motion = m } }
                        }
                        Spacer(Modifier.height(6.dp))
                    }
                }
            }
        } else {
            item {
                Section(card, line) {
                    Label("PRESETS", dim)
                    Spacer(Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(BootStudio.PRESETS.size) { i ->
                            val s = BootStudio.PRESETS[i]
                            Chip(s.name, scene.name == s.name, dark) { scene = s }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Label("ACCENT", dim)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BootStudio.ACCENTS.forEach { a ->
                            Swatch(Color(a.second), accent.second == a.second) { accent = a }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Label("BACKDROP", dim)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BootStudio.BG_PAIRS.forEach { b ->
                            Swatch(Color(b.second.second), bg.second == b.second) { bg = b }
                        }
                    }
                }
            }

            item {
                Section(card, line) {
                    Label("LAYERS", dim)
                    Spacer(Modifier.height(4.dp))
                    Text("Tap a layer to change its shape, motion or size.", color = dim, fontSize = 11.sp)
                    Spacer(Modifier.height(8.dp))
                    scene.layers.forEachIndexed { i, layer ->
                        LayerRow(
                            layer = layer,
                            dark = dark,
                            onChange = { updated ->
                                scene = scene.copy(layers = scene.layers.toMutableList().also { it[i] = updated })
                            },
                            onDelete = {
                                if (scene.layers.size > 1)
                                    scene = scene.copy(layers = scene.layers.filterIndexed { j, _ -> j != i })
                            },
                        )
                        Spacer(Modifier.height(6.dp))
                    }
                    Spacer(Modifier.height(4.dp))
                    Chip("+ Add layer", false, dark) {
                        scene = scene.copy(layers = scene.layers + BootStudio.Layer(
                            BootStudio.Shape.RING, BootStudio.Move.POP,
                            accent.second, 0.3f, 1, 0.4f, 0.6f,
                        ))
                    }
                }
            }
        }

        item {
            Section(card, line) {
                Label("TIMING", dim)
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("LENGTH", color = dim, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(10.dp))
                    Text("%.1f s · %d frames".format(seconds, BootAnimEngine.framesFor(seconds)), color = text, fontSize = 12.sp)
                }
                Slider(seconds, { seconds = it }, valueRange = 0.5f..8f, enabled = !encoding)
                Text("QMG plays at 12 fps and tops out at 99 frames per part.", color = dim, fontSize = 11.sp)
            }
        }

        item {
            Section(card, line) {
                Label("TARGET", dim)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    BootAnimEngine.PANELS.forEach { p ->
                        Chip("${p.label} ${p.w}×${p.h}", panel == p && !bothPanels, dark) { panel = p; bothPanels = false }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Chip("Both panels", bothPanels, dark) { bothPanels = true }
                Spacer(Modifier.height(12.dp))
                Toggle("Loop the last frame", loop, dark) { loop = it }
                Toggle("Seamless loop (mirror the intro)", seamless, dark) { seamless = it }
                Text("A boot part that just stops can leave the panel on a still frame.", color = dim, fontSize = 11.sp)
            }
        }

        item {
            Section(card, line) {
                Label("EXPORT", dim)
                Spacer(Modifier.height(10.dp))
                val ready = preview.isNotEmpty() && engineReady && !encoding
                BigButton(if (encoding) "Encoding… $progress%" else "Encode QMG pack", ready, dark) {
                    encoding = true; progress = 0; status = ""
                }
                Spacer(Modifier.height(8.dp))
                if (status.isNotEmpty()) Text(status,
                    color = if (status.startsWith("✔")) DevColors.ForgeEmerald else dim, fontSize = 12.sp)
                proof?.let { (bmp, frames) ->
                    Spacer(Modifier.height(10.dp))
                    Text("DECODED BACK FROM THE FILE", color = dim, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Box(Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(10.dp)).background(Color.Black),
                        contentAlignment = Alignment.Center) {
                        Image(bmp.asImageBitmap(), "Decoded frame", Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text("$frames frames read by the phone's Qmage decoder", color = dim, fontSize = 11.sp)
                }
                lastExport?.let { pack ->
                    Spacer(Modifier.height(8.dp))
                    Text("${pack.name} · ${pack.length() / 1024} KB · $lastVerified file(s) verified", color = text, fontSize = 12.sp)
                    Spacer(Modifier.height(6.dp))
                    BigButton("Hand to Packs", true, dark) { onOpenPacks() }
                }
            }
        }
        item { Spacer(Modifier.height(90.dp)) }
        }
    }

    LaunchedEffect(encoding) {
        if (!encoding) return@LaunchedEffect
        if (!studio && sourceFile == null) { encoding = false; return@LaunchedEffect }
        val result = withContext(Dispatchers.IO) {
            runCatching {
                val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
                val dir = File(ctx.getExternalFilesDir(null), "bootpacks/$stamp").apply { mkdirs() }
                val targets = if (bothPanels) BootAnimEngine.PANELS else listOf(panel)
                val mirroring = seamless && loop
                val total = BootAnimEngine.framesFor(seconds)
                // Mirrored loop plays the clip twice, so only the loop part is halved -
                // the intro used to be halved as well and lost half its frames.
                val count = if (mirroring) (total / 2).coerceAtLeast(2) else total
                val from = (durationMs * startFraction).toLong()
                val resolved = BootStudio.recolour(scene, accent.second, bg.second)
                var verified = 0
                var step = 0
                val totalSteps = count * targets.size * 2
                for (t in targets) {
                    fun sequence(): Sequence<ShortArray> = if (studio) {
                        (0 until count).asSequence().mapNotNull { i ->
                            val bmp = BootStudio.render(resolved, t.w, t.h, i / (count - 1f).coerceAtLeast(1f))
                            val px = BootAnimEngine.to565(bmp)
                            bmp.recycle()
                            px
                        }
                    } else {
                        // A local fun cannot return out of the enclosing lambda, so the
                        // missing-file case is an empty sequence, not a `!!`.
                        sourceFile?.let { file ->
                            BootAnimEngine.frameSequence(
                                file, t.w, t.h, count, from, from + (seconds * 1000).toLong(),
                            ) { bmp, pos -> motion.render(bmp, t.w, t.h, pos) }
                        } ?: emptySequence()
                    }

                    val intro = File(dir, if (t.id == "main") "bootsamsung.qmg" else "sub_bootsamsung.qmg")
                    val introSeq = if (studio) {
                        (0 until total).asSequence().mapNotNull { i ->
                            val bmp = BootStudio.render(resolved, t.w, t.h, i / (total - 1f).coerceAtLeast(1f))
                            val px = BootAnimEngine.to565(bmp)
                            bmp.recycle(); px
                        }
                    } else sequence()
                    BootAnimEngine.encode(introSeq, t.w, t.h, intro) { progress = (100 * ++step / totalSteps).coerceAtMost(99) }
                    if (BootAnimEngine.verify(intro) != null) verified++

                    if (loop) {
                        val loopFile = File(dir, if (t.id == "main") "bootsamsungloop.qmg" else "sub_bootsamsungloop.qmg")
                        val loopSeq = if (mirroring) sequence().let { s -> s + s.toList().asReversed().asSequence() } else sequence()
                        BootAnimEngine.encode(loopSeq, t.w, t.h, loopFile) { progress = (100 * ++step / totalSteps).coerceAtMost(99) }
                        if (BootAnimEngine.verify(loopFile) != null) verified++
                    }
                }
                val outDir = File(
                    android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS),
                    "UnboltPacks",
                ).apply { mkdirs() }
                val pack = File(outDir, "unbolt-bootanim-$stamp.ubpack")
                ZipOutputStream(pack.outputStream().buffered()).use { zip ->
                    dir.listFiles { f -> f.extension == "qmg" }?.sortedBy { it.name }?.forEach { qmg ->
                        zip.putNextEntry(ZipEntry("system/media/${qmg.name}"))
                        qmg.inputStream().use { it.copyTo(zip) }
                        zip.closeEntry()
                    }
                }
                Triple(verified, pack, dir)
            }
        }
        encoding = false
        progress = 0
        result.onSuccess { (ok, pack, dir) ->
            lastExport = pack
            lastVerified = ok
            proof = runCatching {
                dir.listFiles { f -> f.name == "sub_bootsamsung.qmg" || f.name == "bootsamsung.qmg" }
                    ?.firstOrNull()?.let { BootAnimEngine.decodeFirstFrame(it) }
            }.getOrNull()
            status = if (ok > 0) "✔ $ok file(s) encoded and decoded back clean — ready for PolyQon."
            else "✖ The encoder ran but nothing decoded back. Not a valid pack."
            if (ok == 0) dir.deleteRecursively().also { lastExport = null }
        }.onFailure { status = "✖ ${it.message ?: "encode failed"}" }
    }
}

/** One editable layer: shape, motion, size and delay, all cycling in place. */
@Composable
private fun LayerRow(
    layer: BootStudio.Layer,
    dark: Boolean,
    onChange: (BootStudio.Layer) -> Unit,
    onDelete: () -> Unit,
) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
        .background(if (dark) DevColors.CardElevated else DevColors.CardElevated)
        .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(14.dp).clip(RoundedCornerShape(4.dp)).background(Color(layer.color)))
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Row {
                MiniChip(layer.shape.label) {
                    val next = BootStudio.Shape.entries[(layer.shape.ordinal + 1) % BootStudio.Shape.entries.size]
                    onChange(layer.copy(shape = next))
                }
                Spacer(Modifier.width(6.dp))
                MiniChip(layer.move.label) {
                    val next = BootStudio.Move.entries[(layer.move.ordinal + 1) % BootStudio.Move.entries.size]
                    onChange(layer.copy(move = next))
                }
            }
            Spacer(Modifier.height(4.dp))
            Slider(
                value = layer.size,
                onValueChange = { onChange(layer.copy(size = it)) },
                valueRange = 0.05f..0.8f,
                modifier = Modifier.height(24.dp),
            )
        }
        Spacer(Modifier.width(6.dp))
        Box(Modifier.size(26.dp).clip(RoundedCornerShape(6.dp)).clickable { onDelete() },
            contentAlignment = Alignment.Center) {
            Text("✕", color = DevColors.TextSecondary, fontSize = 13.sp)
        }
    }
}

@Composable
private fun MiniChip(label: String, onClick: () -> Unit) {
    Box(Modifier.clip(RoundedCornerShape(7.dp))
        .background(DevColors.SignalPurple.copy(alpha = 0.14f))
        .border(1.dp, DevColors.SignalPurple.copy(alpha = 0.5f), RoundedCornerShape(7.dp))
        .clickable { onClick() }
        .padding(horizontal = 8.dp, vertical = 4.dp)) {
        Text(label, color = DevColors.SignalPurple, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun Swatch(c: Color, on: Boolean, onClick: () -> Unit) {
    Box(Modifier.size(30.dp).clip(RoundedCornerShape(9.dp)).background(c)
        .border(if (on) 2.dp else 1.dp, if (on) DevColors.TextPrimary else DevColors.BorderSubtle, RoundedCornerShape(9.dp))
        .clickable { onClick() })
}

/** Camera moves applied across a video clip. */
enum class Motion(val label: String) {
    CONTAIN("Fit"),
    FILL("Fill"),
    ZOOM_IN("Push in"),
    ZOOM_OUT("Pull out"),
    DRIFT("Drift"),
    PULSE("Pulse");

    fun render(src: Bitmap, w: Int, h: Int, t: Float): Bitmap = when (this) {
        CONTAIN -> BootAnimEngine.fit(src, w, h)
        FILL -> scaleTo(src, w, h, maxOf(w.toFloat() / src.width, h.toFloat() / src.height), 0f, 0f)
        ZOOM_IN -> scaleTo(src, w, h, base(src, w, h) * (1.0f + 0.16f * t), 0f, 0f)
        ZOOM_OUT -> scaleTo(src, w, h, base(src, w, h) * (1.16f - 0.16f * t), 0f, 0f)
        DRIFT -> scaleTo(src, w, h, base(src, w, h) * 1.08f, 0f, (t - 0.5f) * h * 0.06f)
        PULSE -> scaleTo(src, w, h, base(src, w, h) * (1.02f + 0.04f * kotlin.math.sin(t * Math.PI).toFloat()), 0f, 0f)
    }

    private fun base(src: Bitmap, w: Int, h: Int): Float =
        maxOf(w.toFloat() / src.width, h.toFloat() / src.height)

    private fun scaleTo(src: Bitmap, w: Int, h: Int, scale: Float, dx: Float, dy: Float): Bitmap {
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(out)
        c.drawColor(android.graphics.Color.BLACK)
        val dw = (src.width * scale).toInt().coerceAtLeast(1)
        val dh = (src.height * scale).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(src, dw, dh, true)
        c.drawBitmap(scaled, (w - dw) / 2f + dx, (h - dh) / 2f + dy, null)
        if (scaled !== src) scaled.recycle()
        return out
    }
}

@Composable
private fun Label(t: String, dim: Color) {
    Text(t, color = dim, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
}

@Composable
private fun Section(bg: Color, line: Color, body: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(bg)
        .border(1.dp, line, RoundedCornerShape(18.dp)).padding(16.dp)) { body() }
}

@Composable
private fun Chip(label: String, on: Boolean, dark: Boolean, onClick: () -> Unit) {
    val accent = DevColors.SignalPurple
    Box(Modifier.clip(RoundedCornerShape(12.dp))
        .background(if (on) accent.copy(alpha = 0.18f) else Color.Transparent)
        .border(1.dp, if (on) accent else DevColors.BorderSubtle, RoundedCornerShape(12.dp))
        .clickable { onClick() }
        .padding(horizontal = 10.dp, vertical = 7.dp)) {
        Text(label, color = if (on) accent else DevColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun Toggle(label: String, on: Boolean, dark: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!on) }.padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(18.dp).clip(RoundedCornerShape(5.dp))
            .background(if (on) DevColors.SignalPurple else Color.Transparent)
            .border(1.dp, if (on) DevColors.SignalPurple else DevColors.BorderSubtle, RoundedCornerShape(5.dp)),
            contentAlignment = Alignment.Center) {
            if (on) Text("✓", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(10.dp))
        Text(label, color = DevColors.TextPrimary, fontSize = 13.sp)
    }
}

@Composable
private fun BigButton(label: String, enabled: Boolean, dark: Boolean, onClick: () -> Unit) {
    val accent = DevColors.SignalPurple
    Box(Modifier.fillMaxWidth().heightIn(min = 46.dp).clip(RoundedCornerShape(12.dp))
        .background(if (enabled) accent.copy(alpha = 0.16f) else DevColors.CardSurface)
        .border(1.dp, if (enabled) accent else DevColors.BorderSubtle, RoundedCornerShape(12.dp))
        .clickable(enabled = enabled) { onClick() }
        .padding(horizontal = 14.dp, vertical = 13.dp),
        contentAlignment = Alignment.CenterStart) {
        Text(label, color = if (enabled) accent else DevColors.TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}
