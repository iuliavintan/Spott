package com.example.spott.ui.drafts

import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import com.example.spott.ui.theme.SpottStatus
import com.example.spott.ui.theme.SpottSection
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.spott.drafts.*
import com.example.spott.map.mapPointOrNull
import com.example.spott.ui.theme.SpottTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

internal fun formatDraftTimestamp(value: Long): String = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
    .withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(value))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DraftPage(title: String, onBack: (() -> Unit)? = null, busy: Boolean = false,
    action: @Composable () -> Unit = {}, content: @Composable () -> Unit) {
    BackHandler(enabled = busy) { /* Finish the local write before leaving this screen. */ }
    Scaffold(topBar = { TopAppBar(title = { Text(title) }, navigationIcon = {
        if (onBack != null) IconButton(onClick = onBack, enabled = !busy) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
    }) }, floatingActionButton = action) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            Box(Modifier.widthIn(max = 720.dp).fillMaxSize()) { content() }
        }
    }
}

@Composable
private fun MessageState(title: String, message: String, onRetry: (() -> Unit)? = null) {
    Column(Modifier.fillMaxWidth().padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        Text(message, style = MaterialTheme.typography.bodyLarge)
        if (onRetry != null) Button(onClick = onRetry) { Text("Try again") }
    }
}

@Composable
fun DraftListScreen(state: LoadState<List<ParkingReportDraft>>, onRetry: () -> Unit, onCreate: () -> Unit, onOpen: (String) -> Unit, onBack: (() -> Unit)? = null) {
    DraftPage(title = "Saved drafts", onBack = onBack, action = { ExtendedFloatingActionButton(onClick = onCreate) { Icon(Icons.Rounded.Add, null); Spacer(Modifier.width(8.dp)); Text("New draft") } }) {
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 104.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Your places, ready.", style = MaterialTheme.typography.headlineMedium)
                    Text("Private drafts. Share only when you choose.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            when (state) {
                LoadState.Loading -> item { CircularProgressIndicator() }
                LoadState.Error -> item { MessageState("Could not load drafts", "Your stored drafts have not been changed.", onRetry) }
                is LoadState.Ready -> {
                    if (state.value.isEmpty()) item { MessageState("Your next report starts here", "Save a location and a few notes as a draft. Use New draft to get started.") }
                    items(state.value, key = { it.id }) { draft ->
                        Card(onClick = { onOpen(draft.id) }, modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                            Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                SpottStatus("Unpublished draft", Icons.Rounded.EditNote)
                                Text(draft.location, style = MaterialTheme.typography.titleLarge)
                                Text(draft.notes.ifBlank { "No notes added" }, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                                Text("Updated ${formatDraftTimestamp(draft.updatedAt)}", style = MaterialTheme.typography.bodySmall)
                                if (draft.mapPointOrNull() == null) Text("No map position", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DraftEditorScreen(state: EditorState, editing: Boolean, onInput: (DraftInput) -> Unit, onSave: () -> Unit, onBack: () -> Unit, onRetry: () -> Unit, onPickLocation: (() -> Unit)? = null) {
    DraftPage(if (editing) "Edit draft" else "New draft", onBack, state.busy) {
        when {
            state.loading -> CircularProgressIndicator(Modifier.padding(16.dp))
            state.missing -> MessageState("Draft no longer exists", "Return to the list to choose another draft.")
            state.loadFailed -> MessageState("Could not open draft", "Try loading it again.", onRetry)
            else -> Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                val input = state.input
                Text(if (editing) "Fine-tune your place." else "Keep a place in mind.", style = MaterialTheme.typography.headlineSmall)
                Text("Add a location and the details you want to remember.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (onPickLocation != null) FilledTonalButton(onClick = onPickLocation, enabled = !state.busy, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                    Icon(Icons.Rounded.AddLocationAlt, null); Spacer(Modifier.width(8.dp))
                    Text(if (input.latitude.isBlank()) "Choose location on map" else "Adjust location on map")
                }
                OutlinedTextField(value = input.location, onValueChange = { onInput(input.copy(location = it)) }, label = { Text("Location / address") }, modifier = Modifier.fillMaxWidth(), enabled = !state.busy,
                    isError = state.errors.location != null, supportingText = { Text(state.errors.location ?: "Required. Describe the location clearly.") })
                var showCoordinates by rememberSaveable { mutableStateOf(false) }
                TextButton(onClick = { showCoordinates = !showCoordinates }) { Text(if (showCoordinates) "Hide coordinates" else "Coordinates (advanced)") }
                if (showCoordinates || state.errors.latitude != null || state.errors.longitude != null) {
                Text("Enter both or leave both blank. Use a decimal dot, for example 45.75 and 21.23.", style = MaterialTheme.typography.bodyMedium)
                // Text keyboards consistently allow both a minus sign and decimal dot across IMEs.
                OutlinedTextField(value = input.latitude, onValueChange = { onInput(input.copy(latitude = it)) }, label = { Text("Latitude") }, modifier = Modifier.fillMaxWidth(), singleLine = true, enabled = !state.busy,
                    isError = state.errors.latitude != null, supportingText = { Text(state.errors.latitude ?: "From -90 to 90") })
                OutlinedTextField(value = input.longitude, onValueChange = { onInput(input.copy(longitude = it)) }, label = { Text("Longitude") }, modifier = Modifier.fillMaxWidth(), singleLine = true, enabled = !state.busy,
                    isError = state.errors.longitude != null, supportingText = { Text(state.errors.longitude ?: "From -180 to 180") })
                }
                OutlinedTextField(value = input.notes, onValueChange = { onInput(input.copy(notes = it)) }, label = { Text("Notes (optional)") }, modifier = Modifier.fillMaxWidth(), minLines = 3, enabled = !state.busy)
                if (state.storageError) Text("Could not save. Your input is kept; tap Save draft to retry.", color = MaterialTheme.colorScheme.error)
                Button(onClick = onSave, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), enabled = !state.busy) { Text(if (state.busy) "Saving…" else "Save draft") }
                TextButton(onClick = onBack, modifier = Modifier.fillMaxWidth(), enabled = !state.busy) { Text("Cancel") }
            }
        }
    }
}

@Composable
fun DraftDetailsScreen(state: LoadState<ParkingReportDraft?>, deletion: DeleteState, onRetry: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit, onBack: () -> Unit, onShowMap: (() -> Unit)? = null) {
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    DraftPage("Draft details", onBack, deletion.busy) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            when (state) {
                LoadState.Loading -> CircularProgressIndicator()
                LoadState.Error -> MessageState("Could not load draft", "Try loading it again.", onRetry)
                is LoadState.Ready -> {
                    val draft = state.value
                    if (draft == null) MessageState("Draft no longer exists", "Return to the list to choose another draft.") else {
                        SpottStatus("Unpublished draft", Icons.Rounded.EditNote)
                        Text(draft.location, style = MaterialTheme.typography.headlineMedium)
                        SpottSection {
                            Text("Notes", style = MaterialTheme.typography.titleMedium)
                            Text(draft.notes.ifBlank { "No notes added" })
                        }
                        if (draft.latitude != null && draft.longitude != null) Text("Coordinates: ${draft.latitude}, ${draft.longitude}")
                        if (draft.mapPointOrNull() != null && onShowMap != null) FilledTonalButton(onClick = onShowMap, enabled = !deletion.busy, modifier = Modifier.fillMaxWidth()) { Text("Show on map") }
                        HorizontalDivider()
                        SpottSection {
                            Text("Created ${formatDraftTimestamp(draft.createdAt)}", style = MaterialTheme.typography.bodyMedium)
                            Text("Updated ${formatDraftTimestamp(draft.updatedAt)}", style = MaterialTheme.typography.bodyMedium)
                        }
                        Button(onClick = onEdit, enabled = !deletion.busy, modifier = Modifier.fillMaxWidth()) { Text("Edit draft") }
                        OutlinedButton(onClick = { confirmDelete = true }, enabled = !deletion.busy, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)) {
                            Text(if (deletion.busy) "Deleting…" else "Delete draft")
                        }
                    }
                }
            }
            if (deletion.error) Text("Could not delete. Try Delete draft again.", color = MaterialTheme.colorScheme.error)
        }
    }
    if (confirmDelete) AlertDialog(onDismissRequest = { confirmDelete = false }, title = { Text("Delete this draft?") },
        text = { Text("This removes the unpublished draft from this device. This cannot be undone.") },
        confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete() }) { Text("Delete") } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Keep draft") } })
}

private val previewDraft = ParkingReportDraft("preview", "University library", 45.75, 21.23, "Side street, near the entrance", 1_790_000_000_000, 1_790_000_000_000)

@Preview(showBackground = true)
@Composable
private fun EmptyListPreview() { SpottTheme(dynamicColor = false) { DraftListScreen(LoadState.Ready(emptyList()), {}, {}, {}) } }

@Preview(showBackground = true)
@Composable
private fun PopulatedListPreview() { SpottTheme(dynamicColor = false) { DraftListScreen(LoadState.Ready(listOf(previewDraft)), {}, {}, {}) } }

@Preview(showBackground = true)
@Composable
private fun EditorPreview() { SpottTheme(dynamicColor = false) { DraftEditorScreen(EditorState(), false, {}, {}, {}, {}) } }

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun DetailsPreview() { SpottTheme(dynamicColor = false) { DraftDetailsScreen(LoadState.Ready(previewDraft), DeleteState(), {}, {}, {}, {}) } }
