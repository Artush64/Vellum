package com.designviewer.app

import com.designviewer.app.model.AiDocument
import com.designviewer.app.model.AiLayer
import com.designviewer.app.model.AppLanguage
import com.designviewer.app.model.CanvasDomainOps
import com.designviewer.app.model.LoadedDesignDocument
import com.designviewer.app.model.SvgDocument
import com.designviewer.app.model.UndoRedoHistory
import com.designviewer.app.ui.i18n.AppStrings
import com.designviewer.app.ui.i18n.stringsFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Wave3ModularityTest {

    @Test
    fun undoRedoHistory_pushUndoRedoClear_andMaxDepthCap() {
        val history = UndoRedoHistory<String>(maxDepth = 3)
        assertFalse(history.canUndo)
        assertFalse(history.canRedo)

        history.push("s0")
        history.push("s0") // consecutive duplicate ignored
        history.push("s1")
        history.push("s2")
        history.push("s3") // exceeds maxDepth=3, drops s0

        assertTrue(history.canUndo)
        assertFalse(history.canRedo)

        assertEquals("s3", history.undo("s4"))
        assertEquals("s2", history.undo("s3"))
        assertEquals("s1", history.undo("s2"))
        assertNull(history.undo("s1")) // s0 was evicted

        assertEquals("s2", history.redo("s1"))
        assertTrue(history.canRedo)

        // New edit clears redo stack
        history.push("s2_branch")
        assertFalse(history.canRedo)

        history.clear()
        assertFalse(history.canUndo)
        assertFalse(history.canRedo)
    }

    @Test
    fun canvasDomainOps_strokeHitsPoint_singleAndSegment() {
        assertFalse(CanvasDomainOps.strokeHitsPoint(emptyList(), 0f, 0f, 100f))
        assertTrue(CanvasDomainOps.strokeHitsPoint(listOf(10f to 10f), 13f, 14f, 25f))
        assertFalse(CanvasDomainOps.strokeHitsPoint(listOf(10f to 10f), 20f, 20f, 25f))

        val segment = listOf(0f to 0f, 100f to 0f)
        assertTrue(CanvasDomainOps.strokeHitsPoint(segment, 50f, 4f, 25f))
        assertFalse(CanvasDomainOps.strokeHitsPoint(segment, 50f, 8f, 25f))
        assertFalse(CanvasDomainOps.strokeHitsPoint(segment, 120f, 0f, 25f))
    }

    @Test
    fun canvasDomainOps_orderSignature_andCollectAncestorOcgIds() {
        val root = AiLayer(objectNumber = 1, name = "Root", initiallyVisible = true, depth = 0, parentObjectNumber = null)
        val child = AiLayer(objectNumber = 2, name = "Child", initiallyVisible = true, depth = 1, parentObjectNumber = 1)
        val grand = AiLayer(objectNumber = 3, name = "Grand", initiallyVisible = true, depth = 2, parentObjectNumber = 2)
        val doc = AiDocument(
            isPdfCompatible = true,
            pdfVersion = "1.6",
            pageCount = 1,
            artboards = emptyList(),
            title = "Map",
            creator = null,
            producer = null,
            pdfByteLength = 1024L,
            layers = listOf(root, child, grand)
        )

        assertEquals(0, CanvasDomainOps.orderSignatureFor(doc, listOf(root, child, grand)))
        assertTrue(CanvasDomainOps.orderSignatureFor(doc, listOf(root, grand, child)) != 0)

        val ancestors = CanvasDomainOps.collectAncestorOcgIds(doc.layers, setOf(3))
        assertEquals(setOf(2, 1), ancestors)

        // Cycle guard on malformed parent cycle
        val cycA = AiLayer(objectNumber = 10, name = "A", initiallyVisible = true, parentObjectNumber = 11)
        val cycB = AiLayer(objectNumber = 11, name = "B", initiallyVisible = true, parentObjectNumber = 10)
        val cycAncestors = CanvasDomainOps.collectAncestorOcgIds(listOf(cycA, cycB), setOf(10))
        assertEquals(setOf(11, 10), cycAncestors)
    }

    @Test
    fun canvasDomainOps_cyclePsdLayerVisibility_cyclesThreeStates() {
        // Visible -> Dimmed
        val (vis1, dim1) = CanvasDomainOps.cyclePsdLayerVisibility(5, setOf(5), emptySet())
        assertTrue(5 in vis1 && 5 in dim1)

        // Dimmed -> Hidden
        val (vis2, dim2) = CanvasDomainOps.cyclePsdLayerVisibility(5, vis1, dim1)
        assertTrue(5 !in vis2 && 5 !in dim2)

        // Hidden -> Visible
        val (vis3, dim3) = CanvasDomainOps.cyclePsdLayerVisibility(5, vis2, dim2)
        assertTrue(5 in vis3 && 5 !in dim3)
    }

    @Test
    fun canvasDomainOps_fileSizeAndExportBaseName() {
        val svg = LoadedDesignDocument.Svg(
            fileName = "plan.svg",
            document = SvgDocument(
                width = 100f,
                height = 100f,
                viewBox = "0 0 100 100",
                title = "Plan",
                elementCount = 1,
                rawSvgXml = "<svg/>"
            )
        )
        assertEquals(6L, CanvasDomainOps.estimateLoadedFileSize(svg))
        assertEquals("site_artboard_2", CanvasDomainOps.buildExportBaseName("site.ai", true, 3, 1))
        assertEquals("site.ai", CanvasDomainOps.buildExportBaseName("site.ai", false, 1, 0))
    }

    @Test
    fun appStrings_englishAndDutchParity_allStringsNonBlank() {
        val en = stringsFor(AppLanguage.EN)
        val nl = stringsFor(AppLanguage.NL)

        assertEquals("Clear search", en.clearSearch)
        assertEquals("Zoekopdracht wissen", nl.clearSearch)
        assertEquals("Clear unpinned", en.clearUnpinnedRecents)
        assertEquals("Niet-vastgezette wissen", nl.clearUnpinnedRecents)
        assertEquals("No GeoJSON / GeoPackage loaded", en.noGeoFileLoaded)
        assertEquals("Geen GeoJSON / GeoPackage geladen", nl.noGeoFileLoaded)

        val stringGetters = AppStrings::class.java.methods.filter {
            it.parameterCount == 0 && it.returnType == String::class.java && it.name.startsWith("get")
        }
        assertTrue("Expected AppStrings getters", stringGetters.size > 50)
        for (getter in stringGetters) {
            val enVal = getter.invoke(en) as? String
            val nlVal = getter.invoke(nl) as? String
            assertFalse("Blank EN string for ${getter.name}", enVal.isNullOrBlank())
            assertFalse("Blank NL string for ${getter.name}", nlVal.isNullOrBlank())
        }
    }
}
