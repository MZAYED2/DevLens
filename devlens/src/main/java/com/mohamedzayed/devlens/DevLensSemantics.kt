package com.mohamedzayed.devlens

import android.view.View
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.AccessibilityAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties as Property
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import kotlin.math.roundToInt
import org.json.JSONArray
import org.json.JSONObject

internal const val devLensControlsTag = "devlens.controls"

internal data class DevLensSemanticRecord(
    val id: String,
    val parent: String?,
    val bounds: DevLensBounds,
    val tag: String?,
    val labels: List<String>,
    val actions: List<String>,
    val state: Map<String, String>,
    val typography: Map<String, String>
) {
    fun json() = JSONObject().apply {
        put("id", id)
        put("parent", parent ?: JSONObject.NULL)
        put("boundsPx", bounds.json())
        tag?.let { put("testTag", it) }
        if (labels.isNotEmpty()) put("displayTextOrDescription", JSONArray(labels))
        if (actions.isNotEmpty()) put("registeredActions", JSONArray(actions))
        if (state.isNotEmpty()) put("state", JSONObject(state))
        if (typography.isNotEmpty()) put("textLayout", JSONObject(typography))
    }
}

internal fun View.captureDevLensSemantics(): List<DevLensSemanticRecord>? {
    val root = (this as? RootForTest)?.semanticsOwner?.unmergedRootSemanticsNode ?: return null
    return buildList {
        fun visit(node: SemanticsNode, parent: String?, index: Int) {
            if (size >= 900) return
            val config = node.config
            val tag = config.getOrNull(Property.TestTag)
            if (tag == devLensControlsTag) return
            val id = if (parent == null) "s" else "$parent.$index"
            val box = node.boundsInRoot
            val bounds = DevLensBounds(box.left.roundToInt(), box.top.roundToInt(),
                box.right.roundToInt(), box.bottom.roundToInt())
            val password = Property.Password in config
            val labels = if (password) emptyList() else buildList {
                config.getOrNull(Property.Text)?.mapTo(this) { it.text }
                config.getOrNull(Property.EditableText)?.text?.let(::add)
                config.getOrNull(Property.ContentDescription)?.let(::addAll)
            }.distinct()
            val actions = buildList {
                config.forEach { (key, value) ->
                    if (value is AccessibilityAction<*> && value.action != null &&
                        key.name in userActionNames) add(key.name)
                }
                config.getOrNull(SemanticsActions.CustomActions)?.forEach { add("Custom: ${it.label}") }
            }
            val state = buildMap {
                if (Property.Disabled in config) put("disabled", "true")
                if (password) put("password", "text withheld")
                config.getOrNull(Property.Role)?.let { put("role", it.toString()) }
                config.getOrNull(Property.Selected)?.let { put("selected", it.toString()) }
                config.getOrNull(Property.Focused)?.let { put("focused", it.toString()) }
                config.getOrNull(Property.ToggleableState)?.let { put("toggle", it.name) }
                config.getOrNull(Property.StateDescription)?.let { put("description", it) }
                config.getOrNull(Property.ProgressBarRangeInfo)?.let { put("progress", it.toString()) }
                config.getOrNull(Property.HorizontalScrollAxisRange)?.let {
                    put("horizontalScroll", runCatching { "${it.value()} / ${it.maxValue()}" }.getOrDefault("unavailable"))
                }
                config.getOrNull(Property.VerticalScrollAxisRange)?.let {
                    put("verticalScroll", runCatching { "${it.value()} / ${it.maxValue()}" }.getOrDefault("unavailable"))
                }
            }
            val layouts = mutableListOf<TextLayoutResult>()
            if (!password) runCatching {
                config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
            }
            val typography = layouts.singleOrNull()?.let { result ->
                result.layoutInput.style.devLensFields() + mapOf(
                    "lines" to result.lineCount.toString(),
                    "overflow" to result.hasVisualOverflow.toString(),
                    "layoutPx" to "${result.size.width} Ã— ${result.size.height}"
                )
            }.orEmpty()
            add(DevLensSemanticRecord(id, parent, bounds, tag, labels, actions, state, typography))
            node.children.forEachIndexed { childIndex, child -> visit(child, id, childIndex) }
        }
        visit(root, null, 0)
    }
}

private val userActionNames = setOf(
    "OnClick", "OnLongClick", "ScrollBy", "ScrollToIndex", "SetText", "SetSelection",
    "InsertTextAtCursor", "SetProgress", "Dismiss", "Expand", "Collapse",
    "PageUp", "PageDown", "PageLeft", "PageRight", "CopyText", "CutText", "PasteText",
    "RequestFocus"
)

internal fun List<DevLensSemanticRecord>.nearestActionable(x: Float, y: Float): DevLensSemanticRecord? {
    val hits = filter {
        x >= it.bounds.left && x < it.bounds.right && y >= it.bounds.top && y < it.bounds.bottom &&
            (it.actions.isNotEmpty() || it.labels.isNotEmpty())
    }.sortedBy { it.bounds.area }
    val label = hits.firstOrNull { it.labels.isNotEmpty() }
    val action = hits.firstOrNull { it.actions.isNotEmpty() }
    return if (action != null && label != null && label.id.startsWith("${action.id}.")) {
        action.copy(labels = label.labels)
    } else action ?: label
}

internal fun DevLensBounds.json() = JSONArray(listOf(left, top, right, bottom))
