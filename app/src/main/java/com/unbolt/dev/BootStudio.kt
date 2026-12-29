// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright 2026, Unbolt Inc.

package com.unbolt.dev

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * The boot-animation studio: a scene is a background plus layers of shapes, and every
 * layer animates on its own delay and span. The preview and the QMG encoder both call
 * [Scene.render], so what is on screen is exactly what gets written into the pack.
 *
 * This exists because "drop a video on a black canvas" is what every other tool does.
 * A boot animation is the one place a phone is allowed to be a title sequence, so the
 * building blocks here are primitives with real motion rather than a filter list.
 */
object BootStudio {

    enum class Shape(val label: String) {
        BOLT("Bolt"), RING("Ring"), DISC("Disc"), BAR("Bar"),
        TRIANGLE("Triangle"), SQUARE("Square"), STAR("Star"), ORBITER("Orbit");
    }

    enum class Move(val label: String) {
        POP("Pop in"), FLY_UP("Fly up"), SLIDE("Slide"), SPIN("Spin"),
        PULSE("Pulse"), ORBIT_MOVE("Orbit"), FADE("Fade"), DROP("Drop");
    }

    data class Layer(
        val shape: Shape,
        val move: Move,
        val color: Int,
        /** Fraction of the short edge. */
        val size: Float = 0.22f,
        /** How many copies; copies fan out for rings/orbiters. */
        val count: Int = 1,
        val delay: Float = 0f,
        val span: Float = 1f,
        val stroke: Float = 0f,
    )

    data class Scene(
        val name: String,
        val top: Int,
        val bottom: Int,
        val layers: List<Layer>,
    )

    // ---- palettes -----------------------------------------------------------
    val BG_PAIRS = listOf(
        "Void" to (0xFF05070B.toInt() to 0xFF0B1220.toInt()),
        "Navy" to (0xFF070B14.toInt() to 0xFF101B33.toInt()),
        "Ink" to (0xFF0A0710.toInt() to 0xFF1B1030.toInt()),
        "Forest" to (0xFF04100A.toInt() to 0xFF0B2418.toInt()),
        "Ember" to (0xFF120806.toInt() to 0xFF2A120B.toInt()),
        "Paper" to (0xFF101014.toInt() to 0xFF1E1E26.toInt()),
    )

    val ACCENTS = listOf(
        "Signal" to 0xFF6C8CFF.toInt(),
        "Amber" to 0xFFFFC24B.toInt(),
        "Cyan" to 0xFF38BDF8.toInt(),
        "Emerald" to 0xFF34D399.toInt(),
        "Rose" to 0xFFFB7185.toInt(),
        "Violet" to 0xFFA78BFA.toInt(),
    )

    // ---- presets ------------------------------------------------------------
    val PRESETS: List<Scene> = listOf(
        Scene("Unbolt bolt", 0xFF05070B.toInt(), 0xFF0B1220.toInt(), listOf(
            Layer(Shape.BOLT, Move.POP, 0xFFFFC24B.toInt(), 0.34f, 1, 0.05f, 0.45f),
            Layer(Shape.RING, Move.PULSE, 0xFFFFC24B.toInt(), 0.52f, 1, 0.35f, 0.6f, 0.9f),
            Layer(Shape.ORBITER, Move.ORBIT_MOVE, 0xFF6C8CFF.toInt(), 0.40f, 6, 0.15f, 0.85f, 0.0f),
        )),
        Scene("Charge bar", 0xFF05070B.toInt(), 0xFF101B33.toInt(), listOf(
            Layer(Shape.BAR, Move.SLIDE, 0xFF38BDF8.toInt(), 0.60f, 1, 0.0f, 1.0f),
            Layer(Shape.DISC, Move.PULSE, 0xFF34D399.toInt(), 0.12f, 1, 0.75f, 0.25f),
        )),
        Scene("Beacon", 0xFF070B14.toInt(), 0xFF0B1220.toInt(), listOf(
            Layer(Shape.RING, Move.PULSE, 0xFF38BDF8.toInt(), 0.30f, 3, 0.0f, 1.0f, 0.7f),
            Layer(Shape.DISC, Move.POP, 0xFF6C8CFF.toInt(), 0.10f, 1, 0.1f, 0.3f),
        )),
        Scene("Spark grid", 0xFF05070B.toInt(), 0xFF140F22.toInt(), listOf(
            Layer(Shape.SQUARE, Move.FADE, 0xFFA78BFA.toInt(), 0.08f, 9, 0.0f, 1.0f),
            Layer(Shape.ORBITER, Move.SPIN, 0xFFFFFFFF.toInt(), 0.34f, 1, 0.2f, 0.8f, 0.6f),
        )),
        Scene("Ribbon", 0xFF0A0710.toInt(), 0xFF1B1030.toInt(), listOf(
            Layer(Shape.TRIANGLE, Move.SLIDE, 0xFFFB7185.toInt(), 0.42f, 3, 0.0f, 0.9f),
            Layer(Shape.BAR, Move.FLY_UP, 0xFFA78BFA.toInt(), 0.70f, 1, 0.3f, 0.7f),
        )),
        Scene("Rise", 0xFF04100A.toInt(), 0xFF0B2418.toInt(), listOf(
            Layer(Shape.DISC, Move.FLY_UP, 0xFF34D399.toInt(), 0.10f, 5, 0.0f, 1.0f),
            Layer(Shape.BOLT, Move.DROP, 0xFFF0FFF6.toInt(), 0.26f, 1, 0.35f, 0.5f),
        )),
    )

    /** Copy a preset with a new accent and background pair. */
    fun recolour(scene: Scene, accent: Int, bg: Pair<Int, Int>): Scene =
        scene.copy(
            top = bg.first,
            bottom = bg.second,
            layers = scene.layers.map { l -> if (l.shape == Shape.BOLT || l.shape == Shape.DISC) l.copy(color = accent) else l },
        )

    // ---- rendering ----------------------------------------------------------
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    /**
     * Draw the scene at clip position [t] (0..1) onto a fresh w x h bitmap.
     * Pure function of (scene, w, h, t) so preview frames and exported frames match.
     */
    fun render(scene: Scene, w: Int, h: Int, t: Float): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        paint.shader = LinearGradient(0f, 0f, 0f, h.toFloat(), scene.top, scene.bottom, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
        paint.shader = null

        val short = minOf(w, h).toFloat()
        for (layer in scene.layers) {
            val p = ((t - layer.delay) / layer.span.coerceAtLeast(0.01f)).coerceIn(0f, 1f)
            if (p <= 0f) continue
            drawLayer(c, layer, w.toFloat(), h.toFloat(), short, p, t)
        }
        return bmp
    }

    private fun drawLayer(c: Canvas, layer: Layer, w: Float, h: Float, short: Float, p: Float, t: Float) {
        paint.color = layer.color
        paint.alpha = 255
        paint.style = if (layer.stroke > 0f) Paint.Style.STROKE else Paint.Style.FILL
        paint.strokeWidth = (short * layer.stroke).coerceAtLeast(1f)
        paint.strokeCap = Paint.Cap.ROUND

        val ease = easeOut(p)
        val baseSize = short * layer.size
        val copies = layer.count.coerceIn(1, 12)

        for (i in 0 until copies) {
            val phase = if (copies == 1) 0f else i / copies.toFloat()
            val angle = (phase + t * 0.6f) * 2f * PI.toFloat()
            var cx = w / 2f
            var cy = h / 2f
            var scale = 1f
            var alpha = 255
            var rotation = 0f

            when (layer.move) {
                Move.POP -> { scale = ease; alpha = (255 * p).toInt() }
                Move.FLY_UP -> { cy = h / 2f + (1f - ease) * h * 0.35f; alpha = (255 * p).toInt() }
                Move.DROP -> { cy = h / 2f - (1f - ease) * h * 0.35f; scale = 0.6f + 0.4f * ease }
                Move.SLIDE -> {
                    cx = w / 2f + (if (copies == 1) 0f else (phase - 0.5f) * w * 0.4f)
                    cx += (1f - ease) * w * 0.25f
                }
                Move.SPIN -> rotation = t * 360f * (1f + phase)
                Move.PULSE -> scale = 0.82f + 0.18f * sin(p * PI).toFloat()
                Move.ORBIT_MOVE -> {
                    val r = short * 0.34f * (if (copies == 1) 1f else 1f)
                    cx = w / 2f + cos(angle) * r
                    cy = h / 2f + sin(angle) * r
                    scale = 0.35f + 0.15f * sin(p * PI).toFloat()
                }
                Move.FADE -> { alpha = (255 * p).toInt() }
            }

            paint.alpha = alpha.coerceIn(0, 255)
            val size = baseSize * scale * (if (layer.shape == Shape.ORBITER) 0.9f else 1f)
            when (layer.shape) {
                Shape.BOLT -> c.drawPath(boltPath(cx, cy, size, rotation), paint)
                Shape.RING -> c.drawCircle(cx, cy, size / 2f, paint)
                Shape.DISC -> c.drawCircle(cx, cy, size / 2f, paint)
                Shape.BAR -> {
                    val bw = w * 0.62f
                    val bh = size * 0.28f
                    c.save()
                    c.rotate(rotation, cx, cy)
                    c.drawRoundRect(cx - bw / 2f, cy - bh / 2f, cx - bw / 2f + bw * p, cy + bh / 2f, bh / 2f, bh / 2f, paint)
                    c.restore()
                }
                Shape.TRIANGLE -> c.drawPath(trianglePath(cx, cy, size, rotation), paint)
                Shape.SQUARE -> {
                    c.save(); c.rotate(rotation, cx, cy)
                    val s = size * 0.5f
                    c.drawRoundRect(cx - s, cy - s, cx + s, cy + s, size * 0.18f, size * 0.18f, paint)
                    c.restore()
                }
                Shape.STAR -> c.drawPath(starPath(cx, cy, size, rotation), paint)
                Shape.ORBITER -> c.drawCircle(cx, cy, size * 0.16f, paint)
            }
        }
        paint.style = Paint.Style.FILL
    }

    private fun easeOut(p: Float): Float = 1f - (1f - p) * (1f - p) * (1f - p)

    private fun boltPath(cx: Float, cy: Float, size: Float, rotation: Float): Path {
        val pts = floatArrayOf(0.16f, -0.5f, -0.22f, 0.02f, -0.02f, 0.02f, -0.16f, 0.5f, 0.24f, -0.04f, 0.04f, -0.04f)
        val path = Path()
        val cosR = cos(rotation * PI.toFloat() / 180f)
        val sinR = sin(rotation * PI.toFloat() / 180f)
        for (i in pts.indices step 2) {
            val x = pts[i] * size
            val y = pts[i + 1] * size
            val rx = x * cosR - y * sinR
            val ry = x * sinR + y * cosR
            if (i == 0) path.moveTo(cx + rx, cy + ry) else path.lineTo(cx + rx, cy + ry)
        }
        path.close()
        return path
    }

    private fun trianglePath(cx: Float, cy: Float, size: Float, rotation: Float): Path {
        val path = Path()
        val r = size * 0.5f
        for (i in 0 until 3) {
            val a = (i * 120f - 90f + rotation) * PI.toFloat() / 180f
            val x = cx + cos(a) * r
            val y = cy + sin(a) * r
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        return path
    }

    private fun starPath(cx: Float, cy: Float, size: Float, rotation: Float): Path {
        val path = Path()
        val outer = size * 0.5f
        val inner = outer * 0.45f
        for (i in 0 until 10) {
            val r = if (i % 2 == 0) outer else inner
            val a = (i * 36f - 90f + rotation) * PI.toFloat() / 180f
            val x = cx + cos(a) * r
            val y = cy + sin(a) * r
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        return path
    }
}
