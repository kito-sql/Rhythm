package com.rhythm.app.ui

import android.nfc.NfcAdapter
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rhythm.app.ui.components.CheckIcon
import com.rhythm.app.ui.components.CloseIcon
import com.rhythm.app.ui.components.MinusIcon
import com.rhythm.app.ui.components.NfcTagIcon
import com.rhythm.app.ui.components.PastDayPickerDialog
import com.rhythm.app.ui.components.PlusIcon
import com.rhythm.app.ui.components.RhythmHairlineCard
import com.rhythm.app.ui.components.RhythmIconTile
import com.rhythm.app.ui.components.RhythmStrip
import com.rhythm.app.ui.components.SearchIcon
import com.rhythm.app.ui.components.formatLogDate
import com.rhythm.app.ui.components.formatShortDate
import com.rhythm.app.ui.components.resolveRhythmIcon
import com.rhythm.app.ui.components.rhythmIcons
import com.rhythm.app.ui.theme.RhythmDesign
import com.rhythm.app.ui.theme.tabular
import com.rhythm.core.Freshness
import com.rhythm.core.Kind
import com.rhythm.core.Log
import com.rhythm.core.Mode
import com.rhythm.core.Rhythm
import com.rhythm.core.Source
import com.rhythm.core.TodayItem

private enum class RhythmFilter(val label: String) {
    ALL("All"),
    SCHEDULED("Scheduled"),
    MEMORY("Memory"),
    PAUSED("Paused"),
    ARCHIVED("Archived"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RhythmsScreen(
    scheduledItems: List<TodayItem>,
    memoryItems: List<TodayItem>,
    pausedItems: List<TodayItem>,
    archived: List<ArchivedRhythm>,
    logs: List<Log>,
    today: Int,
    writingTagFor: Rhythm?,
    nfcWriteStatus: NfcWriteStatus,
    onAddRhythm: (RhythmDraft) -> Unit,
    onUpdateRhythm: (Rhythm) -> Unit,
    onPauseRhythm: (Rhythm, untilDay: Int?) -> Unit,
    onSetArchived: (Rhythm, Boolean) -> Unit,
    onDeleteRhythm: (Rhythm) -> Unit,
    onDeleteLog: (Log) -> Unit,
    onAddPastLog: (Rhythm, day: Int) -> Unit,
    onSetNote: (Log, String) -> Unit,
    onStartNfcWrite: (Rhythm) -> Unit,
    onCancelNfcWrite: () -> Unit,
    onClearTagBadge: (Rhythm) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = RhythmDesign.colors
    val context = LocalContext.current
    var editingRhythmId by rememberSaveable { mutableStateOf<String?>(null) }
    var deletingArchived by remember { mutableStateOf<Rhythm?>(null) }
    var showCreateSheet by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var activeFilter by rememberSaveable { mutableStateOf(RhythmFilter.ALL) }

    val allRhythms = remember(scheduledItems, memoryItems, pausedItems) {
        (scheduledItems + memoryItems + pausedItems).map { it.rhythm }
    }
    val editingRhythm = editingRhythmId?.let { id -> allRhythms.firstOrNull { it.id == id } }

    val normalizedQuery = searchQuery.trim()
    val filteredScheduled = remember(scheduledItems, normalizedQuery, activeFilter) {
        if (activeFilter != RhythmFilter.ALL && activeFilter != RhythmFilter.SCHEDULED) {
            emptyList()
        } else {
            scheduledItems.filter { matchesQuery(it.rhythm, normalizedQuery) }
        }
    }
    val filteredMemory = remember(memoryItems, normalizedQuery, activeFilter) {
        if (activeFilter != RhythmFilter.ALL && activeFilter != RhythmFilter.MEMORY) {
            emptyList()
        } else {
            memoryItems.filter { matchesQuery(it.rhythm, normalizedQuery) }
        }
    }
    val filteredPaused = remember(pausedItems, normalizedQuery, activeFilter) {
        if (activeFilter != RhythmFilter.ALL && activeFilter != RhythmFilter.PAUSED) {
            emptyList()
        } else {
            pausedItems.filter { matchesQuery(it.rhythm, normalizedQuery) }
        }
    }

    // Archived rhythms stay out of "All", but a search or their own filter finds them.
    val filteredArchived = remember(archived, normalizedQuery, activeFilter) {
        if (activeFilter == RhythmFilter.ARCHIVED || (activeFilter == RhythmFilter.ALL && normalizedQuery.isNotEmpty())) {
            archived.filter { matchesQuery(it.rhythm, normalizedQuery) }
        } else {
            emptyList()
        }
    }

    val activeCount = scheduledItems.size + memoryItems.size
    val totalCount = activeCount + pausedItems.size
    val subtitle = if (pausedItems.isEmpty()) {
        "$activeCount active"
    } else {
        "$activeCount active · ${pausedItems.size} paused"
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(c.bg),
    ) {
        // Matte header with + Add pill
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
                    text = "Rhythms",
                    style = MaterialTheme.typography.headlineLarge,
                    color = c.ink,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium.tabular(),
                    color = c.ink2,
                )
            }
            Button(
                onClick = { showCreateSheet = true },
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = c.accent,
                    contentColor = c.accentInk,
                ),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .semantics { contentDescription = "Add rhythm" },
            ) {
                PlusIcon(tint = c.accentInk, size = 16.dp)
                Spacer(Modifier.width(6.dp))
                Text("Add", style = MaterialTheme.typography.labelLarge)
            }
        }

        // Search input
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = {
                Text(
                    text = "Search rhythms",
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.ink2,
                )
            },
            leadingIcon = { SearchIcon(tint = c.ink2, size = 18.dp) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(
                        onClick = { searchQuery = "" },
                        modifier = Modifier.semantics { contentDescription = "Clear search" },
                    ) {
                        CloseIcon(tint = c.ink2, size = 18.dp)
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = c.surfaceCard,
                unfocusedContainerColor = c.surfaceCard,
                focusedBorderColor = c.accent,
                unfocusedBorderColor = c.border,
                focusedTextColor = c.ink,
                unfocusedTextColor = c.ink,
                cursorColor = c.accent,
                focusedLeadingIconColor = c.accent,
                unfocusedLeadingIconColor = c.ink2,
            ),
            textStyle = MaterialTheme.typography.bodyMedium,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
        )

        // Filter pills
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp, bottom = 4.dp),
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val filters = listOf(
                RhythmFilter.ALL to totalCount,
                RhythmFilter.SCHEDULED to scheduledItems.size,
                RhythmFilter.MEMORY to memoryItems.size,
                RhythmFilter.PAUSED to pausedItems.size,
                RhythmFilter.ARCHIVED to archived.size,
            )
            items(filters, key = { it.first.name }) { (filter, count) ->
                FilterPill(
                    label = if (count > 0) "${filter.label} $count" else filter.label,
                    selected = activeFilter == filter,
                    onClick = { activeFilter = filter },
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val hasAnyRhythm = totalCount > 0 || archived.isNotEmpty()
            val hasVisibleMatch =
                filteredScheduled.isNotEmpty() || filteredMemory.isNotEmpty() ||
                    filteredPaused.isNotEmpty() || filteredArchived.isNotEmpty()

            if (!hasAnyRhythm) {
                item(key = "empty_all") {
                    RhythmHairlineCard(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(20.dp),
                    ) {
                        Text(
                            text = "No rhythms yet",
                            style = MaterialTheme.typography.titleMedium,
                            color = c.ink,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Tap Add to track something that repeats every few days, a few times a week, or just remember when you last did it.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = c.ink2,
                        )
                    }
                }
            } else if (!hasVisibleMatch) {
                item(key = "empty_filtered") {
                    RhythmHairlineCard(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(20.dp),
                    ) {
                        Text(
                            text = if (normalizedQuery.isNotEmpty()) {
                                "No matches for \"$normalizedQuery\""
                            } else {
                                "Nothing in ${activeFilter.label.lowercase()}"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = c.ink,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Try another filter or clear your search.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = c.ink2,
                        )
                        Spacer(Modifier.height(10.dp))
                        TextButton(
                            onClick = {
                                searchQuery = ""
                                activeFilter = RhythmFilter.ALL
                            },
                            contentPadding = PaddingValues(horizontal = 0.dp),
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text("Show all rhythms", color = c.accent, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }

            if (filteredScheduled.isNotEmpty()) {
                item(key = "hdr_scheduled") {
                    SectionLabel("Scheduled", count = filteredScheduled.size)
                }
                items(filteredScheduled, key = { it.rhythm.id }) { item ->
                    LibraryRow(item = item, today = today, onClick = { editingRhythmId = item.rhythm.id })
                }
            }

            if (filteredMemory.isNotEmpty()) {
                item(key = "hdr_memory") {
                    SectionLabel("Memory log", count = filteredMemory.size, topPadding = 8.dp)
                }
                items(filteredMemory, key = { it.rhythm.id }) { item ->
                    LibraryRow(item = item, today = today, onClick = { editingRhythmId = item.rhythm.id })
                }
            }

            if (filteredPaused.isNotEmpty()) {
                item(key = "hdr_paused") {
                    SectionLabel("Paused", count = filteredPaused.size, topPadding = 8.dp)
                }
                items(filteredPaused, key = { it.rhythm.id }) { item ->
                    LibraryRow(
                        item = item,
                        today = today,
                        isPaused = true,
                        onClick = { editingRhythmId = item.rhythm.id },
                    )
                }
            }

            if (filteredArchived.isNotEmpty()) {
                item(key = "hdr_archived") {
                    SectionLabel("Archived", count = filteredArchived.size, topPadding = 8.dp)
                }
                items(filteredArchived, key = { it.rhythm.id }) { entry ->
                    ArchivedRow(
                        entry = entry,
                        onRestore = { onSetArchived(entry.rhythm, false) },
                        onDelete = { deletingArchived = entry.rhythm },
                    )
                }
            }
        }
    }

    if (showCreateSheet) {
        RhythmEditSheet(
            initial = null,
            recentLogs = emptyList(),
            today = today,
            onDismiss = { showCreateSheet = false },
            onSave = { draft ->
                onAddRhythm(draft)
                showCreateSheet = false
            },
            onPause = { },
            onArchive = { },
            onDelete = { },
            onDeleteLog = { },
            onAddPastLog = { },
            onSetNote = { _, _ -> },
            onWriteNfc = { },
            onClearTag = { },
        )
    }

    editingRhythm?.let { target ->
        val rLogs = remember(logs, target.id) {
            logs.filter { it.rhythmId == target.id }
                .sortedWith(compareByDescending<Log> { it.day }.thenByDescending { it.at })
                .take(12)
        }
        RhythmEditSheet(
            initial = target,
            recentLogs = rLogs,
            today = today,
            onDismiss = { editingRhythmId = null },
            onSave = { draft ->
                onUpdateRhythm(draft.applyTo(target))
                editingRhythmId = null
            },
            onPause = { untilDay ->
                onPauseRhythm(target, untilDay)
                editingRhythmId = null
            },
            onArchive = {
                onSetArchived(target, true)
                editingRhythmId = null
            },
            onDelete = {
                onDeleteRhythm(target)
                editingRhythmId = null
            },
            onDeleteLog = onDeleteLog,
            onAddPastLog = { day -> onAddPastLog(target, day) },
            onSetNote = onSetNote,
            onWriteNfc = {
                val adapter = NfcAdapter.getDefaultAdapter(context)
                if (adapter == null) {
                    onShowMessage("This phone doesn't have NFC — use the widget instead")
                } else if (!adapter.isEnabled) {
                    onShowMessage("Turn on NFC in phone settings to write a sticker")
                } else {
                    onStartNfcWrite(target)
                }
            },
            onClearTag = {
                onClearTagBadge(target)
            },
        )
    }

    deletingArchived?.let { rhythm ->
        DeleteRhythmDialog(
            name = rhythm.name,
            text = "This removes the rhythm and all of its log history. It can't be undone.",
            onDismiss = { deletingArchived = null },
            onConfirm = {
                deletingArchived = null
                onDeleteRhythm(rhythm)
            },
        )
    }

    if (writingTagFor != null) {
        WriteNfcSheet(
            rhythm = writingTagFor,
            status = nfcWriteStatus,
            onDismiss = onCancelNfcWrite,
        )
    }
}

private fun matchesQuery(rhythm: Rhythm, query: String): Boolean {
    if (query.isEmpty()) return true
    return rhythm.name.contains(query, ignoreCase = true) ||
        rhythm.tiny?.contains(query, ignoreCase = true) == true
}

@Composable
private fun FilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val c = RhythmDesign.colors
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = false, radius = 28.dp),
                role = Role.Tab,
                onClick = onClick,
            )
            .semantics {
                this.selected = selected
                this.role = Role.Tab
            },
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = if (selected) c.accentSoft else c.surfaceCard,
            border = BorderStroke(1.dp, if (selected) c.accent.copy(alpha = 0.45f) else c.border),
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.tabular(),
                color = if (selected) c.tonalInk else c.ink2,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
            )
        }
    }
}

@Composable
private fun SectionLabel(
    text: String,
    count: Int,
    topPadding: androidx.compose.ui.unit.Dp = 2.dp,
) {
    val c = RhythmDesign.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = topPadding, bottom = 2.dp, start = 2.dp, end = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleSmall,
            color = c.ink2,
        )
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.labelSmall.tabular(),
            color = c.ink2,
        )
    }
}

@Composable
private fun LibraryRow(
    item: TodayItem,
    today: Int,
    isPaused: Boolean = false,
    onClick: () -> Unit,
) {
    val c = RhythmDesign.colors
    val subtitleText = when {
        isPaused && item.rhythm.pausedUntil != null -> {
            val u = item.rhythm.pausedUntil!!
            if (u == today) "Paused through today" else "Paused until ${formatShortDate(u)}"
        }
        isPaused -> "Paused"
        else -> item.statusLabel
    }

    val statusTint = urgencyStatusColor(freshness = item.freshness, isPaused = isPaused)

    RhythmHairlineCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick,
        containerColor = c.surfaceCard,
        borderColor = c.border,
        cornerRadius = 16.dp,
        contentPadding = PaddingValues(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            RhythmIconTile(
                name = item.rhythm.name,
                kind = item.rhythm.kind,
                freshness = if (isPaused) null else item.freshness,
                iconHint = item.rhythm.icon,
                size = 44.dp,
                cornerRadius = 12.dp,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = item.rhythm.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (isPaused) c.ink2 else c.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitleText,
                    style = MaterialTheme.typography.bodySmall.tabular(),
                    color = statusTint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (item.rhythm.hasTag) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = c.accentSoft,
                    border = BorderStroke(1.dp, c.accent.copy(alpha = 0.25f)),
                ) {
                    Row(
                        modifier = Modifier
                            .padding(horizontal = 9.dp, vertical = 4.dp)
                            .semantics { contentDescription = "Has NFC tag" },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        NfcTagIcon(tint = c.tonalInk, size = 12.dp)
                        Text(
                            text = "Tag",
                            style = MaterialTheme.typography.labelSmall,
                            color = c.tonalInk,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        RhythmStrip(item = item, surfaceColor = c.surfaceCard)
    }
}

@Composable
private fun urgencyStatusColor(freshness: Freshness, isPaused: Boolean): Color {
    val c = RhythmDesign.colors
    if (isPaused) return c.ink2
    return when (freshness) {
        Freshness.DRIFTING -> c.driftText
        Freshness.DUE_TODAY, Freshness.DUE_SOON -> c.dueText
        Freshness.FRESH, Freshness.ON_TRACK, Freshness.DONE, Freshness.JUST_LOG -> c.ink2
    }
}

@Composable
private fun <T> SegmentedPillSelector(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = RhythmDesign.colors
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(999.dp),
        color = c.surfaceInset,
        border = BorderStroke(1.dp, c.border),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            options.forEach { (value, label) ->
                val isSelected = value == selected
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 42.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (isSelected) c.accentSoft else Color.Transparent)
                        .clickable(
                            role = Role.RadioButton,
                            onClick = { onSelect(value) },
                        )
                        .semantics {
                            this.selected = isSelected
                            this.role = Role.RadioButton
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isSelected) c.tonalInk else c.ink2,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 6.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun RhythmEditSheet(
    initial: Rhythm?,
    recentLogs: List<Log>,
    today: Int,
    onDismiss: () -> Unit,
    onSave: (RhythmDraft) -> Unit,
    onPause: (untilDay: Int?) -> Unit,
    onArchive: () -> Unit,
    onDelete: () -> Unit,
    onDeleteLog: (Log) -> Unit,
    onAddPastLog: (day: Int) -> Unit,
    onSetNote: (Log, String) -> Unit,
    onWriteNfc: () -> Unit,
    onClearTag: () -> Unit,
) {
    val c = RhythmDesign.colors
    var name by rememberSaveable(initial?.id) { mutableStateOf(initial?.name ?: "") }
    var kind by rememberSaveable(initial?.id) { mutableStateOf(initial?.kind ?: Kind.EVERY_N_DAYS) }
    var everyDays by rememberSaveable(initial?.id) { mutableIntStateOf((initial?.everyDays ?: 7).coerceAtLeast(2)) }
    var perWeek by rememberSaveable(initial?.id) { mutableIntStateOf((initial?.perWeek ?: 3).coerceIn(1, 7)) }
    var tiny by rememberSaveable(initial?.id) { mutableStateOf(initial?.tiny ?: "") }
    var icon by rememberSaveable(initial?.id) { mutableStateOf(initial?.icon ?: "") }
    var showIcons by rememberSaveable { mutableStateOf(false) }
    var showPastDayPicker by rememberSaveable { mutableStateOf(false) }
    var notingLog by remember { mutableStateOf<Log?>(null) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = c.surfaceInset,
        unfocusedContainerColor = c.surfaceInset,
        focusedBorderColor = c.accent,
        unfocusedBorderColor = c.border,
        focusedTextColor = c.ink,
        unfocusedTextColor = c.ink,
        focusedLabelColor = c.accent,
        unfocusedLabelColor = c.ink2,
        cursorColor = c.accent,
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        containerColor = c.bg,
        tonalElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                RhythmIconTile(
                    name = name.ifBlank { initial?.name ?: "Rhythm" },
                    kind = kind,
                    iconHint = icon,
                    size = 42.dp,
                    cornerRadius = 12.dp,
                )
                Text(
                    text = if (initial == null) "New rhythm" else "Edit rhythm",
                    style = MaterialTheme.typography.titleLarge,
                    color = c.ink,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { showIcons = !showIcons }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(if (showIcons) "Hide icons" else "Change icon", color = c.accent)
                }
            }
            if (showIcons) {
                IconPicker(selected = icon, name = name, kind = kind, onSelect = { icon = it })
            }

            // Main form card
            RhythmHairlineCard(
                modifier = Modifier.fillMaxWidth(),
                containerColor = c.surfaceCard,
                borderColor = c.border,
                contentPadding = PaddingValues(16.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    placeholder = { Text("e.g. Wash sheets", color = c.ink2) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(Modifier.height(14.dp))
                Text("How it repeats", style = MaterialTheme.typography.titleSmall, color = c.ink2)
                Spacer(Modifier.height(8.dp))
                SegmentedPillSelector(
                    options = listOf(
                        Kind.EVERY_N_DAYS to "Every N days",
                        Kind.PER_WEEK to "Per week",
                        Kind.JUST_LOG to "Just log",
                    ),
                    selected = kind,
                    onSelect = { kind = it },
                )

                if (kind == Kind.EVERY_N_DAYS) {
                    Spacer(Modifier.height(14.dp))
                    HorizontalDivider(color = c.borderSubtle)
                    Spacer(Modifier.height(12.dp))
                    IntervalEditor(everyDays = everyDays, onChange = { everyDays = it })
                } else if (kind == Kind.PER_WEEK) {
                    Spacer(Modifier.height(14.dp))
                    HorizontalDivider(color = c.borderSubtle)
                    Spacer(Modifier.height(12.dp))
                    StepperRow(
                        label = "Weekly target",
                        valueText = "$perWeek× per week",
                        onDecrement = { if (perWeek > 1) perWeek -= 1 },
                        onIncrement = { if (perWeek < 7) perWeek += 1 },
                        decrementEnabled = perWeek > 1,
                    )
                }

                if (kind != Kind.JUST_LOG) {
                    Spacer(Modifier.height(14.dp))
                    OutlinedTextField(
                        value = tiny,
                        onValueChange = { tiny = it },
                        label = { Text("Tiny version (optional)") },
                        placeholder = { Text("e.g. 5 min round the block", color = c.ink2) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            // Primary Save button
            Button(
                onClick = {
                    val trimmed = name.trim()
                    if (trimmed.isNotEmpty()) {
                        onSave(RhythmDraft(trimmed, kind, everyDays, perWeek, tiny, icon))
                    }
                },
                enabled = name.trim().isNotEmpty(),
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = c.accent,
                    contentColor = c.accentInk,
                    disabledContainerColor = c.surfaceInset,
                    disabledContentColor = c.ink2,
                ),
                elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                Text(
                    if (initial == null) "Add rhythm" else "Save changes",
                    style = MaterialTheme.typography.labelLarge,
                )
            }

            if (initial != null) {
                // NFC sticker & Pause grouped card
                RhythmHairlineCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = c.surfaceCard,
                    borderColor = c.border,
                    contentPadding = PaddingValues(16.dp),
                ) {
                    Text("NFC sticker", style = MaterialTheme.typography.titleSmall, color = c.ink2)
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            onClick = onWriteNfc,
                            shape = RoundedCornerShape(999.dp),
                            color = c.accentSoft,
                            border = BorderStroke(1.dp, c.accent.copy(alpha = 0.25f)),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                            ) {
                                NfcTagIcon(tint = c.tonalInk, size = 16.dp)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = if (initial.hasTag) "Rewrite NFC tag" else "Write NFC tag",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = c.tonalInk,
                                )
                            }
                        }
                        if (initial.hasTag) {
                            TextButton(
                                onClick = onClearTag,
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text("Clear badge", color = c.ink2)
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    HorizontalDivider(color = c.borderSubtle)
                    Spacer(Modifier.height(14.dp))

                    Text("Pause", style = MaterialTheme.typography.titleSmall, color = c.ink2)
                    Spacer(Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (initial.isPausedOn(today)) {
                            Surface(
                                onClick = { onPause(null) },
                                shape = RoundedCornerShape(999.dp),
                                color = c.accentSoft,
                                border = BorderStroke(1.dp, c.accent.copy(alpha = 0.35f)),
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = "Resume now",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = c.tonalInk,
                                    )
                                }
                            }
                        } else {
                            PauseOptionPill(label = "Pause 3 days", onClick = { onPause(today + 2) })
                            PauseOptionPill(label = "Pause 7 days", onClick = { onPause(today + 6) })
                        }
                    }
                }

                // Recent log dates card
                RhythmHairlineCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = c.surfaceCard,
                    borderColor = c.border,
                    contentPadding = PaddingValues(16.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Recent logs",
                            style = MaterialTheme.typography.titleSmall,
                            color = c.ink2,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { showPastDayPicker = true }, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text("Add past log", color = c.accent)
                        }
                    }
                    if (recentLogs.isEmpty()) {
                        Text(
                            "No logs recorded yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.ink2,
                        )
                    } else {
                        recentLogs.forEachIndexed { index, log ->
                            val modeLabel = if (log.mode == Mode.TINY) "Tiny" else "Full"
                            val sourceLabel = when (log.source) {
                                Source.APP -> "App"
                                Source.WIDGET -> "Widget"
                                Source.TAG -> "NFC tag"
                                Source.TILE -> "Tile"
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${formatLogDate(log.day, today)} · $modeLabel · $sourceLabel",
                                        style = MaterialTheme.typography.bodyMedium.tabular(),
                                        color = c.ink,
                                    )
                                    log.note?.let {
                                        Text(it, style = MaterialTheme.typography.bodySmall, color = c.ink2)
                                    }
                                }
                                TextButton(
                                    onClick = { notingLog = log },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                ) {
                                    Text("Note", color = c.accent)
                                }
                                TextButton(
                                    onClick = { onDeleteLog(log) },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                ) {
                                    Text("Remove", color = c.driftText)
                                }
                            }
                            if (index < recentLogs.lastIndex) {
                                HorizontalDivider(color = c.borderSubtle)
                            }
                        }
                    }
                }

                // Archive / Delete card
                RhythmHairlineCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = c.surfaceCard,
                    borderColor = c.border,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TextButton(
                            onClick = onArchive,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp),
                        ) {
                            Text("Archive", color = c.ink2, style = MaterialTheme.typography.labelLarge)
                        }
                        TextButton(
                            onClick = { showDeleteConfirm = true },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp),
                        ) {
                            Text("Delete", color = c.driftText, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
    }

    if (showPastDayPicker) {
        PastDayPickerDialog(
            today = today,
            initial = today - 1,
            onDismiss = { showPastDayPicker = false },
            onPick = {
                showPastDayPicker = false
                onAddPastLog(it)
            },
        )
    }

    notingLog?.let { log ->
        NoteDialog(
            initial = log.note.orEmpty(),
            onDismiss = { notingLog = null },
            onSave = {
                notingLog = null
                onSetNote(log, it)
            },
        )
    }

    if (showDeleteConfirm && initial != null) {
        DeleteRhythmDialog(
            name = initial.name,
            text = "This removes the rhythm and all of its log history. Archive keeps history if you just want it hidden.",
            onDismiss = { showDeleteConfirm = false },
            onConfirm = {
                showDeleteConfirm = false
                onDelete()
            },
        )
    }
}

@Composable
private fun DeleteRhythmDialog(
    name: String,
    text: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val c = RhythmDesign.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(18.dp),
        containerColor = c.surfaceCard,
        tonalElevation = 0.dp,
        title = { Text("Delete $name?", color = c.ink) },
        text = { Text(text, color = c.ink2) },
        confirmButton = {
            TextButton(onClick = onConfirm, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Delete", color = c.driftText, style = MaterialTheme.typography.labelLarge)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Cancel", color = c.ink2, style = MaterialTheme.typography.labelLarge)
            }
        },
    )
}

@Composable
private fun NoteDialog(initial: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    val c = RhythmDesign.colors
    var text by rememberSaveable { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(18.dp),
        containerColor = c.surfaceCard,
        tonalElevation = 0.dp,
        title = { Text("Note", color = c.ink) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = { Text("e.g. used the new filter", color = c.ink2) },
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = { onSave(text) }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Save", color = c.accent)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Cancel", color = c.ink2)
            }
        },
    )
}

@Composable
private fun ArchivedRow(entry: ArchivedRhythm, onRestore: () -> Unit, onDelete: () -> Unit) {
    val c = RhythmDesign.colors
    RhythmHairlineCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.rhythm.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = c.ink2,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (entry.logCount == 1) "1 log kept" else "${entry.logCount} logs kept",
                    style = MaterialTheme.typography.bodySmall.tabular(),
                    color = c.ink2,
                )
            }
            TextButton(onClick = onRestore, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Restore", color = c.accent)
            }
            TextButton(onClick = onDelete, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Delete", color = c.driftText)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IconPicker(selected: String, name: String, kind: Kind, onSelect: (String) -> Unit) {
    val c = RhythmDesign.colors
    // Stored ids can be starter-pack aliases, so compare what is actually shown.
    val picked = if (selected.isEmpty()) null else resolveRhythmIcon(name, kind, selected).id
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilterPill(label = "Auto", selected = picked == null, onClick = { onSelect("") })
        rhythmIcons.forEach { option ->
            val isSelected = picked == option.id
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .border(2.dp, if (isSelected) c.accent else Color.Transparent, RoundedCornerShape(12.dp))
                    .clickable(role = Role.RadioButton) { onSelect(option.id) }
                    .semantics {
                        contentDescription = option.label
                        this.selected = isSelected
                    },
                contentAlignment = Alignment.Center,
            ) {
                RhythmIconTile(name = "", kind = kind, iconHint = option.id, size = 40.dp, cornerRadius = 10.dp)
            }
        }
    }
}

private val intervalPresets = listOf(
    3 to "3 days", 7 to "Week", 14 to "2 weeks", 30 to "Month",
    90 to "3 months", 180 to "6 months", 365 to "Year",
)

/** Presets for common intervals, a field for any number, and −/+ for fine tuning. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IntervalEditor(everyDays: Int, onChange: (Int) -> Unit) {
    val c = RhythmDesign.colors
    // Holds what is being typed, which may briefly be empty or out of range.
    var typed by remember { mutableStateOf(everyDays.toString()) }
    val set: (Int) -> Unit = {
        typed = it.toString()
        onChange(it)
    }
    Text("Repeat interval", style = MaterialTheme.typography.titleSmall, color = c.ink2)
    Spacer(Modifier.height(8.dp))
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = typed,
            onValueChange = { raw ->
                typed = raw.filter { it.isDigit() }.take(3)
                typed.toIntOrNull()?.takeIf { it >= MIN_INTERVAL }?.let(onChange)
            },
            label = { Text("Every (days)") },
            isError = (typed.toIntOrNull() ?: 0) < MIN_INTERVAL,
            supportingText = if ((typed.toIntOrNull() ?: 0) < MIN_INTERVAL) {
                { Text("At least 2. For daily, use 7× per week.") }
            } else {
                null
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.weight(1f),
        )
        StepButtons(
            onDecrement = { set((everyDays - 1).coerceAtLeast(MIN_INTERVAL)) },
            onIncrement = { set((everyDays + 1).coerceAtMost(999)) },
            decrementEnabled = everyDays > MIN_INTERVAL,
        )
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        intervalPresets.forEach { (days, label) ->
            FilterPill(label = label, selected = everyDays == days, onClick = { set(days) })
        }
    }
}

private const val MIN_INTERVAL = 2

@Composable
private fun PauseOptionPill(
    label: String,
    onClick: () -> Unit,
) {
    val c = RhythmDesign.colors
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        color = c.surfaceInset,
        border = BorderStroke(1.dp, c.border),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        modifier = Modifier.heightIn(min = 48.dp),
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(label, style = MaterialTheme.typography.labelLarge, color = c.ink)
        }
    }
}

@Composable
private fun StepperRow(
    label: String,
    valueText: String,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    decrementEnabled: Boolean,
) {
    val c = RhythmDesign.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.titleSmall, color = c.ink2)
            Text(valueText, style = MaterialTheme.typography.titleMedium.tabular(), color = c.ink)
        }
        StepButtons(onDecrement, onIncrement, decrementEnabled)
    }
}

@Composable
private fun StepButtons(onDecrement: () -> Unit, onIncrement: () -> Unit, decrementEnabled: Boolean) {
    val c = RhythmDesign.colors
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Surface(
            onClick = onDecrement,
            enabled = decrementEnabled,
            shape = CircleShape,
            color = c.surfaceInset,
            border = BorderStroke(1.dp, c.border),
            modifier = Modifier
                .size(48.dp)
                .semantics { contentDescription = "Decrease" },
        ) {
            Box(contentAlignment = Alignment.Center) {
                MinusIcon(tint = if (decrementEnabled) c.ink else c.ink2.copy(alpha = 0.4f), size = 20.dp)
            }
        }
        Surface(
            onClick = onIncrement,
            shape = CircleShape,
            color = c.accentSoft,
            border = BorderStroke(1.dp, c.accent.copy(alpha = 0.25f)),
            modifier = Modifier
                .size(48.dp)
                .semantics { contentDescription = "Increase" },
        ) {
            Box(contentAlignment = Alignment.Center) {
                PlusIcon(tint = c.tonalInk, size = 20.dp)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WriteNfcSheet(
    rhythm: Rhythm,
    status: NfcWriteStatus,
    onDismiss: () -> Unit,
) {
    val c = RhythmDesign.colors
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        containerColor = c.surfaceCard,
        tonalElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                shape = CircleShape,
                color = when (status) {
                    NfcWriteStatus.Success -> c.accent
                    is NfcWriteStatus.Error -> c.surfaceInset
                    else -> c.accentSoft
                },
                border = BorderStroke(
                    1.dp,
                    when (status) {
                        NfcWriteStatus.Success -> Color.Transparent
                        is NfcWriteStatus.Error -> c.driftText.copy(alpha = 0.4f)
                        else -> c.accent.copy(alpha = 0.35f)
                    },
                ),
                modifier = Modifier.size(84.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    when (status) {
                        NfcWriteStatus.Success -> CheckIcon(tint = c.accentInk, size = 34.dp)
                        is NfcWriteStatus.Error -> CloseIcon(tint = c.driftText, size = 34.dp)
                        else -> NfcTagIcon(tint = c.tonalInk, size = 34.dp)
                    }
                }
            }

            Text(
                text = when (status) {
                    NfcWriteStatus.Waiting -> "Hold phone near sticker"
                    NfcWriteStatus.Success -> "Sticker ready"
                    is NfcWriteStatus.Error -> "Write failed"
                    NfcWriteStatus.Idle -> "Ready to write"
                },
                style = MaterialTheme.typography.titleLarge,
                color = c.ink,
            )

            Text(
                text = when (status) {
                    NfcWriteStatus.Waiting -> "Writes \"${rhythm.name}\" (rhythm://log/...). Any future tap logs it without opening the app."
                    NfcWriteStatus.Success -> "Stick it on the thing — tap your unlocked phone on it to log ${rhythm.name}."
                    is NfcWriteStatus.Error -> status.message
                    NfcWriteStatus.Idle -> "Hold a writable NFC sticker against the back of your phone."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = if (status is NfcWriteStatus.Error) c.driftText else c.ink2,
            )

            Spacer(Modifier.height(4.dp))
            Button(
                onClick = onDismiss,
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (status == NfcWriteStatus.Success) c.accent else c.surfaceInset,
                    contentColor = if (status == NfcWriteStatus.Success) c.accentInk else c.ink,
                ),
                border = if (status == NfcWriteStatus.Success) null else BorderStroke(1.dp, c.border),
                elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
                modifier = Modifier
                    .widthIn(min = 148.dp)
                    .heightIn(min = 48.dp),
            ) {
                Text(
                    if (status == NfcWriteStatus.Success) "Done" else "Cancel",
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}
