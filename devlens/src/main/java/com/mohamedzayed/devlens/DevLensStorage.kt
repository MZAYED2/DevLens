package com.mohamedzayed.devlens

import android.content.Context
import android.graphics.Bitmap
import android.view.View
import android.util.AtomicFile
import androidx.core.view.drawToBitmap
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Local JSON persistence and optional screenshot capture for DevLens notes.
 */
class DevLensStorage(private val rootDir: File) {

    constructor(context: Context) : this(File(context.filesDir, "devlens"))

    private val notesFile: File get() = File(rootDir, "notes.json")
    private val screenshotsDir: File get() = File(rootDir, "screenshots")

    fun loadNotes(): List<DevLensNote> {
        if (!notesFile.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(notesFile.readText(Charsets.UTF_8))
            buildList {
                for (i in 0 until arr.length()) {
                    add(noteFromJson(arr.getJSONObject(i)))
                }
            }
        }.getOrElse { emptyList() }
    }

    fun saveNotes(notes: List<DevLensNote>) {
        rootDir.mkdirs()
        val arr = JSONArray()
        notes.forEach { arr.put(noteToJson(it)) }
        val atomic = AtomicFile(notesFile)
        val stream = atomic.startWrite()
        try {
            stream.write(arr.toString(2).toByteArray(Charsets.UTF_8))
            atomic.finishWrite(stream)
        } catch (failure: Exception) {
            atomic.failWrite(stream)
            throw failure
        }
    }

    fun addNote(note: DevLensNote): List<DevLensNote> {
        val updated = loadNotes() + note
        saveNotes(updated)
        return updated
    }

    fun updateNote(
        noteId: String, action: DevLensAction, comment: String,
        expected: String? = null, actual: String? = null, observedResult: DevLensObservedResult? = null
    ): List<DevLensNote> {
        val updated = loadNotes().map {
            if (it.id == noteId) it.copy(action = action, comment = comment, expected = expected ?: it.expected,
                actual = actual ?: it.actual, observedResult = observedResult ?: it.observedResult) else it
        }
        saveNotes(updated)
        return updated
    }

    fun deleteNote(noteId: String): List<DevLensNote> {
        val updated = loadNotes().filterNot { it.id == noteId }
        saveNotes(updated)
        return updated
    }

    fun clearNotes(): List<DevLensNote> {
        if (notesFile.exists()) notesFile.delete()
        return emptyList()
    }

    /**
     * Captures a PNG screenshot only when explicitly requested by the user (off by default).
     */
    fun captureScreenshot(view: View, noteId: String): String? = runCatching {
        screenshotsDir.mkdirs()
        val bitmap = view.drawToBitmap()
        val out = File(screenshotsDir, "devlens_$noteId.png")
        out.outputStream().use { stream ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 90, stream)
        }
        bitmap.recycle()
        out.absolutePath
    }.getOrNull()

    fun exportBundle(output: OutputStream, notes: List<DevLensNote>) {
        ZipOutputStream(output).use { archive ->
            archive.putNextEntry(ZipEntry("DevLens.md"))
            archive.write(DevLensMarkdownExporter.export(notes).toByteArray(Charsets.UTF_8))
            archive.closeEntry()
            val snapshot = JSONArray()
            notes.forEach { note ->
                val path = note.target.screenshotPath?.substringAfterLast('/')?.substringAfterLast('\\')?.let { "screenshots/$it" }
                snapshot.put(noteToJson(note.copy(target = note.target.copy(screenshotPath = path))))
            }
            archive.putNextEntry(ZipEntry("notes.json"))
            archive.write(snapshot.toString(2).toByteArray(Charsets.UTF_8))
            archive.closeEntry()
            notes.mapNotNull { it.target.screenshotPath?.substringAfterLast('/')?.substringAfterLast('\\') }
                .distinct()
                .filter { it.matches(Regex("devlens_[a-fA-F0-9-]+[.]png")) }
                .forEach { name ->
                    val image = File(screenshotsDir, name)
                    if (image.isFile) {
                        archive.putNextEntry(ZipEntry("screenshots/$name"))
                        image.inputStream().use { it.copyTo(archive) }
                        archive.closeEntry()
                    }
                }
        }
    }

    private fun noteToJson(note: DevLensNote): JSONObject = JSONObject().apply {
        put("id", note.id)
        put("createdAtMillis", note.createdAtMillis)
        put("action", note.action.name)
        put("comment", note.comment)
        if (note.expected.isNotBlank()) put("expected", note.expected)
        if (note.actual.isNotBlank()) put("actual", note.actual)
        if (note.observedResult != DevLensObservedResult.NOT_TESTED) put("observedResult", note.observedResult.name)
        put("target", targetToJson(note.target))
    }

    private fun noteFromJson(obj: JSONObject): DevLensNote = DevLensNote(
        id = obj.getString("id"),
        createdAtMillis = obj.getLong("createdAtMillis"),
        action = DevLensAction.entries.firstOrNull { it.name == obj.optString("action") }
            ?: DevLensAction.EDIT,
        comment = obj.optString("comment", ""),
        target = targetFromJson(obj.getJSONObject("target")),
        expected = obj.optString("expected"),
        actual = obj.optString("actual"),
        observedResult = DevLensObservedResult.entries.firstOrNull { it.name == obj.optString("observedResult") }
            ?: DevLensObservedResult.NOT_TESTED
    )

    private fun targetToJson(t: DevLensTarget): JSONObject = JSONObject().apply {
        put("isScreenLevel", t.isScreenLevel)
        t.screenName?.let { put("screenName", it) }
        t.route?.let { put("route", it) }
        t.componentName?.let { put("componentName", it) }
        t.sourceFile?.let { put("sourceFile", it) }
        t.sourceLine?.let { put("sourceLine", it) }
        if (t.hierarchyPath.isNotEmpty()) put("hierarchyPath", JSONArray(t.hierarchyPath))
        t.boundsPx?.let { b ->
            put("boundsPx", JSONObject().apply {
                put("left", b.left)
                put("top", b.top)
                put("right", b.right)
                put("bottom", b.bottom)
            })
        }
        t.sizeDp?.let { put("sizeDp", it) }
        t.modifierSummary?.let { put("modifierSummary", it) }
        t.themeInfo?.let { th ->
            put("themeInfo", JSONObject().apply {
                put("isDark", th.isDark)
                put("fontScale", th.fontScale.toDouble())
                put("densityDpi", th.densityDpi)
                th.locale?.let { put("locale", it) }
                th.themeMode?.let { put("themeMode", it) }
            })
        }
        t.buildInfo?.let { bi ->
            put("buildInfo", JSONObject().apply {
                put("applicationId", bi.applicationId)
                put("versionName", bi.versionName)
                put("versionCode", bi.versionCode)
                bi.buildType?.let { put("buildType", it) }
            })
        }
        t.screenshotPath?.let { put("screenshotPath", it) }
        t.semanticId?.let { put("semanticId", it) }
        if (t.displayText.isNotEmpty()) put("displayText", JSONArray(t.displayText))
        if (t.registeredActions.isNotEmpty()) put("registeredActions", JSONArray(t.registeredActions))
    }

    private fun JSONObject.readStringList(key: String): List<String> =
        optJSONArray(key)?.let { row -> List(row.length()) { row.getString(it) } }.orEmpty()

    private fun targetFromJson(obj: JSONObject): DevLensTarget {
        val hierarchy = obj.optJSONArray("hierarchyPath")?.let { arr ->
            List(arr.length()) { idx -> arr.getString(idx) }
        } ?: emptyList()
        val bounds = obj.optJSONObject("boundsPx")?.let { b ->
            DevLensBounds(b.getInt("left"), b.getInt("top"), b.getInt("right"), b.getInt("bottom"))
        }
        val theme = obj.optJSONObject("themeInfo")?.let { th ->
            DevLensThemeInfo(
                isDark = th.getBoolean("isDark"),
                fontScale = th.getDouble("fontScale").toFloat(),
                densityDpi = th.getInt("densityDpi"),
                locale = th.optString("locale").takeIf { it.isNotEmpty() },
                themeMode = th.optString("themeMode").takeIf { it.isNotEmpty() }
            )
        }
        val build = obj.optJSONObject("buildInfo")?.let { bi ->
            DevLensBuildInfo(
                applicationId = bi.getString("applicationId"),
                versionName = bi.getString("versionName"),
                versionCode = bi.getLong("versionCode"),
                buildType = bi.optString("buildType").takeIf { it.isNotEmpty() }
            )
        }
        return DevLensTarget(
            isScreenLevel = obj.optBoolean("isScreenLevel", false),
            screenName = obj.optString("screenName").takeIf { it.isNotEmpty() },
            route = obj.optString("route").takeIf { it.isNotEmpty() },
            componentName = obj.optString("componentName").takeIf { it.isNotEmpty() },
            sourceFile = obj.optString("sourceFile").takeIf { it.isNotEmpty() },
            sourceLine = if (obj.has("sourceLine")) obj.getInt("sourceLine") else null,
            hierarchyPath = hierarchy,
            boundsPx = bounds,
            sizeDp = obj.optString("sizeDp").takeIf { it.isNotEmpty() },
            modifierSummary = obj.optString("modifierSummary").takeIf { it.isNotEmpty() },
            themeInfo = theme,
            buildInfo = build,
            screenshotPath = obj.optString("screenshotPath").takeIf { it.isNotEmpty() },
            semanticId = obj.optString("semanticId").takeIf(String::isNotEmpty),
            displayText = obj.readStringList("displayText"),
            registeredActions = obj.readStringList("registeredActions")
        )
    }
}
