package com.rhythm.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.rhythm.app.ui.theme.RhythmDesign
import com.rhythm.core.Freshness
import com.rhythm.core.Kind
import com.rhythm.core.TodayItem
import kotlin.math.max

/**
 * Signature Rhythm visual: a horizontal line diagram of a rhythm's recent stops,
 * active interval gap, dashed due mark, and solid today marker.
 *
 * State is readable by **position and shape** (where the today marker sits relative
 * to the dashed due mark), never colour alone.
 *
 * @param doneProgress Optional 0..1 progress for the one authored animation on Done:
 *   draws a new stop arriving at today and closes the gap smoothly before the row exits.
 * @param surfaceColor Background colour behind hollow seed stops (defaults to matte card surface).
 */
@Composable
fun RhythmStrip(
    item: TodayItem,
    modifier: Modifier = Modifier,
    doneProgress: Float = 0f,
    surfaceColor: Color = RhythmDesign.colors.surfaceCard,
) {
    when (item.rhythm.kind) {
        Kind.PER_WEEK -> WeekCells(
            weekDaysDone = item.weekDaysDone,
            todayWeekIndex = item.todayWeekIndex,
            modifier = modifier,
        )
        Kind.JUST_LOG -> MemoryStrip(
            recentLogDaysAgo = item.recentLogDaysAgo,
            modifier = modifier,
            doneProgress = doneProgress,
        )
        Kind.EVERY_N_DAYS -> IntervalStrip(
            item = item,
            modifier = modifier,
            doneProgress = doneProgress,
            surfaceColor = surfaceColor,
        )
    }
}

@Composable
private fun IntervalStrip(
    item: TodayItem,
    modifier: Modifier = Modifier,
    doneProgress: Float = 0f,
    surfaceColor: Color = RhythmDesign.colors.surfaceCard,
) {
    val c = RhythmDesign.colors
    val every = max(1, item.rhythm.everyDays ?: 1)
    val since = item.daysSinceLast
    val clampedProgress = doneProgress.coerceIn(0f, 1f)

    val description = when {
        since == null -> "${item.rhythm.name}: not logged yet, every $every days"
        item.freshness == Freshness.DRIFTING -> "${item.rhythm.name}: drifting past due mark, last done $since days ago"
        item.freshness == Freshness.DUE_TODAY -> "${item.rhythm.name}: due today, every $every days"
        item.freshness == Freshness.DUE_SOON -> "${item.rhythm.name}: due soon, last done $since days ago"
        else -> "${item.rhythm.name}: fresh, last done $since days ago"
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(18.dp)
            .semantics { contentDescription = description },
    ) {
        val w = size.width
        val h = size.height
        val cy = h / 2f
        val baseStroke = 2.dp.toPx()
        val segHeight = 4.dp.toPx()
        val segTop = cy - segHeight / 2f
        val stopRadius = 5.dp.toPx()
        val pad = stopRadius + 2.dp.toPx()
        val usableW = (w - pad * 2f).coerceAtLeast(1f)

        // Base hairline
        drawLine(
            color = c.border,
            start = Offset(0f, cy),
            end = Offset(w, cy),
            strokeWidth = baseStroke,
            cap = StrokeCap.Round,
        )

        if (since == null) {
            // Honest unlogged state: hollow anchor + solid today marker
            val nowX = pad + usableW * 0.78f
            drawCircle(
                color = c.ink2,
                radius = stopRadius,
                center = Offset(nowX, cy),
                style = Stroke(width = 1.8.dp.toPx()),
            )
            if (clampedProgress > 0f) {
                drawCircle(
                    color = c.fresh,
                    radius = stopRadius * clampedProgress,
                    center = Offset(nowX, cy),
                )
            }
            val markerW = 3.dp.toPx()
            drawRoundRect(
                color = c.ink,
                topLeft = Offset(nowX - markerW / 2f, 1.dp.toPx()),
                size = Size(markerW, h - 2.dp.toPx()),
                cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx()),
            )
            return@Canvas
        }

        val past = max(every * 2, since + 3).toFloat()
        val dueIn = item.dueInDays ?: (every - since) // Includes paused days.
        val fut = (max(0, dueIn) + 2).toFloat()
        val span = (past + fut).coerceAtLeast(1f)
        fun xOf(daysAgo: Float): Float = pad + ((past - daysAgo) / span) * usableW

        val dueAgo = -dueIn.toFloat()
        val startX = xOf(since.toFloat())
        val dueX = xOf(dueAgo)
        val nowX = xOf(0f)

        // Active gap segment (fades/closes smoothly toward today on Done animation)
        val segAlpha = 1f - (clampedProgress * 0.65f)
        if (item.freshness == Freshness.DRIFTING) {
            val freshWidth = (dueX - startX).coerceAtLeast(0f)
            if (freshWidth > 0f) {
                drawRoundRect(
                    color = c.fresh.copy(alpha = segAlpha),
                    topLeft = Offset(startX, segTop),
                    size = Size(freshWidth, segHeight),
                    cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
                )
            }
            val driftWidth = (nowX - dueX).coerceAtLeast(0f)
            if (driftWidth > 0f) {
                drawRoundRect(
                    color = (if (clampedProgress > 0.3f) c.fresh else c.drift).copy(alpha = 1f - clampedProgress * 0.5f),
                    topLeft = Offset(dueX, segTop),
                    size = Size(driftWidth * (1f - clampedProgress), segHeight),
                    cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
                )
            }
        } else {
            val segColor = when (item.freshness) {
                Freshness.DUE_SOON, Freshness.DUE_TODAY -> if (clampedProgress > 0.3f) c.fresh else c.dueBar
                else -> c.fresh
            }
            val gapWidth = (nowX - startX).coerceAtLeast(0f)
            if (gapWidth > 0f) {
                drawRoundRect(
                    color = segColor.copy(alpha = segAlpha),
                    topLeft = Offset(startX, segTop),
                    size = Size(gapWidth, segHeight),
                    cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
                )
            }
        }

        // Past real log stops (filled circles)
        val realLogs = item.recentLogDaysAgo.filter { it in 0..past.toInt() }
        if (realLogs.isNotEmpty()) {
            realLogs.forEach { d ->
                drawCircle(
                    color = c.fresh,
                    radius = stopRadius,
                    center = Offset(xOf(d.toFloat()), cy),
                )
            }
        } else {
            // Seed-only anchor (hollow circle so onboarding estimate stays honest)
            drawCircle(color = surfaceColor, radius = stopRadius, center = Offset(startX, cy))
            drawCircle(
                color = c.ink2,
                radius = stopRadius,
                center = Offset(startX, cy),
                style = Stroke(width = 2.dp.toPx()),
            )
        }

        // Dashed vertical due mark
        drawLine(
            color = c.ink2,
            start = Offset(dueX, 1.dp.toPx()),
            end = Offset(dueX, h - 1.dp.toPx()),
            strokeWidth = 1.8.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 2.5.dp.toPx()), 0f),
        )

        // Solid vertical today marker
        val markerW = 3.dp.toPx()
        drawRoundRect(
            color = c.ink,
            topLeft = Offset(nowX - markerW / 2f, 0.dp.toPx()),
            size = Size(markerW, h),
            cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx()),
        )

        // Authored Done animation: new circular stop appears at today
        if (clampedProgress > 0f) {
            drawCircle(
                color = c.fresh,
                radius = (stopRadius + 1.dp.toPx()) * clampedProgress,
                center = Offset(nowX, cy),
            )
        }
    }
}

/**
 * 7 rounded cells for weekly quota rhythms (`PER_WEEK`).
 * Filled for done days, crisp ink outline for today.
 */
@Composable
fun WeekCells(
    weekDaysDone: List<Boolean>,
    todayWeekIndex: Int,
    modifier: Modifier = Modifier,
) {
    val c = RhythmDesign.colors
    val cells = if (weekDaysDone.size == 7) weekDaysDone else List(7) { idx -> weekDaysDone.getOrNull(idx) == true }
    val doneCount = cells.count { it }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(14.dp)
            .semantics { contentDescription = "$doneCount of 7 days logged this week" },
    ) {
        val gap = 4.dp.toPx()
        val cellW = ((size.width - gap * 6f) / 7f).coerceAtLeast(1f)
        val cellH = size.height
        val radius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
        val strokeW = 1.5.dp.toPx()

        for (i in 0 until 7) {
            val left = i * (cellW + gap)
            val isDone = cells[i]
            val isToday = i == todayWeekIndex
            if (isDone) {
                drawRoundRect(
                    color = c.fresh,
                    topLeft = Offset(left, 0f),
                    size = Size(cellW, cellH),
                    cornerRadius = radius,
                )
                if (isToday) {
                    drawRoundRect(
                        color = c.ink,
                        topLeft = Offset(left + strokeW / 2f, strokeW / 2f),
                        size = Size(cellW - strokeW, cellH - strokeW),
                        cornerRadius = radius,
                        style = Stroke(width = strokeW),
                    )
                }
            } else {
                drawRoundRect(
                    color = if (isToday) c.ink else c.border,
                    topLeft = Offset(left + strokeW / 2f, strokeW / 2f),
                    size = Size(cellW - strokeW, cellH - strokeW),
                    cornerRadius = radius,
                    style = Stroke(width = strokeW),
                )
            }
        }
    }
}

/**
 * Calm memory strip for `JUST_LOG` rhythms: muted circular stops only + today marker,
 * explicitly NO due mark.
 */
@Composable
fun MemoryStrip(
    recentLogDaysAgo: List<Int>,
    modifier: Modifier = Modifier,
    doneProgress: Float = 0f,
) {
    val c = RhythmDesign.colors
    val clampedProgress = doneProgress.coerceIn(0f, 1f)
    val description = if (recentLogDaysAgo.isEmpty()) {
        "Memory log: no logs yet"
    } else {
        "Memory log: last logged ${recentLogDaysAgo.first()} days ago"
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(16.dp)
            .semantics { contentDescription = description },
    ) {
        val w = size.width
        val h = size.height
        val cy = h / 2f
        val stopRadius = 5.dp.toPx()
        val pad = stopRadius + 2.dp.toPx()
        val usableW = (w - pad * 2f).coerceAtLeast(1f)

        drawLine(
            color = c.border,
            start = Offset(0f, cy),
            end = Offset(w, cy),
            strokeWidth = 2.dp.toPx(),
            cap = StrokeCap.Round,
        )

        val maxAge = max(30, (recentLogDaysAgo.maxOrNull() ?: 0) + 5).toFloat()
        fun xOf(daysAgo: Float): Float = pad + ((maxAge - daysAgo) / maxAge) * usableW

        recentLogDaysAgo.forEach { d ->
            if (d in 0..maxAge.toInt()) {
                drawCircle(
                    color = c.ink2,
                    radius = stopRadius,
                    center = Offset(xOf(d.toFloat()), cy),
                )
            }
        }

        val nowX = xOf(0f)
        val markerW = 3.dp.toPx()
        drawRoundRect(
            color = c.ink,
            topLeft = Offset(nowX - markerW / 2f, 0.dp.toPx()),
            size = Size(markerW, h),
            cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx()),
        )

        if (clampedProgress > 0f) {
            drawCircle(
                color = c.ink2,
                radius = (stopRadius + 1.dp.toPx()) * clampedProgress,
                center = Offset(nowX, cy),
            )
        }
    }
}

/**
 * Sample static preview strip used on Onboarding Step 1 (Welcome) to explain freshness
 * without words or decorative illustrations.
 */
@Composable
fun SampleAnatomyStrip(modifier: Modifier = Modifier) {
    val c = RhythmDesign.colors
    Canvas(modifier = modifier.fillMaxWidth().height(20.dp)) {
        val w = size.width
        val h = size.height
        val cy = h / 2f
        val stopR = 5.5.dp.toPx()
        val pad = stopR + 2.dp.toPx()
        val usable = (w - pad * 2f).coerceAtLeast(1f)
        fun x(frac: Float) = pad + frac * usable

        drawLine(c.border, Offset(0f, cy), Offset(w, cy), 2.5.dp.toPx(), StrokeCap.Round)
        drawRoundRect(
            color = c.fresh,
            topLeft = Offset(x(0.54f), cy - 2.5.dp.toPx()),
            size = Size(x(0.84f) - x(0.54f), 5.dp.toPx()),
            cornerRadius = CornerRadius(2.5.dp.toPx(), 2.5.dp.toPx()),
        )
        drawRoundRect(
            color = c.drift,
            topLeft = Offset(x(0.84f), cy - 2.5.dp.toPx()),
            size = Size(x(0.96f) - x(0.84f), 5.dp.toPx()),
            cornerRadius = CornerRadius(2.5.dp.toPx(), 2.5.dp.toPx()),
        )
        listOf(0.10f, 0.32f, 0.54f).forEach { f ->
            drawCircle(c.fresh, stopR, Offset(x(f), cy))
        }
        drawLine(
            color = c.ink2,
            start = Offset(x(0.84f), 1.dp.toPx()),
            end = Offset(x(0.84f), h - 1.dp.toPx()),
            strokeWidth = 2.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 2.5.dp.toPx()), 0f),
        )
        drawRoundRect(
            color = c.ink,
            topLeft = Offset(x(0.96f) - 1.5.dp.toPx(), 0f),
            size = Size(3.dp.toPx(), h),
            cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx()),
        )
    }
}

@Composable
fun stateColor(freshness: Freshness): Color {
    val c = RhythmDesign.colors
    return when (freshness) {
        Freshness.DRIFTING -> c.driftText
        Freshness.DUE_SOON, Freshness.DUE_TODAY -> c.dueText
        Freshness.FRESH, Freshness.ON_TRACK, Freshness.DONE, Freshness.JUST_LOG -> c.ink2
    }
}
