package com.mohamedzayed.devlens

import android.view.View
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CenterFocusStrong
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.time.Instant
import java.util.UUID

@Composable
internal fun DevLensBlueprintDialog(
    snapshot: DevLensBlueprint?,
    existing: SavedBlueprint?,
    store: DevLensReportStore,
    view: View,
    screenshotsAllowed: Boolean,
    onChanged: () -> Unit,
    onDismiss: () -> Unit
) {
    val id = rememberSaveable { existing?.id ?: UUID.randomUUID().toString() }
    val initial = remember(id) { store.state(id) }
    var feedback by rememberSaveable(id) { mutableStateOf(initial.comment) }
    var includeShot by rememberSaveable(id) { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    val colors = MaterialTheme.colorScheme
    val devColors = LocalDevLensColors.current
    val title = existing?.title ?: readableDevLensScreen(snapshot?.target?.screenName)
    val audit = remember(snapshot) { snapshot?.let(DevLensAuditor::audit) }

    fun storeComment(): ReportState = store.update(id) { state ->
        when {
            state.comment == feedback -> state
            existing == null && !store.hasState(id) -> state.copy(comment = feedback)
            else -> state.edit(feedback)
        }
    }

    fun draftDocument(state: ReportState): ReportDocument {
        if (existing != null) return ReportDocument(id, existing.markdown(state), existing.screenshot)
        val capture = requireNotNull(snapshot)
        val image = if (screenshotsAllowed && includeShot) store.captureScreenshot(view, id) else null
        val reference = image?.let { "screenshots/${it.name}" }
            ?: if (includeShot) "unavailable (capture failed)" else null
        val original = capture.markdown(reference)
        return ReportDocument(id, reportMarkdown(id, state, capture.capturedAt.toString(), original), image)
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BoxWithConstraints(Modifier.fillMaxWidth().imePadding(), contentAlignment = Alignment.Center) {
            Surface(
                Modifier.width(minOf(360.dp, maxWidth * 0.9f)),
                shape = RoundedCornerShape(20.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.outlineVariant),
                shadowElevation = 6.dp
            ) {
                Column(
                    Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Outlined.CenterFocusStrong, null, Modifier.size(22.dp), tint = colors.primary)
                        Text("Screen Blueprint", Modifier.weight(1f), fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                        IconButton(onClick = onDismiss) { Icon(Icons.Outlined.Close, "Close") }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Outlined.CheckCircle, "Capture available", Modifier.size(16.dp), tint = colors.primary)
                        Column(Modifier.weight(1f)) {
                            Text(title, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            Text(
                                snapshot?.let { "${it.layout.size} layout Â· ${it.semantics?.size ?: 0} semantics records" }
                                    ?: "Saved capture Â· Revision ${initial.revision}",
                                fontSize = 12.sp, color = colors.onSurfaceVariant
                            )
                        }
                    }
                    audit?.let { report ->
                        Surface(
                            shape = DevLensTokens.InnerShape,
                            color = devColors.surfaceElevated,
                            border = BorderStroke(DevLensTokens.HairlineWidth, devColors.hairline)
                        ) {
                            Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                    Text("Design Studio V4.1 Audit", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = devColors.textPrimary)
                                    Text(
                                        "${report.score}/100 Â· ${report.failCount} fail Â· ${report.warnCount} warn",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (report.failCount > 0) devColors.destructive else devColors.accent
                                    )
                                }
                                report.findings.firstOrNull()?.let { top ->
                                    Text(
                                        "${top.ruleId} (${top.target}): ${top.actual} -> ${top.expected}",
                                        fontSize = 11.sp,
                                        color = devColors.textSecondary
                                    )
                                } ?: Text(
                                    "All ${report.checkedNodes} checked nodes pass touch, contrast, and label rules.",
                                    fontSize = 11.sp,
                                    color = devColors.textSecondary
                                )
                            }
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Design feedback", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        OutlinedTextField(
                            value = feedback,
                            onValueChange = { feedback = it },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 96.dp)
                                .semantics { contentDescription = "Design feedback" },
                            placeholder = { Text("Describe what you want to change...", fontSize = 14.sp) },
                            textStyle = LocalTextStyle.current.copy(fontSize = 14.sp),
                            shape = RoundedCornerShape(10.dp),
                            colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = colors.outlineVariant),
                            maxLines = 5
                        )
                        Text("Optional Â· Included in the exported report", fontSize = 11.sp, color = colors.onSurfaceVariant)
                    }
                    if (snapshot != null && screenshotsAllowed) {
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(includeShot, role = Role.Checkbox) { includeShot = it },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Checkbox(includeShot, onCheckedChange = null)
                            Text("Include screenshot", fontSize = 13.sp)
                        }
                    }
                    DevLensCompactExports(
                        copy = { draftDocument(storeComment()).markdown },
                        prepare = {
                            val state = storeComment()
                            val item = draftDocument(state)
                            ShareRequest(documentExport("DevLens-Blueprint-$id-r${state.revision}", listOf(item))) {
                                store.update(id) { it.confirmShared(state.revision, Instant.now()) }
                                onChanged()
                            }
                        },
                        onStatus = { status = it }
                    )
                    status?.let { Text(it, fontSize = 12.sp, color = colors.onSurfaceVariant) }
                    Button(
                        onClick = {
                            try {
                                if (snapshot != null) {
                                    val image = if (screenshotsAllowed && includeShot) store.captureScreenshot(view, id) else null
                                    val reference = image?.let { "screenshots/${it.name}" }
                                        ?: if (includeShot) "unavailable (capture failed)" else null
                                    store.saveCapture(id, snapshot.markdown(reference))
                                }
                                storeComment()
                                onChanged()
                                onDismiss()
                            } catch (_: Exception) {
                                status = "Could not save Blueprint"
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Text(if (existing == null) "Save Blueprint" else "Save changes", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
    }
}
