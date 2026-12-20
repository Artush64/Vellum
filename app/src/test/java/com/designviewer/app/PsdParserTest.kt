package com.designviewer.app

import com.designviewer.app.model.DesignFormat
import com.designviewer.app.model.PsdColorMode
import com.designviewer.app.model.PsdDocument
import com.designviewer.app.model.PsdHeader
import com.designviewer.app.model.PsdLayer
import com.designviewer.app.parser.PsdParser
import com.designviewer.app.parser.RawImage
import com.designviewer.app.ui.viewers.PsdLayerTreeNode
import com.designviewer.app.ui.viewers.buildPsdLayerTree
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.Deflater

class PsdParserTest {

    @Test
    fun parsesSamplePsdLayersAndComposite() {
        val bytes = TestSampleLoader.loadSampleBytes("sample.psd")
        assertEquals(DesignFormat.PSD, DesignFormat.fromFileNameOrBytes("sample.psd", bytes))

        val doc = PsdParser.parse(bytes)

        assertEquals(256, doc.header.width)
        assertEquals(256, doc.header.height)
        assertEquals(4, doc.header.channels)
        assertEquals(8, doc.header.depth)
        assertEquals(PsdColorMode.RGB, doc.header.colorMode)

        assertEquals(2, doc.layers.size)

        val bgLayer = doc.layers[0]
        assertEquals("Background Sky", bgLayer.name)
        assertTrue(bgLayer.initiallyVisible)
        assertEquals(256, bgLayer.width)
        assertEquals(256, bgLayer.height)
        assertNotNull(bgLayer.image)

        val badgeLayer = doc.layers[1]
        assertEquals("Accent Badge", badgeLayer.name)
        assertTrue(badgeLayer.initiallyVisible)
        assertEquals(160, badgeLayer.width)
        assertEquals(160, badgeLayer.height)
        assertNotNull(badgeLayer.image)

        assertNotNull(doc.compositeImage)
        assertEquals(256, doc.compositeImage!!.width)
        assertEquals(256, doc.compositeImage!!.height)

        // Verify toggling top layer changes center pixel (128, 128)
        val withBadge = doc.renderComposite(setOf(bgLayer.id, badgeLayer.id))
        val withoutBadge = doc.renderComposite(setOf(bgLayer.id))
        val centerIndex = 128 * 256 + 128
        assertNotEquals(
            "Toggling Accent Badge layer off must change center pixel color",
            withBadge.argbPixels[centerIndex],
            withoutBadge.argbPixels[centerIndex]
        )
    }

    @Test
    fun decodesZipAndZipPredictionCompressedPsdLayers() {
        val psdZip = buildMinimalRgbPsd(
            width = 4,
            height = 2,
            rPlane = byteArrayOf(10, 20, 30, 40, 50, 60, 70, 80),
            gPlane = byteArrayOf(100.toByte(), 110, 120, 130.toByte(), 140.toByte(), 150.toByte(), 160.toByte(), 170.toByte()),
            bPlane = byteArrayOf(200.toByte(), 210.toByte(), 220.toByte(), 230.toByte(), 240.toByte(), 250.toByte(), 15, 25),
            compression = 2
        )
        val docZip = PsdParser.parse(psdZip)
        assertEquals(1, docZip.layers.size)
        val imgZip = docZip.layers[0].image
        assertNotNull(imgZip)
        assertEquals(0xFF0A64C8.toInt(), imgZip!!.argbPixels[0])
        assertEquals(0xFF2882E6.toInt(), imgZip.argbPixels[3])
        assertNotNull(docZip.compositeImage)
        assertEquals(0xFF50AA19.toInt(), docZip.compositeImage!!.argbPixels[7])

        val psdZipPred = buildMinimalRgbPsd(
            width = 4,
            height = 2,
            rPlane = byteArrayOf(10, 25, 45, 70, 15, 35, 60, 90),
            gPlane = byteArrayOf(20, 20, 20, 20, 30, 30, 30, 30),
            bPlane = byteArrayOf(100, 90, 80, 70, 50, 40, 30, 20),
            compression = 3
        )
        val docPred = PsdParser.parse(psdZipPred)
        val imgPred = docPred.layers[0].image
        assertNotNull(imgPred)
        assertEquals(0xFF0A1464.toInt(), imgPred!!.argbPixels[0])
        assertEquals(0xFF461446.toInt(), imgPred.argbPixels[3])
        assertEquals(0xFF5A1E14.toInt(), imgPred.argbPixels[7])
    }

    @Test
    fun rendersLargePsdCompositeAcrossParallelStripes() {
        val w = 512
        val h = 512
        val bgPixels = IntArray(w * h) { 0xFF102030.toInt() }
        val overlayPixels = IntArray(256 * 256) { 0x80FF0000.toInt() }
        val doc = PsdDocument(
            header = PsdHeader(channels = 4, height = h, width = w, depth = 8, colorMode = PsdColorMode.RGB),
            layers = listOf(
                PsdLayer(0, "BG", 0, 0, h, w, 255, "norm", true, RawImage(w, h, bgPixels)),
                PsdLayer(1, "Overlay", 128, 128, 384, 384, 255, "norm", true, RawImage(256, 256, overlayPixels))
            ),
            compositeImage = null
        )
        val rendered = doc.renderComposite(setOf(0, 1))
        assertEquals(w, rendered.width)
        assertEquals(h, rendered.height)
        assertEquals(0xFF102030.toInt(), rendered.argbPixels[0])
        assertNotEquals(0xFF102030.toInt(), rendered.argbPixels[256 * w + 256])

        // Live opacity override: setting overlay opacity to 0 restores pure background color
        val renderedZeroOpacity = doc.renderComposite(setOf(0, 1), opacityOverrides = mapOf(1 to 0))
        assertEquals(0xFF102030.toInt(), renderedZeroOpacity.argbPixels[256 * w + 256])
    }

    @Test
    fun buildsPsdFolderTreeFromGroupPaths() {
        val l1 = PsdLayer(0, "Base", 0, 0, 10, 10, 255, "norm", true, null, groupPath = emptyList())
        val l2 = PsdLayer(1, "Roads", 0, 0, 10, 10, 255, "norm", true, null, groupPath = listOf("Map", "Infra"))
        val l3 = PsdLayer(2, "Bridges", 0, 0, 10, 10, 255, "norm", true, null, groupPath = listOf("Map", "Infra"))
        val tree = buildPsdLayerTree(listOf(l3, l2, l1))
        assertEquals(2, tree.size)
        val mapFolder = tree[0] as PsdLayerTreeNode.Folder
        assertEquals("Map", mapFolder.name)
        assertEquals(setOf(1, 2), mapFolder.allLayerIds)
        val infraFolder = mapFolder.children[0] as PsdLayerTreeNode.Folder
        assertEquals("Infra", infraFolder.name)
        assertEquals(2, infraFolder.children.size)
    }

    private fun buildMinimalRgbPsd(
        width: Int,
        height: Int,
        rPlane: ByteArray,
        gPlane: ByteArray,
        bPlane: ByteArray,
        compression: Int
    ): ByteArray {
        val rawPlanes = listOf(rPlane, gPlane, bPlane)
        val encodedPlanes = rawPlanes.map { plane ->
            val src = if (compression == 3) applyHorizontalPrediction(plane, width, height) else plane
            deflateBytes(src)
        }

        val layerRecord = ByteArrayOutputStream().also { rec ->
            val d = DataOutputStream(rec)
            d.writeInt(0) // top
            d.writeInt(0) // left
            d.writeInt(height) // bottom
            d.writeInt(width) // right
            d.writeShort(3) // 3 channels (R, G, B)
            for (c in 0 until 3) {
                d.writeShort(c) // channel ID
                d.writeInt(2 + encodedPlanes[c].size) // compression (2) + compressed payload
            }
            d.write("8BIM".toByteArray(StandardCharsets.US_ASCII))
            d.write("norm".toByteArray(StandardCharsets.US_ASCII))
            d.writeByte(255) // opacity
            d.writeByte(0) // clipping
            d.writeByte(0) // flags (visible)
            d.writeByte(0) // filler
            val nameBytes = "ZipLayer".toByteArray(StandardCharsets.US_ASCII)
            val pascalPaddedLen = ((1 + nameBytes.size + 3) / 4) * 4
            d.writeInt(4 + 4 + pascalPaddedLen) // extra data length
            d.writeInt(0) // mask length
            d.writeInt(0) // blending ranges length
            d.writeByte(nameBytes.size)
            d.write(nameBytes)
            val pad = pascalPaddedLen - (1 + nameBytes.size)
            repeat(pad) { d.writeByte(0) }
        }.toByteArray()

        val channelData = ByteArrayOutputStream().also { ch ->
            val d = DataOutputStream(ch)
            for (c in 0 until 3) {
                d.writeShort(compression)
                d.write(encodedPlanes[c])
            }
        }.toByteArray()

        val layerInfoPayload = ByteArrayOutputStream().also { info ->
            val d = DataOutputStream(info)
            d.writeShort(1) // layer count
            d.write(layerRecord)
            d.write(channelData)
            if ((layerRecord.size + channelData.size + 2) % 2 != 0) d.writeByte(0)
        }.toByteArray()

        val layerAndMaskSection = ByteArrayOutputStream().also { sec ->
            val d = DataOutputStream(sec)
            d.writeInt(layerInfoPayload.size)
            d.write(layerInfoPayload)
            d.writeInt(0) // global layer mask info length
        }.toByteArray()

        val allCompositeRaw = ByteArray(rPlane.size + gPlane.size + bPlane.size).also { dst ->
            var offset = 0
            for (p in rawPlanes) {
                val src = if (compression == 3) applyHorizontalPrediction(p, width, height) else p
                src.copyInto(dst, offset)
                offset += src.size
            }
        }
        val compositeDeflated = deflateBytes(allCompositeRaw)

        return ByteArrayOutputStream().also { out ->
            val d = DataOutputStream(out)
            d.write("8BPS".toByteArray(StandardCharsets.US_ASCII))
            d.writeShort(1) // version
            d.write(ByteArray(6)) // reserved
            d.writeShort(3) // channels
            d.writeInt(height)
            d.writeInt(width)
            d.writeShort(8) // depth
            d.writeShort(3) // RGB
            d.writeInt(0) // Color mode data length
            d.writeInt(0) // Image resources length
            d.writeInt(layerAndMaskSection.size)
            d.write(layerAndMaskSection)
            d.writeShort(compression) // Composite compression
            d.write(compositeDeflated)
        }.toByteArray()
    }

    private fun applyHorizontalPrediction(plane: ByteArray, width: Int, height: Int): ByteArray {
        val out = ByteArray(plane.size)
        for (y in 0 until height) {
            val rowStart = y * width
            out[rowStart] = plane[rowStart]
            for (x in 1 until width) {
                val cur = plane[rowStart + x].toInt() and 0xFF
                val prev = plane[rowStart + x - 1].toInt() and 0xFF
                out[rowStart + x] = ((cur - prev) and 0xFF).toByte()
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
