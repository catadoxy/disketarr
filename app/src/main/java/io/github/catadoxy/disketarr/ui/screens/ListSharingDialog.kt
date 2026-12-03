package io.github.catadoxy.disketarr.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.catadoxy.disketarr.viewmodel.ListSharingState

/**
 * Exact-username sharing management.
 *
 * Floppy's web UI gets a user autocomplete from a session-only select2 route;
 * the app-token API only accepts exact usernames, so this dialog deliberately
 * does not pretend to search.
 */
@Composable
internal fun ListSharingDialog(
    state: ListSharingState,
    onDismiss: () -> Unit,
    onAddCollaborator: (String) -> Unit,
    onRemoveCollaborator: (String) -> Unit,
    onAddViewer: (String) -> Unit,
    onRemoveViewer: (String) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Manage sharing") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    text = "Usernames must match Floppy exactly. " +
                        "Collaborators can edit this list; shared viewers can only read it.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                if (state.loading && !state.loaded) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                        )
                        Text("Loading sharing…")
                    }
                }

                if (state.readOnly) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                    ) {
                        Text(
                            text = "Shared with you — view only. " +
                                "Only the owner or a collaborator can change sharing.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(10.dp),
                        )
                    }
                }

                SharingSection(
                    title = "Owner",
                    usernames = listOfNotNull(state.owner.takeIf { it.isNotBlank() }),
                    editable = false,
                    updating = state.updating,
                    emptyText = "Unknown owner",
                    onAdd = {},
                    onRemove = {},
                )

                SharingSection(
                    title = "Collaborators",
                    subtitle = "Can edit this list",
                    usernames = state.collaborators,
                    editable = state.loaded && !state.readOnly,
                    updating = state.updating,
                    emptyText = "No collaborators yet.",
                    onAdd = onAddCollaborator,
                    onRemove = onRemoveCollaborator,
                )

                SharingSection(
                    title = "Shared with — view only",
                    subtitle = "Can read this list but cannot change it",
                    usernames = state.viewers,
                    editable = state.loaded && !state.readOnly,
                    updating = state.updating,
                    emptyText = "Not shared with anyone yet.",
                    onAdd = onAddViewer,
                    onRemove = onRemoveViewer,
                )

                state.error?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                state.actionMessage?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, enabled = !state.updating) {
                Text("Close")
            }
        },
    )
}

@Composable
private fun SharingSection(
    title: String,
    subtitle: String? = null,
    usernames: List<String>,
    editable: Boolean,
    updating: Boolean,
    emptyText: String,
    onAdd: (String) -> Unit,
    onRemove: (String) -> Unit,
) {
    var input by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
        )
        if (subtitle != null) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (usernames.isEmpty()) {
            Text(
                text = emptyText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            usernames.forEach { username ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = username,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (editable) {
                        IconButton(
                            onClick = { onRemove(username) },
                            enabled = !updating,
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Remove $username",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        if (editable) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    placeholder = { Text("Exact username") },
                    singleLine = true,
                    enabled = !updating,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = {
                        val name = input.trim()
                        if (name.isNotEmpty()) {
                            input = ""
                            onAdd(name)
                        }
                    },
                    enabled = !updating && input.isNotBlank(),
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add username")
                }
            }
        }
        Spacer(Modifier.height(2.dp))
    }
}
