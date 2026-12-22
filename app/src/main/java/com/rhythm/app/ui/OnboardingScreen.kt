package com.rhythm.app.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.rhythm.app.ui.components.PulseLogoMark
import com.rhythm.app.ui.components.ReminderTimePickerDialog
import com.rhythm.app.ui.components.RhythmHairlineCard
import com.rhythm.app.ui.components.RhythmIconTile
import com.rhythm.app.ui.components.SampleAnatomyStrip
import com.rhythm.app.ui.components.formatMinutesAsClock
import com.rhythm.app.ui.components.formatStarterCadence
import com.rhythm.app.ui.components.label
import com.rhythm.app.ui.theme.RhythmDesign
import com.rhythm.app.ui.theme.tabular
import com.rhythm.core.Freshness
import com.rhythm.core.Kind
import com.rhythm.core.SeedChoice
import com.rhythm.core.StarterItem
import com.rhythm.core.starterPacks

/**
 * <=30-second zero-login onboarding in matte charcoal-green + light mode card language:
 * Step 0: Welcome + crisp promise.
 * Step 1: 3 starter packs (*Home reset*, *Body basics*, *Adult admin*) with selectable items.
 * Step 2: "When did you last do this?" per chosen rhythm + daily reminder toggle/time.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingScreen(
    initialReminderOn: Boolean,
    initialReminderMinute: Int,
    onFinish: (items: List<Pair<StarterItem, SeedChoice>>, reminderOn: Boolean, reminderMinute: Int) -> Unit,
) {
    val c = RhythmDesign.colors
    val context = LocalContext.current
    val packs = remember { starterPacks() }
    val allItemsByKey = remember(packs) {
        packs.flatMap { pack -> pack.items.map { item -> "${pack.id}:${item.name}" to item } }.toMap()
    }

    var step by rememberSaveable { mutableIntStateOf(0) }
    val selectedKeys = rememberSaveable(saver = stateMapSaver()) {
        mutableStateMapOf<String, Boolean>().apply {
            // Two from each pack, so day one is fast without being heavy.
            packs.forEach { pack ->
                pack.items.take(2).forEach { item -> put("${pack.id}:${item.name}", true) }
            }
        }
    }
    val seedChoices = rememberSaveable(saver = stateMapSaver()) { mutableStateMapOf<String, SeedChoice>() }
    var reminderOn by rememberSaveable { mutableStateOf(initialReminderOn) }
    var reminderMinute by rememberSaveable { mutableIntStateOf(initialReminderMinute) }
    var showTimePicker by rememberSaveable { mutableStateOf(false) }
    var pendingFinishItems by remember { mutableStateOf<List<Pair<StarterItem, SeedChoice>>?>(null) }

    val hasNotificationPermission: () -> Boolean = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        reminderOn = granted
        val finishItems = pendingFinishItems
        if (finishItems != null) {
            pendingFinishItems = null
            onFinish(finishItems, granted, reminderMinute)
        }
    }

    val completeWithPermissionCheck: (List<Pair<StarterItem, SeedChoice>>) -> Unit = { items ->
        if (reminderOn && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission()) {
            pendingFinishItems = items
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            onFinish(items, reminderOn, reminderMinute)
        }
    }

    BackHandler(enabled = step > 0) { step -= 1 }

    val chosenItems = remember(selectedKeys.toMap()) {
        allItemsByKey.entries.filter { selectedKeys[it.key] == true }.map { it.key to it.value }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg),
    ) {
        // Matte canvas header matching the approved v2 design system
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(c.bg)
                .statusBarsPadding()
                .padding(horizontal = 20.dp, vertical = if (step == 1) 12.dp else 18.dp),
        ) {
            if (step == 0) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PulseLogoMark(size = 24.dp, tint = c.accent)
                    Text(
                        text = "Rhythm",
                        style = MaterialTheme.typography.titleMedium,
                        color = c.ink,
                    )
                }
                Spacer(Modifier.height(18.dp))
                Text(
                    text = "A habit app for the things that don't happen every day",
                    style = MaterialTheme.typography.headlineLarge,
                    color = c.ink,
                )
            } else if (step == 1) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    PulseLogoMark(size = 18.dp, tint = c.accent)
                    Text(
                        text = "Step 1 of 2",
                        style = MaterialTheme.typography.labelLarge.tabular(),
                        color = c.accent,
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Pick what to keep fresh",
                    style = MaterialTheme.typography.headlineLarge,
                    color = c.ink,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "Every row is editable later. You can also start empty.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.ink2,
                )
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PulseLogoMark(size = 20.dp, tint = c.accent)
                    Text(
                        text = "Step 2 of 2",
                        style = MaterialTheme.typography.labelLarge.tabular(),
                        color = c.accent,
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "When did you last do this?",
                    style = MaterialTheme.typography.headlineLarge,
                    color = c.ink,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Seeds freshness so day one feels honest.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.ink2,
                )
            }
        }
        if (step > 0) {
            HorizontalDivider(color = c.borderSubtle, thickness = 1.dp)
        }

        // Main body
        Box(modifier = Modifier.weight(1f)) {
            when (step) {
                0 -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Text(
                            text = "Most of life repeats every few days or a few times a week. Rhythm shows how fresh each thing is — never streaks, never guilt.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = c.ink2,
                        )

                        RhythmHairlineCard(
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(16.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                RhythmIconTile(
                                    name = "Wash sheets",
                                    kind = Kind.EVERY_N_DAYS,
                                    freshness = Freshness.DRIFTING,
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "Wash sheets",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = c.ink,
                                    )
                                    Text(
                                        text = "Every 14 days · 2 days late",
                                        style = MaterialTheme.typography.labelMedium.tabular(),
                                        color = c.driftText,
                                    )
                                }
                            }
                            Spacer(Modifier.height(14.dp))
                            SampleAnatomyStrip()
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("Past logs", style = MaterialTheme.typography.labelSmall, color = c.ink2)
                                Text("Due mark · today", style = MaterialTheme.typography.labelSmall, color = c.ink2)
                            }
                        }

                        RhythmHairlineCard(
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(0.dp),
                        ) {
                            PromiseLine(
                                title = "Freshness instead of streaks",
                                body = "Missing a day never wipes anything out.",
                            )
                            HorizontalDivider(color = c.borderSubtle, thickness = 1.dp)
                            PromiseLine(
                                title = "Tiny wins count",
                                body = "On low-energy days, do the 2-minute version.",
                            )
                            HorizontalDivider(color = c.borderSubtle, thickness = 1.dp)
                            PromiseLine(
                                title = "No account, no tracking",
                                body = "Your data lives on this phone, plus your own Android backup if you use one.",
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                }

                1 -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(packs, key = { it.id }) { pack ->
                            val packKeys = pack.items.map { "${pack.id}:${it.name}" }
                            val allSelected = packKeys.all { selectedKeys[it] == true }
                            RhythmHairlineCard(
                                modifier = Modifier.fillMaxWidth(),
                                contentPadding = PaddingValues(0.dp),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(c.surfaceInset)
                                        .padding(start = 14.dp, end = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(vertical = 4.dp)) {
                                        Text(
                                            text = pack.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = c.ink,
                                        )
                                        if (pack.description.isNotBlank()) {
                                            Text(
                                                text = pack.description,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = c.ink2,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                    TextButton(
                                        onClick = {
                                            val target = !allSelected
                                            packKeys.forEach { selectedKeys[it] = target }
                                        },
                                        modifier = Modifier.heightIn(min = 48.dp),
                                    ) {
                                        Text(
                                            text = if (allSelected) "Clear" else "Select all",
                                            color = c.tinyAction,
                                        )
                                    }
                                }
                                HorizontalDivider(color = c.border, thickness = 1.dp)

                                pack.items.forEachIndexed { index, item ->
                                    val key = "${pack.id}:${item.name}"
                                    val checked = selectedKeys[key] == true
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { selectedKeys[key] = !checked }
                                            .heightIn(min = 48.dp)
                                            .padding(start = 12.dp, end = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        RhythmIconTile(
                                            name = item.name,
                                            kind = item.kind,
                                            iconHint = item.icon,
                                            size = 32.dp,
                                            cornerRadius = 8.dp,
                                        )
                                        Text(
                                            text = item.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = c.ink,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Text(
                                            text = formatStarterCadence(item),
                                            style = MaterialTheme.typography.labelMedium.tabular(),
                                            color = c.ink2,
                                        )
                                        Checkbox(
                                            checked = checked,
                                            onCheckedChange = { selectedKeys[key] = it },
                                            colors = CheckboxDefaults.colors(
                                                checkedColor = c.accent,
                                                checkmarkColor = c.accentInk,
                                                uncheckedColor = c.checkRing,
                                            ),
                                        )
                                    }
                                    if (index < pack.items.lastIndex) {
                                        HorizontalDivider(color = c.borderSubtle, thickness = 1.dp)
                                    }
                                }
                            }
                        }
                        item { Spacer(Modifier.height(4.dp)) }
                    }
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        // Weekly targets start fresh each week, so only intervals need a starting point.
                        items(chosenItems.filter { it.second.kind == Kind.EVERY_N_DAYS }, key = { it.first }) { (key, item) ->
                            val selectedChoice = seedChoices[key] ?: SeedChoice.NOT_SURE
                            RhythmHairlineCard(
                                modifier = Modifier.fillMaxWidth(),
                                contentPadding = PaddingValues(16.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    RhythmIconTile(
                                        name = item.name,
                                        kind = item.kind,
                                        iconHint = item.icon,
                                        size = 38.dp,
                                        cornerRadius = 10.dp,
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = c.ink,
                                        )
                                        Text(
                                            text = formatStarterCadence(item),
                                            style = MaterialTheme.typography.labelMedium.tabular(),
                                            color = c.ink2,
                                        )
                                    }
                                }
                                Spacer(Modifier.height(10.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    SeedChoice.entries.forEach { choice ->
                                        val isSelected = selectedChoice == choice
                                        FilterChip(
                                            selected = isSelected,
                                            onClick = { seedChoices[key] = choice },
                                            label = { Text(choice.label()) },
                                            modifier = Modifier.heightIn(min = 48.dp),
                                            shape = RoundedCornerShape(24.dp),
                                            border = BorderStroke(
                                                width = 1.dp,
                                                color = if (isSelected) c.accent else c.border,
                                            ),
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = c.accentSoft,
                                                selectedLabelColor = c.tonalInk,
                                                containerColor = c.surfaceInset,
                                                labelColor = c.ink2,
                                            ),
                                        )
                                    }
                                }
                            }
                        }

                        item {
                            RhythmHairlineCard(
                                modifier = Modifier.fillMaxWidth(),
                                contentPadding = PaddingValues(16.dp),
                            ) {
                                Text(
                                    text = "Daily reminder",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = c.ink,
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "One calm nudge a day. Silent when everything is fresh.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.ink2,
                                )
                                Spacer(Modifier.height(12.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text(
                                            text = if (reminderOn) "At ${formatMinutesAsClock(context, reminderMinute)}" else "Off",
                                            style = MaterialTheme.typography.titleMedium.tabular(),
                                            color = c.ink,
                                        )
                                        if (reminderOn) {
                                            TextButton(
                                                onClick = { showTimePicker = true },
                                                modifier = Modifier.heightIn(min = 48.dp),
                                            ) {
                                                Text("Change time", color = c.tinyAction)
                                            }
                                        }
                                    }
                                    Switch(
                                        checked = reminderOn,
                                        onCheckedChange = { wantOn ->
                                            if (wantOn && !hasNotificationPermission()) {
                                                notificationPermissionLauncher.launch(
                                                    Manifest.permission.POST_NOTIFICATIONS,
                                                )
                                            } else {
                                                reminderOn = wantOn
                                            }
                                        },
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = c.accentInk,
                                            checkedTrackColor = c.accent,
                                            uncheckedThumbColor = c.ink2,
                                            uncheckedTrackColor = c.surfaceInset,
                                            uncheckedBorderColor = c.border,
                                        ),
                                    )
                                }
                            }
                        }
                        item { Spacer(Modifier.height(4.dp)) }
                    }
                }
            }
        }

        // Bottom action bar
        HorizontalDivider(color = c.border, thickness = 1.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(c.surfaceInset)
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            when (step) {
                0 -> {
                    TextButton(
                        onClick = { completeWithPermissionCheck(emptyList()) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text("Start empty", color = c.tinyAction)
                    }
                    Spacer(Modifier.weight(1f))
                    Button(
                        onClick = { step = 1 },
                        shape = RoundedCornerShape(24.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = c.accent,
                            contentColor = c.accentInk,
                        ),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text("Pick starter rhythms")
                    }
                }

                1 -> {
                    TextButton(
                        onClick = { completeWithPermissionCheck(emptyList()) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text("Start empty", color = c.ink2)
                    }
                    Spacer(Modifier.weight(1f))
                    Button(
                        onClick = {
                            if (chosenItems.isEmpty()) {
                                completeWithPermissionCheck(emptyList())
                            } else {
                                step = 2
                            }
                        },
                        shape = RoundedCornerShape(24.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = c.accent,
                            contentColor = c.accentInk,
                        ),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text(
                            text = if (chosenItems.isEmpty()) "Skip" else "Next (${chosenItems.size})",
                            style = MaterialTheme.typography.labelLarge.tabular(),
                        )
                    }
                }

                else -> {
                    TextButton(
                        onClick = { step = 1 },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text("Back", color = c.ink2)
                    }
                    Spacer(Modifier.weight(1f))
                    Button(
                        onClick = {
                            val pairs = chosenItems.map { (key, item) ->
                                item to (seedChoices[key] ?: SeedChoice.NOT_SURE)
                            }
                            completeWithPermissionCheck(pairs)
                        },
                        shape = RoundedCornerShape(24.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = c.accent,
                            contentColor = c.accentInk,
                        ),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text("Start Rhythm")
                    }
                }
            }
        }
    }

    if (showTimePicker) {
        ReminderTimePickerDialog(
            initialMinuteOfDay = reminderMinute,
            onDismiss = { showTimePicker = false },
            onConfirm = { newMinute ->
                reminderMinute = newMinute
                showTimePicker = false
            },
        )
    }
}

/** Survives rotation and process death, unlike a plain remembered map. */
private fun <V : Any> stateMapSaver(): Saver<SnapshotStateMap<String, V>, Any> = Saver(
    save = { map -> HashMap(map) },
    restore = { saved ->
        @Suppress("UNCHECKED_CAST")
        mutableStateMapOf<String, V>().apply { putAll(saved as Map<String, V>) }
    },
)

@Composable
private fun PromiseLine(title: String, body: String) {
    val c = RhythmDesign.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(text = title, style = MaterialTheme.typography.titleMedium, color = c.ink)
        Text(text = body, style = MaterialTheme.typography.bodyMedium, color = c.ink2)
    }
}
