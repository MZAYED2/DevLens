package com.mohamedzayed.devlens

import kotlin.math.pow
import kotlin.math.roundToInt
import org.json.JSONObject

/**
 * Autonomous UI audit thresholds based on WCAG 2.1 contrast and
 * Apple HIG (44dp) / Android Material (48dp) touch-target standards.
 */
internal object DevLensDesignSpec {
    const val SPEC_VERSION = "4.1.0"
    const val MIN_TOUCH_TARGET_APPLE_DP = 44f
    const val MIN_TOUCH_TARGET_ANDROID_DP = 48f
    const val MIN_CONTRAST_NORMAL = 4.5
    const val MIN_CONTRAST_LARGE = 3.0
    const val OVERFLOW_TOLERANCE_PX = 2
}

internal enum class DevLensSeverity(val label: String) {
    FAIL("fail"),
    WARN("warn")
}

internal data class DevLensAuditFinding(
    val ruleId: String,
    val severity: DevLensSeverity,
    val target: String,
    val actual: String,
    val expected: String,
    val suggestion: String
) {
    fun json(): JSONObject = JSONObject().apply {
        put("ruleId", ruleId)
        put("severity", severity.label)
        put("target", target)
        put("actual", actual)
        put("expected", expected)
        put("suggestion", suggestion)
    }
}

internal data class DevLensAuditReport(
    val specVersion: String = DevLensDesignSpec.SPEC_VERSION,
    val score: Int,
    val checkedNodes: Int,
    val findings: List<DevLensAuditFinding>
) {
    val failCount: Int get() = findings.count { it.severity == DevLensSeverity.FAIL }
    val warnCount: Int get() = findings.count { it.severity == DevLensSeverity.WARN }

    fun summaryJson(): JSONObject = JSONObject().apply {
        put("specVersion", specVersion)
        put("score", score)
        put("checkedNodes", checkedNodes)
        put("failCount", failCount)
        put("warnCount", warnCount)
    }
}

internal object DevLensAuditor {
    private val interactiveActions = setOf("OnClick", "OnLongClick", "SetText", "PerformImeAction")
    private val palettePairs = listOf(
        "onSurface" to "surface",
        "onBackground" to "background",
        "onPrimary" to "primary",
        "onSurfaceVariant" to "surfaceVariant",
        "error" to "surface"
    )

    fun audit(blueprint: DevLensBlueprint): DevLensAuditReport {
        val findings = mutableListOf<DevLensAuditFinding>()
        val density = blueprint.density.takeIf { it > 0f } ?: 1f
        val viewport = blueprint.target.boundsPx

        // 1. WCAG contrast audit on recorded opaque theme pairs
        for ((fgKey, bgKey) in palettePairs) {
            val fg = blueprint.palette[fgKey] ?: continue
            val bg = blueprint.palette[bgKey] ?: continue
            val ratio = contrastRatio(fg, bg) ?: continue
            if (ratio < DevLensDesignSpec.MIN_CONTRAST_NORMAL) {
                val severity = if (ratio < DevLensDesignSpec.MIN_CONTRAST_LARGE) {
                    DevLensSeverity.FAIL
                } else {
                    DevLensSeverity.WARN
                }
                findings += DevLensAuditFinding(
                    ruleId = "CONTRAST",
                    severity = severity,
                    target = "$fgKey / $bgKey",
                    actual = "${"%.2f".format(ratio)}:1 ($fg on $bg)",
                    expected = ">= 4.50:1",
                    suggestion = "Increase luminance separation between $fgKey and $bgKey."
                )
            }
        }

        // 2. Semantic touch target, accessibility label, and viewport bounds audit
        val semantics = blueprint.semantics.orEmpty()
        for (node in semantics) {
            val isInteractive = node.actions.any { it in interactiveActions }
            val nodeName = node.tag ?: node.labels.firstOrNull()?.take(32) ?: "node#${node.id}"

            if (isInteractive && node.bounds.widthPx > 0 && node.bounds.heightPx > 0) {
                val wDp = node.bounds.widthPx / density
                val hDp = node.bounds.heightPx / density
                val minDim = minOf(wDp, hDp)
                if (minDim < DevLensDesignSpec.MIN_TOUCH_TARGET_APPLE_DP) {
                    findings += DevLensAuditFinding(
                        ruleId = "TOUCH_TARGET",
                        severity = DevLensSeverity.FAIL,
                        target = nodeName,
                        actual = "${wDp.roundToInt()}x${hDp.roundToInt()}dp",
                        expected = ">= 44x44dp (48dp recommended)",
                        suggestion = "Expand touch target padding or minimum size to at least 44-48dp."
                    )
                } else if (minDim < DevLensDesignSpec.MIN_TOUCH_TARGET_ANDROID_DP) {
                    findings += DevLensAuditFinding(
                        ruleId = "TOUCH_TARGET",
                        severity = DevLensSeverity.WARN,
                        target = nodeName,
                        actual = "${wDp.roundToInt()}x${hDp.roundToInt()}dp",
                        expected = ">= 48x48dp",
                        suggestion = "Consider expanding Android Material touch target to 48dp."
                    )
                }

                if (node.labels.isEmpty() && node.state.isEmpty()) {
                    findings += DevLensAuditFinding(
                        ruleId = "A11Y_LABEL",
                        severity = DevLensSeverity.FAIL,
                        target = nodeName,
                        actual = "missing contentDescription/text",
                        expected = "descriptive accessibility label",
                        suggestion = "Add text or semantics contentDescription for TalkBack/VoiceOver."
                    )
                }
            }

            if (viewport != null && node.bounds.area > 0 && "ScrollBy" !in node.actions) {
                val tol = DevLensDesignSpec.OVERFLOW_TOLERANCE_PX
                val intersects = node.bounds.left < viewport.right && node.bounds.right > viewport.left &&
                    node.bounds.top < viewport.bottom && node.bounds.bottom > viewport.top
                if (intersects && (node.bounds.left < viewport.left - tol || node.bounds.right > viewport.right + tol)) {
                    findings += DevLensAuditFinding(
                        ruleId = "BOUNDS_OVERFLOW",
                        severity = DevLensSeverity.WARN,
                        target = nodeName,
                        actual = "${node.bounds.left}..${node.bounds.right}px",
                        expected = "${viewport.left}..${viewport.right}px",
                        suggestion = "Check horizontal clipping or missing width constraint."
                    )
                }
            }
        }

        val penalty = findings.sumOf { if (it.severity == DevLensSeverity.FAIL) 12L else 4L }.toInt()
        val score = (100 - penalty).coerceIn(0, 100)
        return DevLensAuditReport(
            score = score,
            checkedNodes = semantics.size,
            findings = findings
        )
    }

    /**
     * Computes WCAG 2.2 relative luminance contrast ratio for two opaque `#AARRGGBB` or `#RRGGBB` colors.
     * Returns null if either color is malformed or translucent (`alpha < 255`).
     */
    fun contrastRatio(fgHex: String, bgHex: String): Double? {
        val fg = parseOpaqueRgb(fgHex) ?: return null
        val bg = parseOpaqueRgb(bgHex) ?: return null
        val l1 = relativeLuminance(fg)
        val l2 = relativeLuminance(bg)
        val lighter = maxOf(l1, l2)
        val darker = minOf(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }

    private fun parseOpaqueRgb(hex: String): Triple<Int, Int, Int>? {
        val clean = hex.trim().removePrefix("#")
        val value = clean.toLongOrNull(16) ?: return null
        return when (clean.length) {
            6 -> Triple(((value shr 16) and 0xFF).toInt(), ((value shr 8) and 0xFF).toInt(), (value and 0xFF).toInt())
            8 -> {
                val alpha = ((value shr 24) and 0xFF).toInt()
                if (alpha < 255) return null
                Triple(((value shr 16) and 0xFF).toInt(), ((value shr 8) and 0xFF).toInt(), (value and 0xFF).toInt())
            }
            else -> null
        }
    }

    private fun relativeLuminance(rgb: Triple<Int, Int, Int>): Double {
        fun channel(c: Int): Double {
            val s = c / 255.0
            return if (s <= 0.04045) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(rgb.first) + 0.7152 * channel(rgb.second) + 0.0722 * channel(rgb.third)
    }
}
