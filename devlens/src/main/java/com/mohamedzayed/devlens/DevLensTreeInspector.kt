@file:OptIn(androidx.compose.ui.tooling.data.UiToolingDataApi::class)

package com.mohamedzayed.devlens

import androidx.compose.runtime.tooling.CompositionData
import androidx.compose.ui.tooling.data.Group
import androidx.compose.ui.tooling.data.UiToolingDataApi
import androidx.compose.ui.tooling.data.asTree
import androidx.compose.ui.unit.IntRect
import kotlin.math.roundToInt

/**
 * Inspects live Compose [CompositionData] via `ui-tooling-data` without fabricating missing metadata.
 */
object DevLensTreeInspector {

    private data class Candidate(
        val group: Group,
        val path: List<String>,
        val bounds: DevLensBounds,
        val depth: Int,
        val parent: Candidate?
    )

    /**
     * Finds the deepest/smallest Compose element at ([tapX], [tapY]) in root coordinates.
     * Returns null if no non-empty Compose group bounds contain the tap point.
     */
    @OptIn(UiToolingDataApi::class)
    fun hitTest(
        tables: Set<CompositionData>,
        tapX: Float,
        tapY: Float,
        density: Float,
        screenName: String?,
        route: String?,
        themeInfo: DevLensThemeInfo?,
        buildInfo: DevLensBuildInfo?,
        selectParent: Boolean = false,
        viewport: DevLensBounds? = null
    ): DevLensTarget? {
        val ix = tapX.roundToInt()
        val iy = tapY.roundToInt()
        val candidates = mutableListOf<Candidate>()

        for (table in tables) {
            val root = runCatching { table.asTree() }.getOrNull() ?: continue
            collectCandidates(
                group = root,
                ancestors = emptyList(),
                depth = 0,
                parent = null,
                tapX = ix,
                tapY = iy,
                viewport = viewport,
                out = candidates
            )
        }

        val best = candidates.minWithOrNull(
            compareBy<Candidate>(
                { it.group.name.isToolingDetail() },
                { it.bounds.area },
                { it.group.location == null },
                { it.depth }
            )
        ) ?: return null

        return buildTarget(
            candidate = if (selectParent) best.selectableParent() ?: return null else best,
            density = density,
            screenName = screenName,
            route = route,
            themeInfo = themeInfo,
            buildInfo = buildInfo
        )
    }

    /**
     * Captures screen-level metadata without fabricating element-level details.
     */
    fun captureScreenTarget(
        screenName: String?,
        route: String?,
        widthPx: Int,
        heightPx: Int,
        density: Float,
        themeInfo: DevLensThemeInfo?,
        buildInfo: DevLensBuildInfo?
    ): DevLensTarget {
        val bounds = if (widthPx > 0 && heightPx > 0) DevLensBounds(0, 0, widthPx, heightPx) else null
        return DevLensTarget(
            isScreenLevel = true,
            screenName = screenName?.takeIf { it.isNotBlank() },
            route = route?.takeIf { it.isNotBlank() },
            boundsPx = bounds,
            sizeDp = bounds?.let { formatSizeDp(it, density) },
            themeInfo = themeInfo,
            buildInfo = buildInfo
        )
    }

    @OptIn(UiToolingDataApi::class)
    private fun collectCandidates(
        group: Group,
        ancestors: List<String>,
        depth: Int,
        parent: Candidate?,
        tapX: Int,
        tapY: Int,
        viewport: DevLensBounds?,
        out: MutableList<Candidate>
    ) {
        val label = group.name?.takeIf { it.isNotBlank() }
        if (label == "DevLensCaptureDialog" || label == "DevLensReviewDialog") return

        val nextAncestors = if (label != null && ancestors.lastOrNull() != label) {
            ancestors + label
        } else {
            ancestors
        }

        val box = viewport?.let {
            group.box.intersect(IntRect(it.left, it.top, it.right, it.bottom))
        } ?: group.box
        val candidate = if (box.isSelectableAt(tapX, tapY) && (label != null || group.location != null)) {
            Candidate(
                group = group,
                path = nextAncestors,
                bounds = DevLensBounds(box.left, box.top, box.right, box.bottom),
                depth = depth,
                parent = parent
            ).also(out::add)
        } else null

        for (child in group.children) {
            collectCandidates(child, nextAncestors, depth + 1, candidate ?: parent, tapX, tapY, viewport, out)
        }
    }

    private fun Candidate.selectableParent(): Candidate? =
        generateSequence(parent) { it.parent }
            .firstOrNull { it.bounds != bounds && !it.group.name.isToolingDetail() }

    private fun String?.isToolingDetail(): Boolean = this == null || this in setOf(
        "Layout", "ReusableComposeNode", "BasicText", "CompositionLocalProvider", "ProvideCommonCompositionLocals"
    ) || startsWith("DevLens") || contains('$')

    private fun IntRect.isSelectableAt(x: Int, y: Int): Boolean =
        width > 0 && height > 0 && x in left until right && y in top until bottom

    @OptIn(UiToolingDataApi::class)
    private fun buildTarget(
        candidate: Candidate,
        density: Float,
        screenName: String?,
        route: String?,
        themeInfo: DevLensThemeInfo?,
        buildInfo: DevLensBuildInfo?
    ): DevLensTarget {
        val loc = candidate.group.location
        val modSummary = candidate.group.modifierInfo
            .mapNotNull { it.modifier.javaClass.simpleName.takeIf(String::isNotBlank) }
            .distinct()
            .take(6)
            .joinToString(", ")
            .takeIf { it.isNotBlank() }

        return DevLensTarget(
            isScreenLevel = false,
            screenName = screenName?.takeIf { it.isNotBlank() },
            route = route?.takeIf { it.isNotBlank() },
            componentName = candidate.group.name?.takeIf { it.isNotBlank() }
                ?: candidate.path.lastOrNull(),
            sourceFile = loc?.sourceFile?.takeIf { it.isNotBlank() },
            sourceLine = loc?.lineNumber?.takeIf { it > 0 },
            hierarchyPath = candidate.path.takeLast(8),
            boundsPx = candidate.bounds,
            sizeDp = formatSizeDp(candidate.bounds, density),
            modifierSummary = modSummary,
            themeInfo = themeInfo,
            buildInfo = buildInfo
        )
    }

    internal fun formatSizeDp(bounds: DevLensBounds, density: Float): String? {
        if (density <= 0f) return null
        val w = (bounds.widthPx / density).roundToInt()
        val h = (bounds.heightPx / density).roundToInt()
        return "${w}x${h}dp"
    }
}
