package com.rhythm.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

private const val DAY_MS = 86_400_000L

/** "When was it?" chips: today, yesterday, or any earlier date. */
@Composable
fun PastDayChips(
    today: Int,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showPicker by rememberSaveable { mutableStateOf(false) }
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        DayChip("Today", selected == today) { onSelect(today) }
        DayChip("Yesterday", selected == today - 1) { onSelect(today - 1) }
        val earlier = selected < today - 1
        DayChip(if (earlier) formatShortDate(selected) else "Earlier…", earlier) { showPicker = true }
    }
    if (showPicker) {
        PastDayPickerDialog(
            today = today,
            initial = selected,
            onDismiss = { showPicker = false },
            onPick = {
                showPicker = false
                onSelect(it)
            },
        )
    }
}

@Composable
private fun DayChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        modifier = Modifier.heightIn(min = 48.dp),
    )
}

/** Date picker limited to today and earlier. Days are local epoch days. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PastDayPickerDialog(
    today: Int,
    initial: Int,
    onDismiss: () -> Unit,
    onPick: (Int) -> Unit,
) {
    // The Material picker works in UTC midnights, which map 1:1 onto epoch days.
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initial * DAY_MS,
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean = utcTimeMillis / DAY_MS <= today
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                enabled = state.selectedDateMillis != null,
                onClick = { state.selectedDateMillis?.let { onPick((it / DAY_MS).toInt()) } },
            ) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    ) {
        DatePicker(state = state)
    }
}
