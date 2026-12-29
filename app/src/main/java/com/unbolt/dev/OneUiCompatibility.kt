package com.unbolt.dev

import android.os.Build
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.ui.graphics.Color
import java.io.File

object OneUiCompatibility {
    // Crisp, low-overshoot 120Hz One UI motion specs
    val fastSpring120 = spring<Float>(
        dampingRatio = 0.78f,
        stiffness = Spring.StiffnessMedium
    )
    val menuSpring120 = spring<Float>(
        dampingRatio = 0.82f,
        stiffness = Spring.StiffnessMedium
    )

    fun detectOneUiLabel(): String {
        val raw = runCatching {
            Runtime.getRuntime().exec(arrayOf("getprop", "ro.build.version.oneui")).inputStream.bufferedReader().readText().trim()
        }.getOrDefault("")
        val code = raw.toIntOrNull() ?: 0
        if (code >= 80500) return "One UI 8.5"
        if (code >= 80000) return "One UI 8.0"
        if (code >= 70000) return "One UI 7.0"
        if (code >= 60100) return "One UI 6.1"
        if (code >= 50100) return "One UI 5.1"
        val sdk = Build.VERSION.SDK_INT
        return when {
            sdk >= 36 -> "One UI 8.5"
            sdk == 35 -> "One UI 7.0"
            sdk == 34 -> "One UI 6.1"
            sdk == 33 -> "One UI 5.1"
            sdk == 31 || sdk == 32 -> "One UI 4.x"
            else -> "One UI"
        }
    }

    fun detectRootMode(): String {
        val hasSuBinary = listOf(
            "/system/bin/su",
            "/system/xbin/su",
            "/sbin/su",
            "/data/adb/ksu/bin/su",
            "/data/adb/magisk/magisk"
        ).any { path ->
            runCatching { File(path).exists() }.getOrDefault(false)
        }
        val ksuEnv = runCatching { File("/data/adb/ksu").exists() }.getOrDefault(false)
        return when {
            ksuEnv && hasSuBinary -> "Full Root (KSU-Next)"
            hasSuBinary -> "Root / Temp Root (su)"
            else -> "ADB / Non-Root Safe"
        }
    }


    data class OneUiTargetSpec(
        val label: String,
        val defaultCornerDp: Float,
        val maxCornerDp: Float,
        val innerPaddingDp: Float,
        val supportsBackdropBlur: Boolean,
        val minSafeAlpha: Float,
        val iconExportPx: Int,
        val supportedGrids: List<String>
    )

    fun resolveTargetSpec(target: String): OneUiTargetSpec {
        val norm = if (target.startsWith("Auto")) detectOneUiLabel() else target
        return when {
            "5.1" in norm -> OneUiTargetSpec("One UI 5.1", 18f, 22f, 14f, supportsBackdropBlur = false, minSafeAlpha = 0.92f, iconExportPx = 512, supportedGrids = listOf("2x1", "2x2", "4x1", "4x2"))
            "6.1" in norm -> OneUiTargetSpec("One UI 6.1", 20f, 26f, 15f, supportsBackdropBlur = false, minSafeAlpha = 0.88f, iconExportPx = 1024, supportedGrids = listOf("2x1", "2x2", "4x1", "4x2"))
            "7" in norm -> OneUiTargetSpec("One UI 7.0", 22f, 32f, 16f, supportsBackdropBlur = true, minSafeAlpha = 0.72f, iconExportPx = 1024, supportedGrids = listOf("2x2", "3x2", "4x1", "4x2", "5x2"))
            "9" in norm -> OneUiTargetSpec("One UI 9.0", 26f, 48f, 18f, supportsBackdropBlur = true, minSafeAlpha = 0.65f, iconExportPx = 2048, supportedGrids = listOf("2x2", "3x2", "4x1", "4x2", "5x2", "4x3"))
            "8.5" in norm -> OneUiTargetSpec("One UI 8.5", 24f, 48f, 16f, supportsBackdropBlur = true, minSafeAlpha = 0.68f, iconExportPx = 2048, supportedGrids = listOf("2x2", "3x2", "4x1", "4x2", "5x2", "4x3"))
            else -> OneUiTargetSpec("One UI 8.0", 24f, 44f, 16f, supportsBackdropBlur = true, minSafeAlpha = 0.70f, iconExportPx = 2048, supportedGrids = listOf("2x2", "3x2", "4x1", "4x2", "5x2"))
        }
    }


    data class ExtractedWallpaperPalette(
        val fillDarkHex: Int,
        val primaryHex: Int,
        val secondaryHex: Int,
        val sourceLabel: String,
        val needsPermission: Boolean
    )

    fun hasWallpaperReadPermission(ctx: android.content.Context): Boolean {
        val hasRoot = detectRootMode().contains("Root")
        if (hasRoot) return true
        return if (Build.VERSION.SDK_INT >= 33) {
            ctx.checkSelfPermission(android.Manifest.permission.READ_MEDIA_IMAGES) == android.content.pm.PackageManager.PERMISSION_GRANTED
        } else {
            ctx.checkSelfPermission(android.Manifest.permission.READ_EXTERNAL_STORAGE) == android.content.pm.PackageManager.PERMISSION_GRANTED
        }
    }

    fun extractWallpaperPalette(ctx: android.content.Context, preferCover: Boolean = false): ExtractedWallpaperPalette {
        fun harmonizeFill(colorInt: Int): Int {
            val hsl = FloatArray(3)
            androidx.core.graphics.ColorUtils.colorToHSL(colorInt, hsl)
            hsl[1] = (hsl[1] * 0.65f).coerceIn(0.22f, 0.58f)
            hsl[2] = 0.09f
            return androidx.core.graphics.ColorUtils.HSLToColor(hsl)
        }
        fun boostVibrant(colorInt: Int, minLight: Float = 0.56f): Int {
            val hsl = FloatArray(3)
            androidx.core.graphics.ColorUtils.colorToHSL(colorInt, hsl)
            hsl[1] = hsl[1].coerceIn(0.58f, 0.92f)
            hsl[2] = hsl[2].coerceIn(minLight, 0.72f)
            return androidx.core.graphics.ColorUtils.HSLToColor(hsl)
        }
        fun sampleBitmap(bmp: android.graphics.Bitmap): Triple<Int, Int, Int> {
            val scaled = android.graphics.Bitmap.createScaledBitmap(bmp, 24, 24, true)
            val buckets = mutableMapOf<Int, Pair<Int, Int>>()
            for (y in 0 until 24) {
                for (x in 0 until 24) {
                    val px = scaled.getPixel(x, y)
                    val hsl = FloatArray(3)
                    androidx.core.graphics.ColorUtils.colorToHSL(px, hsl)
                    if (hsl[2] < 0.08f || hsl[2] > 0.94f) continue
                    val key = ((hsl[0] / 24f).toInt())
                    val prev = buckets[key]
                    buckets[key] = if (prev == null) (1 to px) else ((prev.first + 1) to prev.second)
                }
            }
            val sorted = buckets.values.sortedByDescending { it.first }.map { it.second }
            val c1 = sorted.firstOrNull() ?: 0xFF38BDF8.toInt()
            val c2 = sorted.drop(1).firstOrNull() ?: run {
                val h = FloatArray(3); androidx.core.graphics.ColorUtils.colorToHSL(c1, h)
                h[0] = (h[0] + 42f) % 360f
                androidx.core.graphics.ColorUtils.HSLToColor(h)
            }
            return Triple(harmonizeFill(c1), boostVibrant(c1, 0.58f), boostVibrant(c2, 0.62f))
        }

        // 1. Root path (accurate Cover / Unfolded display wallpaper on One UI 5.1-9)
        if (detectRootMode().contains("Root")) {
            val tmp = "/data/local/tmp/unbolt_pal_wall.img"
            val primaryPath = if (preferCover) "/data/system/users/0/wallpaper_display_1/wallpaper" else "/data/system/users/0/wallpaper_display_0/wallpaper"
            runCatching {
                Runtime.getRuntime().exec(arrayOf("su", "-c", "cp $primaryPath $tmp 2>/dev/null || cp /data/system/users/0/wallpaper $tmp 2>/dev/null; chmod 666 $tmp 2>/dev/null")).waitFor()
            }
            val file = File(tmp)
            if (file.exists() && file.length() > 0L) {
                val bmp = android.graphics.BitmapFactory.decodeFile(file.absolutePath, android.graphics.BitmapFactory.Options().apply { inSampleSize = 4 })
                if (bmp != null) {
                    val (fill, p1, p2) = sampleBitmap(bmp)
                    return ExtractedWallpaperPalette(fill, p1, p2, "Active Wallpaper (${if (preferCover) "Cover" else "Main"})", needsPermission = false)
                }
            }
        }

        // 2. Non-root WallpaperManager file path (requires READ_MEDIA_IMAGES / READ_EXTERNAL_STORAGE)
        val permGranted = hasWallpaperReadPermission(ctx)
        if (permGranted) {
            val bmp = runCatching {
                android.app.WallpaperManager.getInstance(ctx).getWallpaperFile(android.app.WallpaperManager.FLAG_SYSTEM)?.use {
                    android.graphics.BitmapFactory.decodeFileDescriptor(it.fileDescriptor, null, android.graphics.BitmapFactory.Options().apply { inSampleSize = 4 })
                }
            }.getOrNull()
            if (bmp != null) {
                val (fill, p1, p2) = sampleBitmap(bmp)
                return ExtractedWallpaperPalette(fill, p1, p2, "Wallpaper Bitmap", needsPermission = false)
            }
        }

        // 3. Fallback to WallpaperColors / One UI Dynamic Monet tokens
        val wmColors = runCatching { android.app.WallpaperManager.getInstance(ctx).getWallpaperColors(android.app.WallpaperManager.FLAG_SYSTEM) }.getOrNull()
        val sysAccent = runCatching {
            if (Build.VERSION.SDK_INT >= 31) ctx.getColor(android.R.color.system_accent1_400) else 0xFF38BDF8.toInt()
        }.getOrDefault(0xFF38BDF8.toInt())
        val raw1 = wmColors?.primaryColor?.toArgb() ?: sysAccent
        val raw2 = wmColors?.secondaryColor?.toArgb() ?: sysAccent
        return ExtractedWallpaperPalette(
            fillDarkHex = harmonizeFill(raw1),
            primaryHex = boostVibrant(raw1, 0.58f),
            secondaryHex = boostVibrant(raw2, 0.62f),
            sourceLabel = if (permGranted) "One UI Dynamic Monet" else "One UI Monet (Grant Media for Full Wallpaper)",
            needsPermission = !permGranted
        )
    }

    fun adaptiveSurface(isDark: Boolean, darkHex: Long, lightHex: Long): Color {
        return if (isDark) Color(darkHex.toInt()) else Color(lightHex.toInt())
    }

    data class LayerPaletteSuggestion(val name: String, val bgStart: Int, val bgEnd: Int, val rimStart: Int, val rimEnd: Int, val symbolColor: Int, val badgeColor: Int)
    fun suggestLayerPalettes(context: android.content.Context): List<LayerPaletteSuggestion> {
        val b = extractWallpaperPalette(context)
        val p1 = b.primaryHex; val p2 = b.secondaryHex; val d = b.fillDarkHex
        val deep = androidx.core.graphics.ColorUtils.blendARGB(d, 0xFF050811.toInt(), 0.45f)
        val sym = androidx.core.graphics.ColorUtils.blendARGB(p1, 0xFFFFFFFF.toInt(), 0.72f)
        return listOf(
            LayerPaletteSuggestion("Wallpaper Tonal", androidx.core.graphics.ColorUtils.blendARGB(d, p1, 0.28f), deep, p1, p2, sym, p2),
            LayerPaletteSuggestion("Vibrant Dual", androidx.core.graphics.ColorUtils.blendARGB(d, p2, 0.34f), deep, p2, sym, 0xFFFFFFFF.toInt(), p1),
            LayerPaletteSuggestion("OLED Rim Glow", deep, 0xFF060913.toInt(), p1, p2, p1, p2)
        )
    }
}
