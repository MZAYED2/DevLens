package com.mohamedzayed.devlens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DevLensAuditTest {
    @Test
    fun contrastRatioMatchesWcagAndFlagsLowContrastPair() {
        val bw = DevLensAuditor.contrastRatio("#FFFFFFFF", "#FF000000")
        assertNotNull(bw)
        assertEquals(21.0, bw!!, 0.05)

        val blueprint = DevLensBlueprint(
            target = DevLensTarget(isScreenLevel = true, screenName = "HOME"),
            density = 2f,
            direction = "Ltr",
            palette = mapOf("onSurface" to "#FF999999", "surface" to "#FFFFFFFF"),
            semantics = emptyList(),
            layout = emptyList(),
            layoutLimited = false
        )
        val report = DevLensAuditor.audit(blueprint)
        assertTrue(report.findings.any { it.ruleId == "CONTRAST" && it.severity == DevLensSeverity.FAIL })
    }

    @Test
    fun auditFlagsSmallTouchTargetAndMissingLabelAndIncludesInMarkdown() {
        val blueprint = DevLensBlueprint(
            target = DevLensTarget(
                isScreenLevel = true,
                screenName = "HOME",
                boundsPx = DevLensBounds(0, 0, 800, 1600)
            ),
            density = 2f,
            direction = "Ltr",
            palette = mapOf("onSurface" to "#FF111111", "surface" to "#FFFFFFFF"),
            semantics = listOf(
                DevLensSemanticRecord(
                    id = "1",
                    parent = null,
                    bounds = DevLensBounds(10, 10, 70, 70), // 30x30dp at density 2
                    tag = "tiny.btn",
                    labels = emptyList(),
                    actions = listOf("OnClick"),
                    state = emptyMap(),
                    typography = emptyMap()
                )
            ),
            layout = emptyList(),
            layoutLimited = false
        )

        val report = DevLensAuditor.audit(blueprint)
        assertEquals(2, report.failCount)
        assertTrue(report.findings.any { it.ruleId == "TOUCH_TARGET" && it.target == "tiny.btn" })
        assertTrue(report.findings.any { it.ruleId == "A11Y_LABEL" && it.target == "tiny.btn" })

        val markdown = blueprint.markdown()
        assertTrue(markdown.contains("## Autonomous Audit (Design Studio V4.1)"))
        assertTrue(markdown.contains("\"ruleId\":\"TOUCH_TARGET\""))
        assertTrue(markdown.contains("\"ruleId\":\"A11Y_LABEL\""))
    }
}
