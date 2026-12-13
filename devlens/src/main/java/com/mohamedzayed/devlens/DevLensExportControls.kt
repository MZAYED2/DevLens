package com.mohamedzayed.devlens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class ShareRequest(val export: DevLensExport, val confirm: () -> Unit)

@Composable
internal fun rememberDevLensShare(onStatus: (String) -> Unit): (ShareRequest) -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val status by rememberUpdatedState(onStatus)
    var request by remember { mutableStateOf<ShareRequest?>(null) }
    var awaitingConfirmation by remember { mutableStateOf(false) }
    val chooser = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (request != null) awaitingConfirmation = true
    }
    if (awaitingConfirmation) {
        AlertDialog(
            onDismissRequest = { awaitingConfirmation = false; request = null },
            title = { Text("Confirm sharing") },
            text = { Text("Android cannot verify delivery. Mark these report revisions as shared only if you completed sharing.") },
            confirmButton = {
                TextButton(onClick = {
                    val current = request
                    awaitingConfirmation = false
                    request = null
                    try {
                        current?.confirm?.invoke()
                        status("Marked as shared")
                    } catch (_: Exception) {
                        status("Could not update sharing status")
                    }
                }) { Text("Mark as shared") }
            },
            dismissButton = {
                TextButton(onClick = { awaitingConfirmation = false; request = null }) { Text("Dismiss") }
            }
        )
    }
    return { item ->
        if (request == null) {
            request = item
            scope.launch {
                try {
                    val intent = withContext(Dispatchers.IO) { context.createDevLensShareIntent(item.export) }
                    chooser.launch(Intent.createChooser(intent, "Share DevLens report"))
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (_: Exception) {
                    request = null
                    status("Could not open Android Share")
                }
            }
        }
    }
}

@Composable
internal fun DevLensCompactExports(
    copy: () -> String,
    prepare: () -> ShareRequest,
    onStatus: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val share = rememberDevLensShare(onStatus)
    var pendingSave by remember { mutableStateOf<DevLensExport?>(null) }
    val save: (android.net.Uri?) -> Unit = { uri ->
        val export = pendingSave
        pendingSave = null
        if (uri != null && export != null) scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    requireNotNull(context.contentResolver.openOutputStream(uri)).use(export.write)
                }
                onStatus("Report exported")
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                onStatus("Could not export report")
            }
        }
    }
    val markdown = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/markdown"), save)
    val zip = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip"), save)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf("Copy" to Icons.Outlined.ContentCopy, "Export" to Icons.Outlined.FileDownload, "Share" to Icons.Outlined.Share)
            .forEach { (label, icon) ->
                OutlinedButton(
                    onClick = {
                        try {
                            when (label) {
                                "Copy" -> {
                                    val clip = ClipData.newPlainText("DevLens Markdown", copy())
                                    clip.description.extras = android.os.PersistableBundle().apply {
                                        putBoolean("android.content.extra.IS_SENSITIVE", true)
                                    }
                                    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
                                    onStatus("Copied Markdown")
                                }
                                "Export" -> {
                                    val item = prepare().export
                                    pendingSave = item
                                    if (item.mime == "application/zip") zip.launch(item.name) else markdown.launch(item.name)
                                }
                                else -> share(prepare())
                            }
                        } catch (_: Exception) {
                            pendingSave = null
                            onStatus("Could not prepare report")
                        }
                    },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 2.dp, vertical = 4.dp)
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(icon, null, Modifier.size(20.dp))
                        Text(label, fontSize = 12.sp)
                    }
                }
            }
    }
}

internal data class ReportDocument(val id: String, val markdown: String, val screenshot: File? = null)

internal fun documentExport(name: String, entries: List<ReportDocument>): DevLensExport {
    if (entries.none { it.screenshot != null }) {
        return DevLensExport.markdown(name) { entries.joinToString("\n\n---\n\n") { it.markdown } }
    }
    return DevLensExport("$name.zip", "application/zip") { output ->
        ZipOutputStream(output).use { zip ->
            entries.forEach { document ->
                zip.putNextEntry(ZipEntry("DevLens-${document.id}.md"))
                zip.write(document.markdown.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
                document.screenshot?.let { image ->
                    zip.putNextEntry(ZipEntry("screenshots/${image.name}"))
                    image.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
            }
        }
    }
}
