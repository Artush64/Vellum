package com.designviewer.app

import com.designviewer.app.android.BackupManager
import com.designviewer.app.android.VersionHistoryStore
import com.designviewer.app.model.AnnotationStroke
import com.designviewer.app.model.AnnotationToolType
import com.designviewer.app.model.AppSettings
import com.designviewer.app.model.AppThemeMode
import com.designviewer.app.model.CanvasBackdrop
import com.designviewer.app.model.CustomProfileSnapshot
import com.designviewer.app.model.WorkspaceProfile
import com.designviewer.app.model.applyWorkspaceProfile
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
import java.util.zip.ZipOutputStream

class QolFeaturesTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun workspaceProfilesApplyExpectedSettingsAndCustomSnapshot() {
        val base = AppSettings()

        val cad = base.applyWorkspaceProfile(WorkspaceProfile.ARCHITECT_CAD)
        assertEquals(WorkspaceProfile.ARCHITECT_CAD, cad.activeProfile)
        assertEquals(AppThemeMode.DARK, cad.themeMode)
        assertTrue(cad.showGrid)
        assertTrue(cad.showRulers)
        assertTrue(cad.palmRejection)

        val site = cad.applyWorkspaceProfile(WorkspaceProfile.FIELD_SITE)
        assertEquals(WorkspaceProfile.FIELD_SITE, site.activeProfile)
        assertEquals(AppThemeMode.LIGHT, site.themeMode)
        assertEquals(CanvasBackdrop.LIGHT, site.backdrop)
        assertFalse(site.showGrid)
        assertFalse(site.showRulers)

        val pres = site.applyWorkspaceProfile(WorkspaceProfile.PRESENTATION)
        assertEquals(WorkspaceProfile.PRESENTATION, pres.activeProfile)
        assertEquals(AppThemeMode.DARK, pres.themeMode)
        assertFalse(pres.backdropFollowsTheme)

        val customSnap = CustomProfileSnapshot(
            themeMode = AppThemeMode.LIGHT,
            backdrop = CanvasBackdrop.WHITE,
            backdropFollowsTheme = false,
            showGrid = true,
            showRulers = false,
            palmRejection = true,
            toolRailOnRight = true
        )
        val custom = pres.applyWorkspaceProfile(WorkspaceProfile.CUSTOM, customSnap)
        assertEquals(WorkspaceProfile.CUSTOM, custom.activeProfile)
        assertEquals(AppThemeMode.LIGHT, custom.themeMode)
        assertEquals(CanvasBackdrop.WHITE, custom.backdrop)
        assertTrue(custom.showGrid)
        assertFalse(custom.showRulers)
        assertTrue(custom.toolRailOnRight)
    }

    @Test
    fun versionHistoryStoreRoundTripsEscapesAndCapsAt25() {
        val dir = tempFolder.newFolder("version_history")
        val store = VersionHistoryStore(dir)
        val docKey = "doc_hash_alpha_01"

        val strokes = listOf(
            AnnotationStroke(
                points = listOf(0.125f to 0.25f, 0.75f to 0.875f),
                colorArgb = 0xFFE5484D.toInt(),
                strokeWidthNorm = 0.006f,
                isEraser = false,
                toolType = AnnotationToolType.ARROW
            ),
            AnnotationStroke(
                points = listOf(0.5f to 0.5f, 0.52f to 0.53f),
                colorArgb = 0xFF000000.toInt(),
                strokeWidthNorm = 0.012f,
                isEraser = true,
                toolType = AnnotationToolType.PEN
            )
        )

        val saved = store.saveSnapshot(
            docKey = docKey,
            label = "Client | Phase \\ Revision\nNotes",
            isAutoSave = true,
            pageIndex = 3,
            annotations = strokes,
            visibleLayerIds = setOf(10, 20, 40),
            layerOrder = listOf(40, 10, 20, 30),
            timestampMs = 1_000_000L
        )
        assertEquals(1, saved.size)

        val reloaded = store.listSnapshots(docKey)
        assertEquals(1, reloaded.size)
        val snap = reloaded[0]
        assertEquals("Client | Phase \\ Revision\nNotes", snap.label)
        assertTrue(snap.isAutoSave)
        assertEquals(3, snap.pageIndex)
        assertEquals(setOf(10, 20, 40), snap.visibleLayerIds)
        assertEquals(listOf(40, 10, 20, 30), snap.layerOrder)
        assertEquals(2, snap.annotations.size)
        assertEquals(AnnotationToolType.ARROW, snap.annotations[0].toolType)
        assertEquals(0.125f, snap.annotations[0].points[0].first, 0.0001f)
        assertTrue(snap.annotations[1].isEraser)

        // Delete snapshot
        val afterDelete = store.deleteSnapshot(docKey, snap.id)
        assertTrue(afterDelete.isEmpty())

        // Verify maxPerDoc = 25 newest-first cap
        for (i in 1..30) {
            store.saveSnapshot(
                docKey = docKey,
                label = "Snap #$i",
                isAutoSave = false,
                pageIndex = i,
                annotations = emptyList(),
                visibleLayerIds = emptySet(),
                layerOrder = emptyList(),
                timestampMs = 2_000_000L + i * 100L,
                maxPerDoc = 25
            )
        }
        val capped = store.listSnapshots(docKey)
        assertEquals(25, capped.size)
        assertEquals("Snap #30", capped.first().label)
        assertEquals("Snap #6", capped.last().label)
    }

    @Test
    fun backupManagerZipRoundTripAndSecurityChecks() {
        val srcRoot = tempFolder.newFolder("src_files")
        val annFile = File(srcRoot, "annotations/doc1/page_0.txt").apply {
            parentFile?.mkdirs()
            writeText("STROKE_DATA_ALPHA", StandardCharsets.UTF_8)
        }
        val projFile = File(srcRoot, "project_data/doc1.proj").apply {
            parentFile?.mkdirs()
            writeText("DVPROJ1\nDOC|id1|Plan.pdf\n", StandardCharsets.UTF_8)
        }
        val histFile = File(srcRoot, "version_history/abc/snapshots.json").apply {
            parentFile?.mkdirs()
            writeText("DVHIST1\n", StandardCharsets.UTF_8)
        }
        val wsFile = File(srcRoot, "workspaces/ws1.dvws").apply {
            parentFile?.mkdirs()
            writeText("DVWS1\n", StandardCharsets.UTF_8)
        }
        val srcPrefs = tempFolder.newFile("designviewer_prefs.xml").apply {
            writeText("<map><string name=\"active_profile\">FIELD_SITE</string></map>", StandardCharsets.UTF_8)
        }

        val zipOut = ByteArrayOutputStream()
        val summary = BackupManager.writeBackupZip(srcRoot, srcPrefs, zipOut, "TestBackup.zip")
        assertEquals(5, summary.entryCount)
        assertEquals("TestBackup.zip", summary.fileName)

        // Restore into a clean directory
        val dstRoot = tempFolder.newFolder("dst_files")
        val dstPrefs = File(tempFolder.newFolder("dst_prefs"), "designviewer_prefs.xml")
        val restoreResult = BackupManager.restoreBackupFromStream(
            appRootFilesDir = dstRoot,
            prefsTarget = dstPrefs,
            inStream = ByteArrayInputStream(zipOut.toByteArray())
        )
        assertTrue(restoreResult.isSuccess)
        assertEquals(5, restoreResult.getOrNull())
        assertEquals(annFile.readText(), File(dstRoot, "annotations/doc1/page_0.txt").readText())
        assertEquals(projFile.readText(), File(dstRoot, "project_data/doc1.proj").readText())
        assertEquals(histFile.readText(), File(dstRoot, "version_history/abc/snapshots.json").readText())
        assertEquals(wsFile.readText(), File(dstRoot, "workspaces/ws1.dvws").readText())
        assertEquals(srcPrefs.readText(), dstPrefs.readText())

        // Reject archive without VELLUM_BACKUP_V1 manifest
        val invalidZip = ByteArrayOutputStream().also { baos ->
            ZipOutputStream(baos).use { zos ->
                zos.putNextEntry(ZipEntry("manifest.json"))
                zos.write("{\"format\":\"OTHER\"}".toByteArray(StandardCharsets.UTF_8))
                zos.closeEntry()
            }
        }
        val missingManifestRes = BackupManager.restoreBackupFromStream(
            appRootFilesDir = dstRoot,
            prefsTarget = null,
            inStream = ByteArrayInputStream(invalidZip.toByteArray())
        )
        assertTrue(missingManifestRes.isFailure)

        // Reject path traversal entry
        val traversalZip = ByteArrayOutputStream().also { baos ->
            ZipOutputStream(baos).use { zos ->
                zos.putNextEntry(ZipEntry("manifest.json"))
                zos.write("{\"format\":\"VELLUM_BACKUP_V1\"}".toByteArray(StandardCharsets.UTF_8))
                zos.closeEntry()
                zos.putNextEntry(ZipEntry("files/annotations/../../evil.txt"))
                zos.write("pwned".toByteArray(StandardCharsets.UTF_8))
                zos.closeEntry()
            }
        }
        val traversalRes = BackupManager.restoreBackupFromStream(
            appRootFilesDir = dstRoot,
            prefsTarget = null,
            inStream = ByteArrayInputStream(traversalZip.toByteArray())
        )
        assertTrue(traversalRes.isFailure)
    }
}
