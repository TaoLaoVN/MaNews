package com.manews.app.ui.common

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.manews.app.ui.theme.AmberTerminal
import com.manews.app.ui.theme.AmberTerminalDark
import com.manews.app.ui.theme.LeadBadge
import com.manews.app.ui.theme.LeadBgDark
import com.manews.app.ui.theme.LeadBgLight
import com.manews.app.ui.theme.LeadTextLight
import com.manews.app.ui.theme.MetricBadge
import com.manews.app.ui.theme.MetricBadgeDark
import com.manews.app.ui.theme.MetricBgDark
import com.manews.app.ui.theme.MetricBgLight
import com.manews.app.ui.theme.MetricTextDark
import com.manews.app.ui.theme.MetricTextLight
import com.manews.app.ui.theme.QuoteBadge
import com.manews.app.ui.theme.QuoteBgDark
import com.manews.app.ui.theme.QuoteBgLight
import com.manews.app.ui.theme.RedPrimaryDark

@Composable
fun SentimentBadge(
    sentiment: String?,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val norm = sentiment?.trim()?.lowercase() ?: return
    val isDark = MaterialTheme.colorScheme.background.red < 0.5f

    val (label, bg, border, text) = when (norm) {
        "positive" -> BadgeColors(
            label = if (compact) "▲" else "▲ TÍCH CỰC",
            bg = if (isDark) MetricBgDark else MetricBgLight,
            border = if (isDark) MetricBadgeDark else MetricBadge,
            text = if (isDark) MetricTextDark else MetricTextLight
        )
        "negative" -> BadgeColors(
            label = if (compact) "▼" else "▼ TIÊU CỰC",
            bg = if (isDark) LeadBgDark else LeadBgLight,
            border = if (isDark) LeadBadge else LeadBadge,
            text = if (isDark) RedPrimaryDark else LeadTextLight
        )
        else -> return
    }

    Surface(
        shape = RoundedCornerShape(3.dp),
        color = bg,
        border = BorderStroke(0.5.dp, border.copy(alpha = 0.75f)),
        modifier = modifier
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.3.sp,
                fontSize = 10.sp
            ),
            color = text,
            modifier = Modifier.padding(horizontal = if (compact) 4.dp else 5.dp, vertical = 2.dp)
        )
    }
}

@Composable
fun ImpactBadge(
    impact: String?,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    showMedium: Boolean = false
) {
    val norm = impact?.trim()?.lowercase() ?: return
    val isDark = MaterialTheme.colorScheme.background.red < 0.5f

    val badgeColors = when (norm) {
        "high" -> BadgeColors(
            label = if (compact) "⚡ CAO" else "⚡ TÁC ĐỘNG CAO",
            bg = if (isDark) QuoteBgDark else QuoteBgLight,
            border = QuoteBadge,
            text = if (isDark) AmberTerminalDark else AmberTerminal
        )
        "medium" -> if (showMedium) {
            BadgeColors(
                label = if (compact) "VỪA" else "TÁC ĐỘNG VỪA",
                bg = MaterialTheme.colorScheme.surfaceVariant,
                border = MaterialTheme.colorScheme.outlineVariant,
                text = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else null
        else -> null
    } ?: return

    Surface(
        shape = RoundedCornerShape(3.dp),
        color = badgeColors.bg,
        border = BorderStroke(0.5.dp, badgeColors.border.copy(alpha = 0.8f)),
        modifier = modifier
    ) {
        Text(
            text = badgeColors.label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.3.sp,
                fontSize = 10.sp
            ),
            color = badgeColors.text,
            modifier = Modifier.padding(horizontal = if (compact) 4.dp else 5.dp, vertical = 2.dp)
        )
    }
}

private data class BadgeColors(
    val label: String,
    val bg: androidx.compose.ui.graphics.Color,
    val border: androidx.compose.ui.graphics.Color,
    val text: androidx.compose.ui.graphics.Color
)
