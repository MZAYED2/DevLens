package com.mohamedzayed.devlens

import java.time.Instant

/**
 * Formats DevLens notes into compact, token-efficient Markdown without fabricating missing fields.
 */
object DevLensMarkdownExporter {

    fun export(notes: List<DevLensNote>): String {
        if (notes.isEmpty()) return "# DevLens Notes\n\nNo notes captured."
        return buildString {
            appendLine("# DevLens Notes (${notes.size})")
            notes.firstNotNullOfOrNull { it.target.buildInfo }?.let { b ->
                val bt = b.buildType?.let { " ($it)" } ?: ""
                appendLine("- Build: `${b.applicationId}` ${b.versionName} (${b.versionCode})$bt")
            }
            notes.forEachIndexed { index, note ->
                val t = note.target
                val title = buildString {
                    append(t.componentName ?: if (t.isScreenLevel) "Screen" else "Element")
                    t.screenName?.let { append(" @ $it") }
                    t.route?.takeIf { it != t.screenName }?.let { append(" (`$it`)") }
                }
                appendLine()
                appendLine("${index + 1}. **[${note.action.label}]** $title")
                appendLine("   - ID: `${note.id}` | UTC: ${Instant.ofEpochMilli(note.createdAtMillis)}")
                if (note.comment.isNotBlank()) {
                    val lines = note.comment.trim().lines()
                    appendLine("   - Comment: ${lines.first()}")
                    lines.drop(1).forEach { appendLine("     > $it") }
                }
                appendLine("   - Observed result (user report): ${note.observedResult.label}")
                appendLine("   - Registered actions (not executed by DevLens): ${t.registeredActions.joinToString().ifBlank { "unavailable" }}")
                appendLine("   - Expected behavior: ${note.expected.ifBlank { "unavailable" }}")
                appendLine("   - Actual behavior: ${note.actual.ifBlank { "unavailable" }}")
                t.semanticId?.let { appendLine("   - Captured semantic identifier: `$it`") }
                if (t.displayText.isNotEmpty()) appendLine("   - Displayed text / description: ${org.json.JSONArray(t.displayText)}")
                if (t.sourceFile == null) appendLine("   - Source: unavailable")
                if (t.boundsPx == null) appendLine("   - Bounds: unavailable")
                t.buildInfo?.let { build ->
                    appendLine("   - Build: `${build.applicationId}` ${build.versionName} (${build.versionCode})")
                }
                t.sourceFile?.let { file ->
                    val loc = t.sourceLine?.let { "$file:$it" } ?: file
                    appendLine("   - Source: `$loc`")
                }
                val layoutParts = buildList {
                    t.sizeDp?.let { add(it) }
                    t.boundsPx?.let { add("px(${it.left},${it.top},${it.right},${it.bottom})") }
                    t.modifierSummary?.let { add("mods: $it") }
                }
                if (layoutParts.isNotEmpty()) {
                    appendLine("   - Layout: ${layoutParts.joinToString(" | ")}")
                }
                if (t.hierarchyPath.isNotEmpty()) {
                    appendLine("   - Hierarchy: `${t.hierarchyPath.joinToString(" > ")}`")
                }
                t.themeInfo?.let { th ->
                    val mode = if (th.isDark) "dark" else "light"
                    val extra = listOfNotNull(
                        th.themeMode,
                        th.locale,
                        "fontScale=${th.fontScale}",
                        "${th.densityDpi}dpi"
                    ).joinToString(", ")
                    appendLine("   - Theme: $mode ($extra)")
                }
                t.screenshotPath?.let { path ->
                    val fileName = path.substringAfterLast('/').substringAfterLast('\\')
                    appendLine("   - Screenshot: `screenshots/$fileName`")
                }
            }
        }.trimEnd()
    }
}
