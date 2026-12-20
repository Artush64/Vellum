package com.designviewer.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfDocument
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.designviewer.app.android.AiPdfRenderer
import com.designviewer.app.android.BackupManager
import com.designviewer.app.android.DiskRenderCache
import com.designviewer.app.android.DocumentSaver
import com.designviewer.app.android.SecureSecretStore
import com.designviewer.app.android.SvgAndroidRenderer
import com.designviewer.app.parser.Model3DParser
import com.designviewer.app.parser.SafeXml
import com.designviewer.app.parser.SvgParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipInputStream

@RunWith(AndroidJUnit4::class)
class AndroidRuntimeValidationTest {

    private val ctx: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun safeXmlAndColladaAndSvgParseOnRealAndroidRuntime() {
        val dae141 = """
            <?xml version="1.0" encoding="utf-8"?>
            <COLLADA xmlns="http://www.collada.org/2005/11/COLLADASchema" version="1.4.1">
              <asset><unit meter="1.0"/><up_axis>Z_UP</up_axis></asset>
              <library_geometries>
                <geometry id="g1" name="Wall"><mesh>
                  <source id="p"><float_array id="pa" count="9">0 0 0 1 0 0 0 1 0</float_array>
                    <technique_common><accessor source="#pa" count="3" stride="3">
                      <param name="X" type="float"/><param name="Y" type="float"/><param name="Z" type="float"/>
                    </accessor></technique_common>
                  </source>
                  <vertices id="v"><input semantic="POSITION" source="#p"/></vertices>
                  <triangles count="1"><input semantic="VERTEX" source="#v" offset="0"/><p>0 1 2</p></triangles>
                </mesh></geometry>
              </library_geometries>
              <library_visual_scenes><visual_scene id="s"><node id="n" name="Wall"><instance_geometry url="#g1"/></node></visual_scene></library_visual_scenes>
              <scene><instance_visual_scene url="#s"/></scene>
            </COLLADA>
        """.trimIndent().toByteArray(StandardCharsets.UTF_8)

        val doc141 = Model3DParser.parse("wall.dae", dae141)
        assertEquals(1, doc141.totalTriangles)

        val dae150 = """
            <?xml version="1.0" encoding="utf-8"?>
            <c:COLLADA xmlns:c="http://www.collada.org/2008/03/COLLADASchema" version="1.5.0">
              <c:library_geometries>
                <c:geometry id="g1" name="Roof"><c:mesh>
                  <c:source id="p"><c:float_array id="pa" count="9">0 0 0 1 0 0 0 1 0</c:float_array>
                    <c:technique_common><c:accessor source="#pa" count="3" stride="3">
                      <c:param name="X" type="float"/><c:param name="Y" type="float"/><c:param name="Z" type="float"/>
                    </c:accessor></c:technique_common>
                  </c:source>
                  <c:vertices id="v"><c:input semantic="POSITION" source="#p"/></c:vertices>
                  <c:triangles count="1"><c:input semantic="VERTEX" source="#v" offset="0"/><c:p>0 1 2</c:p></c:triangles>
                </c:mesh></c:geometry>
              </c:library_geometries>
            </c:COLLADA>
        """.trimIndent().toByteArray(StandardCharsets.UTF_8)

        val doc150 = Model3DParser.parse("roof.dae", dae150)
        assertEquals(1, doc150.totalTriangles)

        // XXE must still be rejected on Android
        val xxe = "<?xml version=\"1.0\"?><!DOCTYPE foo><root/>".toByteArray(StandardCharsets.UTF_8)
        assertTrue(runCatching { SafeXml.parse(xxe) }.isFailure)

        // SVG parse + Android Canvas render
        val svgBytes = "<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"200\" height=\"100\"><rect width=\"100\" height=\"50\" fill=\"#336699\"/></svg>".toByteArray(StandardCharsets.UTF_8)
        val svgDoc = SvgParser.parse(svgBytes)
        val svgBmp = SvgAndroidRenderer.render(svgDoc, targetMaxDimPx = 400)
        assertTrue(svgBmp.width > 0 && svgBmp.height > 0)
        svgBmp.recycle()
    }

    @Test
    fun secureSecretStoreUsesRealAndroidKeystore() {
        val store = SecureSecretStore(ctx)
        val key = "test_android_secret"
        store.putSecret(key, "vellum-pin-987654")
        assertEquals("vellum-pin-987654", store.getSecret(key))
        store.putSecret(key, "")
        assertEquals("", store.getSecret(key))
    }

    @Test
    fun aiPdfRendererAndDiskRenderCacheSampledDecode() {
        val pdfFile = File.createTempFile("runtime_test_", ".pdf", ctx.cacheDir)
        try {
            val pdf = PdfDocument()
            val page = pdf.startPage(PdfDocument.PageInfo.Builder(600, 400, 1).create())
            page.canvas.drawColor(Color.WHITE)
            pdf.finishPage(page)
            FileOutputStream(pdfFile).use { pdf.writeTo(it) }
            pdf.close()

            val fullBmp = AiPdfRenderer(pdfFile, deleteFileOnClose = false).use { renderer ->
                assertEquals(1, renderer.pageCount)
                renderer.renderPage(0, targetMaxDimPx = 1200)
            }
            assertTrue(fullBmp.width >= 600)

            val cache = DiskRenderCache(ctx)
            val cacheKey = cache.buildKey("runtime_test.pdf", pdfFile.length(), 0, emptySet())
            cache.put(cacheKey, fullBmp)
            fullBmp.recycle()

            val sampled = cache.getSampled(cacheKey, maxDimPx = 420)
            assertNotNull(sampled)
            assertTrue((sampled?.width ?: 0) <= 700)
            sampled?.recycle()
            cache.clearAll()
        } finally {
            pdfFile.delete()
        }
    }

    @Test
    fun backupManagerExcludesSecretsOnRealAndroid() {
        val prefsDir = File(ctx.applicationInfo.dataDir, "shared_prefs").apply { mkdirs() }
        val prefsFile = File(prefsDir, "designviewer_prefs.xml")
        prefsFile.writeText(
            "<map><string name=\"app_language\">en</string><string name=\"bridge_pin\">654321</string></map>",
            StandardCharsets.UTF_8
        )
        val zipOut = ByteArrayOutputStream()
        BackupManager.writeBackupZip(ctx.filesDir, prefsFile, zipOut, "RuntimeBackup.zip")

        var prefsXml = ""
        ZipInputStream(ByteArrayInputStream(zipOut.toByteArray())).use { zis ->
            var e = zis.nextEntry
            while (e != null) {
                if (e.name == "prefs/designviewer_prefs.xml") {
                    prefsXml = String(zis.readBytes(), StandardCharsets.UTF_8)
                }
                zis.closeEntry()
                e = zis.nextEntry
            }
        }
        assertTrue(prefsXml.contains("app_language"))
        assertFalse(prefsXml.contains("654321"))
    }

    @Test
    fun documentSaverStagesValidPdf() {
        val bmp = Bitmap.createBitmap(120, 80, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Color.LTGRAY)
        val dest = File.createTempFile("saver_test_", ".pdf", ctx.cacheDir)
        try {
            val ok = DocumentSaver.writePdfBitmapWithAnnotationsToFile(
                bitmap = bmp,
                annotations = emptyList(),
                includeAnnotations = false,
                destFile = dest
            )
            assertTrue(ok)
            assertTrue(dest.readText(StandardCharsets.US_ASCII).startsWith("%PDF-"))
        } finally {
            bmp.recycle()
            dest.delete()
        }
    }
}
