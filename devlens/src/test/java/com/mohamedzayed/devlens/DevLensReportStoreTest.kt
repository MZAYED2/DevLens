package com.mohamedzayed.devlens

import java.io.ByteArrayOutputStream
import java.io.File
import java.time.Instant
import java.util.zip.ZipInputStream
import kotlin.io.path.createTempDirectory
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DevLensReportStoreTest {
    @Test
    fun legacyCaptureStaysByteExactAcrossEditsAndRepeatedSave() {
        val root = createTempDirectory("devlens-reports").toFile()
        try {
            val original = "# DevLens Screen Blueprint\n\n{\"screen\":\"REPORTS\",\"capturedUtc\":\"2026-12-12T00:00:00Z\"}\n"
            val prior = File(root, "blueprints/example.md").apply {
                requireNotNull(parentFile).mkdirs()
                writeText(original)
            }
            val store = DevLensReportStore(root)
            val existing = store.list().single()
            assertEquals("Financial Analytics", existing.title)
            assertEquals("New", store.state(existing.id).status)
            store.update(existing.id) { it.confirmShared(it.revision, Instant.EPOCH) }
            val updated = store.update(existing.id) { it.edit("Put total above the chart.\nPreserve Â£10.0100.") }
            val reopened = DevLensReportStore(root)
            assertEquals("Updated", reopened.state(existing.id).status)
            assertEquals(2, updated.revision)
            assertEquals(1, updated.sharedRevision)
            assertEquals(Instant.EPOCH, updated.sharedAt)
            store.saveCapture(existing.id, "must not replace original")
            assertEquals(original, prior.readText())
            assertEquals(1, reopened.list().size)
            val markdown = existing.markdown(updated)
            assertTrue(markdown.contains("## Desired Changes"))
            assertTrue(markdown.contains("> Preserve Â£10.0100."))
            assertTrue(markdown.contains("2026-12-12T00:00:00Z"))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun confirmationMarksOnlyTheExportedRevisionWithoutResolving() {
        val newer = ReportState().edit("next revision")
        val staleReceipt = newer.confirmShared(1, Instant.EPOCH)
        assertEquals("Updated", staleReceipt.status)
        assertFalse(staleReceipt.resolved)
        assertFalse(staleReceipt.archived)
        val shared = staleReceipt.copy(resolved = true, archived = true).confirmShared(2, Instant.ofEpochSecond(5))
        assertEquals("Shared", shared.status)
        assertTrue(shared.resolved && shared.archived)
        assertEquals(shared, shared.confirmShared(1, Instant.EPOCH))
    }

    @Test
    fun attachmentExportContainsStandaloneMarkdownAndOptionalImage() {
        val image = File.createTempFile("devlens-image", ".png")
        try {
            image.writeBytes(byteArrayOf(1, 2, 3))
            val documents = listOf(ReportDocument("fixture", "# Report\n\n> Desired feedback", image))
            val bundle = documentExport("Fixture", documents)
            val output = ByteArrayOutputStream()
            bundle.write(output)
            assertEquals("application/zip", bundle.mime)
            ZipInputStream(output.toByteArray().inputStream()).use { input ->
                assertEquals("DevLens-fixture.md", input.nextEntry.name)
                assertTrue(input.readBytes().decodeToString().contains("Desired feedback"))
                assertEquals("screenshots/${image.name}", input.nextEntry.name)
                assertArrayEquals(byteArrayOf(1, 2, 3), input.readBytes())
            }
            assertEquals("text/markdown", documentExport("Fixture", listOf(documents.single().copy(screenshot = null))).mime)
        } finally {
            image.delete()
        }
    }
}
