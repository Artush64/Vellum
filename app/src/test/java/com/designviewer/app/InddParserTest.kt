package com.designviewer.app

import com.designviewer.app.model.DesignFormat
import com.designviewer.app.parser.InddParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets
import java.util.Base64

class InddParserTest {

    private fun fakeJpeg(width: Int, height: Int, channels: Int): ByteArray = byteArrayOf(
        0xFF.toByte(), 0xD8.toByte(),
        0xFF.toByte(), 0xC0.toByte(),
        0x00, 0x11, 0x08,
        ((height shr 8) and 0xFF).toByte(), (height and 0xFF).toByte(),
        ((width shr 8) and 0xFF).toByte(), (width and 0xFF).toByte(),
        channels.toByte(),
        0, 0, 0, 0, 0, 0, 0, 0, 0,
        0xFF.toByte(), 0xD9.toByte()
    )

    @Test
    fun extractsMultiPageRgbXmpPreviewsFiltersCmykAndParsesSwatchesFontsLinks() {
        val rgbPage1 = Base64.getEncoder().encodeToString(fakeJpeg(160, 120, 3))
        val rgbPage2 = Base64.getEncoder().encodeToString(fakeJpeg(180, 120, 3))
        val cmykEmbedded = fakeJpeg(800, 600, 4)

        val xmp = """
            <x:xmpmeta xmlns:x="adobe:ns:meta/">
              <rdf:RDF xmlns:rdf="http://www.w3.org/1999/02/22-rdf-syntax-ns#"
                       xmlns:xmp="http://ns.adobe.com/xap/1.0/"
                       xmlns:xmpGImg="http://ns.adobe.com/xap/1.0/g/img/"
                       xmlns:xmpTPg="http://ns.adobe.com/xap/1.0/t/pg/"
                       xmlns:xmpG="http://ns.adobe.com/xap/1.0/g/"
                       xmlns:stFnt="http://ns.adobe.com/xap/1.0/sType/Font#"
                       xmlns:stRef="http://ns.adobe.com/xap/1.0/sType/ResourceRef#"
                       xmlns:dc="http://purl.org/dc/elements/1.1/">
                <rdf:Description>
                  <dc:title><rdf:Alt><rdf:li xml:lang="x-default">Portfolio Studio</rdf:li></rdf:Alt></dc:title>
                  <xmpTPg:NPages>2</xmpTPg:NPages>
                  <xmp:Thumbnails>
                    <rdf:Seq>
                      <rdf:li><xmpGImg:image>$rgbPage1</xmpGImg:image></rdf:li>
                      <rdf:li><xmpGImg:image>$rgbPage2</xmpGImg:image></rdf:li>
                    </rdf:Seq>
                  </xmp:Thumbnails>
                  <xmpTPg:Colorants>
                    <rdf:Seq>
                      <rdf:li>
                        <xmpG:swatchName>Studio Cyan</xmpG:swatchName>
                        <xmpG:mode>CMYK</xmpG:mode>
                        <xmpG:cyan>80</xmpG:cyan>
                        <xmpG:magenta>10</xmpG:magenta>
                        <xmpG:yellow>0</xmpG:yellow>
                        <xmpG:black>0</xmpG:black>
                      </rdf:li>
                    </rdf:Seq>
                  </xmpTPg:Colorants>
                  <xmpTPg:Fonts>
                    <rdf:Bag>
                      <rdf:li>
                        <stFnt:fontName>Inter-SemiBold</stFnt:fontName>
                        <stFnt:fontFamily>Inter</stFnt:fontFamily>
                        <stFnt:fontStyleName>SemiBold</stFnt:fontStyleName>
                        <stFnt:fontType>OpenType</stFnt:fontType>
                      </rdf:li>
                    </rdf:Bag>
                  </xmpTPg:Fonts>
                  <stRef:filePath>/Projects/Map_Legend.ai</stRef:filePath>
                </rdf:Description>
              </rdf:RDF>
            </x:xmpmeta>
        """.trimIndent().toByteArray(StandardCharsets.UTF_8)

        val doc = InddParser.parse(xmp + cmykEmbedded)
        assertEquals(2, doc.pagePreviews.size)
        assertEquals(160, doc.previewWidth)
        assertEquals(3, doc.pagePreviews[0].colorChannels)
        assertEquals(180, doc.pagePreviews[1].width)
        assertEquals(1, doc.metadata.swatchDetails.size)
        assertNotNull(doc.metadata.swatchDetails[0].colorArgb)
        assertEquals("Inter", doc.metadata.fontDetails[0].family)
        assertEquals(listOf("/Projects/Map_Legend.ai"), doc.metadata.linkedAssets)
    }

    @Test
    fun rejectsChunkedContHeaderRawJpegsOverCleanXmpAndWhenAlone() {
        val smallCleanRgb = Base64.getEncoder().encodeToString(fakeJpeg(128, 128, 3))
        val xmp = """
            <x:xmpmeta xmlns:x="adobe:ns:meta/">
              <rdf:RDF xmlns:rdf="http://www.w3.org/1999/02/22-rdf-syntax-ns#"
                       xmlns:xmp="http://ns.adobe.com/xap/1.0/"
                       xmlns:xmpGImg="http://ns.adobe.com/xap/1.0/g/img/">
                <rdf:Description>
                  <xmp:CreatorTool>Adobe InDesign 20.0</xmp:CreatorTool>
                  <xmp:Thumbnails><rdf:Seq><rdf:li><xmpGImg:image>$smallCleanRgb</xmpGImg:image></rdf:li></rdf:Seq></xmp:Thumbnails>
                </rdf:Description>
              </rdf:RDF>
            </x:xmpmeta>
        """.trimIndent().toByteArray(StandardCharsets.UTF_8)

        // Simulate a larger raw binary JPEG split across an InDesign 4KB CONT page header
        val contHeader = byteArrayOf(0xDE.toByte(), 0x39, 0x39, 0x79, 0x51, 0x88.toByte(), 0x4B, 0xF9.toByte())
        val rawChunkedJpeg = byteArrayOf(
            0xFF.toByte(), 0xD8.toByte(),
            0xFF.toByte(), 0xC0.toByte(),
            0x00, 0x11, 0x08, 0x04, 0x00, 0x04, 0x00, 0x03
        ) + ByteArray(9000) + contHeader + ByteArray(200) + byteArrayOf(0xFF.toByte(), 0xD9.toByte())

        // With XMP present, must keep the 128x128 XMP preview instead of overriding with raw chunked JPEG
        val withXmp = InddParser.parse(xmp + rawChunkedJpeg)
        assertEquals(128, withXmp.previewWidth)
        assertEquals("XMP Preview", withXmp.previewSource)

        // Without XMP, chunked CONT-contaminated raw JPEG must be rejected cleanly
        val withoutXmp = InddParser.parse(rawChunkedJpeg)
        assertEquals(null, withoutXmp.jpegPreviewBytes)
    }

    @Test
    fun extractsEmbeddedJpegPreviewAndXmpMetadataFromSampleIndd() {
        val bytes = TestSampleLoader.loadSampleBytes("sample.indd")
        assertEquals(DesignFormat.INDD, DesignFormat.fromFileNameOrBytes("sample.indd", bytes))

        val doc = InddParser.parse(bytes)

        assertTrue("Expected valid INDD GUID header", doc.isValidInddSignature)
        val preview = doc.jpegPreviewBytes
        assertNotNull("Expected extracted JPEG preview bytes", preview)
        assertEquals(0xFF.toByte(), preview!![0])
        assertEquals(0xD8.toByte(), preview[1])
        assertEquals(0xFF.toByte(), preview[preview.size - 2])
        assertEquals(0xD9.toByte(), preview[preview.size - 1])

        assertEquals(320, doc.previewWidth)
        assertEquals(220, doc.previewHeight)

        assertEquals("DesignViewer Magazine Spread", doc.metadata.title)
        assertTrue(doc.metadata.creatorTool?.contains("InDesign") == true)
        assertEquals(4, doc.metadata.pageCount)
        assertEquals("210", doc.metadata.pageWidth)
        assertEquals("297", doc.metadata.pageHeight)
        assertEquals("Millimeters", doc.metadata.pageUnit)
    }
}
