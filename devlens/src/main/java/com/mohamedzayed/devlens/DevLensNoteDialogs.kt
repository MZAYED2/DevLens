package com.mohamedzayed.devlens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
internal fun DevLensCaptureDialog(
    target: DevLensTarget,
    initialAction: DevLensAction,
    initialComment: String,
    allowScreenshotToggle: Boolean,
    onDismiss: () -> Unit,
    functionalFeedback: Boolean,
    initialExpected: String = "",
    initialActual: String = "",
    initialResult: DevLensObservedResult = DevLensObservedResult.NOT_TESTED,
    onSave: (DevLensAction, String, Boolean, String, String, DevLensObservedResult) -> Unit
) {
    var action by remember(target, initialAction) { mutableStateOf(initialAction) }
    var comment by remember(target, initialComment) { mutableStateOf(initialComment) }
    var attachScreenshot by remember { mutableStateOf(false) }
    var expected by remember(target) { mutableStateOf(initialExpected) }
    var actual by remember(target) { mutableStateOf(initialActual) }
    var observed by remember(target) { mutableStateOf(initialResult) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = target.componentName ?: if (target.isScreenLevel) "Screen Note" else "Element Note",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val metaLines = buildList {
                    target.screenName?.let { add("Screen: $it") }
                    target.sourceFile?.let { f ->
                        add("Source: ${target.sourceLine?.let { "$f:$it" } ?: f}")
                    }
                    target.sizeDp?.let { add("Size: $it") }
                    if (target.hierarchyPath.isNotEmpty()) {
                        add("Tree: ${target.hierarchyPath.joinToString(" > ")}")
                    }
                }
                if (metaLines.isNotEmpty()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Column(modifier = Modifier.fillMaxWidth().padding(8.dp)) {
                            metaLines.forEach { line ->
                                Text(line, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DevLensAction.entries.forEach { item ->
                        FilterChip(
                            selected = action == item,
                            onClick = { action = item },
                            label = { Text(item.label) }
                        )
                    }
                }

                OutlinedTextField(
                    value = comment,
                    onValueChange = { comment = it },
                    label = { Text("Comment") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )

                if (functionalFeedback) {
                    Text("Registered actions: ${target.registeredActions.joinToString().ifBlank { "unavailable" }}. DevLens did not execute them.")
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        DevLensObservedResult.entries.forEach { result ->
                            FilterChip(observed == result, { observed = result }, { Text(result.label) })
                        }
                    }
                    OutlinedTextField(expected, { expected = it }, Modifier.fillMaxWidth(), label = { Text("Expected behavior") })
                    OutlinedTextField(actual, { actual = it }, Modifier.fillMaxWidth(), label = { Text("Actual behavior") })
                }

                if (allowScreenshotToggle) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Attach screenshot (off by default)", style = MaterialTheme.typography.bodySmall)
                        Switch(checked = attachScreenshot, onCheckedChange = { attachScreenshot = it })
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSave(action, comment, attachScreenshot, expected, actual, observed) }) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
