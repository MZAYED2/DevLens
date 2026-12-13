package com.mohamedzayed.devlens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant

private enum class ReportFilter(val label: String) {
    ACTIVE("Active"), BLUEPRINTS("Blueprints"), FEEDBACK("Feedback"), ARCHIVED("Archived")
}

private data class LibraryReport(val id: String, val blueprint: SavedBlueprint? = null, val note: DevLensNote? = null) {
    val title: String get() = blueprint?.title ?: readableDevLensScreen(note?.target?.screenName)

    fun document(store: DevLensReportStore, state: ReportState): ReportDocument {
        blueprint?.let { return ReportDocument(id, it.markdown(state), it.screenshot) }
        val feedback = requireNotNull(note)
        val markdown = DevLensMarkdownExporter.export(listOf(feedback)).replaceFirst(
            "# DevLens Notes (1)",
            "# DevLens Notes (1)\n\n- Report revision: ${state.revision}"
        )
        return ReportDocument(id, markdown, store.noteScreenshot(feedback))
    }
}

@Composable
internal fun DevLensSavedReports(
    store: DevLensReportStore,
    blueprints: List<SavedBlueprint>,
    notes: List<DevLensNote>,
    generation: Int,
    onChanged: () -> Unit,
    onEditBlueprint: (SavedBlueprint) -> Unit,
    onEditNote: (DevLensNote) -> Unit,
    onDeleteNote: (DevLensNote) -> Unit,
    onDismiss: () -> Unit
) {
    val entries = remember(blueprints, notes) {
        blueprints.map { LibraryReport(it.id, blueprint = it) } +
            notes.sortedByDescending { it.createdAtMillis }.map { LibraryReport(it.id, note = it) }
    }
    val states = remember(entries, generation) { entries.associate { it.id to store.state(it.id) } }
    var filter by remember { mutableStateOf(ReportFilter.ACTIVE) }
    var selected by remember { mutableStateOf(emptySet<String>()) }
    var deleting by remember { mutableStateOf<LibraryReport?>(null) }
    var detail by remember { mutableStateOf<LibraryReport?>(null) }
    var status by remember { mutableStateOf<String?>(null) }
    val share = rememberDevLensShare { status = it }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val legacyZip = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    requireNotNull(context.contentResolver.openOutputStream(uri)).use {
                        DevLensStorage(context).exportBundle(it, notes)
                    }
                }
                status = "Feedback ZIP exported"
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                status = "Could not export feedback ZIP"
            }
        }
    }
    val visible = entries.filter {
        val archived = states.getValue(it.id).archived
        when (filter) {
            ReportFilter.ACTIVE -> !archived
            ReportFilter.BLUEPRINTS -> !archived && it.blueprint != null
            ReportFilter.FEEDBACK -> !archived && it.note != null
            ReportFilter.ARCHIVED -> archived
        }
    }

    fun request(reports: List<LibraryReport>): ShareRequest {
        val revisions = reports.associate { it.id to states.getValue(it.id) }
        return ShareRequest(
            documentExport("DevLens-Reports", reports.map { it.document(store, revisions.getValue(it.id)) })
        ) {
            val sentAt = Instant.now()
            revisions.forEach { (id, exported) -> store.update(id) { it.confirmShared(exported.revision, sentAt) } }
            onChanged()
        }
    }
    fun update(id: String, edit: (ReportState) -> ReportState) {
        try {
            store.update(id, edit)
            onChanged()
        } catch (_: Exception) {
            status = "Could not update report"
        }
    }
    fun shareScope(reports: List<LibraryReport>) {
        try {
            share(request(reports))
        } catch (_: Exception) {
            status = "Could not prepare reports"
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Saved Reports (${entries.size})") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ReportFilter.entries.forEach { item ->
                        FilterChip(filter == item, { filter = item; selected = emptySet() }, { Text(item.label) })
                    }
                }
                if (visible.isEmpty()) Text("No reports in this filter.")
                LazyColumn(Modifier.heightIn(max = 280.dp)) {
                    items(visible, key = { it.id }) { entry ->
                        val state = states.getValue(entry.id)
                        var menu by remember { mutableStateOf(false) }
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(entry.id in selected, {
                                selected = if (it) selected + entry.id else selected - entry.id
                            })
                            TextButton(onClick = { detail = entry }, modifier = Modifier.weight(1f)) {
                                Column(Modifier.fillMaxWidth()) {
                                    Text(entry.title)
                                    val kind = if (entry.blueprint != null) "Blueprint" else "Feedback"
                                    val issue = if (state.resolved) " Â· Resolved" else ""
                                    Text("$kind Â· r${state.revision} Â· ${state.status}$issue", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            Box {
                                IconButton(onClick = { menu = true }) {
                                    Icon(Icons.Outlined.MoreVert, "Options for ${entry.title}")
                                }
                                DropdownMenu(menu, { menu = false }) {
                                    DropdownMenuItem(text = { Text("Edit") }, onClick = {
                                        menu = false
                                        entry.blueprint?.let(onEditBlueprint) ?: entry.note?.let(onEditNote)
                                    })
                                    DropdownMenuItem(text = { Text(if (state.resolved) "Reopen" else "Resolve") }, onClick = {
                                        menu = false
                                        update(entry.id) { it.copy(resolved = !it.resolved) }
                                    })
                                    DropdownMenuItem(text = { Text(if (state.archived) "Unarchive" else "Archive") }, onClick = {
                                        menu = false
                                        selected = selected - entry.id
                                        update(entry.id) { it.copy(archived = !it.archived) }
                                    })
                                    DropdownMenuItem(text = { Text("Delete") }, onClick = { menu = false; deleting = entry })
                                }
                            }
                        }
                    }
                }
                val recent = entries.filter { states.getValue(it.id).let { state -> !state.archived && state.status != "Shared" } }
                Button(enabled = recent.isNotEmpty(), onClick = { shareScope(recent) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Share New & Updated (${recent.size})")
                }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(enabled = selected.isNotEmpty(), onClick = { shareScope(entries.filter { it.id in selected }) }) {
                        Text("Share Selected")
                    }
                    TextButton(enabled = entries.isNotEmpty(), onClick = { shareScope(entries) }) { Text("Share All") }
                }
                if (filter == ReportFilter.FEEDBACK && notes.isNotEmpty()) {
                    TextButton(onClick = { legacyZip.launch("DevLens.zip") }) { Text("Export legacy feedback ZIP") }
                }
                status?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )

    detail?.let { entry ->
        val state = states.getValue(entry.id)
        AlertDialog(
            onDismissRequest = { detail = null },
            title = { Text(entry.title) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Revision ${state.revision} Â· ${state.status}")
                    state.sharedAt?.let { Text("Last marked shared: $it Â· Revision ${state.sharedRevision}") }
                    DevLensCompactExports(
                        copy = { entry.document(store, state).markdown },
                        prepare = { request(listOf(entry)) },
                        onStatus = { status = it }
                    )
                    status?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = { TextButton(onClick = { detail = null }) { Text("Close") } },
            dismissButton = {
                TextButton(onClick = {
                    detail = null
                    entry.blueprint?.let(onEditBlueprint) ?: entry.note?.let(onEditNote)
                }) { Text("Edit") }
            }
        )
    }

    deleting?.let { entry ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete local report?") },
            text = { Text("Files you previously exported or shared remain available to their recipients.") },
            confirmButton = {
                TextButton(onClick = {
                    try {
                        entry.blueprint?.let { store.deleteCapture(it.id) } ?: entry.note?.let(onDeleteNote)
                        selected = selected - entry.id
                        onChanged()
                    } catch (_: Exception) {
                        status = "Could not delete report"
                    }
                    deleting = null
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } }
        )
    }
}
