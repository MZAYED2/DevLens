package com.mohamedzayed.devlens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.io.path.createTempDirectory

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DevLensCoreTest {

    @Test
    fun storageRoundTripsEditDeleteAndClearNotes() {
        val dir = createTempDirectory("devlens-test").toFile()
        try {
            val storage = DevLensStorage(dir)
            assertTrue(storage.loadNotes().isEmpty())

            val note = DevLensNote(
                id = "note-1",
                createdAtMillis = 1_730_000_000_000L,
                action = DevLensAction.DESIGN,
                comment = "Tighten card padding",
                target = DevLensTarget(
                    isScreenLevel = false,
                    screenName = "HOME",
                    componentName = "BalanceCard",
                    sourceFile = "HomeScreen.kt",
                    sourceLine = 142,
                    hierarchyPath = listOf("AppShell", "HomeScreen", "BalanceCard"),
                    boundsPx = DevLensBounds(10, 20, 310, 120),
                    sizeDp = "100x33dp",
                    themeInfo = DevLensThemeInfo(isDark = true, fontScale = 1.0f, densityDpi = 480, locale = "en-US"),
                    buildInfo = DevLensBuildInfo("com.example.demo", "0.3.3-beta-dev", 12L, "dev")
                )
            )

            assertEquals(1, storage.addNote(note).size)
            assertEquals(note, storage.loadNotes().single())

            val edited = storage.updateNote("note-1", DevLensAction.EDIT, "Updated comment")
            assertEquals(DevLensAction.EDIT, edited.single().action)
            assertEquals("Updated comment", edited.single().comment)

            assertTrue(storage.deleteNote("note-1").isEmpty())
            storage.addNote(note)
            assertTrue(storage.clearNotes().isEmpty())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun markdownExporterFormatsCompactOutputAndNeverFabricatesMissingFields() {
        val note = DevLensNote(
            id = "n2",
            createdAtMillis = 1_730_000_000_000L,
            action = DevLensAction.BROKEN,
            comment = "Button clips on narrow width",
            target = DevLensTarget(
                isScreenLevel = false,
                screenName = "ACCOUNTS",
                componentName = "QuickActionPill",
                sourceFile = null,
                sourceLine = null,
                hierarchyPath = emptyList(),
                boundsPx = null,
                sizeDp = null,
                buildInfo = DevLensBuildInfo("com.example.demo", "0.3.3-beta-dev", 12L, "dev")
            )
        )

        val md = DevLensMarkdownExporter.export(listOf(note))
        assertTrue(md.contains("# DevLens Notes (1)"))
        assertTrue(md.contains("**[Broken]** QuickActionPill @ ACCOUNTS"))
        assertTrue(md.contains("Comment: Button clips on narrow width"))
        assertTrue(md.contains("Source: unavailable"))
        assertFalse(md.contains("Layout:"))
        assertFalse(md.contains("Hierarchy:"))
        assertFalse(md.contains("Screenshot:"))
    }

    @Test
    fun exportBundleIncludesMarkdownJsonAndRelativeScreenshot() {
        val root = java.io.File.createTempFile("devlens-bundle", "").apply { delete(); mkdir() }
        try {
            val png = java.io.File(root, "screenshots/devlens_abc.png").apply {
                parentFile?.mkdirs()
                writeBytes(byteArrayOf(1, 2, 3))
            }
            val note = DevLensNote(
                action = DevLensAction.EDIT,
                comment = "Ø§Ø®ØªØ¨Ø§Ø±\nSecond line",
                target = DevLensTarget(isScreenLevel = true, screenshotPath = png.absolutePath)
            )
            val output = java.io.ByteArrayOutputStream()
            DevLensStorage(root).exportBundle(output, listOf(note))
            val entries = mutableMapOf<String, ByteArray>()
            java.util.zip.ZipInputStream(output.toByteArray().inputStream()).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    entries[entry.name] = zip.readBytes()
                }
            }
            assertTrue(entries.getValue("DevLens.md").decodeToString().contains("     > Second line"))
            assertTrue(entries.getValue("notes.json").decodeToString().contains(note.id))
            assertFalse(entries.getValue("notes.json").decodeToString().contains(root.absolutePath))
            assertEquals(listOf<Byte>(1, 2, 3), entries.getValue("screenshots/devlens_abc.png").toList())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun standaloneBlueprintKeepsExactDisplayedAmountsAndSeparatesActionEvidence() {
        val value = "EGP 1,234.5600 Â· Ù¡Ù¢Ù£Ù«Ù¤Ù¥"
        val bounds = DevLensBounds(24, 96, 324, 160)
        val semantic = DevLensSemanticRecord("s.0", "s", bounds, "confirm", listOf(value),
            listOf("OnClick"), mapOf("role" to "Button"), mapOf("fontSize" to "16.sp"))
        val layout = org.json.JSONObject().put("id", "l0").put("boundsPx", bounds.json())
            .put("component", "Button").put("sourceFile", "QuickAdd.kt").put("sourceLine", 52)
        val result = DevLensBlueprint(
            DevLensTarget(true, "Quick Add", "HOME", boundsPx = DevLensBounds(0, 0, 360, 720)),
            1f, "Ltr", mapOf("primary" to "#FF112233"), listOf(semantic), listOf(layout), false
        ).markdown()
        assertTrue(result.contains(value))
        assertTrue(result.contains("[24,96,324,160]"))
        assertTrue(result.contains("QuickAdd.kt"))
        assertTrue(result.contains("confirm"))
        assertTrue(result.contains("OnClick"))
        assertTrue(result.contains("not executed or verified"))
        assertTrue(result.contains("not attached"))
        assertTrue(result.contains("Uncomposed lazy items"))
    }

    @Test
    fun inspectionUsesTheHitControlAndItsNestedLabel() {
        val control = DevLensSemanticRecord("s.1", "s", DevLensBounds(0, 0, 100, 80), "transfer",
            emptyList(), listOf("OnClick"), emptyMap(), emptyMap())
        val text = DevLensSemanticRecord("s.1.0", "s.1", DevLensBounds(20, 10, 80, 50), null,
            listOf("Transfer"), emptyList(), emptyMap(), emptyMap())
        val hit = listOf(control, text).nearestActionable(40f, 30f)
        assertEquals("transfer", hit?.tag)
        assertEquals(listOf("Transfer"), hit?.labels)
        assertEquals(listOf("OnClick"), hit?.actions)
        assertNull(listOf(control, text).nearestActionable(110f, 10f))
    }

    @Test
    fun functionalFeedbackRoundTripsIndependentlyOfRegisteredActions() {
        val root = createTempDirectory("devlens-feedback").toFile()
        try {
            val storage = DevLensStorage(root)
            val note = DevLensNote(action = DevLensAction.BROKEN, comment = "sample",
                target = DevLensTarget(false, "Notifications", registeredActions = listOf("OnClick")),
                expected = "Open Activity", actual = "Stayed on screen",
                observedResult = DevLensObservedResult.FAILS)
            storage.addNote(note)
            assertEquals(note, storage.loadNotes().single())
            val markdown = DevLensMarkdownExporter.export(listOf(note))
            assertTrue(markdown.contains("Registered actions (not executed by DevLens): OnClick"))
            assertTrue(markdown.contains("Observed result (user report): Observed failing"))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun formatSizeDpReturnsNullForInvalidDensityAndExactDpOtherwise() {
        val bounds = DevLensBounds(0, 0, 300, 150)
        assertNull(DevLensTreeInspector.formatSizeDp(bounds, 0f))
        assertEquals("100x50dp", DevLensTreeInspector.formatSizeDp(bounds, 3.0f))
    }
}
