// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright 2026, Unbolt Inc.

package com.unbolt.dev

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.os.Build
import java.io.File

/**
 * On-device Samsung QMG encoder.
 *
 * One UI plays boot animations from `bootsamsung.qmg` (intro, once) and
 * `bootsamsungloop.qmg` (loop, must never end or the device sits on a still frame).
 * The format needs a delta table that Samsung ships inside `libQmageDecoder.so`; the
 * MIT qmgcore encoder reads it from the phone at run time, so nothing proprietary is
 * bundled here. The same library decodes our output again through [verify], which is
 * how the tab proves an export is playable instead of assuming it.
 */
object BootAnimEngine {

    /** Samsung's decoder/encoder pair, present on every One UI build. */
    private val CANDIDATE_LIBS = listOf(
        "/system/lib64/libQmageDecoder.so",
        "/vendor/lib64/libQmageDecoder.so",
        "/system/lib/libQmageDecoder.so",
        "/vendor/lib/libQmageDecoder.so",
    )

    /** Panels the Fold/Flip boards actually play, measured from their QMG headers. */
    data class Panel(val id: String, val label: String, val w: Int, val h: Int, val verify: String) {
        val size: Pair<Int, Int> get() = w to h
    }

    val PANELS = listOf(
        Panel("cover", "Cover screen", 968, 2376, "sub_bootsamsung.qmg"),
        Panel("main", "Inner screen", 1856, 2160, "bootsamsung.qmg"),
    )

    val library: String? by lazy { CANDIDATE_LIBS.firstOrNull { File(it).exists() } }

    /**
     * Path we actually dlopen.
     *
     * Android 7+ puts apps in a linker namespace that refuses `/system/lib64` dlopens
     * ("library is not accessible for namespace classloader-namespace"), so the system
     * copy is unusable in-process. The file is world-readable, so it is copied into app
     * storage once and loaded from there (2026-12-12).
     */
    @Volatile
    private var nativeLib: String? = null

    fun prepare(context: android.content.Context): Boolean {
        nativeLib?.let { if (File(it).exists()) return true }
        val src = CANDIDATE_LIBS.firstOrNull { File(it).exists() } ?: return false
        val dst = File(context.filesDir, "libQmageDecoder.so")
        runCatching {
            if (!dst.exists() || dst.length() != File(src).length()) {
                File(src).inputStream().use { input -> dst.outputStream().use { input.copyTo(it) } }
            }
            dst.setReadable(true, false)
        }
        nativeLib = if (dst.exists() && dst.length() > 0) dst.absolutePath else null
        return nativeLib != null
    }

    val available: Boolean get() = nativeLib != null || library != null

    private var loaded = false

    private fun load(): Boolean {
        if (loaded) return true
        loaded = runCatching { System.loadLibrary("qmg") }.isSuccess
        return loaded
    }

    private external fun nativeInit(lib: String, w: Int, h: Int, tol: Int): Int
    private external fun nativeAddFrame(px: ShortArray): Int
    private external fun nativeAddFrameBudget(px: ShortArray, budget: Int, maxTol: Int): Int
    private external fun nativeFinish(out: String): Long
    private external fun nativeFree()
    private external fun nativeConvert(argb: IntArray, out: ShortArray, w: Int, h: Int, dither: Boolean, gain: Int)
    private external fun nativeVerify(sysLib: String, qmg: String, ownLib: String): IntArray
    private external fun nativeDecOpen(slot: Int, path: String, lib: String): Int
    private external fun nativeDecInfo(slot: Int): IntArray
    private external fun nativeDecNext(slot: Int, out: ShortArray): Int
    private external fun nativeDecClose(slot: Int)

    /** ARGB bitmap -> RGB565 little-endian, the only input qmgcore takes. */
    fun to565(bmp: Bitmap, dither: Boolean = true): ShortArray? {
        if (!load()) return null
        val w = bmp.width
        val h = bmp.height
        val argb = IntArray(w * h)
        bmp.getPixels(argb, 0, w, 0, 0, w, h)
        val out = ShortArray(w * h)
        // qmgcore treats gain as a multiplier: `if (gain < 256) c = c * gain >> 8`,
        // so 0 wrote pure black into every frame (found 2026-12-12). 256 is identity.
        nativeConvert(argb, out, w, h, dither, 256)
        return out
    }

    /**
     * Encode [frames] (already sized to the panel) into a .qmg at [out].
     * Returns the file size, or a negative code from qmgcore.
     */
    fun encode(frames: Sequence<ShortArray>, w: Int, h: Int, out: File, budget: Int = 0,
               onFrame: (Int) -> Unit = {}): Long {
        val lib = nativeLib ?: library ?: return -1
        if (!load()) return -2
        val rc = nativeInit(lib, w, h, 6)
        if (rc != 0) return rc.toLong()
        try {
            var n = 0
            for (f in frames) {
                val rc2 = if (budget > 0) nativeAddFrameBudget(f, budget, 24) else nativeAddFrame(f)
                if (rc2 < 0) return rc2.toLong()
                onFrame(++n)
            }
            return nativeFinish(out.absolutePath)
        } finally {
            nativeFree()
        }
    }

    /**
     * Decode frame 0 of [qmg] into a Bitmap, plus the frame count.
     *
     * This is the tab's proof: it is the phone's own Qmage decoder reading the file we
     * just wrote, so a wrong size, a truncated part or a bad delta stream shows up as a
     * missing or garbled picture instead of a green tick.
     */
    fun decodeFirstFrame(qmg: File): Pair<Bitmap, Int>? {
        val lib = nativeLib ?: library ?: return null
        if (!load() || !qmg.exists()) return null
        val rc = nativeDecOpen(0, qmg.absolutePath, lib)
        if (rc < 0) return null
        try {
            val info = nativeDecInfo(0)
            val w = info[0]; val h = info[1]; val frames = info[2]
            if (w <= 0 || h <= 0) return null
            val px = ShortArray(w * h)
            if (nativeDecNext(0, px) != 0) return null
            val argb = IntArray(w * h)
            for (i in argb.indices) {
                val v = px[i].toInt() and 0xFFFF
                val r = (v shr 11) and 0x1F
                val g = (v shr 5) and 0x3F
                val b = v and 0x1F
                argb[i] = (0xFF shl 24) or (((r shl 3) or (r shr 2)) shl 16) or
                          (((g shl 2) or (g shr 4)) shl 8) or ((b shl 3) or (b shr 2))
            }
            val bmp = Bitmap.createBitmap(argb, w, h, Bitmap.Config.ARGB_8888)
            return bmp to frames
        } finally {
            nativeDecClose(0)
        }
    }

    /**
     * Decode [qmg] back through the phone's own library.
     * Returns (width, height, frameCount) or null when the file will not open — an
     * unreadable export is a failure to report, never a success to assume.
     */
    fun verify(qmg: File): IntArray? {
        val lib = nativeLib ?: library ?: return null
        if (!load() || !qmg.exists()) return null
        val res = nativeVerify(lib, qmg.absolutePath, lib)
        // qmg_sys_verify reports 0 in res[0] on success and a negative code on failure;
        // res[2] is how many frames the system decoder actually produced. Requiring
        // res[0] > 0 made every good file look broken (2026-12-12).
        return if (res[0] == 0 && res[2] > 0) res else null
    }

    /**
     * Lazily decode [count] frames out of a video, render each through [transition]
     * (which receives the 0..1 position in the clip so motion can animate) and yield
     * RGB565.
     *
     * Why a Sequence: a 968x2376 frame is 9.2 MB as ARGB. Holding 30 of them for the
     * preview and again for the export put the tab one clip away from an OOM on a
     * 6 GB phone. Here exactly one full-size frame exists at a time; the preview uses
     * its own small copy.
     */
    fun frameSequence(
        file: File,
        w: Int,
        h: Int,
        count: Int,
        startMs: Long = 0,
        endMs: Long = -1,
        transition: (Bitmap, Float) -> Bitmap = { bmp, _ -> fit(bmp, w, h) },
    ): Sequence<ShortArray> = sequence {
        val mmr = MediaMetadataRetriever()
        try {
            mmr.setDataSource(file.absolutePath)
            val dur = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: return@sequence
            val from = startMs.coerceIn(0, (dur - 1).coerceAtLeast(0))
            val to = (if (endMs > 0) endMs else dur).coerceIn(from + 1, dur)
            val span = (to - from).coerceAtLeast(1)
            val last = (count - 1).coerceAtLeast(1)
            for (i in 0 until count) {
                val us = (from + span.toFloat() * i / last).toLong() * 1000
                val frame = mmr.getFrameAtTime(us, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) ?: continue
                val rendered = transition(frame, i.toFloat() / last)
                // Never recycle `frame`: MediaMetadataRetriever hands back a bitmap it
                // reuses for the next call, so recycling it made frame 2 draw on a dead
                // bitmap ("Canvas: trying to use a recycled bitmap", 2026-12-12).
                val px = to565(rendered)
                // The transition owns what it returns: the preview keeps its small copy
                // for the on-screen Image, so recycling here handed Compose a dead
                // bitmap ("Canvas: trying to use a recycled bitmap", 2026-12-12).
                if (px != null) yield(px)
            }
        } finally {
            runCatching { mmr.release() }
        }
    }


    /** Clip length in ms, or 0 when the container cannot report one. */
    fun durationMs(file: File): Long = runCatching {
        val mmr = MediaMetadataRetriever()
        try {
            mmr.setDataSource(file.absolutePath)
            mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0
        } finally { mmr.release() }
    }.getOrDefault(0)

    /** Contain-fit [src] onto a black w x h canvas, centred. */
    fun fit(src: Bitmap, w: Int, h: Int): Bitmap {
        val scale = minOf(w.toFloat() / src.width, h.toFloat() / src.height)
        val dw = (src.width * scale).toInt().coerceAtLeast(1)
        val dh = (src.height * scale).toInt().coerceAtLeast(1)
        val canvas = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(canvas)
        c.drawColor(android.graphics.Color.BLACK)
        val scaled = Bitmap.createScaledBitmap(src, dw, dh, true)
        c.drawBitmap(scaled, ((w - dw) / 2f), ((h - dh) / 2f), null)
        if (scaled !== src) scaled.recycle()
        return canvas
    }

    /** QMG plays at ~12 fps; a clip is resampled to that before encoding. */
    const val PLAYBACK_FPS = 12

    fun framesFor(seconds: Float, fps: Int = PLAYBACK_FPS): Int =
        (seconds * fps).toInt().coerceIn(2, 99)   // 99 is the format's per-part ceiling

    fun devicePanel(): Panel = if (Build.MODEL.contains("F9", true) || Build.MODEL.contains("Fold", true))
        PANELS.first { it.id == "main" } else PANELS.first { it.id == "cover" }
}
