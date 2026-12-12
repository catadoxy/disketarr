package io.github.catadoxy.disketarr.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.catadoxy.disketarr.data.model.StatisticsOverview
import io.github.catadoxy.disketarr.data.model.StatisticsRange
import io.github.catadoxy.disketarr.data.model.StatisticsRanges
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * Range and media-type controls for the Statistics screen.
 *
 * With exactly one media type visible the overview is fetched scoped to that
 * type (Floppy v26.12.10+); with several, the unscoped payload is filtered
 * client-side as before, which is also what older servers answer.
 */
@Composable
fun StatisticsFilterBar(
    range: StatisticsRange,
    defaultRangeLabel: String,
    types: List<StatisticsOverview.TypeStats>,
    hiddenTypes: Set<String>,
    onRangeSelected: (StatisticsRange) -> Unit,
    onToggleType: (String) -> Unit,
    onShowAllTypes: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.weight(1f)) {
            RangePicker(
                range = range,
                defaultRangeLabel = defaultRangeLabel,
                onRangeSelected = onRangeSelected,
            )
        }
        if (types.isNotEmpty()) {
            TypeFilter(
                types = types,
                hiddenTypes = hiddenTypes,
                onToggleType = onToggleType,
                onShowAllTypes = onShowAllTypes,
            )
        }
    }
}

@Composable
private fun RangePicker(
    range: StatisticsRange,
    defaultRangeLabel: String,
    onRangeSelected: (StatisticsRange) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    var showCustomDialog by rememberSaveable { mutableStateOf(false) }

    Box {
        FilterTrigger(
            text = rangeLabel(range, defaultRangeLabel),
            icon = { Icon(Icons.Default.DateRange, contentDescription = null, modifier = Modifier.size(16.dp)) },
            onClick = { expanded = true },
            modifier = Modifier.fillMaxWidth(),
        )
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            Text(
                text = "Date range",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 2.dp),
            )
            RangeMenuItem(
                label = "Floppy's default",
                selected = range is StatisticsRange.Default,
                onClick = {
                    expanded = false
                    onRangeSelected(StatisticsRange.Default)
                },
            )
            StatisticsRanges.PRESETS.forEach { name ->
                RangeMenuItem(
                    label = name,
                    selected = range is StatisticsRange.Preset && range.name == name,
                    onClick = {
                        expanded = false
                        onRangeSelected(StatisticsRange.Preset(name))
                    },
                )
            }
            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
            RangeMenuItem(
                label = "Custom range…",
                selected = range is StatisticsRange.Custom,
                onClick = {
                    expanded = false
                    showCustomDialog = true
                },
            )
        }
    }

    if (showCustomDialog) {
        CustomRangeDialog(
            current = range as? StatisticsRange.Custom,
            onDismiss = { showCustomDialog = false },
            onConfirm = { custom ->
                showCustomDialog = false
                onRangeSelected(custom)
            },
        )
    }
}

@Composable
private fun RangeMenuItem(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    DropdownMenuItem(
        text = { Text(label) },
        leadingIcon = { RadioButton(selected = selected, onClick = null) },
        onClick = onClick,
    )
}

@Composable
private fun TypeFilter(
    types: List<StatisticsOverview.TypeStats>,
    hiddenTypes: Set<String>,
    onToggleType: (String) -> Unit,
    onShowAllTypes: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val visibleTypes = types.filter { it.type !in hiddenTypes }.ifEmpty { types }

    Box {
        FilterTrigger(
            text = when {
                visibleTypes.size == types.size -> "All types"
                visibleTypes.size == 1 -> visibleTypes.first().label
                else -> "${visibleTypes.size} types"
            },
            icon = { Icon(Icons.Default.FilterList, contentDescription = null, modifier = Modifier.size(16.dp)) },
            onClick = { expanded = true },
        )
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            Text(
                text = "Media types",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 2.dp),
            )
            DropdownMenuItem(
                text = { Text("All types") },
                leadingIcon = {
                    Checkbox(checked = visibleTypes.size == types.size, onCheckedChange = null)
                },
                onClick = onShowAllTypes,
            )
            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
            types.forEach { stats ->
                val checked = stats.type !in hiddenTypes
                // Never let the filter hide every tab.
                val enabled = !checked || visibleTypes.size > 1
                DropdownMenuItem(
                    text = { Text(stats.label) },
                    leadingIcon = {
                        Checkbox(checked = checked, onCheckedChange = null, enabled = enabled)
                    },
                    enabled = enabled,
                    onClick = { onToggleType(stats.type) },
                )
            }
            Text(
                text = "Selecting one type fetches just that type.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 8.dp),
            )
        }
    }
}

@Composable
private fun FilterTrigger(
    text: String,
    icon: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier.clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 7.dp, bottom = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            icon()
            Spacer(Modifier.width(6.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            Spacer(Modifier.width(2.dp))
            Icon(
                imageVector = Icons.Default.ArrowDropDown,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CustomRangeDialog(
    current: StatisticsRange.Custom?,
    onDismiss: () -> Unit,
    onConfirm: (StatisticsRange.Custom) -> Unit,
) {
    val pickerState = rememberDateRangePickerState(
        initialSelectedStartDateMillis = current?.start?.toUtcMillis(),
        initialSelectedEndDateMillis = current?.end?.toUtcMillis(),
    )
    val startMillis = pickerState.selectedStartDateMillis
    val endMillis = pickerState.selectedEndDateMillis

    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                enabled = startMillis != null && endMillis != null,
                onClick = {
                    if (startMillis != null && endMillis != null) {
                        onConfirm(
                            StatisticsRange.Custom(
                                start = startMillis.toUtcLocalDate(),
                                end = endMillis.toUtcLocalDate(),
                            ),
                        )
                    }
                },
            ) {
                Text("Apply")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    ) {
        DateRangePicker(
            state = pickerState,
            showModeToggle = false,
        )
    }
}

private fun rangeLabel(range: StatisticsRange, defaultRangeLabel: String): String = when (range) {
    StatisticsRange.Default -> defaultRangeLabel.ifBlank { "All Time" }
    is StatisticsRange.Preset -> range.name
    is StatisticsRange.Custom -> "${range.start} – ${range.end}"
}

private fun LocalDate.toUtcMillis(): Long =
    atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

private fun Long.toUtcLocalDate(): LocalDate =
    Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()
