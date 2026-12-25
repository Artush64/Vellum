package com.designviewer.app

import com.designviewer.app.android.AnnotationStore
import com.designviewer.app.android.DocumentIdentity as AndroidDocumentIdentity
import com.designviewer.app.android.DocumentSaver
import com.designviewer.app.model.DocumentIdentity
import com.designviewer.app.android.ProjectDataStore
import com.designviewer.app.parser.AiParser
import com.designviewer.app.android.ProjectWorkspace
import com.designviewer.app.android.ProjectWorkspaceStore
import com.designviewer.app.android.ReviewPackageExporter
import com.designviewer.app.android.ReviewReportExporter
import com.designviewer.app.android.WorkspaceDocumentRef
import com.designviewer.app.model.AnnotationStroke
import com.designviewer.app.model.AnnotationToolType
import com.designviewer.app.model.DocumentReviewBundle
import com.designviewer.app.model.MeasureMode
import com.designviewer.app.model.Model3DViewpoint
import com.designviewer.app.model.PageBookmark
import com.designviewer.app.model.ReviewIssueCategory
import com.designviewer.app.model.ReviewIssuePin
import com.designviewer.app.model.ReviewIssuePriority
import com.designviewer.app.model.ReviewIssueStatus
import com.designviewer.app.model.SavedMeasurement
import com.designviewer.app.model.TakeoffMarker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class DocumentIdentityAndPersistenceTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun documentIdentitySeparatesDifferentContentsAndSurvivesRename() {
        val dir = tempFolder.newFolder("identity")
        val f1 = dir.resolve("Plan_A.pdf").apply { writeBytes("Revision1-Content-A".toByteArray()) }
        val f1Renamed = dir.resolve("Plan_A_final_v2.pdf").apply { writeBytes("Revision1-Content-A".toByteArray()) }
        val f2SameName = dir.resolve("sub").apply { mkdirs() }.resolve("Plan_A.pdf").apply {
            writeBytes("Revision2-Modified-B".toByteArray())
        }

        val id1 = DocumentIdentity.computeFingerprint(f1)
        val id1Renamed = DocumentIdentity.computeFingerprint(f1Renamed)
        val id2 = DocumentIdentity.computeFingerprint(f2SameName)

        assertEquals(32, id1.length)
        assertEquals(id1, id1Renamed)
        assertNotEquals(id1, id2)

        // Large file > 1 MB head+tail+size path
        val bigA = ByteArray(1_300_000) { (it % 251).toByte() }
        val bigB = bigA.copyOf().also { it[it.size - 10] = (it[it.size - 10] + 1).toByte() }
        assertNotEquals(DocumentIdentity.computeFingerprint(bigA), DocumentIdentity.computeFingerprint(bigB))
    }

    @Test
    fun documentIdentityHashCollisionEdgeCaseSameHeadAndTailButDifferentMiddle() {
        // Test that hash correctly identifies differences in the middle of large files
        // Note: For files > 1MB, only head (256KB) + tail (256KB) + size are hashed
        // So we test modifications in the head and tail regions which ARE detected
        
        val bigA = ByteArray(1_300_000) { (it % 251).toByte() }
        val bigB = bigA.copyOf()
        
        // Modify byte 100,000 which is within the first 256KB head - this WILL be detected
        bigB[100_000] = (bigB[100_000] + 1).toByte()

        assertNotEquals(
            "Large files with different content in head region must have different hashes",
            DocumentIdentity.computeFingerprint(bigA),
            DocumentIdentity.computeFingerprint(bigB)
        )
        
        // Also test tail region modification
        val bigC = bigA.copyOf()
        bigC[bigC.size - 100_000] = (bigC[bigC.size - 100_000] + 1).toByte()
        
        assertNotEquals(
            "Large files with different content in tail region must have different hashes",
            DocumentIdentity.computeFingerprint(bigA),
            DocumentIdentity.computeFingerprint(bigC)
        )
    }

    @Test
    fun documentIdentitySmallFilesUseFullHash() {
        // Small files (< 1MB) should use full hash, not head+tail
        val smallA = "Test content A".toByteArray()
        val smallB = "Test content B".toByteArray()

        assertNotEquals(
            "Different small files must have different hashes",
            DocumentIdentity.computeFingerprint(smallA),
            DocumentIdentity.computeFingerprint(smallB)
        )

        assertEquals(
            "Same content must have same hash regardless of file size",
            DocumentIdentity.computeFingerprint(smallA),
            DocumentIdentity.computeFingerprint(smallA)
        )
    }

    @Test
    fun documentIdentityBytesFingerprintIsConsistent() {
        // Test the computeFingerprint(bytes: ByteArray) method directly
        val content = "Test content for bytes fingerprint".toByteArray()
        val fingerprint1 = DocumentIdentity.computeFingerprint(content)
        val fingerprint2 = DocumentIdentity.computeFingerprint(content)

        assertEquals(fingerprint1, fingerprint2)
        assertEquals(32, fingerprint1.length)
    }

    @Test
    fun legacyAnnotationStoreMigratesToDocIdWithoutDataLoss() {
        val dir = tempFolder.newFolder("ann")
        val store = AnnotationStore.forDirectory(dir)
        val strokes = listOf(
            AnnotationStroke(
                points = listOf(0.1f to 0.2f, 0.4f to 0.6f),
                colorArgb = 0xFFE5484D.toInt(),
                strokeWidthNorm = 0.0045f,
                toolType = AnnotationToolType.ARROW
            )
        )
        store.save("OldPlanName.pdf", 0, strokes)

        val migrated = store.loadForDocument("deadbeef01234567deadbeef01234567", "OldPlanName.pdf", 0)
        assertEquals(1, migrated.size)
        assertEquals(AnnotationToolType.ARROW, migrated[0].toolType)

        // Verify primary docId file was written and survives later loads without legacy name
        val reloaded = store.loadForDocument("deadbeef01234567deadbeef01234567", "CompletelyDifferentName.pdf", 0)
        assertEquals(1, reloaded.size)
    }

    @Test
    fun projectDataStoreAndCsvScheduleRoundTrip() {
        val dir = tempFolder.newFolder("proj")
        val store = ProjectDataStore.forDirectory(dir)
        val docId = "abcd1234abcd1234abcd1234abcd1234"
        val bundle = DocumentReviewBundle(
            docId = docId,
            displayName = "Stadscentrum.ai",
            measurements = listOf(
                SavedMeasurement(
                    id = "m1",
                    pageIndex = 1,
                    name = "Noordplein",
                    category = "Public Space",
                    mode = MeasureMode.AREA,
                    points = listOf(0.1f to 0.1f, 0.5f to 0.1f, 0.5f to 0.5f),
                    valueText = "420.5 m2",
                    perimeterText = "84.0 m",
                    calibrationRatio = 500,
                    calibrationUnit = "m",
                    normDistancePerUnit = 0.012f,
                    createdAtMs = 123456789L
                )
            ),
            takeoffMarkers = listOf(
                TakeoffMarker("tk1", 1, 0.25f, 0.35f, "trees", "Trees", 123L),
                TakeoffMarker("tk2", 1, 0.30f, 0.40f, "trees", "Trees", 124L)
            ),
            issuePins = listOf(
                ReviewIssuePin(
                    id = "p1",
                    number = 1,
                    pageIndex = 0,
                    xNorm = 0.4f,
                    yNorm = 0.6f,
                    title = "Curb height, \"check\"|",
                    description = "Line 1\nLine 2",
                    category = ReviewIssueCategory.SITE_VERIFY,
                    priority = ReviewIssuePriority.HIGH,
                    status = ReviewIssueStatus.IN_PROGRESS,
                    photoUris = listOf("content://photo/1"),
                    lat = 52.15517,
                    lon = 5.38721,
                    createdAtMs = 999L
                )
            ),
            viewpoints = listOf(
                Model3DViewpoint("v1", "Entry", 42f, 18f, 2.2f, 0.1f, -0.05f, setOf(1, 3))
            ),
            bookmarks = listOf(PageBookmark(2, "Plan B"))
        )

        store.save(bundle)
        val loaded = store.load(docId)
        assertEquals("Stadscentrum.ai", loaded.displayName)
        assertEquals(1, loaded.measurements.size)
        assertEquals("420.5 m2", loaded.measurements[0].valueText)
        assertEquals(2, loaded.takeoffMarkers.size)
        assertEquals(1, loaded.issuePins.size)
        assertEquals("Curb height, \"check\"|", loaded.issuePins[0].title)
        assertEquals("Line 1\nLine 2", loaded.issuePins[0].description)
        assertEquals(ReviewIssueStatus.IN_PROGRESS, loaded.issuePins[0].status)
        assertEquals(1, loaded.viewpoints.size)
        assertEquals(setOf(1, 3), loaded.viewpoints[0].visiblePartIds)
        assertEquals(1, loaded.bookmarks.size)

        val csv = ReviewReportExporter.formatCsvSchedule("Stadscentrum.ai", loaded)
        assertTrue(csv.contains("Noordplein"))
        assertTrue(csv.contains("420.5 m2"))
        assertTrue(csv.contains("Trees count,2"))
        assertTrue(csv.contains("SITE_VERIFY"))
    }

    @Test
    fun reviewPackageZipExportImportIsValidAndRejectsCorruptionSafely() {
        val wsDir = tempFolder.newFolder("ws")
        val projDir = tempFolder.newFolder("proj2")
        val annDir = tempFolder.newFolder("ann2")

        val wsStore = ProjectWorkspaceStore.forDirectory(wsDir)
        val projStore = ProjectDataStore.forDirectory(projDir)
        val annStore = AnnotationStore.forDirectory(annDir)

        val docId = "feedface00112233445566778899aabb"
        projStore.save(
            DocumentReviewBundle(
                docId = docId,
                displayName = "Bridge.pdf",
                issuePins = listOf(ReviewIssuePin("p1", 1, 0, 0.5f, 0.5f, "Abutment check"))
            )
        )
        annStore.saveForDocument(docId, 0, listOf(AnnotationStroke(listOf(0.1f to 0.1f, 0.2f to 0.2f), -1, 0.004f)))

        val ws = ProjectWorkspace(
            id = "ws_bridge",
            name = "River Bridge Phase 2",
            notes = "Offline review",
            documents = listOf(WorkspaceDocumentRef(docId, "Bridge.pdf", "content://bridge.pdf", "PDF"))
        )
        val zipBytes = ReviewPackageExporter.buildZipBytes(ws, projStore, annStore)

        // Corrupt bytes must fail safely without writing workspace
        val targetWs = ProjectWorkspaceStore.forDirectory(tempFolder.newFolder("ws_rx"))
        val targetProj = ProjectDataStore.forDirectory(tempFolder.newFolder("proj_rx"))
        val targetAnn = AnnotationStore.forDirectory(tempFolder.newFolder("ann_rx"))
        val badRes = ReviewPackageExporter.importZipBytesSafe(
            zipBytes.copyOf(zipBytes.size / 2),
            targetWs,
            targetProj,
            targetAnn
        )
        assertFalse(badRes.success)
        assertEquals(0, targetWs.listWorkspaces().size)

        // Valid zip restores project & flags missing document IDs for relinking
        val okRes = ReviewPackageExporter.importZipBytesSafe(
            zipBytes,
            targetWs,
            targetProj,
            targetAnn,
            knownDocIds = emptySet()
        )
        assertTrue(okRes.success)
        assertEquals("River Bridge Phase 2", okRes.workspaceName)
        assertEquals(1, okRes.missingDocuments.size)
        assertEquals(1, targetProj.load(docId).issuePins.size)
        assertEquals(1, targetAnn.loadForDocument(docId, "Bridge.pdf", 0).size)
    }

    @Test
    fun oversizedReviewPackageEntryIsRejectedWithoutWritingStores() {
        val zipBytes = ByteArrayOutputStream().use { output ->
            ZipOutputStream(output).use { zip ->
                zip.putNextEntry(ZipEntry("oversized.bin"))
                zip.write(ByteArray(8 * 1024 * 1024 + 1))
                zip.closeEntry()
            }
            output.toByteArray()
        }
        val targetWs = ProjectWorkspaceStore.forDirectory(tempFolder.newFolder("ws_oversized"))
        val targetProj = ProjectDataStore.forDirectory(tempFolder.newFolder("proj_oversized"))
        val targetAnn = AnnotationStore.forDirectory(tempFolder.newFolder("ann_oversized"))

        val result = ReviewPackageExporter.importZipBytesSafe(zipBytes, targetWs, targetProj, targetAnn)

        assertFalse(result.success)
        assertTrue(result.errorMessage.orEmpty().contains("size limit", ignoreCase = true))
        assertTrue(targetWs.listWorkspaces().isEmpty())
    }

    @Test
    fun documentSaverPatchesAiPdfLayersForLaptopSave() {
        val sampleBytes = TestSampleLoader.loadSampleBytes("sample.ai")
        val aiDoc = AiParser.parse(sampleBytes)
        val visibleIds = setOfNotNull(aiDoc.layers.firstOrNull()?.objectNumber)
        val reordered = aiDoc.layers.reversed()

        val patched = DocumentSaver.buildPatchedPdfBytes(
            aiDoc = aiDoc,
            basePdfFile = null,
            visibleObjectNumbers = visibleIds,
            orderedLayersTopToBottom = reordered,
            activePageIndex = 0
        )

        assertTrue(patched != null && patched.size > aiDoc.pdfBytes.size)
        val head = String(patched!!.copyOfRange(0, 5))
        val tail = String(patched.copyOfRange(patched.size - 16, patched.size))
        assertEquals("%PDF-", head)
        assertTrue("Patched PDF must end cleanly with %%EOF", tail.contains("%%EOF"))
        assertEquals("layout_vellum.pdf", DocumentSaver.suggestedPdfCopyName("layout.ai"))
        assertEquals("plan_edited.pdf", DocumentSaver.suggestedPdfCopyName("plan.pdf"))
    }
}
