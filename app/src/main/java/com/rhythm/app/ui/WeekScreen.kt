package com.rhythm.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rhythm.app.ui.components.InsightsBarIcon
import com.rhythm.app.ui.components.RhythmHairlineCard
import com.rhythm.app.ui.components.RhythmIconTile
import com.rhythm.app.ui.components.TrendUpIcon
import com.rhythm.app.ui.components.WeekCells
import com.rhythm.app.ui.components.formatShortDate
import com.rhythm.app.ui.components.stateColor
import com.rhythm.app.ui.theme.RhythmDesign
import com.rhythm.app.ui.theme.tabular
import com.rhythm.core.Freshness
import com.rhythm.core.WeekSummary

/**
 * Calendar-week overview in the matte hairline card design:
 * Plain tabular counts for Full vs Tiny vs Total logs (no invented metrics or fake ratios),
 * one plain summary line about what drifted most, and `WeekCells` for each `PER_WEEK` quota.
 */
@Composable
fun WeekScreen(
    summary: WeekSummary,
    modifier: Modifier = Modifier,
) {
    val c = RhythmDesign.colors
    val dateRange = "${formatShortDate(summary.weekStartDay)} – ${formatShortDate(summary.weekEndDay)}"
    val hasDrift = summary.mostDriftedRhythm != null

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(c.bg),
    ) {
        // Matte header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "This week",
                    style = MaterialTheme.typography.headlineLarge,
                    color = c.ink,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = dateRange,
                    style = MaterialTheme.typography.bodyMedium.tabular(),
                    color = c.ink2,
                )
            }
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(c.accentSoft),
                contentAlignment = Alignment.Center,
            ) {
                InsightsBarIcon(tint = c.accent, size = 20.dp)
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Tabular win counts inside matte hairline card
            item(key = "counts_card") {
                RhythmHairlineCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = c.surfaceCard,
                    borderColor = c.border,
                    cornerRadius = 16.dp,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 18.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        StatColumn(
                            value = summary.fullCount.toString(),
                            label = "Full wins",
                            valueColor = if (summary.fullCount > 0) c.accent else c.ink,
                            modifier = Modifier.weight(1f),
                        )
                        VerticalDivider(
                            modifier = Modifier.height(42.dp),
                            thickness = 1.dp,
                            color = c.border,
                        )
                        StatColumn(
                            value = summary.tinyCount.toString(),
                            label = "Tiny wins",
                            valueColor = c.ink,
                            modifier = Modifier.weight(1f),
                        )
                        VerticalDivider(
                            modifier = Modifier.height(42.dp),
                            thickness = 1.dp,
                            color = c.border,
                        )
                        StatColumn(
                            value = summary.totalLogs.toString(),
                            label = "Logs",
                            valueColor = c.ink,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            // One plain summary line styled as calm hairline Insight card
            if (summary.summaryLine.isNotBlank()) {
                item(key = "summary_card") {
                    RhythmHairlineCard(
                        modifier = Modifier.fillMaxWidth(),
                        containerColor = c.surfaceCard,
                        borderColor = c.border,
                        cornerRadius = 16.dp,
                        contentPadding = PaddingValues(16.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (hasDrift) c.iconBgAmber else c.accentSoft),
                                contentAlignment = Alignment.Center,
                            ) {
                                TrendUpIcon(
                                    size = 20.dp,
                                    tint = if (hasDrift) c.driftText else c.accent,
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = when {
                                        hasDrift -> "Most drifted"
                                        summary.totalLogs > 0 -> "Steady"
                                        else -> "Quiet so far"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (hasDrift) c.driftText else c.accent,
                                )
                                Text(
                                    text = summary.summaryLine,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = c.ink,
                                )
                            }
                        }
                    }
                }
            }

            // Weekly quotas section header
            item(key = "quotas_hdr") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 2.dp, end = 2.dp, top = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Weekly quotas",
                        style = MaterialTheme.typography.titleSmall,
                        color = c.ink2,
                    )
                    if (summary.quotaItems.isNotEmpty()) {
                        Text(
                            text = summary.quotaItems.size.toString(),
                            style = MaterialTheme.typography.labelSmall.tabular(),
                            color = c.ink2,
                        )
                    }
                }
            }

            if (summary.quotaItems.isEmpty()) {
                item(key = "quotas_empty") {
                    RhythmHairlineCard(
                        modifier = Modifier.fillMaxWidth(),
                        containerColor = c.surfaceCard,
                        borderColor = c.border,
                        cornerRadius = 16.dp,
                        contentPadding = PaddingValues(20.dp),
                    ) {
                        Text(
                            text = "No weekly quotas yet",
                            style = MaterialTheme.typography.titleMedium,
                            color = c.ink,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Add a \"times per week\" rhythm like Walk 3×/wk to see day cells here.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = c.ink2,
                        )
                    }
                }
            } else {
                items(summary.quotaItems, key = { it.rhythm.id }) { item ->
                    val target = item.weekTarget ?: item.rhythm.perWeek ?: 1
                    val ratioColor = when {
                        item.freshness == Freshness.DONE || item.weekDoneCount >= target -> c.accent
                        item.freshness == Freshness.DRIFTING -> c.driftText
                        item.freshness == Freshness.DUE_TODAY || item.freshness == Freshness.DUE_SOON -> c.dueText
                        else -> c.ink
                    }
                    RhythmHairlineCard(
                        modifier = Modifier.fillMaxWidth(),
                        containerColor = c.surfaceCard,
                        borderColor = c.border,
                        cornerRadius = 16.dp,
                        contentPadding = PaddingValues(14.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RhythmIconTile(
                                name = item.rhythm.name,
                                kind = item.rhythm.kind,
                                freshness = item.freshness,
                                iconHint = item.rhythm.icon,
                                size = 40.dp,
                                cornerRadius = 11.dp,
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = item.rhythm.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = c.ink,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = item.statusLabel,
                                    style = MaterialTheme.typography.bodySmall.tabular(),
                                    color = stateColor(item.freshness),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "${item.weekDoneCount}/$target",
                                style = MaterialTheme.typography.titleLarge.tabular(),
                                color = ratioColor,
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        WeekCells(
                            weekDaysDone = item.weekDaysDone,
                            todayWeekIndex = item.todayWeekIndex,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatColumn(
    value: String,
    label: String,
    valueColor: Color,
    modifier: Modifier = Modifier,
) {
    val c = RhythmDesign.colors
    Column(
        modifier = modifier.padding(horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.headlineLarge.tabular(),
            color = valueColor,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = c.ink2,
        )
    }
}
