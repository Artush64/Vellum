package com.designviewer.app

import com.designviewer.app.model.AiLayer
import com.designviewer.app.model.LayerHierarchyOps
import com.designviewer.app.model.PsdColorMode
import com.designviewer.app.model.PsdDocument
import com.designviewer.app.model.PsdHeader
import com.designviewer.app.model.PsdLayer
import com.designviewer.app.parser.AiParser
import com.designviewer.app.parser.AiPdfLayerPatcher
import com.designviewer.app.parser.RawImage
import com.designviewer.app.ui.viewers.AiLayerTreeNode
import com.designviewer.app.ui.viewers.buildAiLayerTree
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets

class LayerReorderTest {

    @Test
    fun moveAiLayerPlacesWegenBelowGebouwenInsideMapOne() {
        val initial = listOf(
            AiLayer(10, "Map 1 / Wegen", true),
            AiLayer(11, "Map 1 / Gebouwen", true),
            AiLayer(12, "Map 1 / Water", true)
        )

        val reordered = LayerHierarchyOps.moveAiBlock(
            layers = initial,
            sourceObjNums = setOf(10),
            targetObjNums = setOf(11),
            placeAfterTarget = true
        )

        assertEquals(listOf(11, 10, 12), reordered.map { it.objectNumber })
        val tree = buildAiLayerTree(reordered)
        assertEquals(1, tree.size)
        val mapFolder = tree[0] as AiLayerTreeNode.Folder
        assertEquals("Map 1", mapFolder.name)
        val childNames = mapFolder.children.map { (it as AiLayerTreeNode.Leaf).displayName }
        assertEquals(listOf("Gebouwen", "Wegen", "Water"), childNames)
    }

    @Test
    fun moveAiSublayerAcrossFoldersAdoptsTargetParentAndCanUnnest() {
        val initial = listOf(
            AiLayer(10, "Buildings", true, parentObjectNumber = null, depth = 0),
            AiLayer(11, "Residential", true, parentObjectNumber = 10, depth = 1),
            AiLayer(14, "Highways", true, groupPath = listOf("Roads"), depth = 1),
            AiLayer(15, "Cycle Paths", true, groupPath = listOf("Roads"), depth = 1)
        )

        // Drag Highways right below Residential (inside Buildings)
        val movedIntoBuildings = LayerHierarchyOps.moveAiBlock(
            layers = initial,
            sourceObjNums = setOf(14),
            targetObjNums = setOf(11),
            placeAfterTarget = true
        )
        val movedHighways = movedIntoBuildings.first { it.objectNumber == 14 }
        assertEquals(10, movedHighways.parentObjectNumber)
        assertEquals(emptyList<String>(), movedHighways.groupPath)

        // Unnest Highways back to top-level
        val unnested = LayerHierarchyOps.moveAiIntoGroup(
            layers = movedIntoBuildings,
            sourceObjNums = setOf(14),
            targetGroupPath = emptyList(),
            targetParentObjNum = null
        )
        val topHighways = unnested.first { it.objectNumber == 14 }
        assertEquals(null, topHighways.parentObjectNumber)
        assertEquals(emptyList<String>(), topHighways.groupPath)
        assertEquals(14, unnested.first().objectNumber)
    }

    @Test
    fun moveWholeAiFolderAboveSiblingFolderPreservesSublayers() {
        val initial = listOf(
            AiLayer(10, "Buildings", true),
            AiLayer(11, "Residential", true, parentObjectNumber = 10, depth = 1),
            AiLayer(14, "Highways", true, groupPath = listOf("Roads"), depth = 1),
            AiLayer(15, "Cycle Paths", true, groupPath = listOf("Roads"), depth = 1)
        )

        val moved = LayerHierarchyOps.moveAiBlock(
            layers = initial,
            sourceObjNums = setOf(14, 15),
            targetObjNums = setOf(10, 11),
            placeAfterTarget = false,
            adoptTargetPlacement = true
        )

        val tree = buildAiLayerTree(moved)
        assertEquals(2, tree.size)
        assertEquals("Roads", (tree[0] as AiLayerTreeNode.Folder).name)
        assertEquals("Buildings", (tree[1] as AiLayerTreeNode.Folder).name)
    }

    @Test
    fun pdfPatcherReordersContentStreamOcBlocksForRealVisualZOrder() {
        val stream = """
            /OC /OC1 BDC
            1 0 0 rg 0 0 100 100 re f
            EMC
            /OC /OC2 BDC
            0 0 1 rg 20 20 100 100 re f
            EMC
        """.trimIndent()
        val propMap = mapOf("OC1" to 10, "OC2" to 11)

        // Desired top-to-bottom: 10 (Gebouwen) ON TOP of 11 (Wegen) -> PDF must paint 11 FIRST, then 10 LAST!
        val reordered = AiPdfLayerPatcher.reorderContentStreamText(
            streamText = stream,
            propNameToOcgObj = propMap,
            desiredOrderTopToBottom = listOf(10, 11)
        )
        assertNotNull(reordered)
        val idxOc2 = reordered!!.indexOf("/OC /OC2 BDC")
        val idxOc1 = reordered.indexOf("/OC /OC1 BDC")
        assertTrue("Bottom layer OC2 must paint before top layer OC1", idxOc2 in 0 until idxOc1)

        // Also test full incremental PDF patch on test_samples/sample_sublayers.ai
        val sampleBytes = TestSampleLoader.loadSampleBytes("sample_sublayers.ai")
        val doc = AiParser.parse(sampleBytes)
        assertNotNull(doc.ocpPatchInfo)
        val customOrder = doc.layers.map { it.objectNumber }.reversed()
        val patchBytes = AiPdfLayerPatcher.buildIncrementalUpdate(
            basePdfLength = sampleBytes.size.toLong(),
            patchInfo = doc.ocpPatchInfo!!,
            visibleObjectNumbers = customOrder.toSet(),
            allLayers = doc.layers.reversed(),
            basePdfBytes = sampleBytes,
            desiredOrderTopToBottom = customOrder
        )
        val patchText = String(patchBytes, StandardCharsets.ISO_8859_1)
        assertTrue("Incremental patch should override page content stream obj 4", patchText.contains("4 0 obj"))
        assertTrue("Incremental patch must end with %%EOF", patchText.trimEnd().endsWith("%%EOF"))
    }

    @Test
    fun pdfPatcherHandlesIllustratorQWrappedOcBlocksAndStreamingFile() {
        val illustratorStream = """
            q
            /OC /MC0 BDC
            0 0 1 rg 0 0 500 500 re f
            EMC
            Q
            q
            /OC /MC1 BDC
            0 0 0 RG 10 w 0 0 500 500 re S
            EMC
            Q
        """.trimIndent()
        val propMap = mapOf("MC0" to 20, "MC1" to 21) // 20=Water, 21=Kader

        // Move Kader (21) to top above Water (20) -> Water (20) must paint FIRST, Kader (21) LAST
        val reordered = AiPdfLayerPatcher.reorderContentStreamText(
            streamText = illustratorStream,
            propNameToOcgObj = propMap,
            desiredOrderTopToBottom = listOf(21, 20)
        )
        assertNotNull("Expected q-wrapped Illustrator /OC blocks to reorder cleanly", reordered)
        assertTrue(reordered!!.indexOf("/OC /MC0 BDC") < reordered.indexOf("/OC /MC1 BDC"))

        // Now invert: Water (20) above Kader (21) -> Kader (21) paints FIRST, Water (20) LAST
        val inverted = AiPdfLayerPatcher.reorderContentStreamText(
            streamText = illustratorStream,
            propNameToOcgObj = propMap,
            desiredOrderTopToBottom = listOf(20, 21)
        )
        assertNotNull(inverted)
        assertTrue(inverted!!.indexOf("/OC /MC1 BDC") < inverted.indexOf("/OC /MC0 BDC"))

        // Verify streaming file-based patch (RandomAccessFile O(1) xref)
        val sampleFile = TestSampleLoader.resolveSampleFile("sample_sublayers.ai")
        val doc = AiParser.parseFile(sampleFile)
        val customOrder = doc.layers.map { it.objectNumber }.reversed()
        val filePatch = AiPdfLayerPatcher.buildIncrementalUpdate(
            basePdfLength = sampleFile.length(),
            patchInfo = doc.ocpPatchInfo!!,
            visibleObjectNumbers = customOrder.toSet(),
            allLayers = doc.layers.reversed(),
            basePdfFile = sampleFile,
            activePageIndex = 0,
            desiredOrderTopToBottom = customOrder
        )
        val filePatchText = String(filePatch, StandardCharsets.ISO_8859_1)
        assertTrue(filePatchText.contains("4 0 obj"))
        assertTrue(filePatchText.trimEnd().endsWith("%%EOF"))
    }

    @Test
    fun psdReorderChangesActualRenderedPixelZOrder() {
        val blue = 0xFF0000FF.toInt() // Gebouwen
        val red = 0xFFFF0000.toInt()  // Wegen
        val gebouwen = PsdLayer(
            id = 0, name = "Gebouwen", top = 0, left = 0, bottom = 10, right = 10,
            opacity = 255, blendMode = "norm", initiallyVisible = true,
            image = RawImage(10, 10, IntArray(100) { blue }),
            groupPath = listOf("Map 1")
        )
        val wegen = PsdLayer(
            id = 1, name = "Wegen", top = 0, left = 0, bottom = 10, right = 10,
            opacity = 255, blendMode = "norm", initiallyVisible = true,
            image = RawImage(10, 10, IntArray(100) { red }),
            groupPath = listOf("Map 1")
        )
        // Bottom-to-top: [Gebouwen, Wegen] -> Wegen is on top (Red visible)
        val doc = PsdDocument(
            header = PsdHeader(width = 10, height = 10, channels = 4, depth = 8, colorMode = PsdColorMode.RGB),
            layers = listOf(gebouwen, wegen),
            compositeImage = null
        )
        assertEquals(red, doc.renderComposite(setOf(0, 1)).argbPixels[55])

        // Drag Wegen (id=1) BELOW Gebouwen (id=0) in panel
        val reordered = LayerHierarchyOps.movePsdBlock(
            layersBottomToTop = doc.layers,
            sourceIds = setOf(1),
            targetIds = setOf(0),
            placeAfterInPanel = true
        )
        // Now Gebouwen must paint on top of Wegen -> pixel (5,5) is BLUE!
        assertEquals(blue, doc.renderComposite(setOf(0, 1), orderedLayersBottomToTop = reordered).argbPixels[55])
    }
}
