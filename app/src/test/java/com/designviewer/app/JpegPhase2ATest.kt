package com.designviewer.app

import com.designviewer.app.android.DocumentIdentity
import com.designviewer.app.android.RecentFileEntry
import com.designviewer.app.model.AppLanguage
import com.designviewer.app.model.CanvasDomainOps
import com.designviewer.app.model.DesignFormat
import com.designviewer.app.model.JpegDocument
import com.designviewer.app.model.LoadedDesignDocument
import com.designviewer.app.model.ProjectContextSnapshot
import com.designviewer.app.model.ProjectIntelligenceBuilder
import com.designviewer.app.ui.components.formatFromName
import com.designviewer.app.ui.components.shortFormatCode
import com.designviewer.app.ui.home.resolveHomeFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JpegPhase2ATest {

    @Test
    fun jpegExtensionDetectionCoversCaseAndMultiDotNames() {
        val validNames = listOf(
            "site_photo.jpg",
            "site_photo.JPG",
            "floorplan.jpeg",
            "floorplan.JPEG",
            "building.elevation.v2.JpEg"
        )
        for (name in validNames) {
            assertEquals("Expected JPEG for $name", DesignFormat.JPEG, DesignFormat.fromExtension(name))
        }
    }

    @Test
    fun jpegMagicByteDetectionWorksWithoutExtension() {
        val jpegHeader = byteArrayOf(
            0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(),
            0x00, 0x10, 'J'.code.toByte(), 'F'.code.toByte(), 'I'.code.toByte(), 'F'.code.toByte()
        )
        assertTrue(DesignFormat.hasJpegSignature(jpegHeader))
        assertEquals(DesignFormat.JPEG, DesignFormat.fromFileNameOrBytes("extensionless_photo", jpegHeader))
        assertEquals(DesignFormat.JPEG, DesignFormat.fromFileNameOrBytes(null, jpegHeader))
    }

    @Test
    fun invalidAndCorruptSignaturesAreRejected() {
        val pngHeader = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        val gifHeader = "GIF89a".toByteArray(Charsets.US_ASCII)
        val plainText = "not an image".toByteArray(Charsets.UTF_8)

        assertFalse(DesignFormat.hasJpegSignature(ByteArray(0)))
        assertFalse(DesignFormat.hasJpegSignature(byteArrayOf(0xFF.toByte(), 0xD8.toByte())))
        assertFalse(DesignFormat.hasJpegSignature(pngHeader))
        assertFalse(DesignFormat.hasJpegSignature(gifHeader))
        assertFalse(DesignFormat.hasJpegSignature(plainText))

        assertNull(DesignFormat.fromFileNameOrBytes("unknown.bin", pngHeader))
        assertNull(DesignFormat.fromFileNameOrBytes("unknown", plainText))
        assertNull(DesignFormat.fromFileNameOrBytes("unknown", ByteArray(0)))
    }

    @Test
    fun jpegDocumentModelAndInspectorReportExposeExpectedMetadata() {
        val doc = JpegDocument(
            filePath = "/cache/jpeg_doc_test.jpg",
            fileSizeBytes = 245_760L,
            rawWidth = 1200,
            rawHeight = 800,
            uprightWidth = 800,
            uprightHeight = 1200,
            exifOrientation = 6
        )
        val loaded = LoadedDesignDocument.Jpeg("facade.jpg", doc)
        assertEquals(DesignFormat.JPEG, loaded.format)
        assertEquals(245_760L, CanvasDomainOps.estimateLoadedFileSize(loaded))

        val report = ProjectIntelligenceBuilder.buildInspectorReport(
            ProjectContextSnapshot(document = loaded, fileSizeBytes = doc.fileSizeBytes, language = AppLanguage.EN)
        )
        assertEquals("JPG", report.formatBadge)
        assertTrue(report.subtitle.contains("800×1200 px"))
        assertTrue(report.subtitle.contains("JPEG"))
    }

    @Test
    fun documentIdentityProducesStableDistinctFingerprintsForJpegBytes() {
        val a = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 1, 2, 3, 4)
        val aCopy = a.copyOf()
        val b = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 1, 2, 3, 5)

        val idA1 = DocumentIdentity.computeFingerprint(a)
        val idA2 = DocumentIdentity.computeFingerprint(aCopy)
        val idB = DocumentIdentity.computeFingerprint(b)

        assertEquals(32, idA1.length)
        assertEquals(idA1, idA2)
        assertNotEquals(idA1, idB)
    }

    @Test
    fun existingFormatDetectionRegressionsRemainIntact() {
        assertEquals(DesignFormat.PSD, DesignFormat.fromExtension("poster.psd"))
        assertEquals(DesignFormat.AI, DesignFormat.fromExtension("plan.ai"))
        assertEquals(DesignFormat.PDF, DesignFormat.fromExtension("sheet.pdf"))
        assertEquals(DesignFormat.INDD, DesignFormat.fromExtension("book.indd"))
        assertEquals(DesignFormat.IDML, DesignFormat.fromExtension("book.idml"))
        assertEquals(DesignFormat.SVG, DesignFormat.fromExtension("diagram.svg"))
        assertEquals(DesignFormat.TIFF, DesignFormat.fromExtension("scan.tif"))
        assertEquals(DesignFormat.TIFF, DesignFormat.fromExtension("scan.tiff"))
        assertEquals(DesignFormat.ARCHICAD_3D, DesignFormat.fromExtension("house.dae"))
        assertEquals(DesignFormat.ARCHICAD_3D, DesignFormat.fromExtension("house.obj"))
        assertEquals(DesignFormat.ARCHICAD_3D, DesignFormat.fromExtension("house.glb"))
    }

    @Test
    fun programBadgesAndHomeFormatResolveJpegCorrectly() {
        assertEquals(DesignFormat.JPEG, formatFromName("JPG"))
        assertEquals(DesignFormat.JPEG, formatFromName("JPEG"))
        assertEquals("JPG", shortFormatCode(DesignFormat.JPEG))

        val jpgEntry = RecentFileEntry(
            uriString = "content://test/site.jpg",
            fileName = "site.jpg",
            formatName = "JPG",
            lastOpenedMs = 1L
        )
        val jpegEntry = RecentFileEntry(
            uriString = "content://test/plan.v2.JPEG",
            fileName = "plan.v2.JPEG",
            formatName = "JPEG",
            lastOpenedMs = 2L
        )
        assertEquals(DesignFormat.JPEG, resolveHomeFormat(jpgEntry))
        assertEquals(DesignFormat.JPEG, resolveHomeFormat(jpegEntry))
    }

    @Test
    fun misleadingJpegExtensionWithPngBytesFailsSignatureCheck() {
        val pngHeader = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        assertFalse(DesignFormat.hasJpegSignature(pngHeader))
        // DocumentLoader.loadFromUri() rejects this mismatch via require(hasJpegSignature(headerSlice)).
        assertEquals(DesignFormat.JPEG, DesignFormat.fromFileNameOrBytes("fake.jpg", pngHeader))
    }

    @Test
    fun magicBytesTakePrecedenceOverMisleadingExtensionAndPreserveAi() {
        val jpegHeader = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())
        assertEquals(DesignFormat.JPEG, DesignFormat.fromFileNameOrBytes("misnamed.pdf", jpegHeader))
        assertEquals(DesignFormat.JPEG, DesignFormat.fromFileNameOrBytes("misnamed.psd", jpegHeader))
        assertEquals(DesignFormat.JPEG, DesignFormat.fromFileNameOrBytes("misnamed.tif", jpegHeader))

        val psdHeader = "8BPS".toByteArray(Charsets.US_ASCII)
        assertEquals(DesignFormat.PSD, DesignFormat.fromFileNameOrBytes("wrong.jpg", psdHeader))

        val pdfHeader = "%PDF-1.7".toByteArray(Charsets.US_ASCII)
        assertEquals(DesignFormat.AI, DesignFormat.fromFileNameOrBytes("vector.ai", pdfHeader))
        assertEquals(DesignFormat.PDF, DesignFormat.fromFileNameOrBytes("doc.jpg", pdfHeader))
    }

    @Test
    fun computeSampleSizeBoundsNormalHugeAndEdgeDimensions() {
        val decoder = com.designviewer.app.android.JpegImageDecoder
        assertEquals(1, decoder.computeSampleSize(800, 600, 2560))
        assertEquals(1, decoder.computeSampleSize(2560, 1440, 2560))
        assertEquals(2, decoder.computeSampleSize(4000, 3000, 2560))
        assertEquals(4, decoder.computeSampleSize(6000, 4000, 2560))
        assertEquals(8, decoder.computeSampleSize(20000, 15000, 2560))
        assertEquals(1, decoder.computeSampleSize(0, -10, 2560))
    }

    @Test
    fun cleanupOrphanTempFilesRespectsAgePatternActiveSetAndFailures() {
        val decoder = com.designviewer.app.android.JpegImageDecoder
        val dir = java.nio.file.Files.createTempDirectory("vellum_orphan_test_").toFile()
        try {
            val now = 10L * decoder.ORPHAN_TEMP_MAX_AGE_MS
            val oldTime = now - decoder.ORPHAN_TEMP_MAX_AGE_MS - 1_000L
            val recentTime = now - decoder.ORPHAN_TEMP_MAX_AGE_MS + 60_000L

            val oldOrphan = java.io.File(dir, "jpeg_doc_old.jpg").apply { writeText("old"); setLastModified(oldTime) }
            val recentFile = java.io.File(dir, "jpeg_doc_recent.jpg").apply { writeText("recent"); setLastModified(recentTime) }
            val activeOld = java.io.File(dir, "jpeg_doc_active.jpg").apply { writeText("active"); setLastModified(oldTime) }
            val wrongExt = java.io.File(dir, "jpeg_doc_wrong.png").apply { writeText("png"); setLastModified(oldTime) }
            val wrongPrefix = java.io.File(dir, "other_doc.jpg").apply { writeText("other"); setLastModified(oldTime) }
            val subDir = java.io.File(dir, "jpeg_doc_dir.jpg").apply { mkdirs(); setLastModified(oldTime) }

            val deleted = decoder.cleanupOrphanTempFiles(
                cacheDir = dir,
                activeFilePaths = setOf(activeOld.absolutePath),
                nowMs = now
            )

            assertEquals(1, deleted)
            assertFalse(oldOrphan.exists())
            assertTrue(recentFile.exists())
            assertTrue(activeOld.exists())
            assertTrue(wrongExt.exists())
            assertTrue(wrongPrefix.exists())
            assertTrue(subDir.exists())

            val failedNames = mutableListOf<String>()
            val failTarget = java.io.File(dir, "jpeg_doc_locked.jpg").apply { writeText("locked"); setLastModified(oldTime) }
            val deletedOnFail = decoder.cleanupOrphanTempFiles(
                cacheDir = dir,
                activeFilePaths = setOf(activeOld.absolutePath),
                nowMs = now,
                deleteFile = { f ->
                    if (f.name == failTarget.name) throw SecurityException("denied") else false
                },
                onDeleteFailed = { failedNames.add(it) }
            )
            assertEquals(0, deletedOnFail)
            assertTrue(failTarget.exists())
            assertEquals(listOf("jpeg_doc_locked.jpg"), failedNames)

            // Non-existent directory (listFiles() == null) returns 0 safely.
            assertEquals(0, decoder.cleanupOrphanTempFiles(java.io.File(dir, "does_not_exist"), nowMs = now))
        } finally {
            dir.deleteRecursively()
        }
    }
}
