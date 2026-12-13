package com.mohamedzayed.devlens

import java.util.UUID

/**
 * Feedback action categories for DevLens annotations.
 */
enum class DevLensAction(val label: String) {
    REMOVE("Remove"),
    EDIT("Edit"),
    ADD("Add"),
    MOVE("Move"),
    BROKEN("Broken"),
    DESIGN("Design")
}

/**
 * Pixel bounding box in root window coordinates.
 */
data class DevLensBounds(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
) {
    val widthPx: Int get() = (right - left).coerceAtLeast(0)
    val heightPx: Int get() = (bottom - top).coerceAtLeast(0)
    val area: Long get() = widthPx.toLong() * heightPx.toLong()
}

/**
 * Build metadata captured from the running app.
 */
data class DevLensBuildInfo(
    val applicationId: String,
    val versionName: String,
    val versionCode: Long,
    val buildType: String? = null
) {
    companion object
}

/**
 * Theme and display metadata captured from Compose/Configuration.
 */
data class DevLensThemeInfo(
    val isDark: Boolean,
    val fontScale: Float,
    val densityDpi: Int,
    val locale: String? = null,
    val themeMode: String? = null
)

/**
 * Captured metadata for a selected Compose element or screen.
 * Missing fields remain null and are never fabricated.
 */
data class DevLensTarget(
    val isScreenLevel: Boolean,
    val screenName: String? = null,
    val route: String? = null,
    val componentName: String? = null,
    val sourceFile: String? = null,
    val sourceLine: Int? = null,
    val hierarchyPath: List<String> = emptyList(),
    val boundsPx: DevLensBounds? = null,
    val sizeDp: String? = null,
    val modifierSummary: String? = null,
    val themeInfo: DevLensThemeInfo? = null,
    val buildInfo: DevLensBuildInfo? = null,
    val screenshotPath: String? = null,
    val displayText: List<String> = emptyList(),
    val registeredActions: List<String> = emptyList(),
    val semanticId: String? = null
)

/**
 * Persisted DevLens feedback note.
 */
data class DevLensNote(
    val id: String = UUID.randomUUID().toString(),
    val createdAtMillis: Long = System.currentTimeMillis(),
    val action: DevLensAction,
    val comment: String,
    val target: DevLensTarget,
    val expected: String = "",
    val actual: String = "",
    val observedResult: DevLensObservedResult = DevLensObservedResult.NOT_TESTED
)

enum class DevLensObservedResult(val label: String) {
    NOT_TESTED("Not tested"), WORKS("Observed working"), FAILS("Observed failing")
}
