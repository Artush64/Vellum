package com.designviewer.app

import com.designviewer.app.model.AiLayer
import com.designviewer.app.model.DesignFormat
import com.designviewer.app.parser.AiParser
import com.designviewer.app.parser.AiPdfLayerPatcher
import com.designviewer.app.ui.viewers.AiLayerTreeNode
import com.designviewer.app.ui.viewers.buildAiLayerTree
import com.designviewer.app.ui.viewers.collectAllAiFolderKeys
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets

class AiParserTest {

    @Test
    fun parsesSampleAiWithTwoVectorArtboardsAndOcgLayers() {
        val bytes = TestSampleLoader.loadSampleBytes("sample.ai")
        assertEquals(DesignFormat.AI, DesignFormat.fromFileNameOrBytes("sample.ai", bytes))

        val doc = AiParser.parse(bytes)

        assertTrue("Expected PDF-compatible .ai document", doc.isPdfCompatible)
        assertEquals("1.4", doc.pdfVersion)
        assertEquals(2, doc.pageCount)
        assertEquals(2, doc.artboards.size)
        assertEquals("DesignViewer Sample Illustration", doc.title)
        assertEquals("Adobe Illustrator 28.0", doc.creator)

        val pdfPrefix = String(doc.pdfBytes.copyOfRange(0, 5), StandardCharsets.US_ASCII)
        assertEquals("%PDF-", pdfPrefix)
        val pdfText = String(doc.pdfBytes, StandardCharsets.ISO_8859_1).trimEnd()
        assertTrue(pdfText.endsWith("%%EOF"))

        assertEquals(612f, doc.artboards[0].widthPt!!, 0.1f)
        assertEquals(792f, doc.artboards[0].heightPt!!, 0.1f)
        assertEquals(792f, doc.artboards[1].widthPt!!, 0.1f)
        assertEquals(612f, doc.artboards[1].heightPt!!, 0.1f)

        assertEquals(2, doc.layers.size)
        assertEquals("Background Layer", doc.layers[0].name)
        assertTrue(doc.layers[0].initiallyVisible)
        assertEquals("Vector Shapes", doc.layers[1].name)
        assertTrue(doc.layers[1].initiallyVisible)

        val patchInfo = doc.ocpPatchInfo
        assertNotNull("Expected OCG incremental patch metadata", patchInfo)

        val patchBytes = AiPdfLayerPatcher.buildIncrementalUpdate(
            basePdfLength = doc.pdfBytes.size.toLong(),
            patchInfo = patchInfo!!,
            visibleObjectNumbers = setOf(doc.layers[0].objectNumber),
            allLayers = doc.layers
        )
        val patchText = String(patchBytes, StandardCharsets.ISO_8859_1)
        assertTrue(patchText.contains("/BaseState/OFF"))
        assertTrue(patchText.contains("/ON[${doc.layers[0].objectNumber} 0 R]"))
        assertTrue(patchText.contains("/OFF[${doc.layers[1].objectNumber} 0 R]"))
        assertTrue(patchText.contains("xref"))
        assertTrue(patchText.contains("/Prev "))
        assertTrue(patchText.trimEnd().endsWith("%%EOF"))
    }

    @Test
    fun parsesSampleAiViaStreamingFileParserWithoutFullMemoryLoad() {
        val sampleFile = TestSampleLoader.resolveSampleFile("sample.ai")
        val doc = AiParser.parseFile(sampleFile)

        assertTrue(doc.isPdfCompatible)
        assertEquals("1.4", doc.pdfVersion)
        assertEquals(2, doc.pageCount)
        assertEquals(2, doc.artboards.size)
        assertEquals("DesignViewer Sample Illustration", doc.title)
        assertEquals("Adobe Illustrator 28.0", doc.creator)
        assertNotNull(doc.pdfFilePath)
        assertTrue(doc.pdfByteLength > 0L)
        assertTrue(doc.pdfBytes.isEmpty())

        assertEquals(2, doc.layers.size)
        assertEquals("Background Layer", doc.layers[0].name)
        assertEquals("Vector Shapes", doc.layers[1].name)
        assertNotNull(doc.ocpPatchInfo)

        val patchBytes = AiPdfLayerPatcher.buildIncrementalUpdate(
            basePdfLength = doc.pdfByteLength,
            patchInfo = doc.ocpPatchInfo!!,
            visibleObjectNumbers = setOf(doc.layers[1].objectNumber),
            allLayers = doc.layers
        )
        val patchText = String(patchBytes, StandardCharsets.ISO_8859_1)
        assertTrue(patchText.contains("/ON[${doc.layers[1].objectNumber} 0 R]"))
        assertTrue(patchText.contains("/OFF[${doc.layers[0].objectNumber} 0 R]"))
    }

    @Test
    fun decodesEscapedPdfStringsAndAccents() {
        val raw = """(Map één: probleem \(verleden\))"""
        assertEquals("Map één: probleem (verleden)", AiParser.decodePdfString(raw))
    }

    @Test
    fun ordersLayersAccordingToPdfOrderArray() {
        val pdf = """
            %PDF-1.4
            1 0 obj
            << /Type /Catalog /Pages 2 0 R /OCProperties << /D << /ON [9 0 R 10 0 R] /Order [10 0 R 9 0 R] >> /OCGs [9 0 R 10 0 R] >> >>
            endobj
            2 0 obj
            << /Type /Pages /Kids [3 0 R] /Count 1 >>
            endobj
            3 0 obj
            << /Type /Page /Parent 2 0 R /MediaBox [0 0 100 100] >>
            endobj
            9 0 obj
            << /Type /OCG /Name (Bottom Layer) >>
            endobj
            10 0 obj
            << /Type /OCG /Name (Top Layer) >>
            endobj
            trailer
            << /Size 11 /Root 1 0 R >>
            startxref
            0
            %%EOF
        """.trimIndent().toByteArray(StandardCharsets.ISO_8859_1)

        val doc = AiParser.parse(pdf)
        assertEquals(2, doc.layers.size)
        assertEquals("Top Layer", doc.layers[0].name)
        assertEquals("Bottom Layer", doc.layers[1].name)
    }

    @Test
    fun parseFileFallsBackGracefullyWhenStartXrefIsInvalid() {
        val pdf = """
            %PDF-1.4
            1 0 obj
            << /Type /Catalog /Pages 2 0 R /OCProperties << /D << /ON [9 0 R] /Order [9 0 R] >> /OCGs [9 0 R] >> >>
            endobj
            2 0 obj
            << /Type /Pages /Kids [3 0 R] /Count 1 >>
            endobj
            3 0 obj
            << /Type /Page /Parent 2 0 R /MediaBox [0 0 200 300] >>
            endobj
            9 0 obj
            << /Type /OCG /Name (Fallback Layer) >>
            endobj
            trailer
            << /Size 10 /Root 1 0 R >>
            startxref
            0
            %%EOF
        """.trimIndent().toByteArray(StandardCharsets.ISO_8859_1)

        val tempFile = kotlin.io.path.createTempFile("ai_fallback_", ".pdf").toFile()
        try {
            tempFile.writeBytes(pdf)
            val doc = AiParser.parseFile(tempFile)
            assertTrue(doc.isPdfCompatible)
            assertEquals(1, doc.pageCount)
            assertEquals(200f, doc.artboards[0].widthPt!!, 0.1f)
            assertEquals(300f, doc.artboards[0].heightPt!!, 0.1f)
            assertEquals(1, doc.layers.size)
            assertEquals("Fallback Layer", doc.layers[0].name)
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun parsesNestedPdfOrderSublayersAndNamedGroups() {
        val pdf = """
            %PDF-1.5
            1 0 obj
            << /Type /Catalog /Pages 2 0 R /OCProperties << /D << /ON [10 0 R 11 0 R 12 0 R 13 0 R 14 0 R 15 0 R] /Order [10 0 R [11 0 R 12 0 R [13 0 R]] [(Roads) 14 0 R 15 0 R]] >> /OCGs [10 0 R 11 0 R 12 0 R 13 0 R 14 0 R 15 0 R] >> >>
            endobj
            2 0 obj
            << /Type /Pages /Kids [3 0 R] /Count 1 >>
            endobj
            3 0 obj
            << /Type /Page /Parent 2 0 R /MediaBox [0 0 400 400] >>
            endobj
            10 0 obj
            << /Type /OCG /Name (Buildings) >>
            endobj
            11 0 obj
            << /Type /OCG /Name (Residential) >>
            endobj
            12 0 obj
            << /Type /OCG /Name (Commercial) >>
            endobj
            13 0 obj
            << /Type /OCG /Name (Retail Detail) >>
            endobj
            14 0 obj
            << /Type /OCG /Name (Highways) >>
            endobj
            15 0 obj
            << /Type /OCG /Name (Cycle Paths) >>
            endobj
            trailer
            << /Size 16 /Root 1 0 R >>
            startxref
            0
            %%EOF
        """.trimIndent().toByteArray(StandardCharsets.ISO_8859_1)

        val doc = AiParser.parse(pdf)
        assertEquals(6, doc.layers.size)
        val byObj = doc.layers.associateBy { it.objectNumber }

        assertEquals(null, byObj[10]!!.parentObjectNumber)
        assertEquals(10, byObj[11]!!.parentObjectNumber)
        assertEquals(10, byObj[12]!!.parentObjectNumber)
        assertEquals(12, byObj[13]!!.parentObjectNumber)
        assertEquals(listOf("Roads"), byObj[14]!!.groupPath)
        assertEquals(listOf("Roads"), byObj[15]!!.groupPath)

        val tree = buildAiLayerTree(doc.layers)
        assertEquals(2, tree.size)
        val buildingsFolder = tree[0] as AiLayerTreeNode.Folder
        assertEquals("Buildings", buildingsFolder.name)
        assertEquals(setOf(10, 11, 12, 13), buildingsFolder.allObjectNumbers)
        assertEquals(2, buildingsFolder.children.size)

        val commercialFolder = buildingsFolder.children[1] as AiLayerTreeNode.Folder
        assertEquals("Commercial", commercialFolder.name)
        assertEquals(setOf(12, 13), commercialFolder.allObjectNumbers)

        val roadsFolder = tree[1] as AiLayerTreeNode.Folder
        assertEquals("Roads", roadsFolder.name)
        assertEquals(setOf(14, 15), roadsFolder.allObjectNumbers)
        assertEquals(3, collectAllAiFolderKeys(tree).size)
    }

    @Test
    fun buildsMultiLevelTreeFromNonContiguousSlashNamesWithUniqueKeys() {
        val layers = listOf(
            AiLayer(1, "Kaart / Gebouwen / Woningen", true),
            AiLayer(2, "Legenda", true),
            AiLayer(3, "Kaart / Gebouwen / Schuren", true),
            AiLayer(4, "Kaart / Water", true)
        )
        val tree = buildAiLayerTree(layers)
        assertEquals(2, tree.size)
        val kaart = tree[0] as AiLayerTreeNode.Folder
        assertEquals("Kaart", kaart.name)
        assertEquals(setOf(1, 3, 4), kaart.allObjectNumbers)
        val gebouwen = kaart.children[0] as AiLayerTreeNode.Folder
        assertEquals("Gebouwen", gebouwen.name)
        assertEquals(setOf(1, 3), gebouwen.allObjectNumbers)
        val allKeys = mutableListOf<String>()
        fun collectKeys(nodes: List<AiLayerTreeNode>) {
            for (n in nodes) {
                allKeys.add(n.key)
                if (n is AiLayerTreeNode.Folder) collectKeys(n.children)
            }
        }
        collectKeys(tree)
        assertEquals("All tree keys must be unique", allKeys.size, allKeys.toSet().size)
    }
}
