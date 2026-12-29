// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright 2026, Unbolt Inc.

package com.unbolt.dev

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * The first-run tour, the same five-card shape Unpaq uses.
 *
 * Why it exists: four tabs, a dual-page widget tab and a pop-up appearance sheet are
 * obvious once seen and invisible on a fresh install. The flag lives in its own prefs
 * file so it survives updates and can be replayed from More.
 */
object DevTutorial {
    private const val PREFS = "unbolt_dev_tutorial"
    private const val SEEN = "seen_v1"

    fun seen(ctx: Context): Boolean = runCatching {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(SEEN, false)
    }.getOrDefault(false)

    fun markSeen(ctx: Context) {
        runCatching {
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(SEEN, true).apply()
        }
    }
}

data class DevTutorialStep(val where: String, val title: String, val body: String)

val devTutorialSteps: List<DevTutorialStep> = listOf(
    DevTutorialStep(
        "Icons",
        "One job, one screen",
        "Pick a suite app and a preset, then export PNG + adaptive XML at 192 / 512 / 1024px.",
    ),
    DevTutorialStep(
        "Widgets",
        "Your widget, or the suite's",
        "Page one builds your own widget. Page two places the app widgets — Manager stats, Hub pages.",
    ),
    DevTutorialStep(
        "Diagnostics",
        "The phone, as a widget",
        "Device diagnostics is a template you can add and restyle; full telemetry is one tap away.",
    ),
    DevTutorialStep(
        "Packs",
        "What you made, ready to ship",
        "Every export is a signed .ubpack. Send it to Unpaq, share the file, or delete it.",
    ),
    DevTutorialStep(
        "More",
        "Appearance, reports, this tour",
        "Appearance sets theme and palette. Reports go to the maintainers or into the prompt composer.",
    ),
)

/** The tour: scrim, one card, a step counter and Skip / Next. */
@Composable
fun DevTutorialOverlay(steps: List<DevTutorialStep>, onDone: () -> Unit) {
    var index by remember { mutableIntStateOf(0) }
    val step = steps[index.coerceIn(0, steps.lastIndex)]
    val accent = DevColors.SignalPurple
    val muted = DevColors.TextSecondary
    val card = DevColors.CardSurface
    val edge = DevColors.BorderSubtle
    val last = index >= steps.lastIndex

    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.74f)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(card)
                .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(22.dp))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(step.where.uppercase(), color = accent, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.6.sp)
            Text(step.title, color = DevColors.TextPrimary, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            Text(step.body, color = muted, fontSize = 13.sp, lineHeight = 19.sp)

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                steps.indices.forEach { i ->
                    Box(
                        Modifier
                            .size(if (i == index) 8.dp else 6.dp)
                            .clip(CircleShape)
                            .background(if (i == index) accent else muted.copy(alpha = 0.35f))
                    )
                }
            }

            Spacer(Modifier.height(2.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    Modifier
                        .weight(if (last) 0.6f else 1f)
                        .clip(RoundedCornerShape(12.dp))
                        .border(1.dp, edge, RoundedCornerShape(12.dp))
                        .clickable { onDone() }
                        .padding(vertical = 11.dp),
                    contentAlignment = Alignment.Center,
                ) { Text("Skip", color = muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
                Box(
                    Modifier
                        .weight(if (last) 1.4f else 1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(accent.copy(alpha = 0.18f))
                        .border(1.dp, accent, RoundedCornerShape(12.dp))
                        .clickable { if (last) onDone() else index++ }
                        .padding(vertical = 11.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (last) "Start building" else "Next",
                        color = accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

/** More → Tutorial: what the tour covers, and the way back into it. */
@Composable
fun TutorialPage(onShowTutorial: () -> Unit) {
    Column(
        Modifier.fillMaxSize().smoothScrollLayer().verticalScroll(androidx.compose.foundation.rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        DevGlassCard(accentStart = DevColors.SignalPurple, accentEnd = DevColors.TelemetryCyan) {
            DevSectionBar(
                DevColors.SignalPurple,
                "Tutorial",
                "Five steps, one minute. Shown once on install, then only when you ask.",
            )
            listOf(
                "Icons — custom icons for every suite app",
                "Widgets — your widget, or the suite's app widgets",
                "Diagnostics — the phone as a widget you can restyle",
                "Packs — every signed .ubpack you have made",
                "More — appearance, reports and this tour",
            ).forEach { line ->
                Text(line, color = DevColors.TextSecondary, fontSize = 12.sp, lineHeight = 18.sp)
            }
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                    .background(DevColors.SignalPurple.copy(alpha = 0.16f))
                    .border(1.dp, DevColors.SignalPurple.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                    .oneUiPressScale().snappyClick { onShowTutorial() }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) { Text("Show the tour again", color = DevColors.SignalPurple, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
        }
    }
}
