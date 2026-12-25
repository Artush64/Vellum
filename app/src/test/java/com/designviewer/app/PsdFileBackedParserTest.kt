package com.designviewer.app

import com.designviewer.app.model.PsdChannelLocation
import com.designviewer.app.model.PsdColorMode
import com.designviewer.app.model.PsdLayer
import com.designviewer.app.parser.PsdParser
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import java.nio.charset.StandardCharsets
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.zip.Deflater

class PsdFileBackedParserTest {

    @Rule
    @JvmField
    val tempFolder = TemporaryFolder()

    @Test
    fun parseFileMatchesEagerMetadataAndPixelsOnSamplePsd() {
        val bytes = TestSampleLoader.loadSampleBytes("sample.psd")
        val file = writeTempPsd("sample_lazy.psd", bytes)

        val eager = PsdParser.parse(bytes)
        val lazy = PsdParser.parseFile(file)

        assertEquals(eager.header, lazy.header)
        assertEquals(eager.layers.size, lazy.layers.size)
        assertNull("parseFile must not eagerly decode compositeImage", lazy.compositeImage)
        assertNotNull("parseFile must record compositeLocation", lazy.compositeLocation)
        assertTrue(lazy.compositeLocation!!.offset > 0L)
        assertTrue(lazy.compositeLocation!!.length >= 2L)
        assertEquals(file.absolutePath, lazy.sourceFilePath)

        for (i in eager.layers.indices) {
            val e = eager.layers[i]
            val l = lazy.layers[i]
            assertEquals(e.id, l.id)
            assertEquals(e.name, l.name)
            assertEquals(e.top, l.top)
            assertEquals(e.left, l.left)
            assertEquals(e.bottom, l.bottom)
            assertEquals(e.right, l.right)
            assertEquals(e.opacity, l.opacity)
            assertEquals(e.blendMode, l.blendMode)
            assertEquals(e.initiallyVisible, l.initiallyVisible)
            assertEquals(e.groupPath, l.groupPath)
            assertNull("parseFile must not eagerly decode layer pixels", l.image)
            assertTrue("parseFile must record channelLocations", l.channelLocations.isNotEmpty())
            assertTrue(l.channelLocations.all { it.offset > 0L && it.length >= 2 })

            val decoded = PsdParser.decodeLayer(lazy, l)
            assertNotNull(decoded)
            assertEquals(e.image!!.width, decoded!!.width)
            assertEquals(e.image!!.height, decoded.height)
            assertArrayEquals(e.image!!.argbPixels, decoded.argbPixels)
        }
    }

    @Test
    fun parseFilePreservesNestedHierarchyAndInheritedVisibility() {
        val r = byteArrayOf(10, 20, 30, 40)
        val g = byteArrayOf(50, 60, 70, 80)
        val b = byteArrayOf(90, 100, 110, 120)

        // PSD binary order is bottom-to-top:
        //   </Layer group> (3) closes Hidden
        //   HiddenChild (visible flag=true, inherits false from Hidden)
        //   Hidden (2, closed folder, visible=false)
        //   </Layer group> (3) closes Map
        //     </Layer group> (3) closes Infra
        //     Roads (visible=true)
        //     Infra (1, open folder, visible=true)
        //   Map (1, open folder, visible=true)
        val specs = listOf(
            LayerSpec(name = "</Layer group>", divider = 3, visible = true, top = 0, left = 0, bottom = 0, right = 0, channels = emptyList()),
            LayerSpec(name = "HiddenChild", unicodeName = "Verborgen — Laag", divider = 0, visible = true, top = 0, left = 0, bottom = 2, right = 2, channels = listOf(0 to r, 1 to g, 2 to b), compression = 0),
            LayerSpec(name = "Hidden", divider = 2, visible = false, top = 0, left = 0, bottom = 0, right = 0, channels = emptyList()),
            LayerSpec(name = "</Layer group>", divider = 3, visible = true, top = 0, left = 0, bottom = 0, right = 0, channels = emptyList()),
            LayerSpec(name = "</Layer group>", divider = 3, visible = true, top = 0, left = 0, bottom = 0, right = 0, channels = emptyList()),
            LayerSpec(name = "Roads", divider = 0, visible = true, opacity = 180, blendMode = "mult", top = 0, left = 0, bottom = 2, right = 2, channels = listOf(0 to r, 1 to g, 2 to b), compression = 0),
            LayerSpec(name = "Infra", divider = 1, visible = true, top = 0, left = 0, bottom = 0, right = 0, channels = emptyList()),
            LayerSpec(name = "Map", divider = 1, visible = true, top = 0, left = 0, bottom = 0, right = 0, channels = emptyList())
        )

        val bytes = buildPsd(width = 2, height = 2, headerChannels = 3, depth = 8, colorMode = PsdColorMode.RGB, layers = specs)
        val file = writeTempPsd("hierarchy.psd", bytes)

        val eager = PsdParser.parse(bytes)
        val lazy = PsdParser.parseFile(file)

        assertEquals(2, eager.layers.size)
        assertEquals(2, lazy.layers.size)

        val hiddenChild = lazy.layers[0]
        assertEquals("Verborgen — Laag", hiddenChild.name)
        assertEquals(listOf("Hidden"), hiddenChild.groupPath)
        assertFalse("Child of hidden folder must inherit initiallyVisible=false", hiddenChild.initiallyVisible)
        assertEquals(eager.layers[0].initiallyVisible, hiddenChild.initiallyVisible)
        assertEquals(eager.layers[0].groupPath, hiddenChild.groupPath)

        val roads = lazy.layers[1]
        assertEquals("Roads", roads.name)
        assertEquals(listOf("Map", "Infra"), roads.groupPath)
        assertTrue(roads.initiallyVisible)
        assertEquals(180, roads.opacity)
        assertEquals("mult", roads.blendMode)
        assertEquals(eager.layers[1].groupPath, roads.groupPath)
        assertEquals(eager.layers[1].blendMode, roads.blendMode)
        assertEquals(3, roads.channelLocations.size)
    }

    @Test
    fun decodeLayerMatchesEagerPixelsAcrossAllCompressionsAndSkipsMask() {
        val w = 4
        val h = 2
        val r = byteArrayOf(10, 20, 30, 40, 50, 60, 70, 80)
        val g = byteArrayOf(15, 25, 35, 45, 55, 65, 75, 85)
        val b = byteArrayOf(200.toByte(), 210.toByte(), 220.toByte(), 230.toByte(), 100, 110, 120, 130.toByte())
        val a = byteArrayOf(255.toByte(), 128.toByte(), 64, 0, 255.toByte(), 200.toByte(), 100, 50)
        val mask = byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8)

        val compressions = listOf(0, 1, 2, 3)
        val specs = compressions.map { comp ->
            LayerSpec(
                name = "Comp_$comp",
                top = 0, left = 0, bottom = h, right = w,
                channels = listOf(-2 to mask, -1 to a, 0 to r, 1 to g, 2 to b),
                compression = comp
            )
        }
        val bytes = buildPsd(width = w, height = h, headerChannels = 4, depth = 8, colorMode = PsdColorMode.RGB, layers = specs)
        val file = writeTempPsd("compressions.psd", bytes)

        val eager = PsdParser.parse(bytes)
        val lazy = PsdParser.parseFile(file)

        assertEquals(4, lazy.layers.size)
        for (i in compressions.indices) {
            assertEquals("Channel locations must include mask channel -2", 5, lazy.layers[i].channelLocations.size)
            val decoded = PsdParser.decodeLayer(file, lazy, lazy.layers[i])
            assertNotNull("Compression ${compressions[i]} should decode", decoded)
            assertArrayEquals(
                "Pixel mismatch for compression ${compressions[i]}",
                eager.layers[i].image!!.argbPixels,
                decoded!!.argbPixels
            )
        }
    }

    @Test
    fun decodeLayerSupportsColorModesAnd16BitDepth() {
        val w = 2
        val h = 2

        // Grayscale + alpha
        val grayBytes = buildPsd(
            width = w, height = h, headerChannels = 2, depth = 8, colorMode = PsdColorMode.GRAYSCALE,
            layers = listOf(
                LayerSpec("Gray", 0, 0, h, w, listOf(0 to byteArrayOf(10, 90, 180.toByte(), 255.toByte()), -1 to byteArrayOf(255.toByte(), 128.toByte(), 64, 0)), compression = 0)
            )
        )
        assertLazyMatchesEager("gray.psd", grayBytes)

        // CMYK
        val cmykBytes = buildPsd(
            width = w, height = h, headerChannels = 4, depth = 8, colorMode = PsdColorMode.CMYK,
            layers = listOf(
                LayerSpec(
                    "Cmyk", 0, 0, h, w,
                    listOf(
                        0 to byteArrayOf(255.toByte(), 0, 128.toByte(), 200.toByte()),
                        1 to byteArrayOf(0, 255.toByte(), 128.toByte(), 100),
                        2 to byteArrayOf(255.toByte(), 255.toByte(), 0, 50),
                        3 to byteArrayOf(255.toByte(), 200.toByte(), 150.toByte(), 100)
                    ),
                    compression = 0
                )
            )
        )
        assertLazyMatchesEager("cmyk.psd", cmykBytes)

        // Indexed (768-byte RGB palette)
        val palette = ByteArray(768).also { p ->
            p[0] = 255.toByte(); p[256] = 0; p[512] = 0         // idx 0 = red
            p[1] = 0; p[257] = 255.toByte(); p[513] = 0         // idx 1 = green
            p[2] = 0; p[258] = 0; p[514] = 255.toByte()         // idx 2 = blue
            p[3] = 123; p[259] = 45; p[515] = 67                // idx 3 = custom
        }
        val indexedBytes = buildPsd(
            width = w, height = h, headerChannels = 1, depth = 8, colorMode = PsdColorMode.INDEXED,
            colorModeData = palette,
            layers = listOf(
                LayerSpec("Idx", 0, 0, h, w, listOf(0 to byteArrayOf(0, 1, 2, 3)), compression = 0)
            )
        )
        assertLazyMatchesEager("indexed.psd", indexedBytes)

        // 16-bit RGB (2 bytes per sample, big-endian)
        val r16 = byteArrayOf(0x10, 0x22, 0x20, 0x44, 0x30, 0x66, 0x40, 0x88.toByte())
        val g16 = byteArrayOf(0x50, 0x11, 0x60, 0x22, 0x70, 0x33, 0x80.toByte(), 0x44)
        val b16 = byteArrayOf(0x90.toByte(), 0x01, 0xA0.toByte(), 0x02, 0xB0.toByte(), 0x03, 0xC0.toByte(), 0x04)
        val rgb16Bytes = buildPsd(
            width = w, height = h, headerChannels = 3, depth = 16, colorMode = PsdColorMode.RGB,
            layers = listOf(
                LayerSpec("Rgb16", 0, 0, h, w, listOf(0 to r16, 1 to g16, 2 to b16), compression = 0)
            )
        )
        assertLazyMatchesEager("rgb16.psd", rgb16Bytes)
    }

    @Test
    fun decodeLayerHandlesNegativeAndOutOfCanvasLayerBounds() {
        val layerW = 15 // right(12) - left(-3)
        val layerH = 10 // bottom(6) - top(-4)
        val count = layerW * layerH
        val r = ByteArray(count) { (it * 3 and 0xFF).toByte() }
        val g = ByteArray(count) { (it * 5 and 0xFF).toByte() }
        val b = ByteArray(count) { (it * 7 and 0xFF).toByte() }

        val bytes = buildPsd(
            width = 8, height = 8, headerChannels = 3, depth = 8, colorMode = PsdColorMode.RGB,
            layers = listOf(LayerSpec("Bleed", top = -4, left = -3, bottom = 6, right = 12, channels = listOf(0 to r, 1 to g, 2 to b), compression = 1))
        )
        val file = writeTempPsd("bleed.psd", bytes)
        val eager = PsdParser.parse(bytes)
        val lazy = PsdParser.parseFile(file)

        val l = lazy.layers[0]
        assertEquals(-4, l.top)
        assertEquals(-3, l.left)
        assertEquals(6, l.bottom)
        assertEquals(12, l.right)
        assertEquals(15, l.width)
        assertEquals(10, l.height)
        val decoded = PsdParser.decodeLayer(lazy, l)
        assertNotNull(decoded)
        assertArrayEquals(eager.layers[0].image!!.argbPixels, decoded!!.argbPixels)
    }

    @Test
    fun decodeLayerHandlesTruncatedAndInvalidChannelDataSafely() {
        val w = 4
        val h = 2
        val bytes = buildPsd(
            width = w, height = h, headerChannels = 3, depth = 8, colorMode = PsdColorMode.RGB,
            layers = listOf(
                // Unsupported compression 99
                LayerSpec("BadComp", 0, 0, h, w, listOf(0 to ByteArray(w * h)), compression = 99),
                // Zero-area layer
                LayerSpec("Empty", 0, 0, 0, 0, emptyList(), compression = 0)
            )
        )
        val file = writeTempPsd("invalid.psd", bytes)
        val doc = PsdParser.parseFile(file)

        assertNull(PsdParser.decodeLayer(doc, doc.layers[0]))
        assertNull(PsdParser.decodeLayer(doc, doc.layers[1]))

        // Manually crafted truncated and out-of-bounds channel locations
        val bogusLayer = PsdLayer(
            id = 99,
            name = "Truncated",
            top = 0, left = 0, bottom = 2, right = 4,
            opacity = 255, blendMode = "norm", initiallyVisible = true,
            image = null,
            channelLocations = listOf(
                PsdChannelLocation(channelId = 0, offset = file.length() + 100L, length = 32),
                PsdChannelLocation(channelId = 1, offset = -5L, length = 10),
                PsdChannelLocation(channelId = 2, offset = file.length() - 1L, length = 1)
            )
        )
        assertNull(PsdParser.decodeLayer(file, doc, bogusLayer))
    }

    @Test
    fun decodeLayerFailsWithCorruptChannelData() {
        // Create a PSD with a layer that has channel data too short for its dimensions
        // This triggers the sample() bounds check
        val w = 4
        val h = 4
        val count = w * h

        // Channel data is only 8 bytes but layer expects 16 pixels
        val r = byteArrayOf(10, 20, 30, 40, 50, 60, 70, 80)
        val g = byteArrayOf(100, 110, 120, (130 and 0xFF).toByte(), (140 and 0xFF).toByte(), (150 and 0xFF).toByte(), (160 and 0xFF).toByte(), (170 and 0xFF).toByte())
        val b = byteArrayOf((180 and 0xFF).toByte(), (190 and 0xFF).toByte(), (200 and 0xFF).toByte(), (210 and 0xFF).toByte(), (220 and 0xFF).toByte(), (230 and 0xFF).toByte(), (240 and 0xFF).toByte(), (250 and 0xFF).toByte())

        val bytes = buildPsd(
            width = w, height = h, headerChannels = 3, depth = 8, colorMode = PsdColorMode.RGB,
            layers = listOf(LayerSpec("ShortData", 0, 0, h, w, listOf(0 to r, 1 to g, 2 to b), compression = 0))
        )
        val file = writeTempPsd("short_data.psd", bytes)

        // parseFile should succeed, but decodeLayer should fail due to short channel data
        val lazy = PsdParser.parseFile(file)
        val layer = lazy.layers.first()

        // decodeLayer should return null for corrupt channel data
        val decoded = PsdParser.decodeLayer(lazy, layer)
        assertNull("decodeLayer should return null for corrupt channel data", decoded)
    }

    @Test
    fun decodeLayerIsThreadSafeAcrossConcurrentReads() {
        val w = 8
        val h = 4
        val specs = (0 until 6).map { i ->
            val r = ByteArray(w * h) { ((it + i * 17) and 0xFF).toByte() }
            val g = ByteArray(w * h) { ((it * 3 + i * 29) and 0xFF).toByte() }
            val b = ByteArray(w * h) { ((it * 7 + i * 11) and 0xFF).toByte() }
            LayerSpec("Layer_$i", 0, 0, h, w, listOf(0 to r, 1 to g, 2 to b), compression = i % 4)
        }
        val bytes = buildPsd(width = w, height = h, headerChannels = 3, depth = 8, colorMode = PsdColorMode.RGB, layers = specs)
        val file = writeTempPsd("concurrent.psd", bytes)

        val eager = PsdParser.parse(bytes)
        val lazy = PsdParser.parseFile(file)

        val pool = Executors.newFixedThreadPool(4)
        try {
            val futures = pool.invokeAll(
                lazy.layers.mapIndexed { idx, layer ->
                    Callable {
                        idx to PsdParser.decodeLayer(lazy, layer)
                    }
                }
            )
            for (future in futures) {
                val (idx, img) = future.get()
                assertNotNull(img)
                assertArrayEquals(
                    "Concurrent decode mismatch on layer $idx",
                    eager.layers[idx].image!!.argbPixels,
                    img!!.argbPixels
                )
            }
        } finally {
            pool.shutdown()
        }
    }

    private fun assertLazyMatchesEager(fileName: String, bytes: ByteArray) {
        val file = writeTempPsd(fileName, bytes)
        val eager = PsdParser.parse(bytes)
        val lazy = PsdParser.parseFile(file)
        assertEquals(eager.header, lazy.header)
        assertEquals(eager.layers.size, lazy.layers.size)
        for (i in eager.layers.indices) {
            val decoded = PsdParser.decodeLayer(lazy, lazy.layers[i])
            assertNotNull("Expected decoded pixels for $fileName layer $i", decoded)
            assertArrayEquals(eager.layers[i].image!!.argbPixels, decoded!!.argbPixels)
        }
    }

    private fun writeTempPsd(name: String, bytes: ByteArray): File {
        val file = tempFolder.newFile(name)
        file.writeBytes(bytes)
        return file
    }

    private data class LayerSpec(
        val name: String,
        val top: Int,
        val left: Int,
        val bottom: Int,
        val right: Int,
        val channels: List<Pair<Int, ByteArray>>,
        val compression: Int = 0,
        val opacity: Int = 255,
        val blendMode: String = "norm",
        val visible: Boolean = true,
        val divider: Int = 0,
        val unicodeName: String? = null
    )

    private fun buildPsd(
        width: Int,
        height: Int,
        headerChannels: Int,
        depth: Int,
        colorMode: PsdColorMode,
        layers: List<LayerSpec>,
        colorModeData: ByteArray = ByteArray(0)
    ): ByteArray {
        val bytesPerSample = if (depth == 16) 2 else 1
        val encodedLayers = layers.map { spec ->
            val lw = (spec.right - spec.left).coerceAtLeast(0)
            val lh = (spec.bottom - spec.top).coerceAtLeast(0)
            spec.channels.map { (id, raw) ->
                val payload = encodeChannel(raw, lw, lh, bytesPerSample, spec.compression)
                id to payload
            }
        }

        val layerInfoPayload = ByteArrayOutputStream().also { info ->
            val d = DataOutputStream(info)
            d.writeShort(layers.size)
            for ((idx, spec) in layers.withIndex()) {
                val enc = encodedLayers[idx]
                d.writeInt(spec.top)
                d.writeInt(spec.left)
                d.writeInt(spec.bottom)
                d.writeInt(spec.right)
                d.writeShort(enc.size)
                for ((chanId, payload) in enc) {
                    d.writeShort(chanId)
                    d.writeInt(2 + payload.size)
                }
                d.write("8BIM".toByteArray(StandardCharsets.US_ASCII))
                d.write(spec.blendMode.padEnd(4, ' ').take(4).toByteArray(StandardCharsets.US_ASCII))
                d.writeByte(spec.opacity)
                d.writeByte(0) // clipping
                d.writeByte(if (spec.visible) 0 else 0x02) // flags
                d.writeByte(0) // filler

                val extra = ByteArrayOutputStream().also { ex ->
                    val ed = DataOutputStream(ex)
                    ed.writeInt(0) // mask len
                    ed.writeInt(0) // blending ranges len
                    val nameBytes = spec.name.toByteArray(StandardCharsets.ISO_8859_1)
                    val pascalPadded = ((1 + nameBytes.size + 3) / 4) * 4
                    ed.writeByte(nameBytes.size)
                    ed.write(nameBytes)
                    repeat(pascalPadded - (1 + nameBytes.size)) { ed.writeByte(0) }

                    if (spec.unicodeName != null) {
                        val utf16 = spec.unicodeName.toByteArray(StandardCharsets.UTF_16BE)
                        val blockLen = 4 + utf16.size
                        ed.write("8BIM".toByteArray(StandardCharsets.US_ASCII))
                        ed.write("luni".toByteArray(StandardCharsets.US_ASCII))
                        ed.writeInt(blockLen)
                        ed.writeInt(spec.unicodeName.length)
                        ed.write(utf16)
                        if (blockLen % 2 != 0) ed.writeByte(0)
                    }
                    if (spec.divider != 0) {
                        ed.write("8BIM".toByteArray(StandardCharsets.US_ASCII))
                        ed.write("lsct".toByteArray(StandardCharsets.US_ASCII))
                        ed.writeInt(4)
                        ed.writeInt(spec.divider)
                    }
                }.toByteArray()
                d.writeInt(extra.size)
                d.write(extra)
            }
            for ((layerIdx, enc) in encodedLayers.withIndex()) {
                val comp = layers[layerIdx].compression
                for ((_, payload) in enc) {
                    d.writeShort(comp)
                    d.write(payload)
                }
            }
            if (info.size() % 2 != 0) d.writeByte(0)
        }.toByteArray()

        val layerAndMask = ByteArrayOutputStream().also { sec ->
            val d = DataOutputStream(sec)
            d.writeInt(layerInfoPayload.size)
            d.write(layerInfoPayload)
            d.writeInt(0) // global layer mask info
        }.toByteArray()

        return ByteArrayOutputStream().also { out ->
            val d = DataOutputStream(out)
            d.write("8BPS".toByteArray(StandardCharsets.US_ASCII))
            d.writeShort(1)
            d.write(ByteArray(6))
            d.writeShort(headerChannels)
            d.writeInt(height)
            d.writeInt(width)
            d.writeShort(depth)
            d.writeShort(colorMode.code)
            d.writeInt(colorModeData.size)
            d.write(colorModeData)
            d.writeInt(0) // image resources
            d.writeInt(layerAndMask.size)
            d.write(layerAndMask)
            // Minimal raw composite marker so compositeLocation is non-null
            d.writeShort(0)
            d.write(ByteArray(headerChannels * width * height * bytesPerSample))
        }.toByteArray()
    }

    private fun encodeChannel(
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
                val encodedRows = (0 until height).map { y ->
                    encodePackBitsLiteral(raw.copyOfRange(y * rowBytes, (y + 1) * rowBytes))
                }
                ByteArrayOutputStream().also { out ->
                    val d = DataOutputStream(out)
                    for (row in encodedRows) d.writeShort(row.size)
                    for (row in encodedRows) d.write(row)
                }.toByteArray()
            }
            2 -> deflateBytes(raw)
            3 -> deflateBytes(applyHorizontalPrediction(raw, width, height, bytesPerSample))
            else -> raw
        }
    }

    private fun encodePackBitsLiteral(row: ByteArray): ByteArray {
        if (row.isEmpty()) return ByteArray(0)
        val out = ByteArrayOutputStream()
        var idx = 0
        while (idx < row.size) {
            val chunk = minOf(128, row.size - idx)
            out.write(chunk - 1)
            out.write(row, idx, chunk)
            idx += chunk
        }
        return out.toByteArray()
    }

    private fun applyHorizontalPrediction(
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
}
