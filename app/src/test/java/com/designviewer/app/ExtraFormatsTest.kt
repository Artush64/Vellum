package com.designviewer.app

import com.designviewer.app.model.DesignFormat
import com.designviewer.app.model.MeasureLine
import com.designviewer.app.model.ScaleCalibration
import com.designviewer.app.model.ToolMath
import com.designviewer.app.parser.SvgParser
import com.designviewer.app.parser.TiffParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets

class ExtraFormatsTest {

    @Test
    fun detectsPdfSvgAndTiffFormats() {
        assertEquals(DesignFormat.PDF, DesignFormat.fromFileNameOrBytes("blueprint.pdf", "%PDF-1.6".toByteArray()))
        assertEquals(DesignFormat.SVG, DesignFormat.fromFileNameOrBytes("plan.svg", "<svg></svg>".toByteArray()))
        assertEquals(DesignFormat.SVG, DesignFormat.fromFileNameOrBytes("unknown", "<svg viewBox=\"0 0 10 10\"/>".toByteArray()))
        assertEquals(DesignFormat.TIFF, DesignFormat.fromFileNameOrBytes("scan.tif", byteArrayOf(0x49, 0x49, 42, 0)))
        assertEquals(DesignFormat.TIFF, DesignFormat.fromFileNameOrBytes("scan.tiff", byteArrayOf(0x4D, 0x4D, 0, 42)))
    }

    @Test
    fun parsesSvgDimensionsTitleAndShapeCount() {
        val svgXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <svg xmlns="http://www.w3.org/2000/svg" width="200mm" height="100mm" viewBox="0 0 400 200">
              <title>Site Plan</title>
              <g id="roads">
                <rect x="0" y="0" width="400" height="200" fill="#ffffff"/>
                <path d="M 10 10 L 200 100" stroke="#000000"/>
                <circle cx="100" cy="100" r="25" fill="#ff0000"/>
              </g>
            </svg>
        """.trimIndent().toByteArray(StandardCharsets.UTF_8)

        val doc = SvgParser.parse(svgXml)
        assertTrue(doc.width > 750f)
        assertTrue(doc.height > 370f)
        assertEquals("0 0 400 200", doc.viewBox)
        assertEquals("Site Plan", doc.title)
        assertEquals(3, doc.elementCount)
    }

    @Test
    fun parsesBaselineLittleEndianRgbTiff() {
        val width = 2
        val height = 2
        val pixels = byteArrayOf(
            255.toByte(), 0, 0, 0, 255.toByte(), 0,
            0, 0, 255.toByte(), 128.toByte(), 128.toByte(), 128.toByte()
        )
        val tiffBytes = buildLittleEndianRgbTiff(width, height, pixels)
        val doc = TiffParser.parse(tiffBytes)

        assertEquals(width, doc.width)
        assertEquals(height, doc.height)
        assertEquals(8, doc.bitsPerSample)
        assertEquals(3, doc.samplesPerPixel)
        assertEquals(1, doc.compression)
        assertNotNull(doc.image)
        assertEquals(0xFFFF0000.toInt(), doc.image!!.argbPixels[0])
        assertEquals(0xFF00FF00.toInt(), doc.image!!.argbPixels[1])
        assertEquals(0xFF0000FF.toInt(), doc.image!!.argbPixels[2])
        assertEquals(0xFF808080.toInt(), doc.image!!.argbPixels[3])
    }

    @Test
    fun computesCalibratedMeasurementAndColorSample() {
        val line = MeasureLine(0.1f to 0.2f, 0.6f to 0.2f)
        assertEquals("50%", ToolMath.computeRealDistance(line, null))

        val cal = ScaleCalibration(normDistancePerUnit = 0.05f, unitLabel = "m")
        assertEquals("10.00 m", ToolMath.computeRealDistance(line, cal))

        val sample = ToolMath.formatColorInfo(0xFFFF0000.toInt())
        assertEquals("#FF0000", sample.hex)
        assertEquals(255, sample.r)
        assertEquals(0, sample.g)
        assertEquals(0, sample.b)
        assertEquals(0, sample.c)
        assertEquals(100, sample.m)
        assertEquals(100, sample.y)
        assertEquals(0, sample.k)
    }

    private fun buildLittleEndianRgbTiff(width: Int, height: Int, rgbBytes: ByteArray): ByteArray {
        val entryCount = 8
        val ifdOffset = 8
        val ifdSize = 2 + entryCount * 12 + 4
        val dataOffset = ifdOffset + ifdSize
        val buf = ByteBuffer.allocate(dataOffset + rgbBytes.size).order(ByteOrder.LITTLE_ENDIAN)

        // Header
        buf.put(0x49).put(0x49) // II
        buf.putShort(42)
        buf.putInt(ifdOffset)

        // IFD
        buf.putShort(entryCount.toShort())
        fun writeEntry(tag: Int, type: Int, count: Int, valueOrOffset: Int) {
            buf.putShort(tag.toShort())
            buf.putShort(type.toShort())
            buf.putInt(count)
            buf.putInt(valueOrOffset)
        }
        writeEntry(256, 4, 1, width)          // ImageWidth
        writeEntry(257, 4, 1, height)         // ImageLength
        writeEntry(258, 3, 1, 8)              // BitsPerSample
        writeEntry(259, 3, 1, 1)              // Compression = Uncompressed
        writeEntry(262, 3, 1, 2)              // Photometric = RGB
        writeEntry(273, 4, 1, dataOffset)     // StripOffsets
        writeEntry(277, 3, 1, 3)              // SamplesPerPixel
        writeEntry(279, 4, 1, rgbBytes.size)  // StripByteCounts
        buf.putInt(0) // next IFD

        buf.put(rgbBytes)
        return buf.array()
    }
}
