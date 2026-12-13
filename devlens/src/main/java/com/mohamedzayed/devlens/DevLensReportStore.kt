package com.mohamedzayed.devlens

import android.content.Context
import android.view.View
import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.Instant
import org.json.JSONObject

internal data class ReportState(
    val revision: Int = 1,
    val comment: String = "",
    val sharedRevision: Int? = null,
    val sharedAt: Instant? = null,
    val resolved: Boolean = false,
    val archived: Boolean = false
) {
    val status: String get() = when (sharedRevision) {
        null -> "New"
        revision -> "Shared"
        else -> "Updated"
    }

    fun edit(comment: String = this.comment) = copy(revision = revision + 1, comment = comment)

    fun confirmShared(exportedRevision: Int, time: Instant): ReportState =
        if (exportedRevision > revision || exportedRevision < (sharedRevision ?: 0)) this
        else copy(sharedRevision = exportedRevision, sharedAt = time)
}

internal data class SavedBlueprint(val id: String, val file: File, val screenshot: File?) {
    private val header by lazy {
        file.useLines { lines -> lines.firstOrNull { it.startsWith("{") } }
            ?.let { runCatching { JSONObject(it) }.getOrNull() }
    }
    val title get() = readableDevLensScreen(header?.optString("screen"))
    val capturedAt get() = header?.optString("capturedUtc")?.takeIf(String::isNotBlank)

    fun markdown(state: ReportState) = reportMarkdown(id, state, capturedAt, file.readText())
}

internal fun reportMarkdown(id: String, state: ReportState, capturedAt: String?, body: String): String = buildString {
    val heading = body.substringBefore('\n')
    appendLine(heading)
    appendLine()
    appendLine("- Report ID: `$id`")
    appendLine("- Revision: ${state.revision}")
    appendLine("- Captured UTC: ${capturedAt ?: "unavailable"}")
    appendLine()
    appendLine("## Desired Changes")
    appendLine()
    if (state.comment.isBlank()) appendLine("No design feedback provided.")
    else state.comment.lineSequence().forEach { appendLine("> $it") }
    appendLine()
    append(body.substringAfter('\n', "").trimStart('\n'))
}

internal fun readableDevLensScreen(name: String?): String = when (name?.trim()) {
    "REPORTS", "ANALYTICS" -> "Financial Analytics"
    null, "" -> "Current screen"
    else -> if (name.any(Char::isLetter) && name.none(Char::isLowerCase)) {
        name.split('_', ' ').joinToString(" ") { it.lowercase().replaceFirstChar(Char::titlecase) }
    } else name
}

internal class DevLensReportStore(private val root: File) {
    constructor(context: Context) : this(File(context.filesDir, "devlens"))

    private val blueprints = File(root, "blueprints")
    private val screenshots = File(root, "screenshots")

    fun list(): List<SavedBlueprint> = blueprints.listFiles().orEmpty()
        .filter { it.isFile && it.extension == "md" }
        .sortedByDescending(File::lastModified)
        .map { savedBlueprint(it.nameWithoutExtension) }

    fun savedBlueprint(id: String): SavedBlueprint = SavedBlueprint(
        id, File(blueprints, "$id.md"), File(screenshots, "devlens_$id.png").takeIf(File::isFile)
    )

    fun captureScreenshot(view: View, id: String): File? =
        savedBlueprint(id).screenshot ?: DevLensStorage(root).captureScreenshot(view, id)?.let(::File)

    fun saveCapture(id: String, body: String): SavedBlueprint {
        val file = savedBlueprint(id).file
        if (!file.isFile) writeAtomic(file, body)
        return savedBlueprint(id)
    }

    fun noteScreenshot(note: DevLensNote): File? {
        val name = note.target.screenshotPath?.substringAfterLast('/')?.substringAfterLast('\\') ?: return null
        if (!name.matches(Regex("devlens_[a-zA-Z0-9-]+[.]png"))) return null
        return File(screenshots, name).takeIf(File::isFile)
    }

    fun deleteCapture(id: String) {
        val report = savedBlueprint(id)
        if (report.file.exists()) check(report.file.delete())
        // The screenshot is also referenced by previously exported Markdown.
        // Keep it in the old archive layout and only remove the local listing.
    }

    private fun stateFile(id: String): File {
        require(id.matches(Regex("[a-zA-Z0-9-]{1,100}")))
        return File(root, "report-state/$id.json")
    }

    fun hasState(id: String): Boolean = stateFile(id).isFile

    fun state(id: String): ReportState {
        val file = stateFile(id)
        if (!file.isFile) return ReportState()
        val data = JSONObject(file.readText())
        return ReportState(
            revision = data.optInt("revision", 1),
            comment = data.optString("comment"),
            sharedRevision = if (data.has("sharedRevision")) data.getInt("sharedRevision") else null,
            sharedAt = data.optString("sharedAt").takeIf(String::isNotBlank)?.let(Instant::parse),
            resolved = data.optBoolean("resolved"),
            archived = data.optBoolean("archived")
        )
    }

    fun update(id: String, transform: (ReportState) -> ReportState): ReportState {
        val before = state(id)
        val state = transform(before)
        if (before != state || !hasState(id)) {
            writeAtomic(stateFile(id), JSONObject().apply {
                put("revision", state.revision)
                put("comment", state.comment)
                state.sharedRevision?.let { put("sharedRevision", it) }
                state.sharedAt?.let { put("sharedAt", it.toString()) }
                put("resolved", state.resolved)
                put("archived", state.archived)
            }.toString())
        }
        return state
    }

    private fun writeAtomic(file: File, text: String) {
        val parent = file.parentFile?.apply { mkdirs() }
        val temp = File.createTempFile("${file.name}.", ".tmp", parent)
        try {
            temp.writeText(text, Charsets.UTF_8)
            try {
                Files.move(
                    temp.toPath(),
                    file.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE
                )
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        } catch (failure: Exception) {
            temp.delete()
            throw failure
        }
    }
}
