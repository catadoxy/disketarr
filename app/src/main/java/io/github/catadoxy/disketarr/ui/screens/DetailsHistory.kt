package io.github.catadoxy.disketarr.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.catadoxy.disketarr.data.model.Consumption
import io.github.catadoxy.disketarr.data.model.MediaStatus
import io.github.catadoxy.disketarr.viewmodel.HistoryEntryUpdate
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The watch-history tab on a movie or show detail screen. */
@Composable
internal fun DetailsHistoryTab(
    entries: List<Consumption>,
    actionMessage: String?,
    busy: Boolean,
    canLogAnotherWatch: Boolean,
    onLogAnotherWatch: () -> Unit,
    onSaveEntry: (Consumption, HistoryEntryUpdate) -> Unit,
    onDeleteEntry: (Consumption) -> Unit,
) {
    var editing by remember { mutableStateOf<Consumption?>(null) }
    var deleting by remember { mutableStateOf<Consumption?>(null) }

    Column(
        modifier = Modifier.padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (canLogAnotherWatch) {
            Button(
                onClick = onLogAnotherWatch,
                enabled = !busy,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
            ) {
                if (busy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                    )
                } else {
                    Icon(Icons.Default.Add, contentDescription = null)
                }
                Spacer(Modifier.width(6.dp))
                Text(if (busy) "Logging watch..." else "Log another watch")
            }
        } else {
            Text(
                text = "Floppy keeps one show-level history entry. Repeat TV " +
                    "watches are logged per season or episode in Floppy.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        actionMessage?.takeIf { it.isNotBlank() }?.let { message ->
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }

        if (entries.isEmpty()) {
            Text(
                text = "No watch entries yet.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            entries.forEach { entry ->
                HistoryEntryCard(
                    entry = entry,
                    onEdit = { editing = entry },
                    onDelete = { deleting = entry },
                )
            }
        }
    }

    editing?.let { entry ->
        HistoryEditDialog(
            entry = entry,
            onDismiss = { editing = null },
            onSave = { update ->
                editing = null
                onSaveEntry(entry, update)
            },
        )
    }

    deleting?.let { entry ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete watch entry?") },
            text = {
                Text(
                    "This removes this play from Floppy. If it is the only entry, " +
                        "the title will no longer be tracked.",
                )
            },
            confirmButton = {
                TextButton(
                    enabled = !busy,
                    onClick = {
                        deleting = null
                        onDeleteEntry(entry)
                    },
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { deleting = null }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun HistoryEntryCard(
    entry: Consumption,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = historyStatusLabel(entry.status) ?: "No status",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                entry.score?.let { score ->
                    Text(
                        text = "★ ${formatHistoryNumber(score)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                IconButton(onClick = onEdit) {
                    Icon(Icons.Default.Edit, contentDescription = "Edit watch entry")
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete watch entry")
                }
            }

            val dates = buildList {
                entry.startDate?.let { add("Started ${formatHistoryDate(it) ?: it}") }
                entry.endDate?.let { add("Finished ${formatHistoryDate(it) ?: it}") }
            }
            if (dates.isNotEmpty()) {
                Text(
                    text = dates.joinToString("  ·  "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                val fallback = entry.progressedAt ?: entry.created
                formatHistoryDate(fallback)?.let { date ->
                    Text(
                        text = "Added $date",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            entry.progress?.takeIf { it > 0.0 }?.let { progress ->
                Text(
                    text = "Progress ${formatHistoryNumber(progress)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            entry.notes?.takeIf { it.isNotBlank() }?.let { notes ->
                Text(
                    text = notes,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HistoryEditDialog(
    entry: Consumption,
    onDismiss: () -> Unit,
    onSave: (HistoryEntryUpdate) -> Unit,
) {
    var status by remember(entry.consumptionId) {
        mutableStateOf(entry.status ?: MediaStatus.IN_PROGRESS)
    }
    var scoreText by remember(entry.consumptionId) {
        mutableStateOf(entry.score?.let { formatHistoryNumber(it) }.orEmpty())
    }
    var progressText by remember(entry.consumptionId) {
        mutableStateOf(entry.progress?.let { formatHistoryNumber(it) }.orEmpty())
    }
    var startDate by remember(entry.consumptionId) {
        mutableStateOf(entry.startDate?.take(10).orEmpty())
    }
    var endDate by remember(entry.consumptionId) {
        mutableStateOf(entry.endDate?.take(10).orEmpty())
    }
    var notes by remember(entry.consumptionId) {
        mutableStateOf(entry.notes.orEmpty())
    }
    var error by remember(entry.consumptionId) { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit watch entry") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Status",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    MediaStatus.options.forEach { (code, label) ->
                        FilterChip(
                            selected = status == code,
                            onClick = { status = code },
                            label = { Text(label) },
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = scoreText,
                        onValueChange = { scoreText = it },
                        label = { Text("Score") },
                        placeholder = { Text("0–10") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = progressText,
                        onValueChange = { progressText = it },
                        label = { Text("Progress") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = startDate,
                        onValueChange = { startDate = it },
                        label = { Text("Start date") },
                        placeholder = { Text("YYYY-MM-DD") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = endDate,
                        onValueChange = { endDate = it },
                        label = { Text("End date") },
                        placeholder = { Text("YYYY-MM-DD") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                )

                error?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val score = scoreText.trim().takeIf { it.isNotEmpty() }?.let {
                        it.toDoubleOrNull()
                    }
                    if (scoreText.isNotBlank() && (score == null || score !in 0.0..10.0)) {
                        error = "Score must be between 0 and 10."
                        return@TextButton
                    }
                    val progress = progressText.trim().takeIf { it.isNotEmpty() }?.let {
                        it.toDoubleOrNull()
                    }
                    if (progressText.isNotBlank() && (progress == null || progress < 0.0)) {
                        error = "Progress must be zero or more."
                        return@TextButton
                    }
                    if (!validHistoryDate(startDate) || !validHistoryDate(endDate)) {
                        error = "Use YYYY-MM-DD for dates."
                        return@TextButton
                    }
                    onSave(
                        HistoryEntryUpdate(
                            status = status,
                            score = score,
                            progress = progress,
                            startDate = startDate.trim().takeIf { it.isNotEmpty() },
                            endDate = endDate.trim().takeIf { it.isNotEmpty() },
                            notes = notes.trim(),
                        ),
                    )
                },
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

private fun validHistoryDate(value: String): Boolean {
    val trimmed = value.trim()
    if (trimmed.isEmpty()) return true
    return runCatching { LocalDate.parse(trimmed) }.isSuccess
}

private fun historyStatusLabel(status: Int?): String? =
    MediaStatus.options.firstOrNull { it.first == status }?.second

private fun formatHistoryNumber(value: Double): String =
    if (value % 1.0 == 0.0) value.toInt().toString() else value.toString()

private fun formatHistoryDate(raw: String?): String? {
    if (raw.isNullOrBlank()) return null
    val parsed = runCatching { OffsetDateTime.parse(raw) }.getOrNull()
        ?: runCatching { Instant.parse(raw).atOffset(ZoneOffset.UTC) }.getOrNull()
        ?: return raw
    return DateTimeFormatter
        .ofPattern("d MMM yyyy", Locale.getDefault())
        .format(parsed.toLocalDate())
}
