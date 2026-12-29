package com.unbolt.dev

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.*
import android.os.Build
import android.os.Bundle
import android.widget.RemoteViews
import org.json.JSONArray
import org.json.JSONObject

open class UnboltNativeWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (id in appWidgetIds) {
            updateWidget(context, appWidgetManager, id, defaultGrid())
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        updateWidget(context, appWidgetManager, appWidgetId, defaultGrid())
    }

    open fun defaultGrid(): String = "4x2"

    companion object {
        private const val PREFS = "unbolt_native_widget_prefs"

        fun saveStudioState(
            context: Context,
            title: String,
            gridSize: String,
            bgColor: Int,
            bgAlpha: Float,
            borderColor: Int,
            cornerRadius: Float,
            gradientModeName: String,
            gradStart: Int,
            gradEnd: Int,
            layers: List<KustomLayer>,
            boxFill: String = "Solid Dark",
            boxOutline: String = "Glow Neon",
            boxShape: String = "Pill",
            boxPadding: String = "Standard",
            textFont: String = "Samsung One",
            gradientAngle: Float = 135f,
            outlineGradStart: Int = borderColor,
            outlineGradEnd: Int = gradEnd,
            outlineWidthDp: Float = 1.4f,
            cardShape: String = "Squircle",
            targetWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID
        ) {
            val arr = JSONArray()
            layers.forEach { l ->
                arr.put(JSONObject().apply {
                    put("id", l.id)
                    put("name", l.name)
                    put("type", l.type.name)
                    put("formula", l.formula)
                    put("xPercent", l.xPercent.toDouble())
                    put("yPercent", l.yPercent.toDouble())
                    put("widthPercent", l.widthPercent.toDouble())
                    put("heightDp", l.heightDp.toDouble())
                    put("fontSize", l.fontSize.toDouble())
                    put("bold", l.bold)
                    put("colorHex", l.colorHex)
                    put("bgAlpha", l.bgAlpha.toDouble())
                    put("cornerRadius", l.cornerRadius.toDouble())
                    put("progressValue", l.progressValue.toDouble())
                    put("visible", l.visible)
                })
            }
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val prefixes = if (targetWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) listOf("w_${targetWidgetId}_", "latest_") else listOf("latest_")
            val ed = prefs.edit()
            prefixes.forEach { p ->
                ed.putBoolean("${p}bound", true)
                    .putString("${p}title", title)
                    .putString("${p}gridSize", gridSize)
                    .putInt("${p}bgColor", bgColor)
                    .putFloat("${p}bgAlpha", bgAlpha)
                    .putInt("${p}borderColor", borderColor)
                    .putFloat("${p}cornerRadius", cornerRadius)
                    .putString("${p}gradientMode", gradientModeName)
                    .putInt("${p}gradStart", gradStart)
                    .putInt("${p}gradEnd", gradEnd)
                    .putString("${p}layersJson", arr.toString())
                    .putString("${p}boxFill", boxFill)
                    .putString("${p}boxOutline", boxOutline)
                    .putString("${p}boxShape", boxShape)
                    .putString("${p}boxPadding", boxPadding)
                    .putString("${p}textFont", textFont)
                    .putFloat("${p}gradientAngle", gradientAngle)
                    .putInt("${p}outlineGradStart", outlineGradStart)
                    .putInt("${p}outlineGradEnd", outlineGradEnd)
                    .putFloat("${p}outlineWidthDp", outlineWidthDp)
                    .putString("${p}cardShape", cardShape)
            }
            ed.apply()
            if (targetWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                val mgr = AppWidgetManager.getInstance(context)
                updateWidget(context, mgr, targetWidgetId, gridSize)
            }
        }

        private fun loadLayers(rawJson: String?): List<KustomLayer> {
            if (rawJson.isNullOrBlank()) return WidgetEngine.suiteInfoPresets.first().layers
            return runCatching {
                val arr = JSONArray(rawJson)
                (0 until arr.length()).map { i ->
                    val o = arr.getJSONObject(i)
                    KustomLayer(
                        id = o.optString("id", "l_$i"),
                        name = o.optString("name", "Layer $i"),
                        type = runCatching { KustomLayerType.valueOf(o.optString("type")) }.getOrDefault(KustomLayerType.TEXT),
                        formula = o.optString("formula", ""),
                        xPercent = o.optDouble("xPercent", 0.5).toFloat(),
                        yPercent = o.optDouble("yPercent", 0.5).toFloat(),
                        widthPercent = o.optDouble("widthPercent", 0.8).toFloat(),
                        heightDp = o.optDouble("heightDp", 36.0).toFloat(),
                        fontSize = o.optDouble("fontSize", 16.0).toFloat(),
                        bold = o.optBoolean("bold", true),
                        colorHex = o.optInt("colorHex", 0xFFF8FAFC.toInt()),
                        bgAlpha = o.optDouble("bgAlpha", 0.16).toFloat(),
                        cornerRadius = o.optDouble("cornerRadius", 14.0).toFloat(),
                        progressValue = o.optDouble("progressValue", 0.75).toFloat(),
                        visible = o.optBoolean("visible", true)
                    )
                }
            }.getOrDefault(WidgetEngine.suiteInfoPresets.first().layers)
        }

        private fun withAlpha(color: Int, alpha: Float): Int {
            val a = (alpha.coerceIn(0.10f, 1f) * 255).toInt()
            return Color.argb(a, Color.red(color), Color.green(color), Color.blue(color))
        }

        private fun resolvePixelSize(context: Context, mgr: AppWidgetManager, widgetId: Int, fallbackGrid: String): Pair<Int, Int> {
            val density = context.resources.displayMetrics.density.coerceIn(2.0f, 4.0f)
            val superScale = density * 1.65f
            if (widgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                val opts = mgr.getAppWidgetOptions(widgetId)
                val minW = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
                val maxH = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)
                if (minW > 40 && maxH > 30) {
                    return (minW * superScale).toInt().coerceIn(480, 1800) to (maxH * superScale).toInt().coerceIn(240, 1400)
                }
            }
            return when (fallbackGrid) {
                "2x1" -> 680 to 330
                "2x2" -> 720 to 720
                "4x1" -> 1360 to 330
                "4x3" -> 1360 to 990
                else  -> 1360 to 660
            }
        }

        private fun bindLatestToWidget(prefs: android.content.SharedPreferences, widgetId: Int) {
            val p = "w_${widgetId}_"
            if (prefs.getBoolean("${p}bound", false)) return
            val ed = prefs.edit().putBoolean("${p}bound", true)
            prefs.all.forEach { (k, v) ->
                if (k.startsWith("latest_") && k != "latest_bound") {
                    val suffix = k.removePrefix("latest_")
                    when (v) {
                        is String -> ed.putString("$p$suffix", v)
                        is Int -> ed.putInt("$p$suffix", v)
                        is Float -> ed.putFloat("$p$suffix", v)
                        is Boolean -> ed.putBoolean("$p$suffix", v)
                    }
                }
            }
            ed.apply()
        }

        fun getActiveWidgetIds(context: Context): List<Pair<Int, String>> {
            val mgr = AppWidgetManager.getInstance(context)
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            return listOf(
                UnboltWidget2x1::class.java to "2x1",
                UnboltWidget2x2::class.java to "2x2",
                UnboltWidget4x1::class.java to "4x1",
                UnboltWidget4x2::class.java to "4x2",
                UnboltWidget4x3::class.java to "4x3"
            ).flatMap { (cls, grid) ->
                mgr.getAppWidgetIds(ComponentName(context, cls)).map { id ->
                    val title = prefs.getString("w_${id}_title", null) ?: "Widget #$id ($grid)"
                    id to "$title · $grid"
                }
            }
        }

        private fun renderWidgetBitmap(context: Context, mgr: AppWidgetManager, widgetId: Int, fallbackGrid: String): Bitmap {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            if (widgetId != AppWidgetManager.INVALID_APPWIDGET_ID) bindLatestToWidget(prefs, widgetId)
            val p = if (widgetId != AppWidgetManager.INVALID_APPWIDGET_ID && prefs.getBoolean("w_${widgetId}_bound", false)) "w_${widgetId}_" else "latest_"
            val bgColor = prefs.getInt("${p}bgColor", prefs.getInt("bgColor", 0xFF0B0E1A.toInt()))
            val bgAlpha = prefs.getFloat("${p}bgAlpha", prefs.getFloat("bgAlpha", 0.94f))
            val borderColor = prefs.getInt("${p}borderColor", prefs.getInt("borderColor", 0xFF10B981.toInt()))
            val cornerRadius = prefs.getFloat("${p}cornerRadius", prefs.getFloat("cornerRadius", 24f))
            val mode = prefs.getString("${p}gradientMode", prefs.getString("gradientMode", "FULL_GRADIENT")) ?: "FULL_GRADIENT"
            val gradStart = prefs.getInt("${p}gradStart", prefs.getInt("gradStart", 0xFF10B981.toInt()))
            val gradEnd = prefs.getInt("${p}gradEnd", prefs.getInt("gradEnd", 0xFF38BDF8.toInt()))
            val layers = loadLayers(prefs.getString("${p}layersJson", prefs.getString("layersJson", null)))
            val boxFill = prefs.getString("${p}boxFill", prefs.getString("boxFill", "Solid Dark")) ?: "Solid Dark"
            val boxOutline = prefs.getString("${p}boxOutline", prefs.getString("boxOutline", "Glow Neon")) ?: "Glow Neon"
            val boxShape = prefs.getString("${p}boxShape", prefs.getString("boxShape", "Pill")) ?: "Pill"
            val boxPadding = prefs.getString("${p}boxPadding", prefs.getString("boxPadding", "Standard")) ?: "Standard"
            val textFont = prefs.getString("${p}textFont", prefs.getString("textFont", "Samsung One")) ?: "Samsung One"
            val gradientAngle = prefs.getFloat("${p}gradientAngle", prefs.getFloat("gradientAngle", 135f))
            val outlineGradStart = prefs.getInt("${p}outlineGradStart", prefs.getInt("outlineGradStart", borderColor))
            val outlineGradEnd = prefs.getInt("${p}outlineGradEnd", prefs.getInt("outlineGradEnd", gradEnd))
            val outlineWidthDp = prefs.getFloat("${p}outlineWidthDp", prefs.getFloat("outlineWidthDp", 1.4f))
            val cardShape = prefs.getString("${p}cardShape", "Squircle") ?: "Squircle"

            val (w, h) = resolvePixelSize(context, mgr, widgetId, fallbackGrid)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val scaleUnit = (minOf(w, h) / 360f).coerceIn(1.0f, 3.2f)
            val pad = 3f * scaleUnit
            val rect = RectF(pad, pad, w - pad, h - pad)
            val minDim = minOf(w, h).toFloat()
            val dpHeight = when (fallbackGrid) { "2x1", "4x1" -> 82f; "4x3" -> 255f; else -> 168f }
            val pxPerDp = h / dpHeight
            val effCornerDp = when (cardShape) {
                "Pill" -> dpHeight * 0.5f
                "Sharp" -> 4f
                "Rounded" -> cornerRadius.coerceIn(8f, 20f)
                else -> cornerRadius.coerceIn(18f, 36f)
            }
            val radPx = (effCornerDp * pxPerDp).coerceAtMost(minDim * 0.495f)

            val hasGradFill = mode in listOf("GRADIENT_FILL", "FULL_GRADIENT", "RADIAL_GLOW")
            val hasGradOutline = mode in listOf("GRADIENT_OUTLINE", "FULL_GRADIENT")
            val effAlpha = bgAlpha.coerceIn(0.48f, 0.98f)
            val radA = Math.toRadians(gradientAngle.toDouble())
            val gx1 = (w * 0.5 - Math.cos(radA) * w * 0.5).toFloat()
            val gy1 = (h * 0.5 - Math.sin(radA) * h * 0.5).toFloat()
            val gx2 = (w * 0.5 + Math.cos(radA) * w * 0.5).toFloat()
            val gy2 = (h * 0.5 + Math.sin(radA) * h * 0.5).toFloat()

            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                style = Paint.Style.FILL
                shader = when {
                    mode == "RADIAL_GLOW" -> RadialGradient(w * 0.28f, h * 0.28f, maxOf(w, h) * 0.85f, withAlpha(gradStart, effAlpha), withAlpha(gradEnd, effAlpha), Shader.TileMode.CLAMP)
                    hasGradFill -> LinearGradient(gx1, gy1, gx2, gy2, withAlpha(gradStart, effAlpha), withAlpha(gradEnd, effAlpha), Shader.TileMode.CLAMP)
                    else -> LinearGradient(0f, 0f, 0f, h.toFloat(), Color.argb((effAlpha * 255).toInt(), (Color.red(bgColor) + 10).coerceAtMost(255), (Color.green(bgColor) + 12).coerceAtMost(255), (Color.blue(bgColor) + 18).coerceAtMost(255)), withAlpha(bgColor, effAlpha), Shader.TileMode.CLAMP)
                }
            }
            canvas.drawRoundRect(rect, radPx, radPx, fillPaint)

            val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                shader = LinearGradient(0f, rect.top, 0f, rect.top + rect.height() * 0.40f, Color.argb(8, 255, 255, 255), Color.TRANSPARENT, Shader.TileMode.CLAMP)
            }
            canvas.drawRoundRect(rect, radPx, radPx, sheenPaint)

            if (outlineWidthDp > 0.05f) {
                val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = (outlineWidthDp.coerceAtLeast(2.0f) * 1.55f) * scaleUnit
                    if (hasGradOutline) shader = LinearGradient(gx1, gy1, gx2, gy2, outlineGradStart, outlineGradEnd, Shader.TileMode.CLAMP)
                    else color = borderColor
                }
                canvas.drawRoundRect(rect, radPx, radPx, strokePaint)
            }

            val isPillCard = cardShape == "Pill" || radPx > minDim * 0.40f
            val hasSplitBars = false
            if (hasSplitBars) {
                val padX = 28f * scaleUnit
                val padY = 24f * scaleUnit
                val titleLayer = layers.firstOrNull { it.visible && it.type == KustomLayerType.TEXT }
                val subLayer = layers.filter { it.visible && it.type == KustomLayerType.TEXT }.getOrNull(1)
                val bars = layers.filter { it.visible && it.type == KustomLayerType.PROGRESS }.take(2)
                val titleStr = titleLayer?.let { WidgetEngine.evalFormula(it.formula, context).removePrefix("[L]").removePrefix("[R]").removePrefix("[C]") } ?: "System & Root Telemetry"
                val subStr = subLayer?.let { WidgetEngine.evalFormula(it.formula, context).removePrefix("[L]").removePrefix("[R]").removePrefix("[C]") } ?: "Updated just now · ↻"

                val headP = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
                    color = 0xFFF8FAFC.toInt()
                    textSize = 24f * scaleUnit
                    typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                    letterSpacing = -0.015f
                }
                val subP = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
                    color = 0xB8CBD5E1.toInt()
                    textSize = 16.5f * scaleUnit
                    typeface = Typeface.create("sans-serif", Typeface.NORMAL)
                }
                canvas.drawText(titleStr, padX, padY + 22f * scaleUnit, headP)
                canvas.drawText(subStr, padX, padY + 46f * scaleUnit, subP)

                val btnR = 38f * scaleUnit
                val btnCx = w - padX - btnR
                val btnCy = h * 0.64f
                val btnBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(gradStart, 0.34f) }
                val btnRim = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.5f * scaleUnit; color = withAlpha(gradStart, 0.75f) }
                canvas.drawCircle(btnCx, btnCy, btnR, btnBg)
                canvas.drawCircle(btnCx, btnCy, btnR, btnRim)
                val bs = btnR * 0.95f
                val bolt = Path().apply {
                    moveTo(btnCx + bs * 0.08f, btnCy - bs * 0.44f)
                    lineTo(btnCx - bs * 0.24f, btnCy + bs * 0.06f)
                    lineTo(btnCx - bs * 0.02f, btnCy + bs * 0.06f)
                    lineTo(btnCx - bs * 0.08f, btnCy + bs * 0.44f)
                    lineTo(btnCx + bs * 0.24f, btnCy - bs * 0.06f)
                    lineTo(btnCx + bs * 0.02f, btnCy - bs * 0.06f)
                    close()
                }
                canvas.drawPath(bolt, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF8FAFC.toInt() })

                val barLeft = padX
                val barRight = btnCx - btnR - 22f * scaleUnit
                val barH = 26f * scaleUnit
                val rowYs = listOf(h * 0.54f, h * 0.76f)
                val barCols = listOf(0xFF22D3EE.toInt(), 0xFF3B82F6.toInt())
                bars.forEachIndexed { idx, bLayer ->
                    val ry = rowYs[idx]
                    val trk = RectF(barLeft, ry - barH / 2f, barRight, ry + barH / 2f)
                    canvas.drawRoundRect(trk, barH / 2f, barH / 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(46, 255, 255, 255) })
                    val pct = bLayer.progressValue.coerceIn(0.08f, 1.0f)
                    val fl = RectF(trk.left, trk.top, (trk.left + trk.width() * pct).coerceAtLeast(trk.left + barH), trk.bottom)
                    val col = if (bLayer.colorHex != 0) bLayer.colorHex else barCols[idx % 2]
                    canvas.drawRoundRect(fl, barH / 2f, barH / 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = col })
                    canvas.drawCircle(trk.left + barH * 0.5f, ry, barH * 0.30f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF8FAFC.toInt() })
                    val valTxt = WidgetEngine.evalFormula(bLayer.formula, context).removePrefix("[L]").removePrefix("[R]").removePrefix("[C]")
                    val vp = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
                        color = 0xFFF8FAFC.toInt()
                        textSize = 15.5f * scaleUnit
                        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                        textAlign = Paint.Align.RIGHT
                    }
                    canvas.drawText(valTxt, trk.right - 12f * scaleUnit, ry + 5.5f * scaleUnit, vp)
                }
                return bmp
            }
            val isSharpCard = cardShape == "Sharp"
            layers.filter { it.visible }.forEach { layer ->
                val rawX = layer.xPercent.coerceIn(0.08f, 0.92f)
                val rawY = layer.yPercent.coerceIn(0.12f, 0.90f)
                val adjX = when {
                    isPillCard && rawY in 0.34f..0.66f -> 0.50f
                    isPillCard -> rawX.coerceIn(0.28f, 0.72f)
                    isSharpCard -> rawX.coerceIn(0.08f, 0.92f)
                    else -> rawX.coerceIn(0.12f, 0.88f)
                }
                val boxW = (w * layer.widthPercent).coerceIn(w * 0.12f, w * 0.94f)
                val boxH = (layer.heightDp * (h / 172f)).coerceIn(22f, h * 0.85f)
                val cx = (w * adjX).coerceIn(boxW / 2f + 10f, w - boxW / 2f - 10f)
                val cy = (h * rawY).coerceIn(boxH / 2f + 8f, h - boxH / 2f - 8f)
                val lRect = RectF(cx - boxW / 2f, cy - boxH / 2f, cx + boxW / 2f, cy + boxH / 2f)

                when (layer.type) {
                    KustomLayerType.SHAPE -> { if (layer.id.contains("badge_bg") || layer.cornerRadius >= 24f) { val rad = minOf(lRect.width(), lRect.height()) / 2f; canvas.drawCircle(cx, cy, rad, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(layer.colorHex, layer.bgAlpha) }); canvas.drawCircle(cx, cy, rad, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 4.5f; color = withAlpha(borderColor, 0.96f) }); return@forEach };
                        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(layer.colorHex, layer.bgAlpha) }
                        canvas.drawRoundRect(lRect, layer.cornerRadius * 1.5f, layer.cornerRadius * 1.5f, p)
                    }
                    KustomLayerType.PROGRESS -> {
                        val barH = (minDim * 0.045f).coerceIn(10f, 18f)
                        val track = RectF(lRect.left, cy - barH / 2f, lRect.right, cy + barH / 2f)
                        val trackP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(45, 255, 255, 255) }
                        canvas.drawRoundRect(track, barH / 2f, barH / 2f, trackP)
                        val fill = RectF(track.left, track.top, track.left + track.width() * layer.progressValue.coerceIn(0.05f, 1f), track.bottom)
                        val fillP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = layer.colorHex }
                        canvas.drawRoundRect(fill, barH / 2f, barH / 2f, fillP)
                    }
                    KustomLayerType.SPARKLINE -> {
                        val pts = listOf(0.5f, 0.5f, 0.18f, 0.85f, 0.28f, 0.62f, 0.5f, 0.5f)
                        val path = Path()
                        pts.forEachIndexed { idx, vy ->
                            val px = lRect.left + lRect.width() * (idx / (pts.size - 1f))
                            val py = lRect.top + lRect.height() * vy
                            if (idx == 0) path.moveTo(px, py) else path.lineTo(px, py)
                        }
                        val waveP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            style = Paint.Style.STROKE
                            strokeWidth = 4f
                            strokeCap = Paint.Cap.ROUND
                            strokeJoin = Paint.Join.ROUND
                            color = layer.colorHex
                        }
                        canvas.drawPath(path, waveP)
                    }
                    KustomLayerType.BOLT -> {
                        val s = minOf(lRect.width(), lRect.height()) * 0.85f
                        val bx = cx - s / 2f
                        val by = cy - s / 2f
                        val bPath = Path().apply {
                            moveTo(bx + s * 0.56f, by + s * 0.12f)
                            lineTo(bx + s * 0.28f, by + s * 0.54f)
                            lineTo(bx + s * 0.48f, by + s * 0.54f)
                            lineTo(bx + s * 0.42f, by + s * 0.88f)
                            lineTo(bx + s * 0.72f, by + s * 0.44f)
                            lineTo(bx + s * 0.52f, by + s * 0.44f)
                            close()
                        }
                        val boltP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = layer.colorHex }
                        canvas.drawPath(bPath, boltP)
                    }
                    KustomLayerType.TEXT -> {
                        val rawEval = WidgetEngine.evalFormula(layer.formula, context)
                        val alignMode = when {
                            rawEval.startsWith("[L]") -> "left"
                            rawEval.startsWith("[R]") -> "right"
                            rawEval.startsWith("[C]") -> "center"
                            layer.xPercent <= 0.32f -> "left"
                            layer.xPercent >= 0.68f -> "right"
                            else -> "center"
                        }
                        val cleanEval = rawEval.removePrefix("[L]").removePrefix("[R]").removePrefix("[C]")
                        val splitParts = if ("||" in cleanEval) cleanEval.split("||", limit = 2) else listOf(cleanEval)
                        val text = splitParts[0].trim()
                        val trailingTag = splitParts.getOrNull(1)?.trim().orEmpty()
                        val gridScale = when (fallbackGrid) { "2x1", "2x2" -> 0.88f; "4x1" -> 0.90f; "3x2" -> 0.96f; "5x2", "4x3" -> 1.12f; else -> 1.0f }
                        val textPx = (layer.fontSize * (minDim / 310f) * 2.15f * gridScale).coerceIn(22f * scaleUnit * 0.52f, minDim * 0.34f)
                        val textP = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
                            textSize = textPx
                            isLinearText = true
                            letterSpacing = if (layer.fontSize <= 11.5f) 0.04f else -0.015f
                            typeface = when (textFont) {
                                "Samsung One" -> Typeface.create(if (layer.fontSize >= 19f) "sans-serif-black" else if (layer.bold) "sans-serif-medium" else "sans-serif", if (layer.bold && layer.fontSize < 19f) Typeface.BOLD else Typeface.NORMAL)
                                "One UI Display" -> Typeface.create("sans-serif-black", Typeface.NORMAL)
                                "Google Sans" -> Typeface.create("google-sans", if (layer.bold) Typeface.BOLD else Typeface.NORMAL)
                                "Clean Sans" -> Typeface.create(Typeface.SANS_SERIF, if (layer.bold) Typeface.BOLD else Typeface.NORMAL)
                                "Editorial Serif" -> Typeface.create(Typeface.SERIF, if (layer.bold) Typeface.BOLD else Typeface.NORMAL)
                                else -> Typeface.create(Typeface.MONOSPACE, if (layer.bold) Typeface.BOLD else Typeface.NORMAL)
                            }
                            textAlign = when (alignMode) {
                                "left" -> Paint.Align.LEFT
                                "right" -> Paint.Align.RIGHT
                                else -> Paint.Align.CENTER
                            }
                            val bgLum = 0.299 * Color.red(if (hasGradFill) gradStart else bgColor) + 0.587 * Color.green(if (hasGradFill) gradStart else bgColor) + 0.114 * Color.blue(if (hasGradFill) gradStart else bgColor)
                            val fgLum = 0.299 * Color.red(layer.colorHex) + 0.587 * Color.green(layer.colorHex) + 0.114 * Color.blue(layer.colorHex)
                            color = if (layer.bgAlpha <= 0.03f && kotlin.math.abs(bgLum - fgLum) < 55.0) {
                                if (bgLum > 195.0) 0xFF090D16.toInt() else 0xFFF8FAFC.toInt()
                            } else layer.colorHex
                            if (bgLum > 95.0) setShadowLayer(2.2f * scaleUnit, 0f, 1.2f * scaleUnit, Color.argb(95, 0, 0, 0))
                        }
                        val edgeMargin = 26f * scaleUnit
                        val maxTextW = (w - edgeMargin * 2f).coerceAtLeast(w * 0.72f)
                        val measured = textP.measureText(text)
                        if (measured > maxTextW && measured > 0f) {
                            textP.textSize = textPx * (maxTextW / measured)
                        }
                        val tw = textP.measureText(text)
                        val fm = textP.fontMetrics
                        val th = fm.descent - fm.ascent
                        val effMargin = if (isPillCard) maxOf(edgeMargin, minDim * 0.19f) else if (isSharpCard) 18f * scaleUnit else edgeMargin
                        val drawX = when {
                            isPillCard && rawY in 0.34f..0.66f -> w * 0.50f
                            alignMode == "left" -> effMargin
                            alignMode == "right" -> w - effMargin
                            else -> cx
                        }
                        val hasPillContainer = layer.bgAlpha > 0.03f && boxFill != "Transparent" && (boxFill != "Badge & CTA" || layer.fontSize <= 13.5f)
                        if (hasPillContainer) {
                            val hPad = (when (boxPadding) { "Compact" -> 11f; "Spacious" -> 20f; else -> 15f }) * scaleUnit
                            val vPad = (when (boxPadding) { "Compact" -> 4.5f; "Spacious" -> 9f; else -> 6.5f }) * scaleUnit
                            val pLeft = when (alignMode) {
                                "left" -> drawX
                                "right" -> drawX - tw - hPad * 2f
                                else -> cx - tw / 2f - hPad
                            }
                            val pillRect = RectF(pLeft, cy - th / 2f - vPad, pLeft + tw + hPad * 2f, cy + th / 2f + vPad)
                            val pillRad = when (boxShape) {
                                "Pill" -> pillRect.height() / 2f
                                "Squircle" -> 14f * scaleUnit
                                "Rounded" -> 10f * scaleUnit
                                else -> 5f * scaleUnit
                            }
                            val cardLum = 0.299 * Color.red(if (hasGradFill) gradStart else bgColor) + 0.587 * Color.green(if (hasGradFill) gradStart else bgColor) + 0.114 * Color.blue(if (hasGradFill) gradStart else bgColor)
                            val brightBg = cardLum > 105.0
                            val pillFillCol = when { boxFill.startsWith("Solid Colour:") -> withAlpha(runCatching { android.graphics.Color.parseColor(boxFill.substringAfter(":")) }.getOrDefault(0xFF0A0E18.toInt()), 0.88f); boxFill in listOf("Solid Dark", "Badge & CTA", "One UI Glass") -> Color.argb(232, 7, 12, 24); boxFill == "Frosted Glass" -> Color.argb(120, 15, 23, 42); brightBg -> Color.argb(165, 10, 14, 24); else -> withAlpha(layer.colorHex, (layer.bgAlpha * 1.25f).coerceIn(0.22f, 0.42f)) }
                            val pillBorderCol = withAlpha(layer.colorHex, 0.65f)
                            if (brightBg && boxFill == "Transparent") textP.color = 0xFFF8FAFC.toInt()
                            val boxP = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = pillFillCol }
                            canvas.drawRoundRect(pillRect, pillRad, pillRad, boxP)
                            if (boxOutline != "None") {
                                val outP = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.1f * scaleUnit; color = pillBorderCol }
                                canvas.drawRoundRect(pillRect, pillRad, pillRad, outP)
                            }
                            val innerTextX = when (alignMode) {
                                "left" -> pillRect.left + hPad
                                "right" -> pillRect.right - hPad
                                else -> cx
                            }
                            val baseline = cy - (fm.ascent + fm.descent) / 2f
                            canvas.drawText(text, innerTextX, baseline, textP)
                            if (trailingTag.isNotEmpty()) {
                                val tagP = Paint(textP).apply { color = Color.argb(195, 203, 213, 225); textAlign = Paint.Align.LEFT }
                                canvas.drawText(trailingTag, pillRect.right + 10f * scaleUnit, baseline, tagP)
                            }
                        } else {
                            val baseline = cy - (fm.ascent + fm.descent) / 2f
                            canvas.drawText(text, drawX, baseline, textP)
                        }
                    }
                }
            }
            return bmp
        }

        fun refreshAll(context: Context) {
            val mgr = AppWidgetManager.getInstance(context)
            listOf(
                UnboltWidget2x1::class.java to "2x1",
                UnboltWidget2x2::class.java to "2x2",
                UnboltWidget4x1::class.java to "4x1",
                UnboltWidget4x2::class.java to "4x2",
                UnboltWidget4x3::class.java to "4x3"
            ).forEach { (cls, grid) ->
                val ids = mgr.getAppWidgetIds(ComponentName(context, cls))
                ids.forEach { id -> updateWidget(context, mgr, id, grid) }
            }
        }

        fun updateWidget(context: Context, mgr: AppWidgetManager, widgetId: Int, fallbackGrid: String = "4x2") {
            val views = RemoteViews(context.packageName, R.layout.widget_unbolt_native)
            views.setImageViewBitmap(R.id.iv_widget_canvas, renderWidgetBitmap(context, mgr, widgetId, fallbackGrid))
            val pi = PendingIntent.getActivity(
                context, widgetId, Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, pi)
            mgr.updateAppWidget(widgetId, views)
        }

        fun pinToHomeScreen(context: Context, gridSize: String): String {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return "Requires Android 8+"
            val mgr = AppWidgetManager.getInstance(context)
            if (!mgr.isRequestPinAppWidgetSupported) return "Launcher blocked widget pinning"
            val cls = when (gridSize) {
                "2x1" -> UnboltWidget2x1::class.java
                "2x2" -> UnboltWidget2x2::class.java
                "4x1" -> UnboltWidget4x1::class.java
                "4x3" -> UnboltWidget4x3::class.java
                else  -> UnboltWidget4x2::class.java
            }
            val previewViews = RemoteViews(context.packageName, R.layout.widget_unbolt_native).apply {
                setImageViewBitmap(R.id.iv_widget_canvas, renderWidgetBitmap(context, mgr, AppWidgetManager.INVALID_APPWIDGET_ID, gridSize))
            }
            val extras = Bundle().apply {
                putParcelable(AppWidgetManager.EXTRA_APPWIDGET_PREVIEW, previewViews)
            }
            val ok = mgr.requestPinAppWidget(ComponentName(context, cls), extras, null)
            return if (ok) "One UI Add-to-Home prompt sent ($gridSize)" else "Unable to request pin"
        }
    }
}

class UnboltWidget2x1 : UnboltNativeWidget() { override fun defaultGrid() = "2x1" }
class UnboltWidget2x2 : UnboltNativeWidget() { override fun defaultGrid() = "2x2" }
class UnboltWidget4x1 : UnboltNativeWidget() { override fun defaultGrid() = "4x1" }
class UnboltWidget4x2 : UnboltNativeWidget() { override fun defaultGrid() = "4x2" }
class UnboltWidget4x3 : UnboltNativeWidget() { override fun defaultGrid() = "4x3" }
