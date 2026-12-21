package com.designviewer.app

import com.designviewer.app.android.RecentFileEntry
import com.designviewer.app.model.AppLanguage
import com.designviewer.app.model.DesignFormat
import com.designviewer.app.parser.Model3DParser
import com.designviewer.app.ui.components.PointerInputUtils
import com.designviewer.app.ui.home.formatHomeFileSize
import com.designviewer.app.ui.home.resolveHomeFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Wave4ReliabilityTest {

    private fun sampleEntry(fileName: String, formatName: String = "Unknown"): RecentFileEntry =
        RecentFileEntry(
            uriString = "content://media/external/file/1",
            fileName = fileName,
            formatName = formatName,
            lastOpenedMs = 1000L
        )

    @Test
    fun resolveHomeFormat_recognizesDaeAndAll3DFormats() {
        val exts3d = listOf("dae", "DAE", "obj", "stl", "glb", "pln", "pla", "3d")
        for (ext in exts3d) {
            assertEquals(
                "Expected ARCHICAD_3D for .$ext",
                DesignFormat.ARCHICAD_3D,
                resolveHomeFormat(sampleEntry("model.$ext"))
            )
        }
        assertEquals(DesignFormat.PDF, resolveHomeFormat(sampleEntry("sheet.pdf")))
        assertEquals(DesignFormat.AI, resolveHomeFormat(sampleEntry("plan.ai")))
        assertEquals(DesignFormat.PSD, resolveHomeFormat(sampleEntry("render.psd")))
        assertEquals(DesignFormat.INDD, resolveHomeFormat(sampleEntry("book.indd")))
        assertEquals(DesignFormat.IDML, resolveHomeFormat(sampleEntry("book.idml")))
        assertEquals(DesignFormat.SVG, resolveHomeFormat(sampleEntry("icon.svg")))
        assertEquals(DesignFormat.TIFF, resolveHomeFormat(sampleEntry("scan.tif")))
        assertEquals(DesignFormat.TIFF, resolveHomeFormat(sampleEntry("scan.tiff")))
    }

    @Test
    fun allWave43DFixtures_parseWithoutError() {
        val samplesDir = File("../test_samples").let { if (it.isDirectory) it else File("test_samples") }
        val expected = mapOf(
            "sample_archicad_pavilion.dae" to 1,
            "sample_archicad_house.obj" to 1,
            "sample_quad.stl" to 2,
            "sample_triangle.glb" to 1
        )
        for ((name, minTriangles) in expected) {
            val file = File(samplesDir, name)
            assertTrue("Missing sample fixture: ${file.absolutePath}", file.isFile)
            val doc = Model3DParser.parse(name, file.readBytes())
            assertTrue(
                "Expected >= $minTriangles triangles in $name, got ${doc.totalTriangles}",
                doc.totalTriangles >= minTriangles
            )
        }
    }

    @Test
    fun pointerInputUtils_palmThresholdScalesWithTabletDensity() {
        // Galaxy Tab S10+ is 320 dpi (density = 2.0f)
        assertEquals(112f, PointerInputUtils.palmMajorPx(2.0f), 0.01f)
        assertEquals(168f, PointerInputUtils.palmMajorPx(3.0f), 0.01f)
    }

    @Test
    fun formatHomeFileSize_formatsLocaleSafely() {
        assertNull(formatHomeFileSize(0L, AppLanguage.EN))
        assertEquals("512 B", formatHomeFileSize(512L, AppLanguage.EN))
        assertEquals("2 KB", formatHomeFileSize(2048L, AppLanguage.EN))
        assertEquals("1.5 MB", formatHomeFileSize((1.5 * 1024 * 1024).toLong(), AppLanguage.EN))
        assertEquals("1,5 MB", formatHomeFileSize((1.5 * 1024 * 1024).toLong(), AppLanguage.NL))
    }
}
