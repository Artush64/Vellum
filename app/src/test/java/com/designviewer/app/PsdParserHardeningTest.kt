package com.designviewer.app

import com.designviewer.app.model.PsdChannelLocation
import com.designviewer.app.model.PsdColorMode
import com.designviewer.app.model.PsdCompositeLocation
import com.designviewer.app.model.PsdDocument
import com.designviewer.app.model.PsdHeader
import com.designviewer.app.model.PsdLayer
import com.designviewer.app.parser.PsdDecodeCancellationToken
import com.designviewer.app.parser.PsdDecodeError
import com.designviewer.app.parser.PsdDecodeLimits
import com.designviewer.app.parser.PsdDecodeResult
import com.designviewer.app.parser.PsdLayerMetadataBudget
import com.designviewer.app.parser.PsdParseException
import com.designviewer.app.parser.PsdParser
import com.designviewer.app.parser.RawImage
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import java.nio.charset.StandardCharsets
import java.util.concurrent.Callable
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.zip.Deflater

private data class TestChannel(
    val id: Int,
    val raw: ByteArray = ByteArray(0),
    val compression: Int = 0,
    val payloadOverride: ByteArray? = null,
    val declaredLengthOverride: Int? = null
)

private data class TestLayer(
    val name: String = "Layer",
    val top: Int = 0,
    val left: Int = 0,
    val bottom: Int = 0,
    val right: Int = 0,
    val channels: List<TestChannel> = emptyList(),
    val opacity: Int = 255,
    val blendMode: String = "norm",
    val visible: Boolean = true,
    val divider: Int = 0,
    val unicodeName: String? = null,
    val extraOverride: ByteArray? = null,
    val blendSignatureOverride: String? = null
)

private class CountingPsdToken : PsdDecodeCancellationToken {
    var calls: Int = 0
        private set

    override fun isCancelled(): Boolean {
        calls++
        return false
    }
}

private class CancelAtPsdToken(private val cancelAt: Int) : PsdDecodeCancellationToken {
    var calls: Int = 0
        private set

    override fun isCancelled(): Boolean {
        calls++
        return calls >= cancelAt
    }
}

private class InterruptAtPsdToken(private val interruptAt: Int) : PsdDecodeCancellationToken {
    var calls: Int = 0
        private set

    override fun isCancelled(): Boolean {
        calls++
        if (calls == interruptAt) Thread.currentThread().interrupt()
        return false
    }
}

class PsdParserHardeningTest {

    @Rule
    @JvmField
    val tempFolder = TemporaryFolder()

    @Test
    fun decodeCompositeMatchesExpectedPixelsAcrossAllCompressions() {
        val width = 3
        val height = 2
        val count = width * height
        // Hand-picked RGB + alpha planes. Repeats exercise PackBits run packets.
        val r = byteArrayOf(10, 20, 20, 30, 40, 50)
        val g = byteArrayOf(100, 110, 120, 130.toByte(), 130.toByte(), 130.toByte())
        val b = byteArrayOf(200.toByte(), 210.toByte(), 220.toByte(), 230.toByte(), 240.toByte(), 250.toByte())
        val a = byteArrayOf(255.toByte(), 128.toByte(), 64, 0, 200.toByte(), 255.toByte())
        val planes = listOf(r, g, b, a)
        val expectedPixels = IntArray(count) { i ->
            ((a[i].toInt() and 0xFF) shl 24) or
                ((r[i].toInt() and 0xFF) shl 16) or
                ((g[i].toInt() and 0xFF) shl 8) or
                (b[i].toInt() and 0xFF)
        }

        for (compression in 0..3) {
            val bytes = buildPsd(
                width = width,
                height = height,
                channels = 4,
                colorMode = PsdColorMode.RGB,
                compositeCompression = compression,
                compositePlanes = planes
            )
            val file = writeTemp("composite_$compression.psd", bytes)
            val doc = PsdParser.parseFile(file)
            val location = doc.compositeLocation
            assertNotNull("Composite location missing for compression $compression", location)
            assertTrue(location!!.offset > 0L)
            assertTrue(location.length >= 2L)
            assertNull("parseFile must not eager-decode composite pixels", doc.compositeImage)

            val result = PsdParser.decodeCompositeResult(file, doc)
            val image = (result as? PsdDecodeResult.Success)?.value
            assertNotNull("Composite compression $compression should decode", image)
            assertEquals(width, image!!.width)
            assertEquals(height, image.height)
            assertArrayEquals("Composite pixels mismatch for compression $compression", expectedPixels, image.argbPixels)
        }
    }

    @Test
    fun decodeCompositeSupportsGrayscaleIndexedAndCmyk() {
        val width = 2
        val height = 1

        val grayBytes = buildPsd(
            width = width,
            height = height,
            channels = 2,
            colorMode = PsdColorMode.GRAYSCALE,
            compositeCompression = 3,
            compositePlanes = listOf(
                byteArrayOf(10, 220.toByte()),
                byteArrayOf(255.toByte(), 64)
            )
        )
        val grayFile = writeTemp("gray_composite.psd", grayBytes)
        val gray = PsdParser.decodeComposite(grayFile, PsdParser.parseFile(grayFile))
        assertNotNull(gray)
        assertArrayEquals(
            intArrayOf(0xFF0A0A0A.toInt(), 0x40DCDCDC.toInt()),
            gray!!.argbPixels
        )

        val palette = ByteArray(768).also { p ->
            // index 0 -> (255, 0, 0), index 1 -> (1, 2, 3)
            p[0] = 255.toByte()
            p[256] = 0
            p[512] = 0
            p[1] = 1
            p[257] = 2
            p[513] = 3
        }
        val indexedBytes = buildPsd(
            width = width,
            height = height,
            channels = 1,
            colorMode = PsdColorMode.INDEXED,
            colorModeData = palette,
            compositeCompression = 1,
            compositePlanes = listOf(byteArrayOf(0, 1))
        )
        val indexedFile = writeTemp("indexed_composite.psd", indexedBytes)
        val indexed = PsdParser.decodeComposite(indexedFile, PsdParser.parseFile(indexedFile))
        assertNotNull(indexed)
        assertArrayEquals(intArrayOf(0xFFFF0000.toInt(), 0xFF010203.toInt()), indexed!!.argbPixels)

        // CMYK with 255 = 0% ink. Pixel 0 is pure white (C=M=Y=0, K=255 -> 0xFF000000?).
        // Parser formula: r=(c/255)*(k/255)*255. With C=0, M=0, Y=0, K=0 -> black; K=255 -> white.
        val cmykBytes = buildPsd(
            width = width,
            height = height,
            channels = 4,
            colorMode = PsdColorMode.CMYK,
            compositeCompression = 0,
            compositePlanes = listOf(
                byteArrayOf(0, 255.toByte()),
                byteArrayOf(0, 255.toByte()),
                byteArrayOf(0, 255.toByte()),
                byteArrayOf(0, 255.toByte())
            )
        )
        val cmykFile = writeTemp("cmyk_composite.psd", cmykBytes)
        val cmyk = PsdParser.decodeComposite(cmykFile, PsdParser.parseFile(cmykFile))
        assertNotNull(cmyk)
        assertArrayEquals(intArrayOf(0xFF000000.toInt(), 0xFFFFFFFF.toInt()), cmyk!!.argbPixels)
    }

    @Test
    fun decodeCompositeSupports16BitZipPredictionWithAlpha() {
        val width = 2
        val height = 2
        val count = width * height
        // 16-bit big-endian samples where the high byte is what the viewer uses.
        val r = byteArrayOf(0x10, 0x01, 0x20, 0x02, 0x30, 0x03, 0x40, 0x04)
        val g = byteArrayOf(0x50, 0x05, 0x60, 0x06, 0x70, 0x07, 0x80.toByte(), 0x08)
        val b = byteArrayOf(0x90.toByte(), 0x09, 0xA0.toByte(), 0x0A, 0xB0.toByte(), 0x0B, 0xC0.toByte(), 0x0C)
        val a = byteArrayOf(0xFF.toByte(), 0xFF.toByte(), 0x80.toByte(), 0x00, 0x40, 0x00, 0x20, 0x00)
        val planes = listOf(r, g, b, a)
        val hi = { p: ByteArray, i: Int -> p[i * 2].toInt() and 0xFF }
        val expected = IntArray(count) { i ->
            (hi(a, i) shl 24) or (hi(r, i) shl 16) or (hi(g, i) shl 8) or hi(b, i)
        }

        for (compression in 2..3) {
            val bytes = buildPsd(
                width = width,
                height = height,
                channels = 4,
                depth = 16,
                colorMode = PsdColorMode.RGB,
                compositeCompression = compression,
                compositePlanes = planes
            )
            val file = writeTemp("rgb16_composite_$compression.psd", bytes)
            val doc = PsdParser.parseFile(file)
            val image = (PsdParser.decodeCompositeResult(file, doc) as? PsdDecodeResult.Success)?.value
            assertNotNull("16-bit composite compression $compression should decode", image)
            assertArrayEquals("16-bit composite mismatch for compression $compression", expected, image!!.argbPixels)
        }
    }

    @Test
    fun decodeLayerSupports16BitRawPackBitsZipAndPrediction() {
        val width = 3
        val height = 2
        val count = width * height
        val r = ByteArray(count * 2)
        val g = ByteArray(count * 2)
        val b = ByteArray(count * 2)
        val a = ByteArray(count * 2)
        for (i in 0 until count) {
            r[i * 2] = (20 + i * 17).toByte()
            r[i * 2 + 1] = (200 - i).toByte()
            g[i * 2] = (40 + i * 13).toByte()
            g[i * 2 + 1] = (100 + i).toByte()
            b[i * 2] = (60 + i * 11).toByte()
            b[i * 2 + 1] = (50 + i).toByte()
            a[i * 2] = (255 - i * 30).toByte()
            a[i * 2 + 1] = (90 + i).toByte()
        }
        val expected = IntArray(count) { i ->
            (((a[i * 2].toInt() and 0xFF)) shl 24) or
                ((r[i * 2].toInt() and 0xFF) shl 16) or
                ((g[i * 2].toInt() and 0xFF) shl 8) or
                (b[i * 2].toInt() and 0xFF)
        }

        for (compression in 0..3) {
            val layer = TestLayer(
                name = "Depth16_$compression",
                top = 0, left = 0, bottom = height, right = width,
                channels = listOf(
                    TestChannel(0, r, compression),
                    TestChannel(1, g, compression),
                    TestChannel(2, b, compression),
                    TestChannel(-1, a, compression)
                )
            )
            val bytes = buildPsd(
                width = width,
                height = height,
                channels = 4,
                depth = 16,
                colorMode = PsdColorMode.RGB,
                layers = listOf(layer)
            )
            val file = writeTemp("layer16_$compression.psd", bytes)
            val doc = PsdParser.parseFile(file)
            val image = (PsdParser.decodeLayerResult(file, doc, doc.layers[0]) as? PsdDecodeResult.Success)?.value
            assertNotNull("16-bit layer compression $compression should decode", image)
            assertArrayEquals("16-bit layer mismatch for compression $compression", expected, image!!.argbPixels)
        }
    }

    @Test
    fun decodeLayerPackBitsHandlesRepeatRunsAndNoOpPacket() {
        val width = 4
        val height = 1
        // One row of four equal samples: header 1-4 = -3, value 77, then -128 no-op.
        val compressedRow = byteArrayOf((-3).toByte(), 77, (-128).toByte())
        val payload = ByteArrayOutputStream().also { out ->
            val d = DataOutputStream(out)
            d.writeShort(compressedRow.size)
            d.write(compressedRow)
        }.toByteArray()
        val layer = TestLayer(
            name = "Runs",
            top = 0, left = 0, bottom = height, right = width,
            channels = listOf(
                TestChannel(0, payloadOverride = payload, compression = 1),
                TestChannel(1, payloadOverride = payload, compression = 1),
                TestChannel(2, payloadOverride = payload, compression = 1)
            )
        )
        val bytes = buildPsd(
            width = width,
            height = height,
            channels = 3,
            colorMode = PsdColorMode.RGB,
            layers = listOf(layer)
        )
        val file = writeTemp("packbits_runs.psd", bytes)
        val doc = PsdParser.parseFile(file)
        val image = (PsdParser.decodeLayerResult(file, doc, doc.layers[0]) as? PsdDecodeResult.Success)?.value
        assertNotNull(image)
        val expectedPixel = (0xFF shl 24) or (77 shl 16) or (77 shl 8) or 77
        assertArrayEquals(IntArray(width) { expectedPixel }, image!!.argbPixels)
    }

    @Test
    fun decodeLayerRejectsMissingDuplicateAndInvalidChannels() {
        val bytes = buildPsd(width = 2, height = 2, channels = 3, colorMode = PsdColorMode.RGB)
        val file = writeTemp("channel_validation.psd", bytes)
        val doc = PsdParser.parseFile(file)
        val baseHeader = doc.header
        fun layerWith(locations: List<PsdChannelLocation>, top: Int = 0, bottom: Int = 2, left: Int = 0, right: Int = 2) =
            PsdLayer(
                id = 1,
                name = "Manual",
                top = top, left = left, bottom = bottom, right = right,
                opacity = 255, blendMode = "norm", initiallyVisible = true,
                image = null,
                channelLocations = locations
            )

        val valid = listOf(
            PsdChannelLocation(0, 0, 2),
            PsdChannelLocation(1, 0, 2),
            PsdChannelLocation(2, 0, 2)
        )
        val manualDoc = PsdDocument(header = baseHeader, layers = emptyList(), compositeImage = null)

        assertNull("Missing required channel", PsdParser.decodeLayer(file, manualDoc, layerWith(valid.dropLast(1))))
        assertFailure(
            PsdParser.decodeLayerResult(file, manualDoc, layerWith(valid.dropLast(1))),
            PsdDecodeError.MISSING_CHANNEL
        )
        assertFailure(
            PsdParser.decodeLayerResult(file, manualDoc, layerWith(listOf(valid[0], valid[0], valid[1], valid[2]))),
            PsdDecodeError.INVALID_CHANNEL
        )
        assertFailure(
            PsdParser.decodeLayerResult(
                file,
                manualDoc,
                layerWith(listOf(PsdChannelLocation(0, -5, 2), valid[1], valid[2]))
            ),
            PsdDecodeError.INVALID_CHANNEL
        )
        assertFailure(
            PsdParser.decodeLayerResult(
                file,
                manualDoc,
                layerWith(listOf(PsdChannelLocation(0, Long.MAX_VALUE, 4), valid[1], valid[2]))
            ),
            PsdDecodeError.OFFSET_OVERFLOW
        )
        assertFailure(
            PsdParser.decodeLayerResult(
                file,
                manualDoc,
                layerWith(listOf(PsdChannelLocation(0, file.length() + 50L, 2), valid[1], valid[2]))
            ),
            PsdDecodeError.TRUNCATED_DATA
        )
        assertFailure(
            PsdParser.decodeLayerResult(file, manualDoc, layerWith(valid, top = 0, bottom = 0)),
            PsdDecodeError.INVALID_LAYER_BOUNDS
        )
        assertFailure(
            PsdParser.decodeLayerResult(file, manualDoc, layerWith(emptyList())),
            PsdDecodeError.MISSING_CHANNEL
        )
        assertFailure(
            PsdParser.decodeLayerResult(file, PsdParser.parseFile(file), layerWith(valid, top = Int.MIN_VALUE, bottom = Int.MAX_VALUE)),
            PsdDecodeError.OVERSIZED_CANVAS
        )
    }

    @Test
    fun decodeLayerRejectsMalformedChannelsAndUnsupportedCompression() {
        val width = 2
        val height = 2
        val goodPlane = byteArrayOf(1, 2, 3, 4)
        val badPackBitsPayload = ByteArrayOutputStream().also { out ->
            val d = DataOutputStream(out)
            d.writeShort(1)
            d.writeShort(1)
            d.writeByte(0) // literal of 1 byte, but no literal follows => truncated PackBits packet
            d.writeByte(0)
        }.toByteArray()

        val fixtures = listOf(
            "truncated_raw" to TestLayer(
                name = "TruncatedRaw", top = 0, left = 0, bottom = height, right = width,
                channels = listOf(
                    TestChannel(0, payloadOverride = byteArrayOf(9), compression = 0),
                    TestChannel(1, goodPlane, 0),
                    TestChannel(2, goodPlane, 0)
                )
            ),
            "trailing_raw" to TestLayer(
                name = "TrailingRaw", top = 0, left = 0, bottom = height, right = width,
                channels = listOf(
                    TestChannel(0, payloadOverride = byteArrayOf(1, 2, 3, 4, 5), compression = 0),
                    TestChannel(1, goodPlane, 0),
                    TestChannel(2, goodPlane, 0)
                )
            ),
            "corrupt_packbits" to TestLayer(
                name = "BadPackBits", top = 0, left = 0, bottom = height, right = width,
                channels = listOf(
                    TestChannel(0, payloadOverride = badPackBitsPayload, compression = 1),
                    TestChannel(1, goodPlane, 0),
                    TestChannel(2, goodPlane, 0)
                )
            ),
            "unsupported_compression" to TestLayer(
                name = "UnknownComp", top = 0, left = 0, bottom = height, right = width,
                channels = listOf(
                    TestChannel(0, payloadOverride = ByteArray(0), compression = 99),
                    TestChannel(1, goodPlane, 0),
                    TestChannel(2, goodPlane, 0)
                )
            )
        )
        val expectedErrors = listOf(
            PsdDecodeError.TRUNCATED_DATA,
            PsdDecodeError.INVALID_CHANNEL,
            PsdDecodeError.DECOMPRESSION_FAILED,
            PsdDecodeError.UNSUPPORTED_COMPRESSION
        )

        for ((index, entry) in fixtures.withIndex()) {
            val bytes = buildPsd(
                width = width,
                height = height,
                channels = 3,
                colorMode = PsdColorMode.RGB,
                layers = listOf(entry.second)
            )
            val file = writeTemp("malformed_${entry.first}.psd", bytes)
            val doc = PsdParser.parseFile(file)
            val result = PsdParser.decodeLayerResult(file, doc, doc.layers[0])
            assertFailure(result, expectedErrors[index])
        }
    }

    @Test
    fun decodeLayerZipRejectsCorruptTruncatedWrongSizeAndTrailingStreams() {
        val width = 2
        val height = 2
        val raw = byteArrayOf(10, 20, 30, 40)
        val goodPlane = byteArrayOf(1, 2, 3, 4)
        val predicted = applyPrediction(raw, width, height, 1)
        val invalidPayloads = listOf(
            "corrupt" to byteArrayOf(0x78, 0x9C.toByte(), 0x01, 0x02, 0x03),
            "short" to deflateBytes(byteArrayOf(1, 2, 3)),
            "long" to deflateBytes(raw + byteArrayOf(99)),
            "trailing" to deflateBytes(predicted) + byteArrayOf(0),
            "prediction_short" to deflateBytes(predicted.copyOfRange(0, predicted.size - 1))
        )
        for ((name, payload) in invalidPayloads) {
            val compression = if (name.startsWith("prediction")) 3 else 2
            val layer = TestLayer(
                name = "Zip_$name",
                top = 0, left = 0, bottom = height, right = width,
                channels = listOf(
                    TestChannel(0, payloadOverride = payload, compression = compression),
                    TestChannel(1, goodPlane, 0),
                    TestChannel(2, goodPlane, 0)
                )
            )
            val bytes = buildPsd(
                width = width,
                height = height,
                channels = 3,
                colorMode = PsdColorMode.RGB,
                layers = listOf(layer)
            )
            val file = writeTemp("zip_layer_$name.psd", bytes)
            val doc = PsdParser.parseFile(file)
            assertFailure(
                PsdParser.decodeLayerResult(file, doc, doc.layers[0]),
                PsdDecodeError.DECOMPRESSION_FAILED
            )
        }
    }

    @Test
    fun decodeCompositeRejectsInvalidLocationsBudgetsAndMalformedSections() {
        val width = 4
        val height = 4
        val planes = List(3) { c -> ByteArray(width * height) { i -> ((i * 7 + c * 31) and 0xFF).toByte() } }
        val bytes = buildPsd(
            width = width,
            height = height,
            channels = 3,
            colorMode = PsdColorMode.RGB,
            compositeCompression = 2,
            compositePlanes = planes
        )
        val file = writeTemp("composite_validation.psd", bytes)
        val doc = PsdParser.parseFile(file)
        val baseHeader = doc.header

        fun docWith(location: PsdCompositeLocation?) = doc.copy(
            header = baseHeader,
            layers = emptyList(),
            compositeImage = null,
            compositeLocation = location,
            sourceFilePath = file.absolutePath
        )

        assertFailure(
            PsdParser.decodeCompositeResult(file, docWith(null)),
            PsdDecodeError.MISSING_COMPOSITE
        )
        assertFailure(
            PsdParser.decodeCompositeResult(file, docWith(PsdCompositeLocation(-1L, 10L))),
            PsdDecodeError.INVALID_CHANNEL
        )
        assertFailure(
            PsdParser.decodeCompositeResult(file, docWith(PsdCompositeLocation(Long.MAX_VALUE, 10L))),
            PsdDecodeError.OFFSET_OVERFLOW
        )
        assertFailure(
            PsdParser.decodeCompositeResult(file, docWith(PsdCompositeLocation(file.length() + 5L, 10L))),
            PsdDecodeError.TRUNCATED_DATA
        )
        assertFailure(
            PsdParser.decodeCompositeResult(file, docWith(PsdCompositeLocation(0L, 1L))),
            PsdDecodeError.INVALID_SECTION_LENGTH
        )
        assertFailure(
            PsdParser.decodeCompositeResult(file, doc, PsdDecodeLimits(maxDecodedBytes = 8)),
            PsdDecodeError.ALLOCATION_BUDGET_EXCEEDED
        )
        assertFailure(
            PsdParser.decodeCompositeResult(file, doc, PsdDecodeLimits(maxCompositeSectionBytes = 8)),
            PsdDecodeError.OVERSIZED_COMPOSITE
        )
    }

    @Test
    fun decodeCompositeRejectsMalformedRawPackBitsAndZipPayloads() {
        val width = 2
        val height = 2
        val goodPlanes = List(3) { c -> ByteArray(4) { ((c + 1) * 10 + it).toByte() } }
        val goodConcat = goodPlanes.fold(ByteArray(0)) { acc, plane -> acc + plane }
        val compressedGood = deflateBytes(goodConcat)

        fun runWith(override: ByteArray, expected: PsdDecodeError, name: String) {
            val bytes = buildPsd(
                width = width,
                height = height,
                channels = 3,
                colorMode = PsdColorMode.RGB,
                compositeOverride = override
            )
            val file = writeTemp("composite_bad_$name.psd", bytes)
            val doc = PsdParser.parseFile(file)
            assertFailure(PsdParser.decodeCompositeResult(file, doc), expected)
        }

        runWith(shortBytes(0) + ByteArray(4), PsdDecodeError.TRUNCATED_DATA, "raw_short")
        runWith(shortBytes(0) + ByteArray(12) + ByteArray(1), PsdDecodeError.INVALID_SECTION_LENGTH, "raw_trailing")

        // PackBits: row table claims 2 rows per channel, rows contain truncated literal packets.
        val badPackBits = ByteArrayOutputStream().also { out ->
            val d = DataOutputStream(out)
            d.writeShort(1) // compression 1
            repeat(6) { d.writeShort(1) }
            repeat(6) { d.writeByte(0) } // header says literal count 1 but no literal follows
        }.toByteArray()
        runWith(badPackBits, PsdDecodeError.DECOMPRESSION_FAILED, "packbits_corrupt")

        val oversizedPackBitsRow = ByteArrayOutputStream().also { out ->
            val d = DataOutputStream(out)
            d.writeShort(1)
            d.writeShort(40000)
            repeat(5) { d.writeShort(1) }
            repeat(6) { d.writeByte(0) }
        }.toByteArray()
        runWith(oversizedPackBitsRow, PsdDecodeError.CORRUPT_COMPRESSION, "packbits_row_too_big")

        runWith(shortBytes(2) + compressedGood + byteArrayOf(0), PsdDecodeError.DECOMPRESSION_FAILED, "zip_trailing")
        runWith(shortBytes(2) + deflateBytes(goodConcat + byteArrayOf(1)), PsdDecodeError.DECOMPRESSION_FAILED, "zip_long")
        runWith(shortBytes(2) + deflateBytes(ByteArray(5)), PsdDecodeError.DECOMPRESSION_FAILED, "zip_short")
        runWith(shortBytes(2) + byteArrayOf(0x78, 0x9C.toByte(), 1, 2, 3), PsdDecodeError.DECOMPRESSION_FAILED, "zip_corrupt")
        runWith(shortBytes(2), PsdDecodeError.TRUNCATED_DATA, "zip_empty")
    }

    @Test
    fun decodeLayerEnforcesDecodeBudgetAndChannelSectionLimits() {
        val width = 4
        val height = 4
        val planes = List(3) { c -> ByteArray(width * height) { i -> ((i + c * 10) and 0xFF).toByte() } }
        val rawLayer = TestLayer(
            name = "Budget",
            top = 0, left = 0, bottom = height, right = width,
            channels = listOf(
                TestChannel(0, planes[0], 0),
                TestChannel(1, planes[1], 0),
                TestChannel(2, planes[2], 0)
            )
        )
        val rawBytes = buildPsd(
            width = width,
            height = height,
            channels = 3,
            colorMode = PsdColorMode.RGB,
            layers = listOf(rawLayer)
        )
        val rawFile = writeTemp("budget_raw.psd", rawBytes)
        val rawDoc = PsdParser.parseFile(rawFile)
        // 16 pixels * (3 planes * 1 byte + 4 byte ARGB) = 112 bytes.
        assertFailure(
            PsdParser.decodeLayerResult(rawFile, rawDoc, rawDoc.layers[0], PsdDecodeLimits(maxDecodedBytes = 111)),
            PsdDecodeError.ALLOCATION_BUDGET_EXCEEDED
        )
        assertFailure(
            PsdParser.decodeLayerResult(rawFile, rawDoc, rawDoc.layers[0], PsdDecodeLimits(maxChannelSectionBytes = 8)),
            PsdDecodeError.OVERSIZED_CHANNEL
        )
        assertNotNull(PsdParser.decodeLayerResult(rawFile, rawDoc, rawDoc.layers[0], PsdDecodeLimits(maxDecodedBytes = 112)))

        val zipLayer = rawLayer.copy(
            channels = listOf(
                TestChannel(0, planes[0], 2),
                TestChannel(1, planes[1], 2),
                TestChannel(2, planes[2], 2)
            )
        )
        val zipBytes = buildPsd(
            width = width,
            height = height,
            channels = 3,
            colorMode = PsdColorMode.RGB,
            layers = listOf(zipLayer)
        )
        val zipFile = writeTemp("budget_zip.psd", zipBytes)
        val zipDoc = PsdParser.parseFile(zipFile)
        assertFailure(
            PsdParser.decodeLayerResult(zipFile, zipDoc, zipDoc.layers[0], PsdDecodeLimits(maxChannelSectionBytes = 8)),
            PsdDecodeError.OVERSIZED_CHANNEL
        )
    }

    @Test
    fun parseFileRejectsMalformedHeadersAndUnsupportedFormats() {
        val valid = buildPsd(width = 2, height = 2, channels = 3, colorMode = PsdColorMode.RGB)

        fun expect(bytes: ByteArray, expected: PsdDecodeError, name: String) {
            val file = writeTemp("header_$name.psd", bytes)
            assertEquals(name, expected, expectParseFailure(file).error)
        }

        expect(ByteArray(10), PsdDecodeError.TRUNCATED_DATA, "tiny")
        expect(valid.copyOf().apply { putAscii(0, "BAD!") }, PsdDecodeError.INVALID_HEADER, "signature")
        expect(valid.copyOf().apply { putShort(4, 2) }, PsdDecodeError.UNSUPPORTED_VERSION, "version")
        expect(valid.copyOf().apply { putByte(11, 1) }, PsdDecodeError.INVALID_HEADER, "reserved")
        expect(valid.copyOf().apply { putShort(12, 0) }, PsdDecodeError.INVALID_HEADER, "zero_channels")
        expect(valid.copyOf().apply { putShort(12, 57) }, PsdDecodeError.INVALID_HEADER, "too_many_channels")
        expect(valid.copyOf().apply { putShort(12, 2) }, PsdDecodeError.INVALID_HEADER, "too_few_rgb_channels")
        expect(valid.copyOf().apply { putInt(18, 0) }, PsdDecodeError.INVALID_DIMENSIONS, "zero_width")
        expect(valid.copyOf().apply { putInt(14, 0) }, PsdDecodeError.INVALID_DIMENSIONS, "zero_height")
        expect(valid.copyOf().apply { putInt(18, -3) }, PsdDecodeError.INVALID_DIMENSIONS, "negative_width")
        expect(valid.copyOf().apply { putInt(18, 100_000); putInt(14, 100_000) }, PsdDecodeError.OVERSIZED_CANVAS, "huge_canvas")

        for (depth in listOf(0, 1, 4, 32)) {
            expect(valid.copyOf().apply { putShort(22, depth) }, PsdDecodeError.UNSUPPORTED_DEPTH, "depth_$depth")
        }
        for (mode in listOf(0, 7, 8, 9, 99)) { // BITMAP, MULTICHANNEL, DUOTONE, LAB, UNKNOWN
            expect(valid.copyOf().apply { putShort(24, mode) }, PsdDecodeError.UNSUPPORTED_COLOR_MODE, "mode_$mode")
        }
        expect(valid.copyOf().apply { putShort(24, 2) }, PsdDecodeError.INVALID_PALETTE, "indexed_missing_palette")

        // Eager parse rejects unsupported formats explicitly as well.
        val eagerFile = writeTemp("header_eager_depth.psd", valid.copyOf().apply { putShort(22, 32) })
        val eagerError = try {
            PsdParser.parse(eagerFile.readBytes())
            fail("Eager parse should reject unsupported depth")
            null
        } catch (e: PsdParseException) {
            e
        }
        assertEquals(PsdDecodeError.UNSUPPORTED_DEPTH, eagerError?.error)
    }

    @Test
    fun parseFileRejectsMalformedSectionsAndMetadata() {
        // Color mode data length and limits.
        val valid = buildPsd(width = 2, height = 2, channels = 3, colorMode = PsdColorMode.RGB)
        expectSectionFailure(
            valid.copyOf().apply { putInt(26, 100_000) },
            PsdDecodeError.TRUNCATED_DATA,
            "color_mode_len"
        )
        val colorDataBytes = buildPsd(
            width = 2, height = 2, channels = 3, colorMode = PsdColorMode.RGB,
            colorModeData = ByteArray(8)
        )
        expectSectionFailure(
            colorDataBytes,
            PsdDecodeError.OVERSIZED_LAYER_METADATA,
            "color_mode_budget",
            PsdDecodeLimits(maxColorModeDataBytes = 4)
        )

        // Image resources length and layer-and-mask lengths.
        val resourcesOffset = 30 // color mode data length is zero for the minimal RGB fixture
        expectSectionFailure(
            valid.copyOf().apply { putInt(resourcesOffset, 100_000) },
            PsdDecodeError.TRUNCATED_DATA,
            "resources_len"
        )
        val layerAndMaskLenOffset = resourcesOffset + 4
        expectSectionFailure(
            valid.copyOf().apply { putInt(layerAndMaskLenOffset, 100_000) },
            PsdDecodeError.TRUNCATED_DATA,
            "layer_mask_len"
        )
        expectSectionFailure(
            buildPsd(width = 2, height = 2, channels = 3, colorMode = PsdColorMode.RGB, layerAndMaskLengthOverride = 2),
            PsdDecodeError.INVALID_SECTION_LENGTH,
            "layer_mask_too_small"
        )
        expectSectionFailure(
            buildPsd(width = 2, height = 2, channels = 3, colorMode = PsdColorMode.RGB, layerInfoLengthOverride = 100_000),
            PsdDecodeError.TRUNCATED_DATA,
            "layer_info_len"
        )
        expectSectionFailure(
            buildPsd(
                width = 2, height = 2, channels = 3, colorMode = PsdColorMode.RGB,
                layerInfoOverride = ByteArray(1)
            ),
            PsdDecodeError.INVALID_SECTION_LENGTH,
            "layer_info_tiny"
        )
        expectSectionFailure(
            buildPsd(
                width = 2, height = 2, channels = 3, colorMode = PsdColorMode.RGB,
                layerInfoOverride = shortBytes(3) + ByteArray(5)
            ),
            PsdDecodeError.OVERSIZED_LAYER_METADATA,
            "layer_count_budget",
            PsdDecodeLimits(maxLayerRecords = 2)
        )
        expectSectionFailure(
            buildPsd(
                width = 2, height = 2, channels = 3, colorMode = PsdColorMode.RGB,
                layerInfoOverride = shortBytes(1) + ByteArray(5)
            ),
            PsdDecodeError.TRUNCATED_DATA,
            "layer_record_truncated"
        )

        // Indexed palette too short.
        expectSectionFailure(
            buildPsd(
                width = 2, height = 2, channels = 1, colorMode = PsdColorMode.INDEXED,
                colorModeData = ByteArray(100)
            ),
            PsdDecodeError.INVALID_PALETTE,
            "palette_short"
        )

        // Layer record specifics.
        val badBlend = TestLayer(
            name = "BadBlend", top = 0, left = 0, bottom = 2, right = 2,
            channels = emptyList(), blendSignatureOverride = "XXXX"
        )
        expectSectionFailure(
            buildPsd(width = 2, height = 2, channels = 3, colorMode = PsdColorMode.RGB, layers = listOf(badBlend)),
            PsdDecodeError.INVALID_LAYER_RECORD,
            "bad_blend"
        )
        val shortExtra = TestLayer(
            name = "ShortExtra", top = 0, left = 0, bottom = 2, right = 2,
            channels = emptyList(), extraOverride = ByteArray(4)
        )
        expectSectionFailure(
            buildPsd(width = 2, height = 2, channels = 3, colorMode = PsdColorMode.RGB, layers = listOf(shortExtra)),
            PsdDecodeError.INVALID_LAYER_RECORD,
            "extra_short"
        )
        val largeExtra = shortExtra.copy(extraOverride = ByteArray(32))
        expectSectionFailure(
            buildPsd(width = 2, height = 2, channels = 3, colorMode = PsdColorMode.RGB, layers = listOf(largeExtra)),
            PsdDecodeError.OVERSIZED_LAYER_METADATA,
            "extra_budget",
            PsdDecodeLimits(maxLayerExtraBytes = 16)
        )

        val validExtraBase = ByteArrayOutputStream().also { out ->
            val d = DataOutputStream(out)
            d.writeInt(0) // mask len
            d.writeInt(0) // blending ranges len
            d.writeByte(1) // name len
            d.writeByte('A'.code)
            d.writeByte(0)
            d.writeByte(0)
        }.toByteArray()
        val badBlockLen = validExtraBase + ascii("8BIMluni") + intBytes(100)
        val badLuniCount = validExtraBase + ascii("8BIMluni") + intBytes(8) + intBytes(-1) + intBytes(0)
        for ((name, extra) in listOf("extra_block_len" to badBlockLen, "luni_count" to badLuniCount)) {
            val layer = TestLayer(
                name = "Extra", top = 0, left = 0, bottom = 2, right = 2,
                channels = emptyList(), extraOverride = extra
            )
            expectSectionFailure(
                buildPsd(width = 2, height = 2, channels = 3, colorMode = PsdColorMode.RGB, layers = listOf(layer)),
                PsdDecodeError.INVALID_LAYER_RECORD,
                name
            )
        }

        val duplicateChannels = TestLayer(
            name = "Duplicate", top = 0, left = 0, bottom = 2, right = 2,
            channels = listOf(
                TestChannel(0, byteArrayOf(1, 2, 3, 4), 0),
                TestChannel(0, byteArrayOf(5, 6, 7, 8), 0),
                TestChannel(1, byteArrayOf(1, 2, 3, 4), 0),
                TestChannel(2, byteArrayOf(1, 2, 3, 4), 0)
            )
        )
        expectSectionFailure(
            buildPsd(width = 2, height = 2, channels = 3, colorMode = PsdColorMode.RGB, layers = listOf(duplicateChannels)),
            PsdDecodeError.INVALID_LAYER_RECORD,
            "duplicate_channels"
        )

        val channelTooLong = TestLayer(
            name = "ChannelTooLong", top = 0, left = 0, bottom = 2, right = 2,
            channels = listOf(
                TestChannel(0, byteArrayOf(1, 2, 3, 4), 0, declaredLengthOverride = 100_000),
                TestChannel(1, byteArrayOf(1, 2, 3, 4), 0),
                TestChannel(2, byteArrayOf(1, 2, 3, 4), 0)
            )
        )
        expectSectionFailure(
            buildPsd(width = 2, height = 2, channels = 3, colorMode = PsdColorMode.RGB, layers = listOf(channelTooLong)),
            PsdDecodeError.TRUNCATED_DATA,
            "channel_length_past_section"
        )
        val channelLengthOne = TestLayer(
            name = "ChannelLengthOne", top = 0, left = 0, bottom = 2, right = 2,
            channels = listOf(
                TestChannel(0, byteArrayOf(1, 2, 3, 4), 0, declaredLengthOverride = 1),
                TestChannel(1, byteArrayOf(1, 2, 3, 4), 0),
                TestChannel(2, byteArrayOf(1, 2, 3, 4), 0)
            )
        )
        expectSectionFailure(
            buildPsd(width = 2, height = 2, channels = 3, colorMode = PsdColorMode.RGB, layers = listOf(channelLengthOne)),
            PsdDecodeError.INVALID_CHANNEL,
            "channel_length_one"
        )

        // Composite marker validation at parse time.
        expectSectionFailure(
            buildPsd(
                width = 2, height = 2, channels = 3, colorMode = PsdColorMode.RGB,
                compositeCompression = 99
            ),
            PsdDecodeError.UNSUPPORTED_COMPRESSION,
            "composite_compression"
        )
        expectSectionFailure(
            buildPsd(
                width = 2, height = 2, channels = 3, colorMode = PsdColorMode.RGB,
                compositeOverride = ByteArray(1)
            ),
            PsdDecodeError.TRUNCATED_DATA,
            "composite_marker_truncated"
        )
    }

    @Test
    fun parseFileHandlesMissingFilesAndMetadataOnlyLargeHeaders() {
        val missing = File(tempFolder.root, "does_not_exist.psd")
        assertEquals(PsdDecodeError.FILE_NOT_FOUND, expectParseFailure(missing).error)

        val directoryAsFile = tempFolder.newFolder("not_a_psd")
        assertEquals(PsdDecodeError.FILE_NOT_FOUND, expectParseFailure(directoryAsFile).error)

        // 8000x8000 = 64M pixels (at the default limit). Metadata-only file has no pixel payload.
        val largeBytes = buildPsd(
            width = 8000,
            height = 8000,
            channels = 3,
            colorMode = PsdColorMode.RGB,
            compositeOverride = shortBytes(0)
        )
        assertTrue("Fixture should stay tiny", largeBytes.size < 256)
        val largeFile = writeTemp("metadata_only_large.psd", largeBytes)
        val doc = PsdParser.parseFile(largeFile)
        assertEquals(8000, doc.header.width)
        assertEquals(8000, doc.header.height)
        assertTrue(doc.layers.isEmpty())
        assertNull(doc.compositeImage)
        assertNotNull(doc.compositeLocation)
        assertFailure(
            PsdParser.decodeCompositeResult(largeFile, doc),
            PsdDecodeError.ALLOCATION_BUDGET_EXCEEDED
        )

        // Missing source path and missing explicit file both surface typed failures.
        val manualDoc = PsdDocument(
            header = doc.header,
            layers = emptyList(),
            compositeImage = null,
            compositeLocation = doc.compositeLocation
        )
        assertFailure(
            PsdParser.decodeCompositeResult(manualDoc),
            PsdDecodeError.FILE_NOT_FOUND
        )
        assertFailure(
            PsdParser.decodeCompositeResult(missing, doc),
            PsdDecodeError.FILE_NOT_FOUND
        )
        val manualLayer = PsdLayer(
            id = 0, name = "Manual", top = 0, left = 0, bottom = 2, right = 2,
            opacity = 255, blendMode = "norm", initiallyVisible = true, image = null,
            channelLocations = listOf(
                PsdChannelLocation(0, 0, 2),
                PsdChannelLocation(1, 0, 2),
                PsdChannelLocation(2, 0, 2)
            )
        )
        val layerDoc = PsdDocument(header = doc.header, layers = listOf(manualLayer), compositeImage = null)
        assertFailure(
            PsdParser.decodeLayerResult(layerDoc, manualLayer),
            PsdDecodeError.FILE_NOT_FOUND
        )
        assertFailure(
            PsdParser.decodeLayerResult(missing, layerDoc, manualLayer),
            PsdDecodeError.FILE_NOT_FOUND
        )
    }

    @Test
    fun handlesAreReleasedAfterParsingAndDecoding() {
        // parseFile must close its RandomAccessFile before returning.
        val parseBytes = buildPsd(width = 2, height = 2, channels = 3, colorMode = PsdColorMode.RGB)
        val parseFile = writeTemp("handle_parse.psd", parseBytes)
        val parsed = PsdParser.parseFile(parseFile)
        assertTrue("parseFile leaked a file handle", parseFile.delete())

        // Repeated successful and failing decodes must also close every handle.
        val width = 2
        val height = 2
        val planes = List(3) { c -> ByteArray(4) { ((it + c * 10) and 0xFF).toByte() } }
        val layer = TestLayer(
            name = "Handle",
            top = 0, left = 0, bottom = height, right = width,
            channels = listOf(
                TestChannel(0, planes[0], 2),
                TestChannel(1, planes[1], 2),
                TestChannel(2, planes[2], 2)
            )
        )
        val bytes = buildPsd(
            width = width,
            height = height,
            channels = 3,
            colorMode = PsdColorMode.RGB,
            layers = listOf(layer),
            compositeCompression = 3,
            compositePlanes = planes
        )
        val file = writeTemp("handle_decode.psd", bytes)
        val doc = PsdParser.parseFile(file)
        repeat(30) {
            assertNotNull(PsdParser.decodeLayer(doc, doc.layers[0]))
            assertNotNull(PsdParser.decodeComposite(doc))
            assertFailure(
                PsdParser.decodeLayerResult(file, doc, doc.layers[0], PsdDecodeLimits(maxDecodedBytes = 4)),
                PsdDecodeError.ALLOCATION_BUDGET_EXCEEDED
            )
            assertFailure(
                PsdParser.decodeCompositeResult(file, doc, PsdDecodeLimits(maxDecodedBytes = 4)),
                PsdDecodeError.ALLOCATION_BUDGET_EXCEEDED
            )
        }
        assertTrue("Decode leaked a file handle", file.delete())
    }

    @Test
    fun eagerParseDecodes16BitLayersAndCompositesAcrossCompressions() {
        val width = 2
        val height = 2
        val r = byteArrayOf(0x11, 0x01, 0x22, 0x02, 0x33, 0x03, 0x44, 0x04)
        val g = byteArrayOf(0x55, 0x05, 0x66, 0x06, 0x77, 0x07, 0x88.toByte(), 0x08)
        val b = byteArrayOf(0x99.toByte(), 0x09, 0xAA.toByte(), 0x0A, 0xBB.toByte(), 0x0B, 0xCC.toByte(), 0x0C)
        val a = byteArrayOf(0xFF.toByte(), 0xFF.toByte(), 0x80.toByte(), 0x00, 0x40, 0x00, 0x20, 0x00)
        val planes = listOf(r, g, b, a)
        val expected = IntArray(width * height) { i ->
            ((a[i * 2].toInt() and 0xFF) shl 24) or
                ((r[i * 2].toInt() and 0xFF) shl 16) or
                ((g[i * 2].toInt() and 0xFF) shl 8) or
                (b[i * 2].toInt() and 0xFF)
        }
        for (compression in 0..3) {
            val layer = TestLayer(
                name = "Eager16_$compression",
                top = 0, left = 0, bottom = height, right = width,
                channels = listOf(
                    TestChannel(0, r, compression),
                    TestChannel(1, g, compression),
                    TestChannel(2, b, compression),
                    TestChannel(-1, a, compression)
                )
            )
            val bytes = buildPsd(
                width = width,
                height = height,
                channels = 4,
                depth = 16,
                colorMode = PsdColorMode.RGB,
                layers = listOf(layer),
                compositeCompression = compression,
                compositePlanes = planes
            )
            val doc = PsdParser.parse(bytes)
            assertEquals(1, doc.layers.size)
            assertNotNull("Eager 16-bit layer compression $compression", doc.layers[0].image)
            assertArrayEquals(
                "Eager 16-bit layer pixels mismatch for compression $compression",
                expected,
                doc.layers[0].image!!.argbPixels
            )
            assertNotNull("Eager 16-bit composite compression $compression", doc.compositeImage)
            assertArrayEquals(
                "Eager 16-bit composite pixels mismatch for compression $compression",
                expected,
                doc.compositeImage!!.argbPixels
            )
        }
    }

    @Test
    fun parseHandlesEmptyLayersAndCachedEagerComposite() {
        val emptyLayer = TestLayer(
            name = "Empty",
            top = 0, left = 0, bottom = 0, right = 0,
            channels = emptyList()
        )
        val solidLayer = TestLayer(
            name = "Solid",
            top = 0, left = 0, bottom = 2, right = 1,
            channels = listOf(
                TestChannel(0, byteArrayOf(10, 20), 0),
                TestChannel(1, byteArrayOf(30, 40), 0),
                TestChannel(2, byteArrayOf(50, 60), 0)
            )
        )
        val bytes = buildPsd(
            width = 1,
            height = 2,
            channels = 3,
            colorMode = PsdColorMode.RGB,
            layers = listOf(emptyLayer, solidLayer),
            compositeCompression = 0,
            compositePlanes = listOf(
                byteArrayOf(1, 2),
                byteArrayOf(3, 4),
                byteArrayOf(5, 6)
            )
        )
        val file = writeTemp("empty_layer.psd", bytes)

        val eager = PsdParser.parse(bytes)
        assertEquals(2, eager.layers.size)
        assertNull("Empty layer should keep a null image in eager parse", eager.layers[0].image)
        assertNotNull(eager.layers[1].image)
        assertNotNull(eager.compositeImage)

        val lazy = PsdParser.parseFile(file)
        assertEquals(2, lazy.layers.size)
        assertNull(lazy.layers[0].image)
        assertFailure(
            PsdParser.decodeLayerResult(file, lazy, lazy.layers[0]),
            PsdDecodeError.INVALID_LAYER_BOUNDS
        )
        val decodedSolid = (PsdParser.decodeLayerResult(file, lazy, lazy.layers[1]) as? PsdDecodeResult.Success)?.value
        assertNotNull(decodedSolid)
        assertArrayEquals(eager.layers[1].image!!.argbPixels, decodedSolid!!.argbPixels)

        // Cached eager images are returned by the result API without needing a source path.
        val cachedLayer = PsdParser.decodeLayerResult(eager, eager.layers[1])
        assertTrue(cachedLayer is PsdDecodeResult.Success)
        val cachedComposite = PsdParser.decodeCompositeResult(eager)
        assertTrue(cachedComposite is PsdDecodeResult.Success)
        assertArrayEquals(eager.compositeImage!!.argbPixels, (cachedComposite as PsdDecodeResult.Success).value.argbPixels)
    }

    @Test
    fun decodeCompositeMatchesEagerCompositeOnSamplePsd() {
        val bytes = TestSampleLoader.loadSampleBytes("sample.psd")
        val file = writeTemp("sample_composite.psd", bytes)
        val eager = PsdParser.parse(bytes)
        val lazy = PsdParser.parseFile(file)

        val eagerComposite = eager.compositeImage
        assertNotNull("Sample PSD should have an eager composite", eagerComposite)
        assertNull("parseFile must not eager-decode the sample composite", lazy.compositeImage)
        assertNotNull(lazy.compositeLocation)

        val decoded = (PsdParser.decodeCompositeResult(lazy) as? PsdDecodeResult.Success)?.value
        assertNotNull("File-backed sample composite should decode", decoded)
        assertEquals(eagerComposite!!.width, decoded!!.width)
        assertEquals(eagerComposite.height, decoded.height)
        assertArrayEquals(eagerComposite.argbPixels, decoded.argbPixels)
    }

    @Test
    fun concurrentLayerAndCompositeDecodesReturnCorrectPixels() {
        val width = 3
        val height = 2
        val count = width * height
        val layers = (0 until 4).map { layerIndex ->
            val planes = List(3) { channel ->
                ByteArray(count) { i -> ((i * 9 + channel * 53 + layerIndex * 31) and 0xFF).toByte() }
            }
            TestLayer(
                name = "Concurrent_$layerIndex",
                top = 0, left = 0, bottom = height, right = width,
                channels = listOf(
                    TestChannel(0, planes[0], layerIndex % 4),
                    TestChannel(1, planes[1], layerIndex % 4),
                    TestChannel(2, planes[2], layerIndex % 4)
                )
            )
        }
        val compositePlanes = List(3) { channel ->
            ByteArray(count) { i -> ((i * 13 + channel * 47) and 0xFF).toByte() }
        }
        val bytes = buildPsd(
            width = width,
            height = height,
            channels = 3,
            colorMode = PsdColorMode.RGB,
            layers = layers,
            compositeCompression = 3,
            compositePlanes = compositePlanes
        )
        val file = writeTemp("concurrent_all.psd", bytes)
        val doc = PsdParser.parseFile(file)
        val eager = PsdParser.parse(bytes)
        val expectedComposite = IntArray(count) { i ->
            (0xFF shl 24) or
                ((compositePlanes[0][i].toInt() and 0xFF) shl 16) or
                ((compositePlanes[1][i].toInt() and 0xFF) shl 8) or
                (compositePlanes[2][i].toInt() and 0xFF)
        }

        val pool = Executors.newFixedThreadPool(6)
        try {
            val tasks = ArrayList<Callable<Pair<String, IntArray>>>()
            repeat(4) { round ->
                for (layerIndex in layers.indices) {
                    tasks.add(Callable {
                        val image = PsdParser.decodeLayer(doc, doc.layers[layerIndex])
                        "round=$round layer=$layerIndex" to (image?.argbPixels ?: IntArray(0))
                    })
                }
                tasks.add(Callable {
                    val image = PsdParser.decodeComposite(doc)
                    "round=$round composite" to (image?.argbPixels ?: IntArray(0))
                })
            }
            val results = pool.invokeAll(tasks)
            for (future in results) {
                val (label, pixels) = future.get()
                if (label.endsWith("composite")) {
                    assertArrayEquals(label, expectedComposite, pixels)
                } else {
                    val layerIndex = label.substringAfter("layer=").toInt()
                    assertArrayEquals(label, eager.layers[layerIndex].image!!.argbPixels, pixels)
                }
            }
        } finally {
            pool.shutdown()
        }
        assertTrue(file.delete())
    }

    @Test
    fun metadataBudgetRejectsExcessiveChannelCountBeforeAllocatingOnAllLayerKinds() {
        val tooManyChannels = (0 until 65).map { TestChannel(id = it) }
        val cases = listOf(
            "normal" to TestLayer(
                name = "Normal", top = 0, left = 0, bottom = 2, right = 2,
                channels = tooManyChannels
            ),
            "zero_area" to TestLayer(
                name = "Zero", top = 0, left = 0, bottom = 0, right = 0,
                channels = tooManyChannels
            ),
            "divider" to TestLayer(
                name = "Divider", top = 0, left = 0, bottom = 0, right = 0,
                channels = tooManyChannels, divider = 1
            )
        )
        for ((kind, layer) in cases) {
            val bytes = buildPsd(
                width = 2, height = 2, channels = 3, colorMode = PsdColorMode.RGB,
                layers = listOf(layer)
            )
            val eagerError = expectParseException { PsdParser.parse(bytes) }
            assertEquals("eager_$kind", PsdDecodeError.OVERSIZED_LAYER_METADATA, eagerError.error)
            val file = writeTemp("meta_channels_$kind.psd", bytes)
            val fileError = expectParseFailure(file)
            assertEquals("file_$kind", PsdDecodeError.OVERSIZED_LAYER_METADATA, fileError.error)
        }
    }

    @Test
    fun metadataBudgetBoundsAggregateChannelDescriptorsAcrossLayersOnBothPaths() {
        val layers = List(4) { layerIndex ->
            TestLayer(
                name = "Aggregate_$layerIndex",
                top = 0, left = 0, bottom = 0, right = 0,
                channels = (0 until 6).map { channelId -> TestChannel(id = channelId) }
            )
        }
        val bytes = buildPsd(
            width = 2, height = 2, channels = 3, colorMode = PsdColorMode.RGB,
            layers = layers
        )
        val tight = PsdDecodeLimits(maxAggregateChannelDescriptors = 18)
        val exact = PsdDecodeLimits(maxAggregateChannelDescriptors = 24)

        val eagerError = expectParseException { PsdParser.parse(bytes, tight) }
        assertEquals(PsdDecodeError.OVERSIZED_LAYER_METADATA, eagerError.error)
        val fileTight = writeTemp("meta_aggregate_tight.psd", bytes)
        assertEquals(
            PsdDecodeError.OVERSIZED_LAYER_METADATA,
            expectParseFailure(fileTight, tight).error
        )

        val eagerDoc = PsdParser.parse(bytes, exact)
        assertEquals(4, eagerDoc.layers.size)
        val fileExact = writeTemp("meta_aggregate_exact.psd", bytes)
        val fileDoc = PsdParser.parseFile(fileExact, exact)
        assertEquals(4, fileDoc.layers.size)
        assertEquals(6, fileDoc.layers[0].channelLocations.size)
    }

    @Test
    fun metadataBudgetRejectsExtraDataOverBudgetBeforeReadingAndAcceptsGenerousCustomLimits() {
        val planes = List(3) { channelIndex ->
            ByteArray(4) { i -> ((i + channelIndex * 10) and 0xFF).toByte() }
        }
        // 64 KiB of zero-filled extra data is a structurally valid extra block.
        val largeExtra = ByteArray(64 * 1024)
        val layer = TestLayer(
            name = "Layer 1",
            top = 0, left = 0, bottom = 2, right = 2,
            channels = listOf(
                TestChannel(0, planes[0]),
                TestChannel(1, planes[1]),
                TestChannel(2, planes[2])
            ),
            extraOverride = largeExtra
        )
        val bytes = buildPsd(
            width = 2, height = 2, channels = 3, colorMode = PsdColorMode.RGB,
            layers = listOf(layer)
        )
        val tight = PsdDecodeLimits(maxAggregateMetadataBytes = 1024)
        val eagerError = expectParseException { PsdParser.parse(bytes, tight) }
        assertEquals(PsdDecodeError.OVERSIZED_LAYER_METADATA, eagerError.error)
        val fileTight = writeTemp("meta_extra_tight.psd", bytes)
        assertEquals(
            PsdDecodeError.OVERSIZED_LAYER_METADATA,
            expectParseFailure(fileTight, tight).error
        )

        val generous = PsdDecodeLimits(
            maxAggregateMetadataBytes = 1_000_000,
            maxRetainedMetadataBytes = 1_000_000
        )
        val eagerDoc = PsdParser.parse(bytes, generous)
        assertEquals(1, eagerDoc.layers.size)
        val fileGenerous = writeTemp("meta_extra_generous.psd", bytes)
        val fileDoc = PsdParser.parseFile(fileGenerous, generous)
        assertEquals(1, fileDoc.layers.size)
        assertEquals("Layer 1", fileDoc.layers[0].name)
    }

    @Test
    fun metadataBudgetRejectsRetainedMetadataAndHonorsCustomRetainedLimit() {
        val planes = List(3) { channelIndex ->
            ByteArray(4) { i -> ((i + channelIndex * 10) and 0xFF).toByte() }
        }
        val layer = TestLayer(
            name = "Retained",
            top = 0, left = 0, bottom = 2, right = 2,
            channels = listOf(
                TestChannel(0, planes[0]),
                TestChannel(1, planes[1]),
                TestChannel(2, planes[2])
            )
        )
        val bytes = buildPsd(
            width = 2, height = 2, channels = 3, colorMode = PsdColorMode.RGB,
            layers = listOf(layer)
        )
        val tight = PsdDecodeLimits(maxRetainedMetadataBytes = 100)
        val eagerError = expectParseException { PsdParser.parse(bytes, tight) }
        assertEquals(PsdDecodeError.OVERSIZED_LAYER_METADATA, eagerError.error)
        val fileTight = writeTemp("meta_retained_tight.psd", bytes)
        assertEquals(
            PsdDecodeError.OVERSIZED_LAYER_METADATA,
            expectParseFailure(fileTight, tight).error
        )

        val generous = PsdDecodeLimits(maxRetainedMetadataBytes = 1_000_000)
        assertEquals(1, PsdParser.parse(bytes, generous).layers.size)
        val fileGenerous = writeTemp("meta_retained_generous.psd", bytes)
        assertEquals(1, PsdParser.parseFile(fileGenerous, generous).layers.size)
    }

    @Test
    fun metadataBudgetUsesCheckedLongArithmeticForAggregateAndRetainedOverflow() {
        val generous = PsdDecodeLimits(
            maxAggregateChannelDescriptors = Int.MAX_VALUE,
            maxAggregateMetadataBytes = Long.MAX_VALUE,
            maxRetainedMetadataBytes = Long.MAX_VALUE
        )
        val aggregateBudget = PsdLayerMetadataBudget(generous)
        aggregateBudget.reserveAggregateMetadataBytes(0, Long.MAX_VALUE - 4L)
        val aggregateError = expectParseException {
            aggregateBudget.reserveAggregateMetadataBytes(1, 8L)
        }
        assertEquals(PsdDecodeError.OVERSIZED_LAYER_METADATA, aggregateError.error)
        assertTrue(aggregateError.message.orEmpty().contains("overflow"))

        val retainedBudget = PsdLayerMetadataBudget(generous)
        retainedBudget.reserveRetainedMetadataBytes(0, Long.MAX_VALUE - 4L)
        val retainedError = expectParseException {
            retainedBudget.reserveRetainedMetadataBytes(1, 8L)
        }
        assertEquals(PsdDecodeError.OVERSIZED_LAYER_METADATA, retainedError.error)
        assertTrue(retainedError.message.orEmpty().contains("overflow"))

        val negativeBudget = PsdLayerMetadataBudget(generous)
        assertEquals(
            PsdDecodeError.OVERSIZED_LAYER_METADATA,
            expectParseException { negativeBudget.reserveAggregateMetadataBytes(0, -1L) }.error
        )

        val channelBudget = PsdLayerMetadataBudget(PsdDecodeLimits(maxChannelsPerLayer = 4))
        assertEquals(
            PsdDecodeError.OVERSIZED_LAYER_METADATA,
            expectParseException { channelBudget.reserveLayerChannels(0, 5) }.error
        )
        assertEquals(
            PsdDecodeError.OVERSIZED_LAYER_METADATA,
            expectParseException { channelBudget.reserveLayerChannels(0, -1) }.error
        )
    }

    @Test
    fun parseHonorsCancellationTokenAndThreadInterruptionOnEagerAndFileBackedPaths() {
        val layers = List(2) { layerIndex ->
            val planes = List(3) { channelIndex ->
                ByteArray(4) { i -> ((i + channelIndex * 10 + layerIndex * 7) and 0xFF).toByte() }
            }
            TestLayer(
                name = "Parse_$layerIndex",
                top = 0, left = 0, bottom = 2, right = 2,
                channels = listOf(
                    TestChannel(0, planes[0]),
                    TestChannel(1, planes[1]),
                    TestChannel(2, planes[2])
                )
            )
        }
        val bytes = buildPsd(
            width = 2, height = 2, channels = 3, colorMode = PsdColorMode.RGB,
            layers = layers
        )
        val limits = PsdDecodeLimits()

        val eagerCounter = CountingPsdToken()
        val eagerDoc = PsdParser.parse(bytes, limits, eagerCounter)
        assertEquals(2, eagerDoc.layers.size)
        assertTrue(eagerCounter.calls > 4)
        val eagerCancelAt = maxOf(2, eagerCounter.calls / 2)
        val eagerCancel = CancelAtPsdToken(eagerCancelAt)
        val eagerError = expectParseException { PsdParser.parse(bytes, limits, eagerCancel) }
        assertEquals(PsdDecodeError.CANCELLED, eagerError.error)
        assertEquals(eagerCancelAt, eagerCancel.calls)

        val file = writeTemp("parse_cancel.psd", bytes)
        val fileCounter = CountingPsdToken()
        val fileDoc = PsdParser.parseFile(file, limits, fileCounter)
        assertEquals(2, fileDoc.layers.size)
        assertTrue(fileCounter.calls > 4)
        val fileCancelAt = 3
        val fileCancel = CancelAtPsdToken(fileCancelAt)
        val fileError = expectParseException { PsdParser.parseFile(file, limits, fileCancel) }
        assertEquals(PsdDecodeError.CANCELLED, fileError.error)
        assertEquals(fileCancelAt, fileCancel.calls)
        assertTrue("Cancelled parseFile leaked a file handle", file.delete())
        file.writeBytes(bytes)
        // Existing callers without a token remain compatible.
        assertEquals(2, PsdParser.parseFile(file).layers.size)

        Thread.currentThread().interrupt()
        try {
            assertEquals(
                PsdDecodeError.CANCELLED,
                expectParseException { PsdParser.parseFile(file) }.error
            )
            Thread.currentThread().interrupt()
            assertEquals(
                PsdDecodeError.CANCELLED,
                expectParseException { PsdParser.parse(bytes) }.error
            )
        } finally {
            Thread.interrupted()
        }

        val doc = PsdParser.parseFile(file)
        val layer = doc.layers[0]
        Thread.currentThread().interrupt()
        try {
            assertFailure(PsdParser.decodeLayerResult(file, doc, layer), PsdDecodeError.CANCELLED)
            Thread.currentThread().interrupt()
            assertFailure(PsdParser.decodeCompositeResult(file, doc), PsdDecodeError.CANCELLED)
        } finally {
            Thread.interrupted()
        }
        assertEquals(2, PsdParser.parseFile(file).layers.size)

        val interruptToken = InterruptAtPsdToken(3)
        val interruptedError = expectParseException {
            PsdParser.parse(bytes, limits, interruptToken)
        }
        assertEquals(PsdDecodeError.CANCELLED, interruptedError.error)
        assertTrue(Thread.currentThread().isInterrupted)
        Thread.interrupted()
        assertEquals(2, PsdParser.parse(bytes, limits).layers.size)
    }

    @Test
    fun cancellationWhileWaitingForDecodePermitReleasesPermitAndKeepsSubsequentDecodesWorking() {
        val planes = List(3) { channelIndex ->
            ByteArray(4) { i -> ((i + channelIndex * 10) and 0xFF).toByte() }
        }
        val permitLayer = TestLayer(
            name = "WaitInterrupt",
            top = 0, left = 0, bottom = 2, right = 2,
            channels = listOf(
                TestChannel(0, planes[0]),
                TestChannel(1, planes[1]),
                TestChannel(2, planes[2])
            )
        )
        val bytes = buildPsd(
            width = 2, height = 2, channels = 3, colorMode = PsdColorMode.RGB,
            layers = listOf(permitLayer)
        )
        val file = writeTemp("permit_wait_interrupt.psd", bytes)
        val doc = PsdParser.parseFile(file)
        val layer = doc.layers[0]

        val holderEntered = CountDownLatch(1)
        val releaseHolder = CountDownLatch(1)
        var holderCalls = 0
        val holderToken = PsdDecodeCancellationToken {
            holderCalls++
            if (holderCalls == 2) {
                holderEntered.countDown()
                releaseHolder.await()
            }
            false
        }
        var holderResult: PsdDecodeResult<RawImage>? = null
        val holder = Thread {
            holderResult = PsdParser.decodeLayerResult(file, doc, layer, PsdDecodeLimits(), holderToken)
        }
        holder.start()

        val waiterPreChecked = CountDownLatch(1)
        var waiterCalls = 0
        val waiterToken = PsdDecodeCancellationToken {
            waiterCalls++
            if (waiterCalls == 1) waiterPreChecked.countDown()
            false
        }
        var waiterResult: PsdDecodeResult<RawImage>? = null
        var waiterInterrupted = false
        val waiter = Thread {
            try {
                waiterResult = PsdParser.decodeLayerResult(file, doc, layer, PsdDecodeLimits(), waiterToken)
            } finally {
                waiterInterrupted = Thread.currentThread().isInterrupted
                Thread.interrupted()
            }
        }

        try {
            assertTrue(
                "Permit holder did not enter decode",
                holderEntered.await(5000, TimeUnit.MILLISECONDS)
            )
            waiter.start()
            assertTrue(
                "Waiter did not reach token pre-check",
                waiterPreChecked.await(5000, TimeUnit.MILLISECONDS)
            )
            waiter.interrupt()
            waiter.join(5000)
            assertFalse("Waiter did not return after interrupt", waiter.isAlive)
            val result = waiterResult ?: error("Waiter produced no result")
            assertFailure(result, PsdDecodeError.CONCURRENCY_INTERRUPTED)
            assertTrue("Interrupted waiter should preserve the interrupt flag", waiterInterrupted)
        } finally {
            releaseHolder.countDown()
            holder.join(5000)
            waiter.join(5000)
        }

        val holderOutcome = holderResult
        assertTrue("Permit holder failed: $holderOutcome", holderOutcome is PsdDecodeResult.Success)
        assertEquals(1, waiterCalls)
        assertFalse(holder.isAlive)
        val valid = runWithTimeout(5000) { PsdParser.decodeLayerResult(file, doc, layer) }
        assertTrue("Permit was not released after interrupted wait", valid is PsdDecodeResult.Success)
        assertTrue(file.delete())
    }

    @Test
    fun tokenCancelledWhileQueuedForDecodePermitReturnsCancelledAndReleasesPermit() {
        val planes = List(3) { channelIndex ->
            ByteArray(4) { i -> ((i + channelIndex * 10) and 0xFF).toByte() }
        }
        val permitLayer = TestLayer(
            name = "WaitToken",
            top = 0, left = 0, bottom = 2, right = 2,
            channels = listOf(
                TestChannel(0, planes[0]),
                TestChannel(1, planes[1]),
                TestChannel(2, planes[2])
            )
        )
        val bytes = buildPsd(
            width = 2, height = 2, channels = 3, colorMode = PsdColorMode.RGB,
            layers = listOf(permitLayer)
        )
        val file = writeTemp("permit_wait_token.psd", bytes)
        val doc = PsdParser.parseFile(file)
        val layer = doc.layers[0]

        val holderEntered = CountDownLatch(1)
        val releaseHolder = CountDownLatch(1)
        var holderCalls = 0
        val holderToken = PsdDecodeCancellationToken {
            holderCalls++
            if (holderCalls == 2) {
                holderEntered.countDown()
                releaseHolder.await()
            }
            false
        }
        var holderResult: PsdDecodeResult<RawImage>? = null
        val holder = Thread {
            holderResult = PsdParser.decodeLayerResult(file, doc, layer, PsdDecodeLimits(), holderToken)
        }
        holder.start()

        val waiterPreChecked = CountDownLatch(1)
        val cancelSignal = CountDownLatch(1)
        var waiterCalls = 0
        val waiterToken = PsdDecodeCancellationToken {
            waiterCalls++
            if (waiterCalls == 1) {
                waiterPreChecked.countDown()
                false
            } else {
                cancelSignal.getCount() == 0L
            }
        }
        var waiterResult: PsdDecodeResult<RawImage>? = null
        val waiter = Thread {
            waiterResult = PsdParser.decodeLayerResult(file, doc, layer, PsdDecodeLimits(), waiterToken)
        }

        try {
            assertTrue(
                "Permit holder did not enter decode",
                holderEntered.await(5000, TimeUnit.MILLISECONDS)
            )
            waiter.start()
            assertTrue(
                "Waiter did not reach token pre-check",
                waiterPreChecked.await(5000, TimeUnit.MILLISECONDS)
            )
            cancelSignal.countDown()
            assertTrue("Queued waiter should still be blocked by the held permit", waiter.isAlive)
            releaseHolder.countDown()
            holder.join(5000)
            waiter.join(5000)
            assertFalse(waiter.isAlive)
            val result = waiterResult ?: error("Waiter produced no result")
            assertFailure(result, PsdDecodeError.CANCELLED)
            assertTrue(waiterCalls >= 2)
        } finally {
            releaseHolder.countDown()
            holder.join(5000)
            waiter.join(5000)
        }

        val holderOutcome = holderResult
        assertTrue("Permit holder failed: $holderOutcome", holderOutcome is PsdDecodeResult.Success)
        val valid = runWithTimeout(5000) { PsdParser.decodeLayerResult(file, doc, layer) }
        assertTrue("Permit was not released after queued cancellation", valid is PsdDecodeResult.Success)
        assertTrue(file.delete())
    }

    @Test
    fun cancellationDuringPixelAssemblyAbortsWithoutCachingPartialPixels() {
        val size = 256
        val count = size * size
        val planes = List(3) { channelIndex ->
            ByteArray(count) { i -> ((i + channelIndex * 71) and 0xFF).toByte() }
        }
        val layer = TestLayer(
            name = "AssemblyCancel",
            top = 0, left = 0, bottom = size, right = size,
            channels = listOf(
                TestChannel(0, planes[0]),
                TestChannel(1, planes[1]),
                TestChannel(2, planes[2])
            )
        )
        val bytes = buildPsd(
            width = size, height = size, channels = 3, colorMode = PsdColorMode.RGB,
            layers = listOf(layer)
        )
        val file = writeTemp("cancel_assembly.psd", bytes)
        val doc = PsdParser.parseFile(file)
        val target = doc.layers[0]

        val counter = CountingPsdToken()
        val baseline = PsdParser.decodeLayerResult(file, doc, target, PsdDecodeLimits(), counter)
        val baselineImage = (baseline as? PsdDecodeResult.Success)?.value
        assertNotNull("Baseline layer decode failed: $baseline", baselineImage)
        assertTrue(counter.calls > 20)

        // For a raw layer the last token call is the post-block check; the calls immediately
        // before it are the periodic pixel-assembly checks (every 4096 pixels).
        val cancelAt = counter.calls - 2
        val cancelToken = CancelAtPsdToken(cancelAt)
        val cancelled = PsdParser.decodeLayerResult(
            file, doc, target, PsdDecodeLimits(), cancelToken
        )
        assertFailure(cancelled, PsdDecodeError.CANCELLED)
        assertEquals(cancelAt, cancelToken.calls)
        assertNull("Cancelled assembly must not cache partial pixels", doc.layers[0].image)

        val subsequent = runWithTimeout(5000) { PsdParser.decodeLayerResult(file, doc, doc.layers[0]) }
        val subsequentImage = (subsequent as? PsdDecodeResult.Success)?.value
        assertNotNull("Subsequent decode failed after assembly cancellation: $subsequent", subsequentImage)
        assertArrayEquals(
            baselineImage?.argbPixels ?: error("baseline image missing"),
            subsequentImage?.argbPixels ?: error("subsequent image missing")
        )
        assertTrue(file.delete())
    }

    @Test
    fun decodeBudgetsIncludePackBitsAndZipScratchWhileRawBaselineStaysExact() {
        val width = 4
        val height = 4
        val count = width * height
        val planes = List(3) { channelIndex ->
            ByteArray(count) { i -> ((i + channelIndex * 10) and 0xFF).toByte() }
        }
        fun scratchLayer(compression: Int) = TestLayer(
            name = "Scratch_$compression",
            top = 0, left = 0, bottom = height, right = width,
            channels = listOf(
                TestChannel(0, planes[0], compression),
                TestChannel(1, planes[1], compression),
                TestChannel(2, planes[2], compression)
            )
        )

        // Raw baseline remains pixelCount * (3 planes + 4-byte ARGB) = 112 bytes.
        val rawBytes = buildPsd(
            width = width, height = height, channels = 3, colorMode = PsdColorMode.RGB,
            layers = listOf(scratchLayer(0))
        )
        val rawFile = writeTemp("scratch_raw.psd", rawBytes)
        val rawDoc = PsdParser.parseFile(rawFile)
        assertFailure(
            PsdParser.decodeLayerResult(
                rawFile, rawDoc, rawDoc.layers[0], PsdDecodeLimits(maxDecodedBytes = 111)
            ),
            PsdDecodeError.ALLOCATION_BUDGET_EXCEEDED
        )
        assertTrue(
            PsdParser.decodeLayerResult(
                rawFile, rawDoc, rawDoc.layers[0], PsdDecodeLimits(maxDecodedBytes = 112)
            ) is PsdDecodeResult.Success
        )

        // PackBits adds rowBytes (4) + max PackBits row (4 + ceil((4+1)/128) + 16 = 21) = 25.
        val packExact = 137L
        val packBytes = buildPsd(
            width = width, height = height, channels = 3, colorMode = PsdColorMode.RGB,
            layers = listOf(scratchLayer(1))
        )
        assertEquals(
            PsdDecodeError.ALLOCATION_BUDGET_EXCEEDED,
            expectParseException {
                PsdParser.parse(packBytes, PsdDecodeLimits(maxDecodedBytes = packExact - 1L))
            }.error
        )
        assertEquals(1, PsdParser.parse(packBytes, PsdDecodeLimits(maxDecodedBytes = packExact)).layers.size)
        val packFile = writeTemp("scratch_pack.psd", packBytes)
        val packDoc = PsdParser.parseFile(packFile)
        assertFailure(
            PsdParser.decodeLayerResult(
                packFile, packDoc, packDoc.layers[0],
                PsdDecodeLimits(maxDecodedBytes = packExact - 1L)
            ),
            PsdDecodeError.ALLOCATION_BUDGET_EXCEEDED
        )
        assertTrue(
            PsdParser.decodeLayerResult(
                packFile, packDoc, packDoc.layers[0],
                PsdDecodeLimits(maxDecodedBytes = packExact)
            ) is PsdDecodeResult.Success
        )

        // Eager ZIP adds the compressed channel buffer + 1 probe byte.
        val maxZipPayload = planes.maxOf { deflateBytes(it).size }.toLong()
        val eagerZipExact = 112L + maxZipPayload + 1L
        val zipBytes = buildPsd(
            width = width, height = height, channels = 3, colorMode = PsdColorMode.RGB,
            layers = listOf(scratchLayer(2))
        )
        assertEquals(
            PsdDecodeError.ALLOCATION_BUDGET_EXCEEDED,
            expectParseException {
                PsdParser.parse(zipBytes, PsdDecodeLimits(maxDecodedBytes = eagerZipExact - 1L))
            }.error
        )
        assertEquals(1, PsdParser.parse(zipBytes, PsdDecodeLimits(maxDecodedBytes = eagerZipExact)).layers.size)

        // File-backed ZIP adds the 64 KiB input buffer + 1 probe byte.
        val fileZipExact = 112L + (64L * 1024L) + 1L
        val zipFile = writeTemp("scratch_zip.psd", zipBytes)
        val zipDoc = PsdParser.parseFile(zipFile)
        assertFailure(
            PsdParser.decodeLayerResult(
                zipFile, zipDoc, zipDoc.layers[0],
                PsdDecodeLimits(maxDecodedBytes = fileZipExact - 1L)
            ),
            PsdDecodeError.ALLOCATION_BUDGET_EXCEEDED
        )
        assertTrue(
            PsdParser.decodeLayerResult(
                zipFile, zipDoc, zipDoc.layers[0],
                PsdDecodeLimits(maxDecodedBytes = fileZipExact)
            ) is PsdDecodeResult.Success
        )
    }

    @Test
    fun zipPackBitsAndPredictionHonorCancellationAtLoopBoundariesAndKeepCompatibility() {
        val payload = ByteArray(512 * 1024)
        val compressed = deflateBytes(payload)
        val zipToken = CancelAtPsdToken(3)
        val zipError = expectParseException {
            PsdParser.inflateZip(compressed, payload.size, zipToken)
        }
        assertEquals(PsdDecodeError.CANCELLED, zipError.error)
        assertEquals(3, zipToken.calls)
        val inflated = PsdParser.inflateZip(compressed, payload.size)
        if (inflated == null) {
            fail("Uncancelled inflateZip should succeed")
        } else {
            assertArrayEquals(payload, inflated)
        }

        val packed = byteArrayOf((-127).toByte(), 1, (-127).toByte(), 2)
        val packedExpected = ByteArray(256) { if (it < 128) 1 else 2 }
        val packToken = CancelAtPsdToken(3)
        val packError = expectParseException {
            PsdParser.decodePackBitsExact(packed, 256, packToken)
        }
        assertEquals(PsdDecodeError.CANCELLED, packError.error)
        assertEquals(3, packToken.calls)
        assertArrayEquals(
            packedExpected,
            PsdParser.decodePackBitsExact(packed, 256, PsdDecodeCancellationToken.NONE)
        )
        assertArrayEquals(packedExpected, PsdParser.decodePackBits(packed, 256))
        val lenientToken = CancelAtPsdToken(3)
        assertEquals(
            PsdDecodeError.CANCELLED,
            expectParseException { PsdParser.decodePackBits(packed, 256, lenientToken) }.error
        )

        val predicted = ByteArray(4096 * 4) { (it * 3).toByte() }
        val predictionToken = CancelAtPsdToken(3)
        val predictionError = expectParseException {
            PsdParser.undoHorizontalPrediction(predicted, 4096, 4, 1, predictionToken)
        }
        assertEquals(PsdDecodeError.CANCELLED, predictionError.error)
        assertEquals(3, predictionToken.calls)

        val small = byteArrayOf(10, 20, 30)
        PsdParser.undoHorizontalPrediction(small, 3, 1, 1)
        assertArrayEquals(byteArrayOf(10, 30, 60), small)
        val otherSmall = byteArrayOf(10, 20, 30)
        PsdParser.undoHorizontalPrediction(
            otherSmall,
            3,
            1,
            1,
            PsdDecodeCancellationToken.NONE
        )
        assertArrayEquals(byteArrayOf(10, 30, 60), otherSmall)
    }

    @Test
    fun threadInterruptionDuringActiveDecodeReturnsCancelledWithoutClearingInterruptFlag() {
        val size = 16
        val planes = List(3) { channelIndex ->
            ByteArray(size * size) { i -> ((i + channelIndex * 31) and 0xFF).toByte() }
        }
        val layer = TestLayer(
            name = "Interrupt",
            top = 0, left = 0, bottom = size, right = size,
            channels = listOf(
                TestChannel(0, planes[0]),
                TestChannel(1, planes[1]),
                TestChannel(2, planes[2])
            )
        )
        val bytes = buildPsd(
            width = size, height = size, channels = 3, colorMode = PsdColorMode.RGB,
            layers = listOf(layer)
        )
        val file = writeTemp("interrupt_active.psd", bytes)
        val doc = PsdParser.parseFile(file)
        val target = doc.layers[0]
        val token = InterruptAtPsdToken(3)
        try {
            val cancelled = PsdParser.decodeLayerResult(file, doc, target, PsdDecodeLimits(), token)
            assertFailure(cancelled, PsdDecodeError.CANCELLED)
            assertTrue("Interrupt flag should remain set", Thread.currentThread().isInterrupted)
        } finally {
            Thread.interrupted()
        }
        assertEquals(3, token.calls)
        val valid = runWithTimeout(5000) { PsdParser.decodeLayerResult(file, doc, target) }
        assertTrue("Subsequent decode failed after interruption: $valid", valid is PsdDecodeResult.Success)
        assertTrue(file.delete())
    }

    @Test
    fun cancelledFileBackedDecodesReleaseHandlesAndPermitWithoutCachingPartialResults() {
        val size = 128
        val count = size * size
        for (compression in 0..3) {
            val planes = List(3) { channelIndex ->
                ByteArray(count) { i ->
                    ((i * 7 + channelIndex * 53 + compression * 11) and 0xFF).toByte()
                }
            }
            val layer = TestLayer(
                name = "Cancel_$compression",
                top = 0, left = 0, bottom = size, right = size,
                channels = listOf(
                    TestChannel(0, planes[0], compression),
                    TestChannel(1, planes[1], compression),
                    TestChannel(2, planes[2], compression)
                )
            )
            val bytes = buildPsd(
                width = size, height = size, channels = 3, colorMode = PsdColorMode.RGB,
                layers = listOf(layer)
            )
            val file = writeTemp("cancel_layer_$compression.psd", bytes)
            val doc = PsdParser.parseFile(file)
            val target = doc.layers[0]

            val baselineCounter = CountingPsdToken()
            val baseline = PsdParser.decodeLayerResult(
                file, doc, target, PsdDecodeLimits(), baselineCounter
            )
            val baselineImage = (baseline as? PsdDecodeResult.Success)?.value
            assertNotNull("Baseline decode failed for compression $compression: $baseline", baselineImage)
            assertTrue(baselineCounter.calls > 4)
            val cancelAt = maxOf(2, baselineCounter.calls / 2)
            val cancelToken = CancelAtPsdToken(cancelAt)
            val cancelled = PsdParser.decodeLayerResult(
                file, doc, target, PsdDecodeLimits(), cancelToken
            )
            assertFailure(cancelled, PsdDecodeError.CANCELLED)
            assertEquals(
                "Token call count for compression $compression",
                cancelAt,
                cancelToken.calls
            )
            assertNull("Cancelled decode must not cache a partial image", doc.layers[0].image)

            val subsequent = runWithTimeout(5000) {
                PsdParser.decodeLayerResult(file, doc, doc.layers[0])
            }
            val subsequentImage = (subsequent as? PsdDecodeResult.Success)?.value
            assertNotNull(
                "Subsequent decode failed after cancellation for compression $compression: $subsequent",
                subsequentImage
            )
            assertArrayEquals(
                "Pixels mismatch after cancellation for compression $compression",
                baselineImage?.argbPixels ?: error("baseline image missing"),
                subsequentImage?.argbPixels ?: error("subsequent image missing")
            )
            assertTrue(
                "Cancelled decode leaked a file handle for compression $compression",
                file.delete()
            )
        }
    }

    @Test
    fun cancelledFileBackedCompositeDecodeReleasesHandleAndPermit() {
        val size = 64
        val count = size * size
        for (compression in listOf(1, 2, 3)) {
            val planes = List(3) { channelIndex ->
                ByteArray(count) { i ->
                    ((i * 5 + channelIndex * 47 + compression * 13) and 0xFF).toByte()
                }
            }
            val bytes = buildPsd(
                width = size, height = size, channels = 3, colorMode = PsdColorMode.RGB,
                compositeCompression = compression,
                compositePlanes = planes
            )
            val file = writeTemp("cancel_composite_$compression.psd", bytes)
            val doc = PsdParser.parseFile(file)
            assertNull(doc.compositeImage)

            val baselineCounter = CountingPsdToken()
            val baseline = PsdParser.decodeCompositeResult(
                file, doc, PsdDecodeLimits(), baselineCounter
            )
            val baselineImage = (baseline as? PsdDecodeResult.Success)?.value
            assertNotNull("Baseline composite failed for compression $compression: $baseline", baselineImage)
            assertTrue(baselineCounter.calls > 4)
            val cancelAt = maxOf(2, baselineCounter.calls / 2)
            val cancelToken = CancelAtPsdToken(cancelAt)
            val cancelled = PsdParser.decodeCompositeResult(
                file, doc, PsdDecodeLimits(), cancelToken
            )
            assertFailure(cancelled, PsdDecodeError.CANCELLED)
            assertEquals(cancelAt, cancelToken.calls)
            assertNull("Cancelled composite decode must not cache a partial image", doc.compositeImage)

            val subsequent = runWithTimeout(5000) {
                PsdParser.decodeCompositeResult(file, doc)
            }
            val subsequentImage = (subsequent as? PsdDecodeResult.Success)?.value
            assertNotNull(
                "Subsequent composite decode failed for compression $compression: $subsequent",
                subsequentImage
            )
            assertArrayEquals(
                "Composite pixels mismatch after cancellation for compression $compression",
                baselineImage?.argbPixels ?: error("baseline composite missing"),
                subsequentImage?.argbPixels ?: error("subsequent composite missing")
            )
            assertTrue(
                "Cancelled composite decode leaked a file handle for compression $compression",
                file.delete()
            )
        }
    }

    private fun expectParseException(block: () -> Unit): PsdParseException {
        return try {
            block()
            fail("Expected PsdParseException")
            error("unreachable")
        } catch (e: PsdParseException) {
            e
        }
    }

    private fun <T> runWithTimeout(timeoutMs: Long, block: () -> T): T {
        val executor = Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable).apply { isDaemon = true }
        }
        try {
            return executor.submit(Callable { block() }).get(timeoutMs, TimeUnit.MILLISECONDS)
        } finally {
            executor.shutdownNow()
        }
    }

    private fun expectSectionFailure(
        bytes: ByteArray,
        expected: PsdDecodeError,
        name: String,
        limits: PsdDecodeLimits = PsdDecodeLimits()
    ) {
        val file = writeTemp("section_$name.psd", bytes)
        assertEquals(name, expected, expectParseFailure(file, limits).error)
    }

    private fun expectParseFailure(file: File, limits: PsdDecodeLimits = PsdDecodeLimits()): PsdParseException {
        return try {
            PsdParser.parseFile(file, limits)
            fail("Expected parseFile to reject ${file.name}")
            error("unreachable")
        } catch (e: PsdParseException) {
            e
        }
    }

    private fun writeTemp(name: String, bytes: ByteArray): File {
        val file = tempFolder.newFile(name)
        file.writeBytes(bytes)
        return file
    }

    private fun buildPsd(
        width: Int,
        height: Int,
        channels: Int,
        depth: Int = 8,
        colorMode: PsdColorMode = PsdColorMode.RGB,
        colorModeData: ByteArray = ByteArray(0),
        layers: List<TestLayer> = emptyList(),
        compositeCompression: Int = 0,
        compositePayload: ByteArray? = null,
        compositePlanes: List<ByteArray>? = null,
        compositeOverride: ByteArray? = null,
        imageResources: ByteArray = ByteArray(0),
        colorModeDataLengthOverride: Int? = null,
        imageResourcesLengthOverride: Int? = null,
        layerAndMaskLengthOverride: Int? = null,
        layerInfoLengthOverride: Int? = null,
        layerInfoOverride: ByteArray? = null
    ): ByteArray {
        val bytesPerSample = if (depth == 16) 2 else 1
        val encodedLayers = layers.map { layer ->
            val lw = (layer.right - layer.left).coerceAtLeast(0)
            val lh = (layer.bottom - layer.top).coerceAtLeast(0)
            layer.channels.map { ch ->
                val payload = ch.payloadOverride ?: encodePlane(ch.raw, lw, lh, bytesPerSample, ch.compression)
                ch to payload
            }
        }

        val generatedLayerInfo = if (layerInfoOverride != null) {
            layerInfoOverride
        } else {
            ByteArrayOutputStream().also { info ->
                val d = DataOutputStream(info)
                d.writeShort(layers.size)
                for ((idx, layer) in layers.withIndex()) {
                    val enc = encodedLayers[idx]
                    d.writeInt(layer.top)
                    d.writeInt(layer.left)
                    d.writeInt(layer.bottom)
                    d.writeInt(layer.right)
                    d.writeShort(enc.size)
                    for ((ch, payload) in enc) {
                        d.writeShort(ch.id)
                        d.writeInt(ch.declaredLengthOverride ?: (2 + payload.size))
                    }
                    d.write(ascii(layer.blendSignatureOverride ?: "8BIM"))
                    d.write(ascii(layer.blendMode.padEnd(4, ' ').take(4)))
                    d.writeByte(layer.opacity)
                    d.writeByte(0) // clipping
                    d.writeByte(if (layer.visible) 0 else 0x02)
                    d.writeByte(0) // filler

                    val extra = layer.extraOverride ?: buildExtra(layer)
                    d.writeInt(extra.size)
                    d.write(extra)
                }
                for ((layerIdx, enc) in encodedLayers.withIndex()) {
                    for ((ch, payload) in enc) {
                        d.writeShort(ch.compression)
                        d.write(payload)
                    }
                }
                if (bytesPerSample > 0 && info.size() % 2 != 0) d.writeByte(0)
            }.toByteArray()
        }

        val globalMask = intBytes(0)
        val layerAndMask = ByteArrayOutputStream().also { sec ->
            val d = DataOutputStream(sec)
            d.writeInt(layerInfoLengthOverride ?: generatedLayerInfo.size)
            d.write(generatedLayerInfo)
            d.write(globalMask)
        }.toByteArray()

        val composite = compositeOverride ?: run {
            val payload = compositePayload ?: when (compositeCompression) {
                0 -> compositePlanes?.fold(ByteArray(0)) { acc, plane -> acc + plane }
                    ?: ByteArray(channels * width * height * bytesPerSample)
                1 -> {
                    val planes = compositePlanes ?: List(channels) { ByteArray(width * height * bytesPerSample) }
                    encodeCompositePackBits(planes, width, height, bytesPerSample)
                }
                2 -> {
                    val planes = compositePlanes ?: List(channels) { ByteArray(width * height * bytesPerSample) }
                    deflateBytes(planes.fold(ByteArray(0)) { acc, plane -> acc + plane })
                }
                3 -> {
                    val planes = compositePlanes ?: List(channels) { ByteArray(width * height * bytesPerSample) }
                    val predicted = planes.map { applyPrediction(it, width, height, bytesPerSample) }
                    deflateBytes(predicted.fold(ByteArray(0)) { acc, plane -> acc + plane })
                }
                else -> compositePlanes?.fold(ByteArray(0)) { acc, plane -> acc + plane } ?: ByteArray(0)
            }
            shortBytes(compositeCompression) + payload
        }

        return ByteArrayOutputStream().also { out ->
            val d = DataOutputStream(out)
            d.write(ascii("8BPS"))
            d.writeShort(1) // version
            d.write(ByteArray(6)) // reserved
            d.writeShort(channels)
            d.writeInt(height)
            d.writeInt(width)
            d.writeShort(depth)
            d.writeShort(colorMode.code)
            d.writeInt(colorModeDataLengthOverride ?: colorModeData.size)
            d.write(colorModeData)
            d.writeInt(imageResourcesLengthOverride ?: imageResources.size)
            d.write(imageResources)
            d.writeInt(layerAndMaskLengthOverride ?: layerAndMask.size)
            d.write(layerAndMask)
            d.write(composite)
        }.toByteArray()
    }

    private fun buildExtra(layer: TestLayer): ByteArray = ByteArrayOutputStream().also { out ->
        val d = DataOutputStream(out)
        d.writeInt(0) // mask len
        d.writeInt(0) // blending ranges len
        val nameBytes = layer.name.toByteArray(StandardCharsets.ISO_8859_1)
        val paddedName = ((1 + nameBytes.size + 3) / 4) * 4
        d.writeByte(nameBytes.size)
        d.write(nameBytes)
        repeat(paddedName - (1 + nameBytes.size)) { d.writeByte(0) }
        if (layer.unicodeName != null) {
            val utf16 = layer.unicodeName.toByteArray(StandardCharsets.UTF_16BE)
            val blockLen = 4 + utf16.size
            d.write(ascii("8BIM"))
            d.write(ascii("luni"))
            d.writeInt(blockLen)
            d.writeInt(layer.unicodeName.length)
            d.write(utf16)
            if (blockLen % 2 != 0) d.writeByte(0)
        }
        if (layer.divider != 0) {
            d.write(ascii("8BIM"))
            d.write(ascii("lsct"))
            d.writeInt(4)
            d.writeInt(layer.divider)
        }
    }.toByteArray()

    private fun encodePlane(
        raw: ByteArray,
        width: Int,
        height: Int,
        bytesPerSample: Int,
        compression: Int
    ): ByteArray {
        return when (compression) {
            0 -> raw
            1 -> {
                val rowBytes = width * bytesPerSample
                val rows = (0 until height).map { y ->
                    encodePackBitsRow(raw.copyOfRange(y * rowBytes, (y + 1) * rowBytes))
                }
                ByteArrayOutputStream().also { out ->
                    val d = DataOutputStream(out)
                    for (row in rows) d.writeShort(row.size)
                    for (row in rows) d.write(row)
                }.toByteArray()
            }
            2 -> deflateBytes(raw)
            3 -> deflateBytes(applyPrediction(raw, width, height, bytesPerSample))
            else -> raw
        }
    }

    private fun encodeCompositePackBits(
        planes: List<ByteArray>,
        width: Int,
        height: Int,
        bytesPerSample: Int
    ): ByteArray {
        val rowBytes = width * bytesPerSample
        val rows = planes.flatMap { plane ->
            (0 until height).map { y ->
                encodePackBitsRow(plane.copyOfRange(y * rowBytes, (y + 1) * rowBytes))
            }
        }
        return ByteArrayOutputStream().also { out ->
            val d = DataOutputStream(out)
            for (row in rows) d.writeShort(row.size)
            for (row in rows) d.write(row)
        }.toByteArray()
    }

    private fun encodePackBitsRow(row: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        var i = 0
        while (i < row.size) {
            var run = 1
            while (i + run < row.size && row[i + run] == row[i] && run < 128) run++
            if (run >= 3) {
                out.write(1 - run)
                out.write(row[i].toInt() and 0xFF)
                i += run
                continue
            }
            val start = i
            var literal = 0
            while (i < row.size && literal < 128) {
                if (i + 2 < row.size && row[i] == row[i + 1] && row[i] == row[i + 2]) break
                i++
                literal++
            }
            out.write(literal - 1)
            out.write(row, start, literal)
        }
        return out.toByteArray()
    }

    private fun applyPrediction(
        plane: ByteArray,
        width: Int,
        height: Int,
        bytesPerSample: Int
    ): ByteArray {
        val out = plane.copyOf()
        if (bytesPerSample == 1) {
            for (y in 0 until height) {
                val rowStart = y * width
                for (x in width - 1 downTo 1) {
                    val cur = plane[rowStart + x].toInt() and 0xFF
                    val prev = plane[rowStart + x - 1].toInt() and 0xFF
                    out[rowStart + x] = ((cur - prev) and 0xFF).toByte()
                }
            }
        } else {
            val rowBytes = width * 2
            for (y in 0 until height) {
                val rowStart = y * rowBytes
                for (x in width - 1 downTo 1) {
                    val curIdx = rowStart + x * 2
                    val prevIdx = curIdx - 2
                    val cur = ((plane[curIdx].toInt() and 0xFF) shl 8) or (plane[curIdx + 1].toInt() and 0xFF)
                    val prev = ((plane[prevIdx].toInt() and 0xFF) shl 8) or (plane[prevIdx + 1].toInt() and 0xFF)
                    val delta = (cur - prev) and 0xFFFF
                    out[curIdx] = (delta ushr 8).toByte()
                    out[curIdx + 1] = (delta and 0xFF).toByte()
                }
            }
        }
        return out
    }

    private fun deflateBytes(input: ByteArray): ByteArray {
        val deflater = Deflater()
        deflater.setInput(input)
        deflater.finish()
        val out = ByteArrayOutputStream()
        val buf = ByteArray(1024)
        while (!deflater.finished()) {
            val n = deflater.deflate(buf)
            if (n > 0) out.write(buf, 0, n) else break
        }
        deflater.end()
        return out.toByteArray()
    }

    private fun ascii(text: String): ByteArray = text.toByteArray(StandardCharsets.US_ASCII)

    private fun shortBytes(value: Int): ByteArray = ByteArray(2).also {
        it[0] = ((value ushr 8) and 0xFF).toByte()
        it[1] = (value and 0xFF).toByte()
    }

    private fun intBytes(value: Int): ByteArray = ByteArray(4).also {
        it[0] = ((value ushr 24) and 0xFF).toByte()
        it[1] = ((value ushr 16) and 0xFF).toByte()
        it[2] = ((value ushr 8) and 0xFF).toByte()
        it[3] = (value and 0xFF).toByte()
    }

    private fun ByteArray.putAscii(offset: Int, text: String) {
        val raw = ascii(text)
        raw.copyInto(this, destinationOffset = offset)
    }

    private fun ByteArray.putShort(offset: Int, value: Int) {
        shortBytes(value).copyInto(this, destinationOffset = offset)
    }

    private fun ByteArray.putInt(offset: Int, value: Int) {
        intBytes(value).copyInto(this, destinationOffset = offset)
    }

    private fun ByteArray.putByte(offset: Int, value: Int) {
        this[offset] = value.toByte()
    }

    private fun <T> assertFailure(result: PsdDecodeResult<T>, expected: PsdDecodeError): PsdDecodeResult.Failure {
        assertTrue("Expected failure $expected but got $result", result is PsdDecodeResult.Failure)
        val failure = result as PsdDecodeResult.Failure
        assertEquals(failure.message, expected, failure.error)
        return failure
    }
}
