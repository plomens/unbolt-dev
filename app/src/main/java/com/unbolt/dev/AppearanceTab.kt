// SPDX-License-Identifier: GPL-3.0-or-later
package com.unbolt.dev

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Appearance: the same two decisions the rest of the suite offers — light or dark, and
 * which skin — plus a live preview so the choice is never a guess.
 */
@Composable
fun AppearanceTab() {
    val ctx = LocalContext.current
    val dark = DevAppearance.isDark

    Column(
        Modifier.fillMaxSize().smoothScrollLayer().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        DevGlassCard(accentStart = DevColors.SignalPurple, accentEnd = DevColors.TelemetryCyan) {
            DevSectionBar(DevColors.SignalPurple, "Theme", "Matches PolyQon, Hub, Home and Manager")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("dark" to "Dark", "light" to "Light", "system" to "System").forEach { (id, label) ->
                    val sel = DevAppearance.mode == id
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                            .background(if (sel) DevColors.SignalPurple.copy(0.22f) else DevColors.BgVoid)
                            .border(1.dp, if (sel) DevColors.SignalPurple else DevColors.BorderSubtle, RoundedCornerShape(12.dp))
                            .oneUiPressScale().snappyClick { DevAppearance.setMode(ctx, id) }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(label, color = if (sel) DevColors.SignalPurple else DevColors.TextSecondary,
                            fontSize = 12.sp, fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium)
                    }
                }
            }
            Text("System follows the phone's dark-mode schedule.", color = DevColors.TextMuted, fontSize = 11.sp)
        }

        DevGlassCard(accentStart = DevColors.BuilderAmber, accentEnd = DevColors.SignalPurple) {
            DevSectionBar(DevColors.BuilderAmber, "Suite palette", "Six skins, identical tokens to the other apps")
            DevPalettes.chunked(2).forEach { pair ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pair.forEach { p ->
                        val sel = DevAppearance.palette.id == p.id && dark
                        Box(
                            Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                                .background(p.bg)
                                .border(1.dp, if (sel) p.accent else DevColors.BorderSubtle, RoundedCornerShape(14.dp))
                                .oneUiPressScale().snappyClick { DevAppearance.setPalette(ctx, p) }
                                .padding(10.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(p.name, color = p.text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    listOf(p.accent, p.accent2, p.accent3, p.surfaceAlt).forEach { c ->
                                        Box(Modifier.size(12.dp).clip(CircleShape).background(c))
                                    }
                                }
                            }
                        }
                    }
                    if (pair.size == 1) Box(Modifier.weight(1f))
                }
            }
        }

        DevGlassCard(accentStart = DevColors.ForgeEmerald, accentEnd = DevColors.TelemetryCyan) {
            DevSectionBar(DevColors.ForgeEmerald, "Live preview", "How cards, chips and the dock will read")
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                    .background(DevColors.CardSurface)
                    .border(1.dp, DevColors.BorderSubtle, RoundedCornerShape(16.dp)).padding(14.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Unbolt Dev", color = DevColors.TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text("Suite Icon Designer — 7 apps · One UI 8.5", color = DevColors.TextSecondary, fontSize = 11.5.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.clip(CircleShape).background(DevColors.SignalPurple.copy(0.22f))
                            .border(1.dp, DevColors.SignalPurple, CircleShape).padding(horizontal = 12.dp, vertical = 6.dp)) {
                            Text("Selected", color = DevColors.SignalPurple, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        Box(Modifier.clip(CircleShape).background(DevColors.ForgeEmerald.copy(0.18f))
                            .border(1.dp, DevColors.ForgeEmerald, CircleShape).padding(horizontal = 12.dp, vertical = 6.dp)) {
                            Text("Export", color = DevColors.ForgeEmerald, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        DevGlassCard(accentStart = DevColors.TelemetryCyan, accentEnd = DevColors.BuilderAmber) {
            DevSectionBar(DevColors.TelemetryCyan, "Reset", "Back to the suite default skin")
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(DevColors.BgVoid)
                    .border(1.dp, DevColors.BorderSubtle, RoundedCornerShape(12.dp))
                    .oneUiPressScale().snappyClick {
                        DevAppearance.setMode(ctx, "dark")
                        DevAppearance.setPalette(ctx, DevPalettes.first())
                    }.padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) { Text("Restore Orbit Ice · Dark", color = DevColors.TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
        }
    }
}

/** More: one entry per tool, so Device, Prompt, Sandbox and the Guide stay reachable. */
