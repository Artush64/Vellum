package com.designviewer.app

import com.designviewer.app.model.DesignFormat
import com.designviewer.app.parser.IdmlParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IdmlParserTest {

    @Test
    fun extractsSpreadsPagesAndTextFramesFromSampleIdml() {
        val bytes = TestSampleLoader.loadSampleBytes("sample.idml")
        assertEquals(DesignFormat.IDML, DesignFormat.fromFileNameOrBytes("sample.idml", bytes))

        val doc = IdmlParser.parse(bytes)

        assertEquals("DesignViewer Editorial Issue 01", doc.metadata.title)
        assertEquals("Adobe InDesign 19.0", doc.metadata.creatorTool)
        assertEquals(595.276, doc.metadata.pageWidth!!, 0.01)
        assertEquals(841.89, doc.metadata.pageHeight!!, 0.01)

        assertEquals(2, doc.spreads.size)
        assertEquals(3, doc.metadata.pageCount)
        assertEquals(3, doc.stories.size)
        assertEquals(3, doc.textFrames.size)

        val combinedText = doc.textFrames.joinToString("\n") { it.text }
        assertTrue(combinedText.contains("DesignViewer Editorial Issue 01"))
        assertTrue(combinedText.contains("Typography & Layout Notes"))
        assertTrue(combinedText.contains("Colophon & Production Specs"))
    }
}
