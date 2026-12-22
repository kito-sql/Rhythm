package com.rhythm.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.rhythm.app.ui.theme.RhythmDesign
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Single-weight rounded stroke icons for Rhythm (rounded caps/joins, zero emoji,
 * zero dependency on `material-icons-extended`).
 */
private val DefaultIconSize = 22.dp

/**
 * Brand pulse waveform mark ONLY (top header / launcher identity).
 * Do NOT use this mark for the Today bottom navigation tab — use [CalendarDayIcon].
 */
@Composable
fun PulseLogoMark(
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    tint: Color = RhythmDesign.colors.accent,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = Stroke(width = w * 0.09f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val path = Path().apply {
            moveTo(w * 0.08f, h * 0.52f)
            lineTo(w * 0.27f, h * 0.52f)
            lineTo(w * 0.40f, h * 0.22f)
            lineTo(w * 0.56f, h * 0.78f)
            lineTo(w * 0.69f, h * 0.40f)
            lineTo(w * 0.78f, h * 0.52f)
            lineTo(w * 0.92f, h * 0.52f)
        }
        drawPath(path, color = tint, style = stroke)
    }
}

/**
 * Clean single-day calendar glyph for the Today bottom navigation tab.
 * Distinguishable from [WeekNavIcon] via a single prominent "today" dot.
 */
@Composable
fun CalendarDayIcon(
    modifier: Modifier = Modifier,
    size: Dp = DefaultIconSize,
    tint: Color = LocalContentColor.current,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = w * 0.085f
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.14f, h * 0.22f),
            size = Size(w * 0.72f, h * 0.62f),
            cornerRadius = CornerRadius(w * 0.12f, w * 0.12f),
            style = Stroke(width = sw),
        )
        drawLine(tint, Offset(w * 0.14f, h * 0.41f), Offset(w * 0.86f, h * 0.41f), sw, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.34f, h * 0.13f), Offset(w * 0.34f, h * 0.28f), sw, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.66f, h * 0.13f), Offset(w * 0.66f, h * 0.28f), sw, StrokeCap.Round)
        // Prominent single-day marker inside the calendar frame
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.39f, h * 0.52f),
            size = Size(w * 0.22f, h * 0.20f),
            cornerRadius = CornerRadius(w * 0.06f, w * 0.06f),
        )
    }
}

/** Today nav tab icon alias; delegates to [CalendarDayIcon] (no heart-pulse on Today tab). */
@Composable
fun TodayNavIcon(
    modifier: Modifier = Modifier,
    size: Dp = DefaultIconSize,
    tint: Color = LocalContentColor.current,
) {
    CalendarDayIcon(modifier = modifier, size = size, tint = tint)
}

/**
 * Signature strip glyph for the Rhythms navigation tab: two horizontal line diagrams
 * with circular stops.
 */
@Composable
fun RhythmNavIcon(
    modifier: Modifier = Modifier,
    size: Dp = DefaultIconSize,
    tint: Color = LocalContentColor.current,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = w * 0.085f
        val r = w * 0.095f
        drawLine(tint, Offset(w * 0.12f, h * 0.34f), Offset(w * 0.88f, h * 0.34f), sw, StrokeCap.Round)
        drawCircle(tint, radius = r, center = Offset(w * 0.30f, h * 0.34f))
        drawCircle(tint, radius = r, center = Offset(w * 0.64f, h * 0.34f))
        drawLine(tint, Offset(w * 0.12f, h * 0.66f), Offset(w * 0.88f, h * 0.66f), sw, StrokeCap.Round)
        drawCircle(tint, radius = r, center = Offset(w * 0.46f, h * 0.66f))
    }
}

/** Three rounded ascending bars for Insights / Week summary accents. */
@Composable
fun InsightsBarIcon(
    modifier: Modifier = Modifier,
    size: Dp = DefaultIconSize,
    tint: Color = LocalContentColor.current,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val barW = w * 0.16f
        val radius = CornerRadius(barW / 2f, barW / 2f)
        val bottom = h * 0.82f
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.18f, h * 0.48f),
            size = Size(barW, bottom - h * 0.48f),
            cornerRadius = radius,
        )
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.42f, h * 0.22f),
            size = Size(barW, bottom - h * 0.22f),
            cornerRadius = radius,
        )
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.66f, h * 0.36f),
            size = Size(barW, bottom - h * 0.36f),
            cornerRadius = radius,
        )
    }
}

@Composable
fun WeekNavIcon(
    modifier: Modifier = Modifier,
    size: Dp = DefaultIconSize,
    tint: Color = LocalContentColor.current,
) {
    InsightsBarIcon(modifier = modifier, size = size, tint = tint)
}

@Composable
fun SettingsNavIcon(
    modifier: Modifier = Modifier,
    size: Dp = DefaultIconSize,
    tint: Color = LocalContentColor.current,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val sw = w * 0.085f
        val center = Offset(w / 2f, w / 2f)
        drawCircle(tint, radius = w * 0.14f, center = center, style = Stroke(width = sw))
        val rInner = w * 0.25f
        val rOuter = w * 0.38f
        for (i in 0 until 8) {
            val angle = (i * 45.0) * PI / 180.0
            val sx = center.x + (rInner * cos(angle)).toFloat()
            val sy = center.y + (rInner * sin(angle)).toFloat()
            val ex = center.x + (rOuter * cos(angle)).toFloat()
            val ey = center.y + (rOuter * sin(angle)).toFloat()
            drawLine(tint, Offset(sx, sy), Offset(ex, ey), sw, StrokeCap.Round)
        }
    }
}

@Composable
fun PlusIcon(
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
    tint: Color = LocalContentColor.current,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = w * 0.11f
        drawLine(tint, Offset(w * 0.50f, h * 0.20f), Offset(w * 0.50f, h * 0.80f), sw, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.20f, h * 0.50f), Offset(w * 0.80f, h * 0.50f), sw, StrokeCap.Round)
    }
}

@Composable
fun MinusIcon(
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
    tint: Color = LocalContentColor.current,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        drawLine(tint, Offset(w * 0.22f, h * 0.50f), Offset(w * 0.78f, h * 0.50f), w * 0.11f, StrokeCap.Round)
    }
}

@Composable
fun CheckIcon(
    modifier: Modifier = Modifier,
    size: Dp = 18.dp,
    tint: Color = LocalContentColor.current,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val path = Path().apply {
            moveTo(w * 0.18f, h * 0.52f)
            lineTo(w * 0.40f, h * 0.74f)
            lineTo(w * 0.82f, h * 0.28f)
        }
        drawPath(path, tint, style = Stroke(w * 0.11f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
fun CloseIcon(
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
    tint: Color = LocalContentColor.current,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val sw = w * 0.10f
        drawLine(tint, Offset(w * 0.24f, w * 0.24f), Offset(w * 0.76f, w * 0.76f), sw, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.76f, w * 0.24f), Offset(w * 0.24f, w * 0.76f), sw, StrokeCap.Round)
    }
}

@Composable
fun SearchIcon(
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
    tint: Color = LocalContentColor.current,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val sw = w * 0.095f
        drawCircle(tint, radius = w * 0.27f, center = Offset(w * 0.44f, w * 0.44f), style = Stroke(sw))
        drawLine(tint, Offset(w * 0.64f, w * 0.64f), Offset(w * 0.85f, w * 0.85f), sw, StrokeCap.Round)
    }
}

@Composable
fun NfcTagIcon(
    modifier: Modifier = Modifier,
    size: Dp = 16.dp,
    tint: Color = LocalContentColor.current,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val sw = w * 0.10f
        drawCircle(tint, radius = w * 0.40f, center = Offset(w / 2f, w / 2f), style = Stroke(sw))
        drawCircle(tint, radius = w * 0.13f, center = Offset(w / 2f, w / 2f))
    }
}

@Composable
fun SkipIcon(
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
    tint: Color = LocalContentColor.current,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = w * 0.095f
        val path = Path().apply {
            moveTo(w * 0.22f, h * 0.26f)
            lineTo(w * 0.60f, h * 0.50f)
            lineTo(w * 0.22f, h * 0.74f)
            close()
        }
        drawPath(path, tint, style = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawLine(tint, Offset(w * 0.76f, h * 0.26f), Offset(w * 0.76f, h * 0.74f), sw, StrokeCap.Round)
    }
}

@Composable
fun ChevronRightIcon(
    modifier: Modifier = Modifier,
    size: Dp = 18.dp,
    tint: Color = LocalContentColor.current,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val path = Path().apply {
            moveTo(w * 0.36f, h * 0.22f)
            lineTo(w * 0.66f, h * 0.50f)
            lineTo(w * 0.36f, h * 0.78f)
        }
        drawPath(path, tint, style = Stroke(w * 0.10f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** Compact right arrow for inline text links such as `See all ->`. */
@Composable
fun ArrowRightIcon(
    modifier: Modifier = Modifier,
    size: Dp = 16.dp,
    tint: Color = LocalContentColor.current,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = w * 0.10f
        drawLine(tint, Offset(w * 0.18f, h * 0.50f), Offset(w * 0.78f, h * 0.50f), sw, StrokeCap.Round)
        val head = Path().apply {
            moveTo(w * 0.54f, h * 0.26f)
            lineTo(w * 0.80f, h * 0.50f)
            lineTo(w * 0.54f, h * 0.74f)
        }
        drawPath(head, tint, style = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** Crisp trend-up zigzag icon for Insight / Learned offer cards. */
@Composable
fun TrendUpIcon(
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
    tint: Color = RhythmDesign.colors.dueText,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = w * 0.10f
        val line = Path().apply {
            moveTo(w * 0.14f, h * 0.68f)
            lineTo(w * 0.38f, h * 0.44f)
            lineTo(w * 0.54f, h * 0.58f)
            lineTo(w * 0.84f, h * 0.28f)
        }
        drawPath(line, tint, style = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
        val head = Path().apply {
            moveTo(w * 0.64f, h * 0.28f)
            lineTo(w * 0.84f, h * 0.28f)
            lineTo(w * 0.84f, h * 0.48f)
        }
        drawPath(head, tint, style = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}
