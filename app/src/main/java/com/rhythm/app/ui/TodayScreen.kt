package com.rhythm.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rhythm.app.ui.components.ChevronRightIcon
import com.rhythm.app.ui.components.PastDayChips
import com.rhythm.app.ui.components.PlusIcon
import com.rhythm.app.ui.components.PulseLogoMark
import com.rhythm.app.ui.components.RhythmCheckCircle
import com.rhythm.app.ui.components.RhythmHairlineCard
import com.rhythm.app.ui.components.RhythmIconTile
import com.rhythm.app.ui.components.RhythmTinyPill
import com.rhythm.app.ui.components.SearchIcon
import com.rhythm.app.ui.components.SkipIcon
import com.rhythm.app.ui.components.TrendUpIcon
import com.rhythm.app.ui.components.areSystemAnimationsDisabled
import com.rhythm.app.ui.components.formatShortDate
import com.rhythm.app.ui.components.label
import com.rhythm.app.ui.components.stateColor
import com.rhythm.app.ui.theme.RhythmColors
import com.rhythm.app.ui.theme.RhythmDesign
import com.rhythm.app.ui.theme.tabular
import com.rhythm.core.Freshness
import com.rhythm.core.Kind
import com.rhythm.core.Mode
import com.rhythm.core.Offer
import com.rhythm.core.Rhythm
import com.rhythm.core.RoomSize
import com.rhythm.core.TodayItem
import com.rhythm.core.TodayPlan
import java.time.LocalTime

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayScreen(
    plan: TodayPlan,
    topOffer: Offer?,
    allActiveItems: List<TodayItem>,
    reduceMotion: Boolean,
    onRoomChange: (RoomSize) -> Unit,
    onMarkDone: (Rhythm, Mode) -> Unit,
    onSkip: (Rhythm) -> Unit,
    onAcceptOffer: (Offer) -> Unit,
    onHideOffer: (Offer) -> Unit,
    onSnoozeDrifting: (keepIds: Set<String>) -> Unit,
    onQuickLog: (Rhythm, Mode, day: Int) -> Unit,
    onAddAndLogMemory: (name: String, day: Int) -> Unit,
    quickLogRequested: Boolean = false,
    onQuickLogClosed: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val c = RhythmDesign.colors
    val context = LocalContext.current
    val animationsOff = reduceMotion || areSystemAnimationsDisabled(context)

    var showQuickLog by rememberSaveable { mutableStateOf(false) }
    var showEaseBackIn by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(quickLogRequested) { if (quickLogRequested) showQuickLog = true }
    val closeQuickLog = {
        showQuickLog = false
        onQuickLogClosed()
    }

    val summaryText = if (plan.needCount > 0) {
        val verb = if (plan.needCount == 1) "needs" else "need"
        "${plan.needCount} $verb you · ${plan.calmCount} calm"
    } else {
        "All calm · ${plan.calmCount} fresh"
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(c.bg),
    ) {
        // Minimal matte top bar: pulse logo mark + "Rhythm" on left, "+" Quick Add on right
        TodayTopBar(onQuickAdd = { showQuickLog = true })
        HorizontalDivider(color = c.borderSubtle, thickness = 1.dp)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 18.dp,
                bottom = 32.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Greeting + honest live-count subtitle
            item(key = "greeting") {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = timeOfDayGreeting(),
                        style = MaterialTheme.typography.headlineMedium,
                        color = c.ink,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = formatShortDate(plan.today),
                            style = MaterialTheme.typography.bodyMedium,
                            color = c.ink2,
                        )
                        Text(
                            text = " · ",
                            style = MaterialTheme.typography.bodyMedium,
                            color = c.ink2,
                        )
                        Text(
                            text = summaryText,
                            style = MaterialTheme.typography.bodyMedium.tabular(),
                            color = c.ink2,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            // How much to show today, with the state meter it caps
            item(key = "room_capsule") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    StateMeter(plan)
                    RoomSegmentedCapsule(selected = plan.room, onSelect = onRoomChange)
                }
            }

            // Optional Ease-back-in banner after >=2 days without logs while something drifted
            if (plan.easeBackInSuggested && plan.driftingItems.isNotEmpty()) {
                item(key = "ease_back_in") {
                    EaseBackInBanner(
                        driftingCount = plan.driftingItems.size,
                        onPickTwo = { showEaseBackIn = true },
                        onSnoozeRest = {
                            val keep = plan.driftingItems.take(2).map { it.rhythm.id }.toSet()
                            onSnoozeDrifting(keep)
                        },
                    )
                }
            }

            // Matte hairline-bordered row cards
            items(plan.items, key = { it.rhythm.id }) { item ->
                TodayRowCard(
                    item = item,
                    modifier = if (animationsOff) Modifier else Modifier.animateItem(),
                    onDone = { mode -> onMarkDone(item.rhythm, mode) },
                    onSkip = { onSkip(item.rhythm) },
                )
            }

            // Waiting footer when room cap hides additional items
            if (plan.waitingCount > 0) {
                item(key = "waiting_footer") {
                    WaitingFooter(plan = plan, onShowAll = { onRoomChange(RoomSize.FULL) })
                }
            }

            // Calm empty state when nothing is left to show
            if (plan.items.isEmpty()) {
                item(key = "empty_state") {
                    RhythmHairlineCard(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 20.dp),
                    ) {
                        Text(
                            text = if (allActiveItems.isEmpty()) "Nothing to track yet" else "Nothing left for today",
                            style = MaterialTheme.typography.titleMedium,
                            color = c.ink,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = if (allActiveItems.isEmpty()) "Tap + to log something you did." else "Take the rest of today off.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = c.ink2,
                        )
                    }
                }
            }

            // Bottom matte hairline Insight card: learned offer when available, else honest live summary
            item(key = if (topOffer != null) "offer_${topOffer.rhythm.id}" else "insight_summary") {
                if (topOffer != null) {
                    LearnedOfferInsightCard(
                        offer = topOffer,
                        onTrack = { onAcceptOffer(topOffer) },
                        onNotNow = { onHideOffer(topOffer) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp),
                    )
                } else {
                    SummaryInsightCard(
                        plan = plan,
                        onClick = { showQuickLog = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp),
                    )
                }
            }
        }
    }

    if (showQuickLog) {
        QuickLogSheet(
            items = allActiveItems,
            today = plan.today,
            onDismiss = closeQuickLog,
            onLog = { rhythm, mode, day ->
                onQuickLog(rhythm, mode, day)
                closeQuickLog()
            },
            onCreateAndLogMemory = { name, day ->
                onAddAndLogMemory(name, day)
                closeQuickLog()
            },
        )
    }

    if (showEaseBackIn && plan.driftingItems.isNotEmpty()) {
        EaseBackInSheet(
            driftingItems = plan.driftingItems,
            onDismiss = { showEaseBackIn = false },
            onConfirm = { keepIds ->
                onSnoozeDrifting(keepIds)
                showEaseBackIn = false
            },
        )
    }
}

private fun timeOfDayGreeting(): String {
    val hour = LocalTime.now().hour
    return when {
        hour < 12 -> "Good morning"
        hour < 17 -> "Good afternoon"
        else -> "Good evening"
    }
}

@Composable
private fun TodayTopBar(
    onQuickAdd: () -> Unit,
) {
    val c = RhythmDesign.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(c.bg)
            .statusBarsPadding()
            .padding(start = 16.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            PulseLogoMark(size = 24.dp, tint = c.accent)
            Text(
                text = "Rhythm",
                style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp),
                color = c.ink,
            )
        }

        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .clickable(
                    role = Role.Button,
                    onClick = onQuickAdd,
                )
                .semantics {
                    contentDescription = "Quick log or add rhythm"
                    role = Role.Button
                },
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                modifier = Modifier.size(38.dp),
                shape = CircleShape,
                color = c.surfaceCard,
                border = BorderStroke(1.dp, c.border),
                tonalElevation = 0.dp,
                shadowElevation = 0.dp,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    PlusIcon(size = 18.dp, tint = c.ink)
                }
            }
        }
    }
}

@Composable
private fun RoomSegmentedCapsule(
    selected: RoomSize,
    onSelect: (RoomSize) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = RhythmDesign.colors
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = c.surfaceInset,
        border = BorderStroke(1.dp, c.border),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier.padding(3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            RoomSize.entries.forEach { size ->
                val isSelected = selected == size
                Box(
                    modifier = Modifier
                        .defaultMinSize(minWidth = 74.dp, minHeight = 40.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (isSelected) c.accentSoft else Color.Transparent)
                        .border(
                            width = if (isSelected) 1.dp else 0.dp,
                            color = if (isSelected) c.accent.copy(alpha = 0.30f) else Color.Transparent,
                            shape = RoundedCornerShape(999.dp),
                        )
                        .clickable(
                            role = Role.RadioButton,
                            onClick = { onSelect(size) },
                        )
                        .semantics {
                            this.selected = isSelected
                            this.role = Role.RadioButton
                        }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = size.label(),
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isSelected) c.tonalInk else c.ink2,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/** Slim calm / due / late bar. The counts are already in the line above, so it is decorative to TalkBack. */
@Composable
private fun StateMeter(plan: TodayPlan) {
    val c = RhythmDesign.colors
    val parts = listOf(
        plan.driftingCount to c.drift,
        plan.dueSoonCount to c.dueBar,
        plan.freshCount to c.accent,
    ).filter { it.first > 0 }
    if (parts.isEmpty()) return
    Row(
        modifier = Modifier.fillMaxWidth().height(6.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        parts.forEach { (count, color) ->
            Box(
                modifier = Modifier
                    .weight(count.toFloat())
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(color),
            )
        }
    }
}

/** Says honestly whether the hidden items can wait, and always offers a way to see them. */
@Composable
private fun WaitingFooter(plan: TodayPlan, onShowAll: () -> Unit) {
    val c = RhythmDesign.colors
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = if (plan.waitingDueCount > 0) {
                "${plan.waitingCount} more hidden, ${plan.waitingDueCount} due"
            } else {
                "${plan.waitingCount} more can wait until tomorrow"
            },
            style = MaterialTheme.typography.bodySmall.tabular(),
            color = if (plan.waitingDueCount > 0) c.dueText else c.ink2,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onShowAll, modifier = Modifier.heightIn(min = 48.dp)) {
            Text("Show all", style = MaterialTheme.typography.labelLarge, color = c.accent)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TodayRowCard(
    item: TodayItem,
    onDone: (Mode) -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = RhythmDesign.colors
    // Saved on the first tap; the list then animates the row away. Guards against double taps only.
    var committed by remember(item.rhythm.id, item.recentLogDaysAgo) { mutableStateOf(false) }
    val triggerDone: (Mode) -> Unit = { mode ->
        if (!committed) {
            committed = true
            onDone(mode)
        }
    }

    // The swipe state is saved with the list, so a row that returns (Undo, or tomorrow) comes back
    // already swiped away. Settle it before listening, or it would skip itself again.
    val dismissState = rememberSwipeToDismissBoxState()
    var listening by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        dismissState.snapTo(SwipeToDismissBoxValue.Settled)
        listening = true
    }
    LaunchedEffect(dismissState.currentValue, listening) {
        if (listening && dismissState.currentValue != SwipeToDismissBoxValue.Settled) onSkip()
    }

    Box(modifier = modifier) {
        SwipeToDismissBox(
            state = dismissState,
            modifier = Modifier.clip(RoundedCornerShape(16.dp)),
            backgroundContent = {
                val bg = if (dismissState.targetValue != SwipeToDismissBoxValue.Settled) c.soft else c.bg
                val align = if (dismissState.dismissDirection == SwipeToDismissBoxValue.StartToEnd) {
                    Alignment.CenterStart
                } else {
                    Alignment.CenterEnd
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(bg)
                        .padding(horizontal = 20.dp),
                    contentAlignment = align,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SkipIcon(tint = c.ink2, size = 18.dp)
                        Text(
                            text = "Skip until tomorrow",
                            style = MaterialTheme.typography.labelLarge,
                            color = c.ink2,
                        )
                    }
                }
            },
        ) {
            RhythmHairlineCard(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    RhythmIconTile(
                        name = item.rhythm.name,
                        kind = item.rhythm.kind,
                        freshness = item.freshness,
                        iconHint = item.rhythm.icon,
                        size = 44.dp,
                        cornerRadius = 12.dp,
                    )

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .semantics(mergeDescendants = true) {
                                // Swiping is not available to TalkBack or switch users.
                                customActions = listOf(
                                    CustomAccessibilityAction("Skip until tomorrow") {
                                        onSkip()
                                        true
                                    },
                                )
                            },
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
                            text = buildStatusAnnotatedString(item.statusLabel, item.freshness, c),
                            style = MaterialTheme.typography.bodySmall.tabular(),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val tinyText = item.rhythm.tiny
                        if (!tinyText.isNullOrBlank()) {
                            RhythmTinyPill(
                                onClick = { if (!committed) triggerDone(Mode.TINY) },
                                label = "Tiny",
                                contentDescription = "Tiny: $tinyText for ${item.rhythm.name}",
                                modifier = Modifier.alpha(if (committed) 0.45f else 1f),
                            )
                        }

                        RhythmCheckCircle(
                            checked = committed || item.freshness == Freshness.DONE,
                            onClick = { triggerDone(Mode.FULL) },
                            contentDescription = "Mark ${item.rhythm.name} done",
                            enabled = !committed,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Applies warm muted amber/coral urgency color ONLY to the overdue / due-today state segment
 * while keeping cadence context calm in secondary ink.
 */
@Composable
private fun buildStatusAnnotatedString(
    statusLabel: String,
    freshness: Freshness,
    c: RhythmColors,
): AnnotatedString {
    val isUrgent = freshness == Freshness.DRIFTING ||
        freshness == Freshness.DUE_TODAY ||
        freshness == Freshness.DUE_SOON
    if (!isUrgent) {
        return buildAnnotatedString {
            withStyle(SpanStyle(color = c.ink2)) { append(statusLabel) }
        }
    }
    val urgentColor = stateColor(freshness)
    val sepIndex = statusLabel.indexOf(" · ")
    return if (sepIndex >= 0) {
        val prefix = statusLabel.substring(0, sepIndex + 3)
        val suffix = statusLabel.substring(sepIndex + 3)
        buildAnnotatedString {
            withStyle(SpanStyle(color = c.ink2)) { append(prefix) }
            withStyle(SpanStyle(color = urgentColor, fontWeight = FontWeight.SemiBold)) { append(suffix) }
        }
    } else {
        buildAnnotatedString {
            withStyle(SpanStyle(color = urgentColor, fontWeight = FontWeight.SemiBold)) { append(statusLabel) }
        }
    }
}

@Composable
private fun LearnedOfferInsightCard(
    offer: Offer,
    onTrack: () -> Unit,
    onNotNow: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = RhythmDesign.colors
    RhythmHairlineCard(
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier.padding(top = 2.dp),
                contentAlignment = Alignment.Center,
            ) {
                TrendUpIcon(size = 20.dp, tint = c.dueText)
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "Insight",
                    style = MaterialTheme.typography.labelMedium,
                    color = c.dueText,
                )
                Text(
                    text = offer.message,
                    style = MaterialTheme.typography.titleSmall.tabular(),
                    color = c.ink,
                )
                Text(
                    text = "Learned from your last ${offer.sampleLogCount} logs. Track it?",
                    style = MaterialTheme.typography.bodySmall.tabular(),
                    color = c.ink2,
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onTrack,
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = c.accent,
                            contentColor = c.accentInk,
                        ),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text("Track it", style = MaterialTheme.typography.labelLarge)
                    }
                    TextButton(
                        onClick = onNotNow,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text("Not now", style = MaterialTheme.typography.labelLarge, color = c.ink2)
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryInsightCard(
    plan: TodayPlan,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = RhythmDesign.colors
    val total = plan.calmCount + plan.needCount
    val labelTint = if (plan.needCount > 0) c.dueText else c.accent
    val copy = when {
        total == 0 -> "Log anything once to start learning your natural pace."
        plan.driftingCount > 0 -> {
            val noun = if (plan.driftingCount == 1) "rhythm is" else "rhythms are"
            "${plan.driftingCount} $noun past due. Start with the smallest one."
        }
        plan.dueSoonCount > 0 -> {
            val noun = if (plan.dueSoonCount == 1) "rhythm is" else "rhythms are"
            "${plan.dueSoonCount} $noun coming up. ${plan.calmCount} holding steady."
        }
        else -> {
            val noun = if (total == 1) "rhythm is" else "rhythms are"
            "All $total active $noun steady right now."
        }
    }

    RhythmHairlineCard(
        modifier = modifier,
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TrendUpIcon(size = 20.dp, tint = labelTint)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "Insight",
                    style = MaterialTheme.typography.labelMedium,
                    color = labelTint,
                )
                Text(
                    text = copy,
                    style = MaterialTheme.typography.bodySmall.tabular(),
                    color = c.ink2,
                )
            }
            ChevronRightIcon(size = 18.dp, tint = c.ink2)
        }
    }
}

@Composable
private fun EaseBackInBanner(
    driftingCount: Int,
    onPickTwo: () -> Unit,
    onSnoozeRest: () -> Unit,
) {
    val c = RhythmDesign.colors
    RhythmHairlineCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = c.soft,
        borderColor = c.border,
        contentPadding = PaddingValues(16.dp),
    ) {
        Text(
            text = "Welcome back — $driftingCount drifted",
            style = MaterialTheme.typography.titleSmall.tabular(),
            color = c.ink,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = "No need to catch up on everything at once.",
            style = MaterialTheme.typography.bodySmall,
            color = c.ink2,
        )
        Spacer(Modifier.height(10.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilledTonalButton(
                onClick = onPickTwo,
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = c.accentSoft,
                    contentColor = c.tonalInk,
                ),
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text("Pick 2 to reset", style = MaterialTheme.typography.labelLarge)
            }
            TextButton(
                onClick = onSnoozeRest,
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text("Snooze rest 3d", style = MaterialTheme.typography.labelLarge, color = c.tinyAction)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EaseBackInSheet(
    driftingItems: List<TodayItem>,
    onDismiss: () -> Unit,
    onConfirm: (keepIds: Set<String>) -> Unit,
) {
    val c = RhythmDesign.colors
    val chosen = remember {
        mutableStateListOf<String>().apply {
            driftingItems.take(2).forEach { add(it.rhythm.id) }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        containerColor = c.surfaceCard,
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
            Text(
                text = "Pick 2 to reset today",
                style = MaterialTheme.typography.titleLarge,
                color = c.ink,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
            Text(
                text = "The rest will pause quietly for 3 days.",
                style = MaterialTheme.typography.bodySmall,
                color = c.ink2,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            )
            Spacer(Modifier.height(8.dp))
            driftingItems.forEach { item ->
                val isChecked = item.rhythm.id in chosen
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            if (isChecked) {
                                chosen.remove(item.rhythm.id)
                            } else if (chosen.size < 2) {
                                chosen.add(item.rhythm.id)
                            }
                        }
                        .heightIn(min = 60.dp)
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Checkbox(
                        checked = isChecked,
                        onCheckedChange = {
                            if (isChecked) {
                                chosen.remove(item.rhythm.id)
                            } else if (chosen.size < 2) {
                                chosen.add(item.rhythm.id)
                            }
                        },
                        colors = CheckboxDefaults.colors(
                            checkedColor = c.accent,
                            checkmarkColor = c.accentInk,
                            uncheckedColor = c.checkRing,
                        ),
                    )
                    RhythmIconTile(
                        name = item.rhythm.name,
                        kind = item.rhythm.kind,
                        freshness = item.freshness,
                        iconHint = item.rhythm.icon,
                        size = 38.dp,
                        cornerRadius = 10.dp,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.rhythm.name, style = MaterialTheme.typography.titleMedium, color = c.ink)
                        Text(
                            text = buildStatusAnnotatedString(item.statusLabel, item.freshness, c),
                            style = MaterialTheme.typography.bodySmall.tabular(),
                        )
                    }
                }
                HorizontalDivider(color = c.borderSubtle, modifier = Modifier.padding(horizontal = 20.dp))
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            ) {
                TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Cancel", color = c.ink2)
                }
                Button(
                    onClick = { onConfirm(chosen.toSet()) },
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = c.accent,
                        contentColor = c.accentInk,
                    ),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text("Snooze the rest", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuickLogSheet(
    items: List<TodayItem>,
    today: Int,
    onDismiss: () -> Unit,
    onLog: (Rhythm, Mode, day: Int) -> Unit,
    onCreateAndLogMemory: (String, day: Int) -> Unit,
) {
    val c = RhythmDesign.colors
    var query by rememberSaveable { mutableStateOf("") }
    var day by rememberSaveable { mutableIntStateOf(today) }
    val trimmed = query.trim()
    val filtered = remember(items, trimmed) {
        if (trimmed.isEmpty()) items.sortedBy { it.rhythm.name.lowercase() }
        else items.filter { it.rhythm.name.contains(trimmed, ignoreCase = true) }
    }
    val exactMatch = items.any { it.rhythm.name.equals(trimmed, ignoreCase = true) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        containerColor = c.surfaceCard,
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
            Text(
                text = "Log anything",
                style = MaterialTheme.typography.titleLarge,
                color = c.ink,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
            Text(
                text = "Log something you did today or earlier.",
                style = MaterialTheme.typography.bodySmall,
                color = c.ink2,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp),
            )
            PastDayChips(
                today = today,
                selected = day,
                onSelect = { day = it },
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
            )
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search or type e.g. Haircut", color = c.ink2) },
                leadingIcon = { SearchIcon(tint = c.ink2, size = 18.dp) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = c.surfaceInset,
                    unfocusedContainerColor = c.surfaceInset,
                    focusedBorderColor = c.accent,
                    unfocusedBorderColor = c.border,
                    focusedTextColor = c.ink,
                    unfocusedTextColor = c.ink,
                    cursorColor = c.accent,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
            )
            Spacer(Modifier.height(8.dp))

            if (trimmed.isNotEmpty() && !exactMatch) {
                RhythmHairlineCard(
                    onClick = { onCreateAndLogMemory(trimmed, day) },
                    containerColor = c.accentSoft,
                    borderColor = c.accent.copy(alpha = 0.28f),
                    cornerRadius = 12.dp,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 6.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 40.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (day == today) "Log \"$trimmed\" today" else "Log \"$trimmed\" on ${formatShortDate(day)}",
                                style = MaterialTheme.typography.titleMedium,
                                color = c.tonalInk,
                            )
                            Text(
                                text = "Saves as a memory log — learns a rhythm if repeated",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.tonalInk,
                            )
                        }
                        PlusIcon(tint = c.tonalInk, size = 20.dp)
                    }
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false),
            ) {
                items(filtered, key = { it.rhythm.id }) { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 20.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        RhythmIconTile(
                            name = item.rhythm.name,
                            kind = item.rhythm.kind,
                            freshness = item.freshness,
                            iconHint = item.rhythm.icon,
                            size = 38.dp,
                            cornerRadius = 10.dp,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.rhythm.name,
                                style = MaterialTheme.typography.titleMedium,
                                color = c.ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val label = when (item.rhythm.kind) {
                                Kind.JUST_LOG -> "Memory · ${item.statusLabel}"
                                else -> item.statusLabel
                            }
                            Text(
                                text = buildStatusAnnotatedString(label, item.freshness, c),
                                style = MaterialTheme.typography.bodySmall.tabular(),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (!item.rhythm.tiny.isNullOrBlank()) {
                                RhythmTinyPill(
                                    onClick = { onLog(item.rhythm, Mode.TINY, day) },
                                    label = "Tiny",
                                    contentDescription = "Tiny: ${item.rhythm.tiny} for ${item.rhythm.name}",
                                )
                            }
                            RhythmCheckCircle(
                                checked = item.freshness == Freshness.DONE,
                                onClick = { onLog(item.rhythm, Mode.FULL, day) },
                                contentDescription = "Log ${item.rhythm.name} done",
                            )
                        }
                    }
                    HorizontalDivider(color = c.borderSubtle, modifier = Modifier.padding(horizontal = 20.dp))
                }
            }
        }
    }
}
