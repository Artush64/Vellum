package com.designviewer.app

import com.designviewer.app.model.PsdColorMode
import com.designviewer.app.model.PsdDocument
import com.designviewer.app.model.PsdHeader
import com.designviewer.app.model.PsdLayer
import com.designviewer.app.parser.RawImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StilleStudioPhase3Test {

    @Test
    fun psdRenderCompositeSupportsThreeStateDimmedOpacityAt32Percent() {
        // 2x2 opaque red layer (opacity 255)
        val redPixel = 0xFFFF0000.toInt()
        val img = RawImage(2, 2, IntArray(4) { redPixel })
        val layer = PsdLayer(
            id = 1,
            name = "Overlay",
            top = 0,
            left = 0,
            bottom = 2,
            right = 2,
            opacity = 255,
            blendMode = "norm",
            initiallyVisible = true,
            image = img
        )
        val doc = PsdDocument(
            header = PsdHeader(width = 2, height = 2, channels = 4, depth = 8, colorMode = PsdColorMode.RGB),
            layers = listOf(layer),
            compositeImage = null
        )

        // State 1: ON -> alpha = 255
        val fullOn = doc.renderComposite(visibleLayerIds = setOf(1), dimmedLayerIds = emptySet())
        val alphaOn = (fullOn.argbPixels[0] ushr 24) and 0xFF
        assertEquals(255, alphaOn)

        // State 2: DIMMED -> alpha = ~32% of 255 (~81)
        val dimmed = doc.renderComposite(visibleLayerIds = setOf(1), dimmedLayerIds = setOf(1))
        val alphaDim = (dimmed.argbPixels[0] ushr 24) and 0xFF
        assertTrue("Dimmed alpha $alphaDim should be ~81 (32% of 255)", alphaDim in 78..84)

        // State 3: OFF -> alpha = 0
        val hidden = doc.renderComposite(visibleLayerIds = emptySet(), dimmedLayerIds = emptySet())
        val alphaOff = (hidden.argbPixels[0] ushr 24) and 0xFF
        assertEquals(0, alphaOff)
    }
}
