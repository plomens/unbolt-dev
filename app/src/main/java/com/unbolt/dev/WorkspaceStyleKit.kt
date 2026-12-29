package com.unbolt.dev

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun WorkspaceSectionCard(
    modifier: Modifier = Modifier,
    accentColor: Color? = null,
    title: String? = null,
    subtitle: String? = null,
    trailingBadge: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val dark = LocalUnboltDark.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = if (dark) DevColors.CardSurface else Color.White,
        border = BorderStroke(1.dp, DevColors.BorderSubtle)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (title != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (accentColor != null) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height(22.dp)
                                .clip(CircleShape)
                                .background(accentColor)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            color = if (dark) DevColors.TextPrimary else Color(0xFF0F172A),
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold
                        )
                        if (!subtitle.isNullOrBlank()) {
                            Text(
                                text = subtitle,
                                color = DevColors.TextSecondary,
                                fontSize = 12.sp,
                                // Two lines, then ellipsis: a long subtitle used to wrap
                                // under the trailing badge and read as one run-on line
                                // (Widgets > "Real telemetry cards from Manager, PolyQon &
                                // Integrity 3 presets", 2026-12-12).
                                maxLines = 2,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (!trailingBadge.isNullOrBlank()) {
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = trailingBadge,
                            color = DevColors.TextSecondary,
                            fontSize = 11.sp,
                            maxLines = 1,
                        )
                    }
                }
            }
            content()
        }
    }
}

@Composable
fun WorkspacePreviewFooter(metaText: String) {
    Text(
        text = metaText,
        color = Color(0xFF7C8BA1),
        fontSize = 11.sp,
        modifier = Modifier.padding(top = 2.dp)
    )
}
