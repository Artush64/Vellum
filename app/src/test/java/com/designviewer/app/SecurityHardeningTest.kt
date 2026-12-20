package com.designviewer.app

import com.designviewer.app.android.AnnotationStore
import com.designviewer.app.android.BackupManager
import com.designviewer.app.android.DocumentSaver
import com.designviewer.app.android.ProjectDataStore
import com.designviewer.app.android.ProjectWorkspace
import com.designviewer.app.android.ProjectWorkspaceStore
import com.designviewer.app.android.ReviewPackageExporter
import com.designviewer.app.model.AiDocument
import com.designviewer.app.model.AiLayer
import com.designviewer.app.model.AiOcpPatchInfo
import com.designviewer.app.parser.ColladaParser
import com.designviewer.app.parser.IdmlParser
import com.designviewer.app.parser.SafeXml
import com.designviewer.app.parser.SvgParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class SecurityHardeningTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun safeXmlRejectsXxeAndDoctypeAcrossParsers() {
        val xxeSvg = """
            <?xml version="1.0"?>
            <!DOCTYPE svg [ <!ENTITY xxe SYSTEM "file:///etc/passwd"> ]>
            <svg xmlns="http://www.w3.org/2000/svg" width="100" height="100"><title>&xxe;</title></svg>
        """.trimIndent().toByteArray(StandardCharsets.UTF_8)

        assertTrue(runCatching { SafeXml.parse(xxeSvg) }.isFailure)
        val parsedSvg = SvgParser.parse(xxeSvg)
        assertEquals(null, parsedSvg.title)

        val xxeDae = """
            <?xml version="1.0"?>
            <!DOCTYPE COLLADA [ <!ENTITY xxe SYSTEM "file:///etc/passwd"> ]>
            <COLLADA><asset><up_axis>&xxe;</up_axis></asset></COLLADA>
        """.trimIndent().toByteArray(StandardCharsets.UTF_8)
        assertTrue(
            runCatching {
                ColladaParser.parse("bad.dae", xxeDae, { _, _ -> floatArrayOf(1f, 1f, 1f, 1f) }) { _, _, _, _, _ ->
                    throw AssertionError("Should not build document")
                }
            }.isFailure
        )
    }

    @Test
    fun idmlParserRejectsUnsafeZipTraversal() {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry("../evil.xml"))
            zos.write("<evil/>".toByteArray(StandardCharsets.UTF_8))
            zos.closeEntry()
        }
        assertTrue(runCatching { IdmlParser.parse(baos.toByteArray()) }.isFailure)
    }

    @Test
    fun backupManagerStripsSecretsAndBlocksTraversal() {
        val rawPrefs = """
            <?xml version='1.0' encoding='utf-8' standalone='yes' ?>
            <map>
                <string name="app_language">nl</string>
                <string name="bridge_pin">123456</string>
                <string name="ai_assistant_api_key">AIzaSecretKey123</string>
            </map>
        """.trimIndent().toByteArray(StandardCharsets.UTF_8)

        val sanitized = String(BackupManager.sanitizePrefsXml(rawPrefs), StandardCharsets.UTF_8)
        assertTrue(sanitized.contains("app_language"))
        assertFalse(sanitized.contains("123456"))
        assertFalse(sanitized.contains("AIzaSecretKey123"))

        val rootDir = tempFolder.newFolder("files")
        val siblingZip = ByteArrayOutputStream()
        ZipOutputStream(siblingZip).use { zos ->
            zos.putNextEntry(ZipEntry("manifest.json"))
            zos.write("""{"format":"VELLUM_BACKUP_V1"}""".toByteArray(StandardCharsets.UTF_8))
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("files/annotations\\evil.txt"))
            zos.write("x".toByteArray(StandardCharsets.UTF_8))
            zos.closeEntry()
        }
        val res = BackupManager.restoreBackupFromStream(
            appRootFilesDir = rootDir,
            prefsTarget = null,
            inStream = ByteArrayInputStream(siblingZip.toByteArray())
        )
        assertTrue(res.isFailure)
    }

    @Test
    fun reviewPackageExporterRejectsUnhashedExtraEntries() {
        val rootDir = tempFolder.newFolder("review_pack")
        val wsStore = ProjectWorkspaceStore.forDirectory(File(rootDir, "ws"))
        val pdStore = ProjectDataStore.forDirectory(File(rootDir, "pd"))
        val annStore = AnnotationStore.forDirectory(File(rootDir, "ann"))
        val ws = ProjectWorkspace(id = "ws1", name = "TestWS")

        val validZip = ReviewPackageExporter.buildZipBytes(ws, pdStore, annStore)
        val tamperedOut = ByteArrayOutputStream()
        ZipOutputStream(tamperedOut).use { zos ->
            ZipInputStream(ByteArrayInputStream(validZip)).use { zis ->
                var e = zis.nextEntry
                while (e != null) {
                    zos.putNextEntry(ZipEntry(e.name))
                    zos.write(zis.readBytes())
                    zos.closeEntry()
                    e = zis.nextEntry
                }
            }
            zos.putNextEntry(ZipEntry("project_data/injected.dvproj"))
            zos.write("injected".toByteArray(StandardCharsets.UTF_8))
            zos.closeEntry()
        }

        val result = ReviewPackageExporter.importZipBytesSafe(tamperedOut.toByteArray(), wsStore, pdStore, annStore)
        assertFalse(result.success)
        assertTrue(result.errorMessage?.contains("checksum", ignoreCase = true) == true)
    }

    @Test
    fun documentSaverStreamsValidPatchedPdfFile() {
        val minimalPdf = "%PDF-1.4\n1 0 obj<</Type/Catalog/Pages 2 0 R>>endobj\n2 0 obj<</Type/Pages/Count 0/Kids[]>>endobj\nxref\n0 3\n0000000000 65535 f \n0000000009 00000 n \n0000000054 00000 n \ntrailer<</Size 3/Root 1 0 R>>\nstartxref\n105\n%%EOF\n"
        val baseBytes = minimalPdf.toByteArray(StandardCharsets.US_ASCII)
        val layer = AiLayer(objectNumber = 10, name = "Walls", initiallyVisible = true)
        val aiDoc = AiDocument(
            pdfBytes = baseBytes,
            isPdfCompatible = true,
            pdfVersion = "1.4",
            pageCount = 1,
            artboards = emptyList(),
            title = null,
            creator = null,
            producer = null,
            layers = listOf(layer),
            ocpPatchInfo = AiOcpPatchInfo(
                catalogObjectNumber = 1,
                catalogDictWithoutOcp = "<</Type/Catalog/Pages 2 0 R>>",
                ocgsArrayBody = "10 0 R",
                orderEntry = "[10 0 R]",
                trailerSize = 11,
                trailerInfoRef = null,
                prevStartXref = 105L
            )
        )
        val destFile = File(tempFolder.root, "streamed.pdf")
        val ok = DocumentSaver.writePatchedPdfToFile(
            aiDoc = aiDoc,
            basePdfFile = null,
            visibleObjectNumbers = setOf(10),
            orderedLayersTopToBottom = listOf(layer),
            activePageIndex = 0,
            destFile = destFile
        )
        assertTrue(ok)
        val outText = destFile.readText(StandardCharsets.US_ASCII)
        assertTrue(outText.startsWith("%PDF-1.4"))
        assertTrue(outText.contains("%%EOF"))
    }
}
