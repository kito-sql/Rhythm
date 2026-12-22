package com.rhythm.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.rhythm.app.ui.theme.RhythmDesign
import com.rhythm.core.Freshness
import com.rhythm.core.Kind
import java.util.Locale

/**
 * Shared matte hairline-bordered card container (16.dp radius, 1.dp border, zero glow/elevation).
 */
@Composable
fun RhythmHairlineCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    containerColor: Color = RhythmDesign.colors.surfaceCard,
    borderColor: Color = RhythmDesign.colors.border,
    cornerRadius: Dp = 16.dp,
    borderWidth: Dp = 1.dp,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(cornerRadius)
    val stroke = BorderStroke(borderWidth, borderColor)
    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier,
            shape = shape,
            color = containerColor,
            border = stroke,
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
        ) {
            Column(
                modifier = Modifier.padding(contentPadding),
                content = content,
            )
        }
    } else {
        Surface(
            modifier = modifier,
            shape = shape,
            color = containerColor,
            border = stroke,
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
        ) {
            Column(
                modifier = Modifier.padding(contentPadding),
                content = content,
            )
        }
    }
}

/**
 * Crisp circular check target with a minimum 48.dp accessible hit area.
 * Unchecked: subtle hairline ring. Checked: filled sage-emerald accent with crisp check mark.
 */
@Composable
fun RhythmCheckCircle(
    checked: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentDescription: String = if (checked) "Completed" else "Mark done",
    visualSize: Dp = 28.dp,
    enabled: Boolean = true,
) {
    val c = RhythmDesign.colors
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(
                enabled = enabled,
                role = Role.Checkbox,
                interactionSource = interactionSource,
                indication = ripple(bounded = false, radius = 24.dp),
                onClick = onClick,
            )
            .semantics {
                this.contentDescription = contentDescription
                this.role = Role.Checkbox
            }
            .alpha(if (enabled) 1f else 0.45f),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(visualSize)
                .clip(CircleShape)
                .background(if (checked) c.accent else Color.Transparent)
                .border(
                    width = if (checked) 0.dp else 1.8.dp,
                    color = if (checked) Color.Transparent else c.checkRing,
                    shape = CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) {
                CheckIcon(size = visualSize * 0.6f, tint = c.accentInk)
            }
        }
    }
}

/**
 * Subtle outlined pill button for the "Tiny" action, keeping a >=48.dp vertical touch area
 * while visually rendering a compact matte capsule.
 */
@Composable
fun RhythmTinyPill(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    label: String = "Tiny",
    contentDescription: String? = null,
) {
    val c = RhythmDesign.colors
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .clickable(
                role = Role.Button,
                interactionSource = interactionSource,
                indication = ripple(bounded = false, radius = 28.dp),
                onClick = onClick,
            )
            .semantics {
                if (contentDescription != null) {
                    this.contentDescription = contentDescription
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = c.surfaceInset,
            border = BorderStroke(1.dp, c.border),
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = c.ink2,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
            )
        }
    }
}

private enum class TileGlyph {
    WATER_PLANT,
    PHONE,
    BED,
    WALK,
    BOOK,
    HEALTH,
    BROOM,
    WRENCH,
    KITCHEN,
    RECYCLE,
    DEVICE,
    DOCUMENT,
    SCISSORS,
    STRETCH,
    REPEAT,
    WEEK,
    LOG,
}

private enum class TileTone {
    CALM,
    VIOLET,
    BLUE,
    AMBER,
}

private data class TileSpec(val glyph: TileGlyph, val tone: TileTone)

private fun resolveTileSpec(name: String, kind: Kind, iconHint: String?): TileSpec {
    val key = "${iconHint.orEmpty()} $name".lowercase(Locale.ROOT)
    return when {
        key.containsAny("potted_plant", "plant", "water", "garden", "flower", "herb", "lawn") ->
            TileSpec(TileGlyph.WATER_PLANT, TileTone.CALM)
        key.containsAny("smartphone", "backup", "back up", "laptop", "computer", "cloud", "password", "update") ->
            TileSpec(TileGlyph.DEVICE, TileTone.BLUE)
        key.containsAny("call", "phone", "grandma", "grandpa", "family", "mom", "dad", "friend", "voice", "message", "text") ->
            TileSpec(TileGlyph.PHONE, TileTone.VIOLET)
        key.containsAny("bed", "sheet", "linen", "pillow", "sleep", "laundry", "towel", "clothes") ->
            TileSpec(TileGlyph.BED, TileTone.BLUE)
        key.containsAny("directions_walk", "walk", "run", "jog", "hike", "bike", "cycle", "gym", "workout", "exercise", "swim") ->
            TileSpec(TileGlyph.WALK, TileTone.AMBER)
        key.containsAny("self_improvement", "stretch", "yoga", "meditat", "breath", "posture") ->
            TileSpec(TileGlyph.STRETCH, TileTone.CALM)
        key.containsAny("book", "read", "study", "journal", "write", "learn", "notes", "course") ->
            TileSpec(TileGlyph.BOOK, TileTone.VIOLET)
        key.containsAny("pill", "med", "vitamin", "dentist", "dentistry", "tooth", "teeth", "floss", "doctor", "health") ->
            TileSpec(TileGlyph.HEALTH, TileTone.CALM)
        key.containsAny("cleaning_services", "plumbing", "vacuum", "sweep", "mop", "broom", "clean", "wipe", "tidy", "sink", "drain", "bath", "dish", "dust") ->
            TileSpec(TileGlyph.BROOM, TileTone.BLUE)
        key.containsAny("kitchen", "fridge", "cook", "meal", "grocer", "food", "coffee", "tea", "pantry") ->
            TileSpec(TileGlyph.KITCHEN, TileTone.AMBER)
        key.containsAny("recycling", "recycle", "trash", "bin", "garbage", "compost", "rubbish") ->
            TileSpec(TileGlyph.RECYCLE, TileTone.CALM)
        key.containsAny("content_cut", "haircut", "hair", "shave", "trim", "nails", "skin") ->
            TileSpec(TileGlyph.SCISSORS, TileTone.VIOLET)
        key.containsAny("receipt_long", "badge", "subscription", "bill", "document", "passport", "expiry", "rent", "tax", "budget") ->
            TileSpec(TileGlyph.DOCUMENT, TileTone.VIOLET)
        key.containsAny("directions_car", "car", "tyre", "tire", "oil", "wrench", "fix", "repair", "filter", "battery", "tool", "maint") ->
            TileSpec(TileGlyph.WRENCH, TileTone.AMBER)
        kind == Kind.PER_WEEK -> TileSpec(TileGlyph.WEEK, TileTone.AMBER)
        kind == Kind.JUST_LOG -> TileSpec(TileGlyph.LOG, TileTone.VIOLET)
        else -> {
            val tones = TileTone.entries
            val fallbackTone = tones[kotlin.math.abs(name.trim().lowercase(Locale.ROOT).hashCode()) % tones.size]
            TileSpec(TileGlyph.REPEAT, fallbackTone)
        }
    }
}

private fun String.containsAny(vararg needles: String): Boolean = needles.any { this.contains(it) }

/**
 * Deterministic low-saturation rounded-square icon tile matching the Rhythm v2 card language.
 * Keeps tiles calm and muted regardless of urgency; state urgency is surfaced cleanly in text/strips.
 */
@Composable
fun RhythmIconTile(
    name: String,
    kind: Kind,
    freshness: Freshness? = null,
    modifier: Modifier = Modifier,
    iconHint: String? = null,
    size: Dp = 44.dp,
    cornerRadius: Dp = 12.dp,
) {
    val c = RhythmDesign.colors
    val spec = remember(name, kind, iconHint) { resolveTileSpec(name, kind, iconHint) }
    val (bg, fg) = when (spec.tone) {
        TileTone.CALM -> c.iconBgCalm to c.iconFgCalm
        TileTone.VIOLET -> c.iconBgViolet to c.iconFgViolet
        TileTone.BLUE -> c.iconBgBlue to c.iconFgBlue
        TileTone.AMBER -> c.iconBgAmber to c.iconFgAmber
    }
    val tileAlpha = if (freshness == Freshness.DONE) 0.92f else 1f

    Box(
        modifier = modifier
            .size(size)
            .alpha(tileAlpha)
            .clip(RoundedCornerShape(cornerRadius))
            .background(bg),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(size * 0.54f)) {
            drawTileGlyph(spec.glyph, fg)
        }
    }
}

private fun DrawScope.drawTileGlyph(glyph: TileGlyph, color: Color) {
    val w = size.width
    val h = size.height
    val sw = (w * 0.085f).coerceAtLeast(1.8f)
    val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)

    when (glyph) {
        TileGlyph.WATER_PLANT -> {
            // Water droplet on left + calm sprout pot on right
            val drop = Path().apply {
                moveTo(w * 0.25f, h * 0.26f)
                quadraticTo(w * 0.10f, h * 0.50f, w * 0.25f, h * 0.62f)
                quadraticTo(w * 0.40f, h * 0.50f, w * 0.25f, h * 0.26f)
                close()
            }
            drawPath(drop, color, style = stroke)
            // Pot
            val pot = Path().apply {
                moveTo(w * 0.48f, h * 0.58f)
                lineTo(w * 0.86f, h * 0.58f)
                lineTo(w * 0.78f, h * 0.86f)
                lineTo(w * 0.56f, h * 0.86f)
                close()
            }
            drawPath(pot, color, style = stroke)
            // Stem + minimal geometric sprouts (no ornate leaf graphic)
            drawLine(color, Offset(w * 0.67f, h * 0.58f), Offset(w * 0.67f, h * 0.24f), sw, StrokeCap.Round)
            drawLine(color, Offset(w * 0.67f, h * 0.40f), Offset(w * 0.52f, h * 0.28f), sw, StrokeCap.Round)
            drawLine(color, Offset(w * 0.67f, h * 0.36f), Offset(w * 0.84f, h * 0.24f), sw, StrokeCap.Round)
        }

        TileGlyph.PHONE -> {
            val handset = Path().apply {
                moveTo(w * 0.24f, h * 0.18f)
                lineTo(w * 0.40f, h * 0.18f)
                lineTo(w * 0.46f, h * 0.36f)
                lineTo(w * 0.36f, h * 0.44f)
                quadraticTo(w * 0.46f, h * 0.58f, w * 0.58f, h * 0.66f)
                lineTo(w * 0.66f, h * 0.56f)
                lineTo(w * 0.82f, h * 0.62f)
                lineTo(w * 0.82f, h * 0.78f)
                quadraticTo(w * 0.76f, h * 0.86f, w * 0.64f, h * 0.84f)
                quadraticTo(w * 0.22f, h * 0.72f, w * 0.16f, h * 0.32f)
                quadraticTo(w * 0.16f, h * 0.22f, w * 0.24f, h * 0.18f)
                close()
            }
            drawPath(handset, color, style = stroke)
            // Subtle voice wave bars
            drawLine(color, Offset(w * 0.62f, h * 0.28f), Offset(w * 0.62f, h * 0.40f), sw * 0.85f, StrokeCap.Round)
            drawLine(color, Offset(w * 0.75f, h * 0.20f), Offset(w * 0.75f, h * 0.44f), sw * 0.85f, StrokeCap.Round)
        }

        TileGlyph.BED -> {
            // Headboard + frame
            drawRoundRect(
                color = color,
                topLeft = Offset(w * 0.16f, h * 0.24f),
                size = Size(w * 0.68f, h * 0.28f),
                cornerRadius = CornerRadius(w * 0.08f, w * 0.08f),
                style = stroke,
            )
            // Pillows
            drawRoundRect(
                color = color,
                topLeft = Offset(w * 0.24f, h * 0.36f),
                size = Size(w * 0.22f, h * 0.16f),
                cornerRadius = CornerRadius(w * 0.05f, w * 0.05f),
                style = stroke,
            )
            drawRoundRect(
                color = color,
                topLeft = Offset(w * 0.54f, h * 0.36f),
                size = Size(w * 0.22f, h * 0.16f),
                cornerRadius = CornerRadius(w * 0.05f, w * 0.05f),
                style = stroke,
            )
            // Mattress + legs
            drawRoundRect(
                color = color,
                topLeft = Offset(w * 0.10f, h * 0.52f),
                size = Size(w * 0.80f, h * 0.22f),
                cornerRadius = CornerRadius(w * 0.06f, w * 0.06f),
                style = stroke,
            )
            drawLine(color, Offset(w * 0.16f, h * 0.74f), Offset(w * 0.16f, h * 0.84f), sw, StrokeCap.Round)
            drawLine(color, Offset(w * 0.84f, h * 0.74f), Offset(w * 0.84f, h * 0.84f), sw, StrokeCap.Round)
        }

        TileGlyph.WALK -> {
            drawCircle(color, radius = w * 0.10f, center = Offset(w * 0.56f, h * 0.20f))
            // Torso
            drawLine(color, Offset(w * 0.54f, h * 0.33f), Offset(w * 0.46f, h * 0.58f), sw * 1.15f, StrokeCap.Round)
            // Arms
            val arms = Path().apply {
                moveTo(w * 0.28f, h * 0.44f)
                lineTo(w * 0.52f, h * 0.36f)
                lineTo(w * 0.74f, h * 0.48f)
            }
            drawPath(arms, color, style = stroke)
            // Legs
            drawLine(color, Offset(w * 0.46f, h * 0.58f), Offset(w * 0.30f, h * 0.84f), sw * 1.15f, StrokeCap.Round)
            val frontLeg = Path().apply {
                moveTo(w * 0.46f, h * 0.58f)
                lineTo(w * 0.62f, h * 0.70f)
                lineTo(w * 0.66f, h * 0.84f)
            }
            drawPath(frontLeg, color, style = stroke)
        }

        TileGlyph.STRETCH -> {
            drawCircle(color, radius = w * 0.10f, center = Offset(w * 0.50f, h * 0.22f))
            val body = Path().apply {
                moveTo(w * 0.20f, h * 0.54f)
                quadraticTo(w * 0.50f, h * 0.30f, w * 0.80f, h * 0.54f)
            }
            drawPath(body, color, style = stroke)
            drawLine(color, Offset(w * 0.50f, h * 0.38f), Offset(w * 0.50f, h * 0.70f), sw, StrokeCap.Round)
            drawLine(color, Offset(w * 0.24f, h * 0.80f), Offset(w * 0.50f, h * 0.68f), sw, StrokeCap.Round)
            drawLine(color, Offset(w * 0.76f, h * 0.80f), Offset(w * 0.50f, h * 0.68f), sw, StrokeCap.Round)
        }

        TileGlyph.BOOK -> {
            drawRoundRect(
                color = color,
                topLeft = Offset(w * 0.20f, h * 0.16f),
                size = Size(w * 0.60f, h * 0.68f),
                cornerRadius = CornerRadius(w * 0.08f, w * 0.08f),
                style = stroke,
            )
            drawLine(color, Offset(w * 0.34f, h * 0.16f), Offset(w * 0.34f, h * 0.84f), sw, StrokeCap.Round)
            drawLine(color, Offset(w * 0.46f, h * 0.38f), Offset(w * 0.68f, h * 0.38f), sw * 0.9f, StrokeCap.Round)
            drawLine(color, Offset(w * 0.46f, h * 0.54f), Offset(w * 0.64f, h * 0.54f), sw * 0.9f, StrokeCap.Round)
        }

        TileGlyph.HEALTH -> {
            drawCircle(color, radius = w * 0.36f, center = Offset(w * 0.50f, h * 0.50f), style = stroke)
            drawLine(color, Offset(w * 0.50f, h * 0.32f), Offset(w * 0.50f, h * 0.68f), sw * 1.1f, StrokeCap.Round)
            drawLine(color, Offset(w * 0.32f, h * 0.50f), Offset(w * 0.68f, h * 0.50f), sw * 1.1f, StrokeCap.Round)
        }

        TileGlyph.BROOM -> {
            // Angled broom handle + brush base
            drawLine(color, Offset(w * 0.72f, h * 0.16f), Offset(w * 0.46f, h * 0.54f), sw, StrokeCap.Round)
            val brush = Path().apply {
                moveTo(w * 0.30f, h * 0.50f)
                lineTo(w * 0.60f, h * 0.64f)
                lineTo(w * 0.46f, h * 0.84f)
                lineTo(w * 0.16f, h * 0.72f)
                close()
            }
            drawPath(brush, color, style = stroke)
            drawLine(color, Offset(w * 0.32f, h * 0.78f), Offset(w * 0.39f, h * 0.66f), sw * 0.85f, StrokeCap.Round)
        }

        TileGlyph.KITCHEN -> {
            drawRoundRect(
                color = color,
                topLeft = Offset(w * 0.24f, h * 0.14f),
                size = Size(w * 0.52f, h * 0.72f),
                cornerRadius = CornerRadius(w * 0.08f, w * 0.08f),
                style = stroke,
            )
            drawLine(color, Offset(w * 0.24f, h * 0.44f), Offset(w * 0.76f, h * 0.44f), sw, StrokeCap.Round)
            drawLine(color, Offset(w * 0.38f, h * 0.26f), Offset(w * 0.38f, h * 0.35f), sw, StrokeCap.Round)
            drawLine(color, Offset(w * 0.38f, h * 0.55f), Offset(w * 0.38f, h * 0.68f), sw, StrokeCap.Round)
        }

        TileGlyph.RECYCLE -> {
            // Clean minimal circular arrows loop
            drawArc(
                color = color,
                startAngle = -75f,
                sweepAngle = 140f,
                useCenter = false,
                topLeft = Offset(w * 0.18f, h * 0.18f),
                size = Size(w * 0.64f, h * 0.64f),
                style = stroke,
            )
            drawArc(
                color = color,
                startAngle = 105f,
                sweepAngle = 140f,
                useCenter = false,
                topLeft = Offset(w * 0.18f, h * 0.18f),
                size = Size(w * 0.64f, h * 0.64f),
                style = stroke,
            )
            drawLine(color, Offset(w * 0.56f, h * 0.18f), Offset(w * 0.72f, h * 0.24f), sw, StrokeCap.Round)
            drawLine(color, Offset(w * 0.44f, h * 0.82f), Offset(w * 0.28f, h * 0.76f), sw, StrokeCap.Round)
        }

        TileGlyph.WRENCH -> {
            val handle = Path().apply {
                moveTo(w * 0.24f, h * 0.78f)
                lineTo(w * 0.60f, h * 0.42f)
            }
            drawPath(handle, color, style = Stroke(width = sw * 1.25f, cap = StrokeCap.Round))
            drawCircle(color, radius = w * 0.18f, center = Offset(w * 0.70f, h * 0.30f), style = stroke)
            drawCircle(color, radius = w * 0.06f, center = Offset(w * 0.24f, h * 0.78f))
        }

        TileGlyph.DEVICE -> {
            drawRoundRect(
                color = color,
                topLeft = Offset(w * 0.26f, h * 0.14f),
                size = Size(w * 0.48f, h * 0.72f),
                cornerRadius = CornerRadius(w * 0.09f, w * 0.09f),
                style = stroke,
            )
            drawLine(color, Offset(w * 0.42f, h * 0.73f), Offset(w * 0.58f, h * 0.73f), sw, StrokeCap.Round)
        }

        TileGlyph.DOCUMENT -> {
            drawRoundRect(
                color = color,
                topLeft = Offset(w * 0.22f, h * 0.16f),
                size = Size(w * 0.56f, h * 0.68f),
                cornerRadius = CornerRadius(w * 0.08f, w * 0.08f),
                style = stroke,
            )
            drawLine(color, Offset(w * 0.36f, h * 0.36f), Offset(w * 0.64f, h * 0.36f), sw * 0.9f, StrokeCap.Round)
            drawLine(color, Offset(w * 0.36f, h * 0.52f), Offset(w * 0.64f, h * 0.52f), sw * 0.9f, StrokeCap.Round)
            drawLine(color, Offset(w * 0.36f, h * 0.68f), Offset(w * 0.54f, h * 0.68f), sw * 0.9f, StrokeCap.Round)
        }

        TileGlyph.SCISSORS -> {
            drawCircle(color, radius = w * 0.12f, center = Offset(w * 0.28f, h * 0.68f), style = stroke)
            drawCircle(color, radius = w * 0.12f, center = Offset(w * 0.28f, h * 0.32f), style = stroke)
            drawLine(color, Offset(w * 0.38f, h * 0.62f), Offset(w * 0.80f, h * 0.26f), sw, StrokeCap.Round)
            drawLine(color, Offset(w * 0.38f, h * 0.38f), Offset(w * 0.80f, h * 0.74f), sw, StrokeCap.Round)
        }

        TileGlyph.REPEAT -> {
            drawCircle(color, radius = w * 0.30f, center = Offset(w * 0.50f, h * 0.50f), style = stroke)
            drawCircle(color, radius = w * 0.09f, center = Offset(w * 0.50f, h * 0.50f))
        }

        TileGlyph.WEEK -> {
            val barW = w * 0.16f
            val r = CornerRadius(barW / 2f, barW / 2f)
            drawRoundRect(color, Offset(w * 0.18f, h * 0.46f), Size(barW, h * 0.32f), r)
            drawRoundRect(color, Offset(w * 0.42f, h * 0.24f), Size(barW, h * 0.54f), r)
            drawRoundRect(color, Offset(w * 0.66f, h * 0.38f), Size(barW, h * 0.40f), r)
        }

        TileGlyph.LOG -> {
            drawLine(color, Offset(w * 0.18f, h * 0.50f), Offset(w * 0.82f, h * 0.50f), sw, StrokeCap.Round)
            drawCircle(color, radius = w * 0.09f, center = Offset(w * 0.32f, h * 0.50f))
            drawCircle(color, radius = w * 0.09f, center = Offset(w * 0.66f, h * 0.50f))
        }
    }
}
