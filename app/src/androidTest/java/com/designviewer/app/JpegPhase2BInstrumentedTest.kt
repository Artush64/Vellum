package com.designviewer.app

import android.graphics.Bitmap
import android.graphics.Color
import android.media.ExifInterface
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.designviewer.app.android.DocumentLoader
import com.designviewer.app.android.JpegImageDecoder
import com.designviewer.app.android.JpegImageDecoder.JpegSession
import com.designviewer.app.android.JpegImageDecoder.TileDecodeResult
import com.designviewer.app.model.ImageTransformMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream

@RunWith(AndroidJUnit4::class)
class JpegPhase2BInstrumentedTest {

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    /**
     * Builds a real JPEG file with raw dimensions [rawW] x [rawH] and EXIF `TAG_ORIENTATION = orientation`.
     * The canonical upright pattern has:
     * - Top-Left: Red `(255, 0, 0)`
     * - Top-Right: Green `(0, 255, 0)`
     * - Bottom-Right: Blue `(0, 0, 255)`
     * - Bottom-Left: Yellow `(255, 255, 0)`
     * - Centered black calibration bar on a white background.
     */
    private fun createExifJpegFixture(
        prefix: String,
        rawW: Int,
        rawH: Int,
        orientation: Int,
        markerSize: Int = 120,
        barWidth: Int = 400,
        barHeight: Int = 40
    ): File {
        val uprightSize = ImageTransformMath.uprightDimensions(rawW, rawH, orientation)
        val upW = uprightSize.width
        val upH = uprightSize.height
        val rawPixels = IntArray(rawW * rawH)
        val barLeft = (upW - barWidth) / 2
        val barRight = barLeft + barWidth
        val barTop = (upH - barHeight) / 2
        val barBottom = barTop + barHeight

        for (uy in 0 until upH) {
            for (ux in 0 until upW) {
                val color = when {
                    ux < markerSize && uy < markerSize -> Color.RED
                    ux >= upW - markerSize && uy < markerSize -> Color.GREEN
                    ux >= upW - markerSize && uy >= upH - markerSize -> Color.BLUE
                    ux < markerSize && uy >= upH - markerSize -> Color.YELLOW
                    ux in barLeft until barRight && uy in barTop until barBottom -> Color.BLACK
                    else -> Color.WHITE
                }
                val rawPt = ImageTransformMath.uprightPxToRawPx(ux, uy, rawW, rawH, orientation)
                rawPixels[rawPt.y * rawW + rawPt.x] = color
            }
        }

        val rawBmp = Bitmap.createBitmap(rawPixels, rawW, rawH, Bitmap.Config.ARGB_8888)
        val file = File.createTempFile("${prefix}_o${orientation}_", ".jpg", context.cacheDir)
        try {
            FileOutputStream(file).use { out ->
                assertTrue(rawBmp.compress(Bitmap.CompressFormat.JPEG, 92, out))
            }
        } finally {
            rawBmp.recycle()
        }

        val exif = ExifInterface(file.absolutePath)
        exif.setAttribute(ExifInterface.TAG_ORIENTATION, orientation.toString())
        exif.saveAttributes()
        return file
    }

    private fun assertRed(pixel: Int, label: String) {
        assertTrue("$label R=${Color.red(pixel)}", Color.red(pixel) >= 200)
        assertTrue("$label G=${Color.green(pixel)}", Color.green(pixel) <= 55)
        assertTrue("$label B=${Color.blue(pixel)}", Color.blue(pixel) <= 55)
    }

    private fun assertGreen(pixel: Int, label: String) {
        assertTrue("$label R=${Color.red(pixel)}", Color.red(pixel) <= 55)
        assertTrue("$label G=${Color.green(pixel)}", Color.green(pixel) >= 200)
        assertTrue("$label B=${Color.blue(pixel)}", Color.blue(pixel) <= 55)
    }

    private fun assertBlue(pixel: Int, label: String) {
        assertTrue("$label R=${Color.red(pixel)}", Color.red(pixel) <= 55)
        assertTrue("$label G=${Color.green(pixel)}", Color.green(pixel) <= 55)
        assertTrue("$label B=${Color.blue(pixel)}", Color.blue(pixel) >= 200)
    }

    private fun assertYellow(pixel: Int, label: String) {
        assertTrue("$label R=${Color.red(pixel)}", Color.red(pixel) >= 200)
        assertTrue("$label G=${Color.green(pixel)}", Color.green(pixel) >= 200)
        assertTrue("$label B=${Color.blue(pixel)}", Color.blue(pixel) <= 55)
    }

    private fun assertBlack(pixel: Int, label: String) {
        assertTrue("$label R=${Color.red(pixel)}", Color.red(pixel) <= 55)
        assertTrue("$label G=${Color.green(pixel)}", Color.green(pixel) <= 55)
        assertTrue("$label B=${Color.blue(pixel)}", Color.blue(pixel) <= 55)
    }

    @Test
    fun allEightExifOrientationsDecodeUprightBaseAndAlignedTiles() {
        val rawW = 1200
        val rawH = 800
        val inset = 55

        for (orientation in 1..8) {
            val file = createExifJpegFixture("exif_test", rawW, rawH, orientation)
            try {
                val meta = JpegImageDecoder.inspectMetadata(file)
                val expectedUpright = ImageTransformMath.uprightDimensions(rawW, rawH, orientation)
                assertEquals("o=$orientation rawW", rawW, meta.rawWidth)
                assertEquals("o=$orientation rawH", rawH, meta.rawHeight)
                assertEquals("o=$orientation upW", expectedUpright.width, meta.uprightWidth)
                assertEquals("o=$orientation upH", expectedUpright.height, meta.uprightHeight)
                assertEquals("o=$orientation exif", orientation, meta.exifOrientation)

                val base = JpegImageDecoder.decodeBaseBitmap(
                    filePath = file.absolutePath,
                    rawWidth = meta.rawWidth,
                    rawHeight = meta.rawHeight,
                    exifOrientation = meta.exifOrientation,
                    maxDimPx = JpegImageDecoder.MAX_BASE_DIM_PX
                )
                assertNotNull("o=$orientation base bitmap", base)
                val bmp = base ?: error("base null")
                try {
                    assertEquals("o=$orientation base width", expectedUpright.width, bmp.width)
                    assertEquals("o=$orientation base height", expectedUpright.height, bmp.height)

                    assertRed(bmp.getPixel(inset, inset), "o=$orientation base TL")
                    assertGreen(bmp.getPixel(bmp.width - inset, inset), "o=$orientation base TR")
                    assertBlue(bmp.getPixel(bmp.width - inset, bmp.height - inset), "o=$orientation base BR")
                    assertYellow(bmp.getPixel(inset, bmp.height - inset), "o=$orientation base BL")
                    assertBlack(bmp.getPixel(bmp.width / 2, bmp.height / 2), "o=$orientation base center bar")

                    JpegSession(
                        tempFile = file,
                        rawWidth = meta.rawWidth,
                        rawHeight = meta.rawHeight,
                        exifOrientation = meta.exifOrientation,
                        deleteFileOnClose = false
                    ).use { session ->
                        // Verify TL, TR, BR, BL corner tiles & center tile alignment with base bitmap
                        val tlTileRes = session.decodeRegionTile(0f, 0f, 0.25f, 0.25f)
                        assertTrue("o=$orientation TL tile", tlTileRes is TileDecodeResult.Success)
                        val tlTile = (tlTileRes as TileDecodeResult.Success).tile
                        try {
                            assertRed(tlTile.bitmap.getPixel(inset, inset), "o=$orientation TL tile")
                        } finally {
                            tlTile.bitmap.recycle()
                        }

                        val trTileRes = session.decodeRegionTile(0.75f, 0f, 1f, 0.25f)
                        assertTrue("o=$orientation TR tile", trTileRes is TileDecodeResult.Success)
                        val trTile = (trTileRes as TileDecodeResult.Success).tile
                        try {
                            assertGreen(trTile.bitmap.getPixel(trTile.bitmap.width - inset, inset), "o=$orientation TR tile")
                        } finally {
                            trTile.bitmap.recycle()
                        }

                        val brTileRes = session.decodeRegionTile(0.75f, 0.75f, 1f, 1f)
                        assertTrue("o=$orientation BR tile", brTileRes is TileDecodeResult.Success)
                        val brTile = (brTileRes as TileDecodeResult.Success).tile
                        try {
                            assertBlue(
                                brTile.bitmap.getPixel(brTile.bitmap.width - inset, brTile.bitmap.height - inset),
                                "o=$orientation BR tile"
                            )
                        } finally {
                            brTile.bitmap.recycle()
                        }

                        val blTileRes = session.decodeRegionTile(0f, 0.75f, 0.25f, 1f)
                        assertTrue("o=$orientation BL tile", blTileRes is TileDecodeResult.Success)
                        val blTile = (blTileRes as TileDecodeResult.Success).tile
                        try {
                            assertYellow(blTile.bitmap.getPixel(inset, blTile.bitmap.height - inset), "o=$orientation BL tile")
                        } finally {
                            blTile.bitmap.recycle()
                        }
                    }
                } finally {
                    bmp.recycle()
                }
            } finally {
                file.delete()
            }
        }
    }

    @Test
    fun largeStressJpegCapsBaseAndTileDimensions() {
        val rawW = 6000
        val rawH = 4000
        val file = createExifJpegFixture("exif_stress", rawW, rawH, orientation = 6, markerSize = 400, barWidth = 800, barHeight = 120)
        try {
            val meta = JpegImageDecoder.inspectMetadata(file)
            assertEquals(4000, meta.uprightWidth)
            assertEquals(6000, meta.uprightHeight)

            val base = JpegImageDecoder.decodeBaseBitmap(
                filePath = file.absolutePath,
                rawWidth = meta.rawWidth,
                rawHeight = meta.rawHeight,
                exifOrientation = meta.exifOrientation,
                maxDimPx = JpegImageDecoder.MAX_BASE_DIM_PX
            )
            assertNotNull(base)
            val bmp = base ?: error("base null")
            try {
                assertTrue("base max <= 2560", maxOf(bmp.width, bmp.height) <= JpegImageDecoder.MAX_BASE_DIM_PX)
                assertTrue("base is portrait for orientation 6", bmp.height > bmp.width)
                assertRed(bmp.getPixel(40, 40), "stress base TL")
            } finally {
                bmp.recycle()
            }

            JpegSession(
                tempFile = file,
                rawWidth = meta.rawWidth,
                rawHeight = meta.rawHeight,
                exifOrientation = meta.exifOrientation,
                deleteFileOnClose = false
            ).use { session ->
                val res = session.decodeRegionTile(0.25f, 0.25f, 0.75f, 0.75f, maxDimPx = JpegImageDecoder.MAX_TILE_DIM_PX)
                assertTrue(res is TileDecodeResult.Success)
                val tile = (res as TileDecodeResult.Success).tile
                try {
                    assertTrue("tile max <= 1800", maxOf(tile.bitmap.width, tile.bitmap.height) <= JpegImageDecoder.MAX_TILE_DIM_PX)
                    assertBlack(tile.bitmap.getPixel(tile.bitmap.width / 2, tile.bitmap.height / 2), "stress tile center")
                } finally {
                    tile.bitmap.recycle()
                }
            }
        } finally {
            file.delete()
        }
    }

    private fun externalTestDir(): File =
        context.externalCacheDir ?: context.getExternalFilesDir(null) ?: error("No external test dir")

    private fun currentJpegTempNames(): Set<String> =
        context.cacheDir.listFiles()
            ?.filter { it.name.startsWith("jpeg_doc_") }
            ?.map { it.name }
            ?.toSet()
            .orEmpty()

    private fun createSimpleJpegBytes(w: Int = 120, h: Int = 80): ByteArray {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        try {
            bmp.eraseColor(Color.WHITE)
            bmp.setPixel(w / 2, h / 2, Color.RED)
            val baos = java.io.ByteArrayOutputStream()
            assertTrue(bmp.compress(Bitmap.CompressFormat.JPEG, 90, baos))
            return baos.toByteArray()
        } finally {
            bmp.recycle()
        }
    }

    @Test
    fun jpegSessionLifecycleHandlesCloseReplacementCancellationAndFailure() {
        val file1 = createExifJpegFixture("lifecycle_1", 1200, 800, orientation = 1)
        val file2 = createExifJpegFixture("lifecycle_2", 1200, 800, orientation = 3)
        try {
            val session1 = JpegSession(file1, 1200, 800, 1, deleteFileOnClose = true)
            val session2 = JpegSession(file2, 1200, 800, 3, deleteFileOnClose = true)

            // Cancelled request leaves file intact and returns Cancelled
            val cancelledRes = session1.decodeRegionTile(0f, 0f, 0.3f, 0.3f, isStillActive = { false })
            assertTrue(cancelledRes is TileDecodeResult.Cancelled)
            assertTrue(file1.exists())

            // Split close lifecycle: markClosing blocks new decodes, releaseResourcesAndDelete removes file
            session1.markClosing()
            assertTrue(session1.isClosed)
            assertTrue(session1.decodeRegionTile(0f, 0f, 0.3f, 0.3f) is TileDecodeResult.Cancelled)
            session1.releaseResourcesAndDelete()
            assertFalse("session1 temp file deleted", file1.exists())
            // Calling releaseResourcesAndDelete again is idempotent
            session1.releaseResourcesAndDelete()

            // Replacing session1 must leave session2 intact
            assertTrue("session2 temp file still exists", file2.exists())
            session2.close()
            assertFalse("session2 temp file deleted", file2.exists())
        } finally {
            file1.delete()
            file2.delete()
        }

        // Pre-SOF corrupt JPEG placed OUTSIDE private dataDir so it actually hits bounds validation
        val beforeSet = currentJpegTempNames()
        val corruptFile = File.createTempFile("corrupt_input_", ".jpg", externalTestDir())
        try {
            corruptFile.writeBytes(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0x00, 0x01))
            var caught: Throwable? = null
            try {
                DocumentLoader.loadFromUri(context, Uri.fromFile(corruptFile))
            } catch (e: Exception) {
                caught = e
            }
            assertTrue(
                "Expected IllegalArgumentException bounds failure, got ${caught?.javaClass?.simpleName}: ${caught?.message}",
                caught is IllegalArgumentException && caught.message.orEmpty().contains("bounds", ignoreCase = true)
            )
            assertEquals("No leaked jpeg_doc_* files", beforeSet, currentJpegTempNames())
        } finally {
            corruptFile.delete()
        }
    }

    @Test
    fun invalidSignatureAndEmptyJpegAreRejectedWithoutTempLeaks() {
        val beforeSet = currentJpegTempNames()
        val extDir = externalTestDir()

        val emptyFile = File.createTempFile("empty_input_", ".jpg", extDir)
        val fakePngFile = File.createTempFile("fake_png_", ".jpg", extDir)
        try {
            emptyFile.writeBytes(ByteArray(0))
            fakePngFile.writeBytes(
                byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
            )

            var emptyErr: Exception? = null
            try {
                DocumentLoader.loadFromUri(context, Uri.fromFile(emptyFile))
            } catch (e: Exception) {
                emptyErr = e
            }
            assertTrue("Expected empty file IllegalArgumentException, got $emptyErr", emptyErr is IllegalArgumentException)

            var fakeErr: Exception? = null
            try {
                DocumentLoader.loadFromUri(context, Uri.fromFile(fakePngFile))
            } catch (e: Exception) {
                fakeErr = e
            }
            assertTrue("Expected invalid signature IllegalArgumentException, got $fakeErr", fakeErr is IllegalArgumentException)
            assertEquals("No leaked jpeg_doc_* files", beforeSet, currentJpegTempNames())
        } finally {
            emptyFile.delete()
            fakePngFile.delete()
        }
    }

    @Test
    fun truncatedAfterSofHeaderAndMalformedExifAreHandledSafely() {
        val beforeSet = currentJpegTempNames()
        val validBytes = createSimpleJpegBytes(120, 80)
        val extDir = externalTestDir()

        // 1. Truncate valid JPEG mid-scan (after SOF header, missing EOI) — must not crash or leak temp files
        val truncFile = File.createTempFile("truncated_scan_", ".jpg", extDir)
        // 2. Inject malformed truncated APP1/Exif segment right after SOI — must fall back to orientation 1
        val badExifFile = File.createTempFile("malformed_exif_", ".jpg", extDir)
        try {
            val cutLen = (validBytes.size * 2) / 3
            truncFile.writeBytes(validBytes.copyOf(cutLen))
            var tempFromTrunc: File? = null
            try {
                val loaded = DocumentLoader.loadFromUri(context, Uri.fromFile(truncFile))
                assertTrue(loaded is com.designviewer.app.model.LoadedDesignDocument.Jpeg)
                val jpg = (loaded as com.designviewer.app.model.LoadedDesignDocument.Jpeg).document
                tempFromTrunc = File(jpg.filePath)
                val decoded = JpegImageDecoder.decodeBaseBitmap(
                    filePath = jpg.filePath,
                    rawWidth = jpg.rawWidth,
                    rawHeight = jpg.rawHeight,
                    exifOrientation = jpg.exifOrientation,
                    maxDimPx = JpegImageDecoder.MAX_BASE_DIM_PX
                )
                // Android decoders may return null or a bounded partial bitmap without crashing
                if (decoded != null) {
                    try {
                        assertTrue(decoded.width > 0 && decoded.height > 0)
                    } finally {
                        decoded.recycle()
                    }
                }
            } catch (e: Exception) {
                assertTrue(
                    "Unexpected exception for truncated JPEG: ${e.javaClass.simpleName}: ${e.message}",
                    e is IllegalArgumentException || e is IllegalStateException
                )
            } finally {
                tempFromTrunc?.delete()
            }

            // Malformed APP1 Exif header inserted right after SOI (FF D8)
            val badApp1 = byteArrayOf(
                0xFF.toByte(), 0xE1.toByte(), 0x00, 0x0A,
                'E'.code.toByte(), 'x'.code.toByte(), 'i'.code.toByte(), 'f'.code.toByte(), 0x00, 0x00,
                0x49, 0x49
            )
            val patched = byteArrayOf(validBytes[0], validBytes[1]) + badApp1 + validBytes.copyOfRange(2, validBytes.size)
            badExifFile.writeBytes(patched)
            val meta = JpegImageDecoder.inspectMetadata(badExifFile)
            assertEquals("Malformed EXIF should fall back to normal orientation", 1, meta.exifOrientation)
            assertEquals(120, meta.uprightWidth)
            assertEquals(80, meta.uprightHeight)

            assertEquals("No leaked jpeg_doc_* files", beforeSet, currentJpegTempNames())
        } finally {
            truncFile.delete()
            badExifFile.delete()
        }
    }
}
