@file:OptIn(androidx.compose.ui.tooling.data.UiToolingDataApi::class)

package com.mohamedzayed.devlens

import android.view.View
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.tooling.CompositionData
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.tooling.data.Group
import androidx.compose.ui.tooling.data.asTree
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import java.time.Instant
import org.json.JSONArray
import org.json.JSONObject

internal data class DevLensBlueprint(
    val target: DevLensTarget,
    val density: Float,
    val direction: String,
    val palette: Map<String, String>,
    val semantics: List<DevLensSemanticRecord>?,
    val layout: List<JSONObject>,
    val layoutLimited: Boolean,
    val capturedAt: Instant = Instant.now()
) {
    fun markdown(screenshot: String? = null): String = buildString {
        appendLine("# DevLens Screen Blueprint")
        appendLine()
        appendLine("Use the viewport, parent links and measured bounds to reconstruct the captured state. " +
            "The layout and semantics trees are separate observations. Semantic labels include displayed text " +
            "and accessibility descriptions. Preserve displayed text verbatim. Registered actions were not executed or verified.")
        appendLine()
        val context = JSONObject().apply {
            put("screen", target.screenName ?: "unavailable")
            put("route", target.route ?: "unavailable")
            put("capturedUtc", capturedAt.toString())
            put("viewportPx", target.boundsPx?.json() ?: "unavailable")
            put("densityPxPerDp", density.toDouble())
            put("layoutDirection", direction)
            target.buildInfo?.let { put("build", "${it.applicationId} ${it.versionName} (${it.versionCode})") }
            target.themeInfo?.let {
                put("systemDark", it.isDark)
                put("locale", it.locale ?: "unavailable")
                put("fontScale", it.fontScale.toDouble())
                put("themeMode", it.themeMode ?: "unavailable")
            }
            put("observedThemePaletteArgb", JSONObject(palette))
            put("screenshot", screenshot ?: "not attached")
        }
        appendLine("## Capture context")
        appendLine()
        appendJsonLines(sequenceOf(context))
        appendLine()
        appendLine("## Layout hierarchy")
        appendLine()
        appendLine("Bounds are left, top, right, bottom in Compose root pixels. They provide measured dimensions, " +
            "relative alignment and spacing. Off-viewport composed groups may include prefetch content.")
        if (layoutLimited) appendLine("The layout snapshot reached its capture limit.")
        if (layout.isEmpty()) appendLine("Layout tooling unavailable for this surface.")
        else appendJsonLines(layout.asSequence())
        appendLine()
        appendLine("## Semantics hierarchy")
        appendLine()
        if (semantics == null) appendLine("Semantics unavailable for this surface.")
        else {
            if (semantics.size >= 900) appendLine("The semantics snapshot reached its capture limit.")
            appendJsonLines(semantics.asSequence().map { it.json() })
        }
        appendLine()
        appendLine("## Autonomous Audit (Design Studio V4.1)")
        appendLine()
        val audit = DevLensAuditor.audit(this@DevLensBlueprint)
        appendJsonLines(sequenceOf(audit.summaryJson()) + audit.findings.asSequence().map { it.json() })
        appendLine()
        appendLine("## Unavailable properties")
        appendLine()
        appendLine("- Any property absent from a row was unavailable for that node. Draw order, canvas effects, " +
            "exact padding/arrangement parameters, vector paths, resolved font files, and effective fills, strokes " +
            "and shapes may be unavailable. Captured arguments are runtime parameters and may be overridden by descendants.")
        appendLine("- Explicit test tags are app-provided identifiers. Path IDs are deterministic for this captured " +
            "structure and can change when sibling order or composition changes.")
        appendLine("- Uncomposed lazy items, other windows and external UI are unavailable. Capture again after scrolling " +
            "to document additional content. Action outcomes require separately recorded observations.")
    }
}

private fun StringBuilder.appendJsonLines(rows: Sequence<JSONObject>) {
    appendLine("```jsonl")
    rows.forEach { appendLine(it.toString().replace("`", "\\u0060")) }
    appendLine("```")
}

internal fun captureDevLensBlueprint(
    view: View,
    tables: Set<CompositionData>,
    target: DevLensTarget,
    density: Density,
    direction: String,
    palette: Map<String, String>
): DevLensBlueprint {
    val layout = mutableListOf<JSONObject>()
    var limited = false
    fun visit(group: Group, parent: String?, path: String) {
        if (layout.size >= 900) {
            limited = true
            return
        }
        val name = group.name
        if (name in excludedDevLensGroups) return
        val modifiers = group.modifierInfo
        if (modifiers.any { it.modifier.javaClass.simpleName == "TestTagElement" &&
                it.modifier.toString().contains(devLensControlsTag) }) return
        val rect = group.box
        val location = group.location
        val present = rect.width > 0 && rect.height > 0 &&
            ((name != null && !name.startsWith("DevLens") && name !in toolingWrappers) ||
                modifiers.isNotEmpty())
        val nextParent = if (present) path else parent
        if (present) {
            val bounds = DevLensBounds(rect.left, rect.top, rect.right, rect.bottom)
            val viewport = target.boundsPx
            val inViewport = viewport?.let {
                bounds.left < it.right && bounds.right > it.left &&
                    bounds.top < it.bottom && bounds.bottom > it.top
            }
            layout += JSONObject().apply {
                put("id", path)
                put("parent", parent ?: JSONObject.NULL)
                name?.let { put("component", it) }
                put("boundsPx", bounds.json())
                put("sizeDp", DevLensTreeInspector.formatSizeDp(bounds, density.density))
                inViewport?.let { put("intersectsViewport", it) }
                location?.sourceFile?.let { put("sourceFile", it) }
                location?.lineNumber?.takeIf { it > 0 }?.let { put("sourceLine", it) }
                val modifierNames = modifiers.map { it.modifier.javaClass.simpleName }.filter(String::isNotBlank)
                if (modifierNames.isNotEmpty()) put("modifierTypes", JSONArray(modifierNames))
                val parameters = JSONObject()
                group.parameters.forEach { parameter ->
                    runtimeParameter(parameter.value, bounds, density)?.let {
                        parameters.put(parameter.name, it)
                    }
                }
                if (parameters.length() > 0) put("runtimeArguments", parameters)
            }
        }
        group.children.forEachIndexed { index, child ->
            visit(child, nextParent, "$path.$index")
        }
    }
    tables.mapNotNull { runCatching { it.asTree() }.getOrNull() }
        .sortedWith(compareBy({ it.name.orEmpty() }, { it.box.left }, { it.box.top }, { it.box.width }, { it.box.height }))
        .forEachIndexed { index, root -> visit(root, null, "l$index") }
    return DevLensBlueprint(target, density.density, direction, palette,
        view.captureDevLensSemantics(), layout, limited)
}

private val excludedDevLensGroups = setOf(
    "DevLensCaptureDialog", "DevLensSavedReports", "DevLensBlueprintDialog", "DevLensDecoration"
)
private val toolingWrappers = setOf(
    "ReusableComposeNode", "ProvideCommonCompositionLocals", "CompositionLocalProvider", "Layout"
)

private fun runtimeParameter(value: Any?, bounds: DevLensBounds, density: Density): Any? = when (value) {
    is Color -> value.devLensArgb()
    is Dp -> value.takeIf { it.value.isFinite() }?.toString()
    is TextUnit -> value.takeUnless { it == TextUnit.Unspecified }?.toString()
    is TextStyle -> JSONObject(value.devLensFields())
    is ImageVector -> value.name.takeIf { it.isNotBlank() }?.let { "vector: $it" }
    is Alignment -> value.toString()
    is Alignment.Horizontal -> value.toString()
    is Alignment.Vertical -> value.toString()
    is Boolean -> value
    is BorderStroke -> JSONObject().apply {
        put("width", value.width.toString())
        (value.brush as? SolidColor)?.value?.devLensArgb()?.let { put("argb", it) }
    }
    is RoundedCornerShape -> {
        val size = Size(bounds.widthPx.toFloat(), bounds.heightPx.toFloat())
        JSONObject().apply {
            put("type", "RoundedCornerShape")
            put("logicalCornersPx", JSONArray(listOf(value.topStart, value.topEnd, value.bottomEnd, value.bottomStart)
                .map { it.toPx(size, density).toDouble() }))
        }
    }
    is Modifier -> value.foldIn(mutableListOf<String>()) { elements, element ->
        elements.apply { add(element.javaClass.simpleName) }
    }.takeIf { it.isNotEmpty() }?.let(::JSONArray)
    else -> null
}

internal fun Color.devLensArgb(): String? =
    takeUnless { it == Color.Unspecified }?.let { "#%08X".format(it.toArgb()) }

internal fun TextStyle.devLensFields(): Map<String, String> = buildMap {
    color.devLensArgb()?.let { put("argb", it) }
    background.devLensArgb()?.let { put("backgroundArgb", it) }
    if (fontSize != TextUnit.Unspecified) put("fontSize", fontSize.toString())
    if (lineHeight != TextUnit.Unspecified) put("lineHeight", lineHeight.toString())
    if (letterSpacing != TextUnit.Unspecified) put("letterSpacing", letterSpacing.toString())
    fontWeight?.let { put("weight", it.weight.toString()) }
    fontStyle?.let { put("fontStyle", it.toString()) }
    textDecoration?.let { put("decoration", it.toString()) }
    put("alignment", textAlign.toString())
}
