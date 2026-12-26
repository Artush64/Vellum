package com.designviewer.app

import android.view.KeyEvent
import com.designviewer.app.android.BatchExporter
import com.designviewer.app.android.ProjectDataStore
import com.designviewer.app.model.AppLanguage
import com.designviewer.app.model.Arch3DCategory
import com.designviewer.app.model.AssistantAction
import com.designviewer.app.model.DocumentReviewBundle
import com.designviewer.app.model.LoadedDesignDocument
import com.designviewer.app.model.MeshPart
import com.designviewer.app.model.Model3DCameraMath
import com.designviewer.app.model.Model3DDocument
import com.designviewer.app.model.Model3DGrouping
import com.designviewer.app.model.Model3DRaycast
import com.designviewer.app.model.Model3DViewpoint
import com.designviewer.app.model.ProjectAssistantEngine
import com.designviewer.app.model.ProjectContextSnapshot
import com.designviewer.app.model.ProjectIntelligenceBuilder
import com.designviewer.app.model.PsdColorMode
import com.designviewer.app.model.PsdDocument
import com.designviewer.app.model.PsdHeader
import com.designviewer.app.model.PsdLayer
import com.designviewer.app.model.Ray3D
import com.designviewer.app.model.Vec3
import com.designviewer.app.parser.Model3DParser
import com.designviewer.app.ui.canvas.StudioShortcutAction
import com.designviewer.app.ui.canvas.resolveStudioShortcut
import com.designviewer.app.ui.i18n.DutchStrings
import com.designviewer.app.ui.i18n.EnglishStrings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.zip.ZipFile

class StudioHardeningAndProTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun model3dCameraMathScalesDynamicallyAcrossMillimeterAndTinyModels() {
        // Architectural Archicad export in millimeters (e.g., 50 meter building -> radius 50,000)
        val (mmNear, mmFar) = Model3DCameraMath.computeClipPlanes(radius = 50_000f, distanceFactor = 2.65f)
        assertTrue(mmNear > 0f)
        assertTrue(mmFar > 50_000f * 2.65f + 50_000f)

        // Small mechanical assembly (radius 0.05)
        val (tinyNear, tinyFar) = Model3DCameraMath.computeClipPlanes(radius = 0.05f, distanceFactor = 0.6f)
        assertTrue(tinyNear > 0f)
        assertTrue(tinyNear < 0.01f)
        assertTrue(tinyFar > tinyNear * 10f)

        // Orthographic half-extents maintain aspect ratio cleanly
        val (halfW, halfH) = Model3DCameraMath.computeOrthoHalfExtents(radius = 12f, distanceFactor = 2.65f, aspect = 1.6f)
        assertTrue(halfH > 0f)
        assertEquals(halfH * 1.6f, halfW, 0.001f)
    }

    @Test
    fun colladaParserReplacesVisualSceneNodeWithRealElementAndMaterialNames() {
        val daeXml = """
            <?xml version="1.0" encoding="utf-8"?>
            <COLLADA xmlns="http://www.collada.org/2005/11/COLLADASchema" version="1.4.1">
              <asset><unit meter="1.0"/><up_axis>Z_UP</up_axis></asset>
              <library_effects>
                <effect id="fx_oak"><profile_COMMON><technique sid="common"><phong><diffuse><color>0.7 0.5 0.3 1</color></diffuse></phong></technique></profile_COMMON></effect>
              </library_effects>
              <library_materials>
                <material id="mat_oak" name="Timber_Oak"><instance_effect url="#fx_oak"/></material>
              </library_materials>
              <library_geometries>
                <geometry id="ID4" name="Floor_Slab">
                  <mesh>
                    <source id="p1"><float_array id="p1a" count="9">0 0 0 1 0 0 0 1 0</float_array><technique_common><accessor source="#p1a" count="3" stride="3"/></technique_common></source>
                    <vertices id="v1"><input semantic="POSITION" source="#p1"/></vertices>
                    <triangles count="1"><input semantic="VERTEX" source="#v1" offset="0"/><p>0 1 2</p></triangles>
                  </mesh>
                </geometry>
                <geometry id="ID9" name="">
                  <mesh>
                    <source id="p2"><float_array id="p2a" count="9">0 0 1 2 0 1 0 2 1</float_array><technique_common><accessor source="#p2a" count="3" stride="3"/></technique_common></source>
                    <triangles count="1" material="mat_oak"><input semantic="POSITION" source="#p2" offset="0"/><p>0 1 2</p></triangles>
                  </mesh>
                </geometry>
                <geometry id="ID12" name="Corner_Mullion">
                  <mesh>
                    <source id="p3"><float_array id="p3a" count="9">1 0 0 1 1 0 1 0 2</float_array><technique_common><accessor source="#p3a" count="3" stride="3"/></technique_common></source>
                    <vertices id="v3"><input semantic="POSITION" source="#p3"/></vertices>
                    <triangles count="1"><input semantic="VERTEX" source="#v3" offset="0"/><p>0 1 2</p></triangles>
                  </mesh>
                </geometry>
              </library_geometries>
              <library_nodes>
                <node id="lib_mullion" name="Corner_Mullion">
                  <instance_geometry url="#ID12"/>
                </node>
              </library_nodes>
              <library_visual_scenes>
                <visual_scene id="Scene">
                  <node id="VisualSceneNode" name="VisualSceneNode" type="NODE">
                    <instance_geometry url="#ID4"/>
                    <instance_geometry url="#ID9"/>
                    <instance_node url="#lib_mullion"/>
                  </node>
                </visual_scene>
              </library_visual_scenes>
            </COLLADA>
        """.trimIndent()

        val doc = Model3DParser.parse("House.dae", daeXml.toByteArray(Charsets.UTF_8))
        assertEquals(3, doc.parts.size)
        val names = doc.parts.map { it.name }
        assertTrue("No part should keep VisualSceneNode name: $names", names.none { it.contains("VisualSceneNode", ignoreCase = true) })
        assertTrue(names.contains("Floor_Slab"))
        assertTrue(names.contains("Timber Oak"))
        assertTrue(names.contains("Corner_Mullion"))
    }

    @Test
    fun pickMeshPartMeasuresDistinctMidWallPointsAndSnapsNearCorners() {
        val obj = """
            o BigWall
            v -5.0 0.0 0.0
            v 5.0 0.0 0.0
            v 5.0 3.0 0.0
            v -5.0 3.0 0.0
            f 1 2 3 4
        """.trimIndent()
        val doc = Model3DParser.parse("Wall.obj", obj.toByteArray(Charsets.UTF_8))
        val vis = setOf(0)

        // Two rays hitting different spots along the centered 10m wall
        val hitLeft = Model3DRaycast.pickMeshPart(
            ray = Ray3D(Vec3(-2.0f, 0.0f, 5.0f), Vec3(0f, 0f, -1f)),
            document = doc,
            visiblePartIds = vis
        )
        val hitRight = Model3DRaycast.pickMeshPart(
            ray = Ray3D(Vec3(2.0f, 0.0f, 5.0f), Vec3(0f, 0f, -1f)),
            document = doc,
            visiblePartIds = vis
        )
        assertTrue(hitLeft != null && hitRight != null)
        val dist = Model3DRaycast.measureBetween(hitLeft!!.snappedVertex, hitRight!!.snappedVertex)
        assertEquals(4.0f, dist.totalDistance, 0.05f)
        assertEquals(0.0f, dist.deltaZ, 0.01f)

        // Ray right near corner (-4.95, -1.45) magnetically snaps to exact corner (-5.0, -1.5)
        val cornerHit = Model3DRaycast.pickMeshPart(
            ray = Ray3D(Vec3(-4.95f, -1.45f, 5.0f), Vec3(0f, 0f, -1f)),
            document = doc,
            visiblePartIds = vis
        )
        assertEquals(-5.0f, cornerHit!!.snappedVertex.x, 0.001f)
        assertEquals(-1.5f, cornerHit.snappedVertex.y, 0.001f)
    }

    @Test
    fun colladaConsolidatesFragmentedUnnamedMaterialsAndRecoversTextureNames() {
        val sb = StringBuilder()
        sb.append(
            """
            <?xml version="1.0" encoding="utf-8"?>
            <COLLADA xmlns="http://www.collada.org/2005/11/COLLADASchema" version="1.4.1">
              <asset><unit meter="1.0"/><up_axis>Y_UP</up_axis></asset>
              <library_images>
                <image id="img_oak"><init_from>Textures/Oak_Plank.jpg</init_from></image>
              </library_images>
              <library_effects>
                <effect id="fx_wall"><profile_COMMON><technique sid="common"><phong><diffuse><color>0.85 0.85 0.85 1</color></diffuse></phong></technique></profile_COMMON></effect>
                <effect id="fx_glass"><profile_COMMON><technique sid="common"><phong><diffuse><color>0.4 0.7 0.95 1</color></diffuse><transparency><float>0.35</float></transparency></phong></technique></profile_COMMON></effect>
                <effect id="fx_oak"><profile_COMMON><newparam sid="surf"><surface type="2D"><init_from>img_oak</init_from></surface></newparam><newparam sid="samp"><sampler2D><source>surf</source></sampler2D></newparam><technique sid="common"><phong><diffuse><texture texture="samp" texcoord="UV"/></diffuse></phong></technique></profile_COMMON></effect>
              </library_effects>
              <library_materials>
            """.trimIndent()
        )
        for (i in 1..60) {
            val fx = when {
                i <= 30 -> "fx_wall"
                i <= 45 -> "fx_glass"
                else -> "fx_oak"
            }
            sb.append("""<material id="Material_$i" name="Material_$i"><instance_effect url="#$fx"/></material>""")
        }
        sb.append("</library_materials><library_geometries>")
        for (i in 1..60) {
            val posText = when {
                i <= 30 -> "0 0 0 4 0 0 0 3 0" // vertical wall face
                i <= 45 -> "1 0 0 2 0 0 1 2 0" // glass pane
                else -> "0 0 0 5 0 0 0 0 5"     // oak floor slab
            }
            sb.append(
                """
                <geometry id="geom_$i" name="Mesh_$i">
                  <mesh>
                    <source id="p_$i"><float_array id="pa_$i" count="9">$posText</float_array><technique_common><accessor source="#pa_$i" count="3" stride="3"/></technique_common></source>
                    <triangles count="1" material="Material_$i"><input semantic="POSITION" source="#p_$i" offset="0"/><p>0 1 2</p></triangles>
                  </mesh>
                </geometry>
                """.trimIndent()
            )
        }
        sb.append("</library_geometries><library_visual_scenes><visual_scene id=\"Scene\"><node id=\"VisualSceneNode\" name=\"VisualSceneNode\">")
        for (i in 1..60) {
            sb.append("<instance_geometry url=\"#geom_$i\"/>")
        }
        sb.append("</node></visual_scene></library_visual_scenes></COLLADA>")

        val doc = Model3DParser.parse("LargeArchicad.dae", sb.toString().toByteArray(Charsets.UTF_8))
        assertEquals(60, doc.totalTriangles)
        assertTrue("Expected <= 10 consolidated groups, got ${doc.parts.size}", doc.parts.size <= 10)
        val names = doc.parts.map { it.name }
        assertTrue("No Material_# generic name should remain: $names", names.none { it.startsWith("Material_", true) || it.startsWith("Material ", true) })
        assertTrue("Expected recovered texture name Oak Plank in $names", names.any { it.contains("Oak Plank", ignoreCase = true) })
        assertTrue("Expected Glass group in $names", names.any { it.contains("Glass", ignoreCase = true) })

        val groups = Model3DGrouping.buildCategoryGroups(doc)
        val cats = groups.map { it.category }.toSet()
        assertTrue(Arch3DCategory.WINDOWS_GLASS in cats)
        assertTrue(Arch3DCategory.SLABS_FLOORS in cats || Arch3DCategory.OBJECTS_DETAILS in cats)
    }

    @Test
    fun keyboardShortcutResolverCoversAllToolsUndoAndModalGuards() {
        // Without a document open, shortcuts never fire
        assertNull(
            resolveStudioShortcut(
                keyCode = KeyEvent.KEYCODE_1,
                isCtrlPressed = false,
                isShiftPressed = false,
                isAltPressed = false,
                hasDocument = false,
                isVisualDoc = true,
                isPresentationMode = false
            )
        )

        // Visual tool hotkeys 1-6
        assertEquals(
            StudioShortcutAction.TOOL_PAN,
            resolveStudioShortcut(KeyEvent.KEYCODE_1, false, false, false, true, true, false)
        )
        assertEquals(
            StudioShortcutAction.TOOL_ANNOTATE,
            resolveStudioShortcut(KeyEvent.KEYCODE_2, false, false, false, true, true, false)
        )
        assertEquals(
            StudioShortcutAction.TOOL_MEASURE,
            resolveStudioShortcut(KeyEvent.KEYCODE_3, false, false, false, true, true, false)
        )
        assertEquals(
            StudioShortcutAction.TOOL_EYEDROPPER,
            resolveStudioShortcut(KeyEvent.KEYCODE_4, false, false, false, true, true, false)
        )
        assertEquals(
            StudioShortcutAction.TOOL_COMPARE,
            resolveStudioShortcut(KeyEvent.KEYCODE_5, false, false, false, true, true, false)
        )
        assertEquals(
            StudioShortcutAction.TOOL_REVIEW_PINS,
            resolveStudioShortcut(KeyEvent.KEYCODE_6, false, false, false, true, true, false)
        )

        // Non-visual docs (3D/IDML) suppress 2D tools & Fit-0 but keep L/G/V/Pages/Presentation
        assertNull(resolveStudioShortcut(KeyEvent.KEYCODE_2, false, false, false, true, false, false))
        assertNull(resolveStudioShortcut(KeyEvent.KEYCODE_0, false, false, false, true, false, false))
        assertEquals(
            StudioShortcutAction.TOGGLE_PANEL,
            resolveStudioShortcut(KeyEvent.KEYCODE_L, false, false, false, true, false, false)
        )

        // Ctrl+Z / Ctrl+Shift+Z / Ctrl+Y / Ctrl+H
        assertEquals(
            StudioShortcutAction.UNDO,
            resolveStudioShortcut(KeyEvent.KEYCODE_Z, true, false, false, true, true, false)
        )
        assertEquals(
            StudioShortcutAction.REDO,
            resolveStudioShortcut(KeyEvent.KEYCODE_Z, true, true, false, true, true, false)
        )
        assertEquals(
            StudioShortcutAction.REDO,
            resolveStudioShortcut(KeyEvent.KEYCODE_Y, true, false, false, true, true, false)
        )
        assertEquals(
            StudioShortcutAction.OPEN_VERSION_HISTORY,
            resolveStudioShortcut(KeyEvent.KEYCODE_H, true, false, false, true, true, false)
        )

        // Presentation mode blocks editing keys, allows Esc & F
        assertNull(resolveStudioShortcut(KeyEvent.KEYCODE_G, false, false, false, true, true, true))
        assertEquals(
            StudioShortcutAction.ESCAPE,
            resolveStudioShortcut(KeyEvent.KEYCODE_ESCAPE, false, false, false, true, true, true)
        )
        assertEquals(
            StudioShortcutAction.TOGGLE_PRESENTATION,
            resolveStudioShortcut(KeyEvent.KEYCODE_F, false, false, false, true, true, true)
        )
    }

    @Test
    fun batchExporterPackFilesToZipDeduplicatesAndPreservesContents() {
        val dirA = tempFolder.newFolder("batch_a")
        val dirB = tempFolder.newFolder("batch_b")
        val fileA = File(dirA, "Plan.pdf").apply { writeText("PDF_CONTENT_A") }
        val fileB = File(dirB, "Plan.pdf").apply { writeText("PDF_CONTENT_B") }
        val fileMissing = File(dirA, "Missing.pdf")

        val destZip = File(tempFolder.newFolder("out"), "batch.zip")
        val count = BatchExporter.packFilesToZip(listOf(fileA, fileB, fileMissing), destZip)
        assertEquals(2, count)
        assertTrue(destZip.isFile)

        ZipFile(destZip).use { zf ->
            val entries = zf.entries().toList().associate { it.name to zf.getInputStream(it).bufferedReader().readText() }
            assertEquals(2, entries.size)
            assertEquals("PDF_CONTENT_A", entries["Plan.pdf"])
            assertEquals("PDF_CONTENT_B", entries["Plan_2.pdf"])
        }
    }

    @Test
    fun cleanupTempFilesDeletesBatchExportCacheDirectoryFiles() {
        val cacheDir = tempFolder.newFolder("cache")
        val shareDir = File(cacheDir, "shared_exports").apply { mkdirs() }
        
        // Create temp files in the share directory
        val tempFile1 = File(shareDir, "temp1.pdf").apply { writeText("TEMP1") }
        val tempFile2 = File(shareDir, "temp2.pdf").apply { writeText("TEMP2") }
        val tempFile3 = File(shareDir, "temp3.png").apply { writeText("TEMP3") }
        
        // Create a subdirectory that should NOT be deleted
        val subDir = File(shareDir, "subdir").apply { mkdirs() }
        val subFile = File(subDir, "nested.pdf").apply { writeText("NESTED") }
        
        // Verify files exist before cleanup
        assertTrue(tempFile1.exists())
        assertTrue(tempFile2.exists())
        assertTrue(tempFile3.exists())
        assertTrue(subFile.exists())
        
        // Call cleanup - this should only delete files, not subdirectories
        BatchExporter.cleanupTempFiles(shareDir)
        
        // Verify temp files were deleted
        assertFalse(tempFile1.exists())
        assertFalse(tempFile2.exists())
        assertFalse(tempFile3.exists())
        
        // Verify subdirectory still exists (cleanup only deletes files)
        assertTrue(subDir.exists())
        assertTrue(subFile.exists())
        
        // Verify share directory still exists (cleanup doesn't delete the directory itself)
        assertTrue(shareDir.exists())
    }

    @Test
    fun cleanupTempFilesHandlesMissingDirectoryGracefully() {
        val cacheDir = tempFolder.newFolder("cache")
        val shareDir = File(cacheDir, "shared_exports")
        
        // Ensure the directory doesn't exist
        assertFalse(shareDir.exists())
        
        // Call cleanup on non-existent directory - should not throw
        BatchExporter.cleanupTempFiles(shareDir)
    }

    @Test
    fun projectDataStoreRoundTrips3dViewpointsWithPartVisibility() {
        val storeDir = tempFolder.newFolder("proj_3d")
        val store = ProjectDataStore.forDirectory(storeDir)
        val docId = "archicad_3d_hash_001"
        val vp1 = Model3DViewpoint(
            id = "vp_1",
            name = "West Facade Cut",
            yawDeg = 125.5f,
            pitchDeg = 18.2f,
            distanceFactor = 1.95f,
            panX = 0.25f,
            panY = -0.15f,
            visiblePartIds = setOf(1, 3, 7)
        )
        val vp2 = Model3DViewpoint(
            id = "vp_2",
            name = "Roof Plan | Level 2",
            yawDeg = 0f,
            pitchDeg = 86f,
            distanceFactor = 2.65f,
            panX = 0f,
            panY = 0f,
            visiblePartIds = setOf(2, 4)
        )
        store.save(DocumentReviewBundle(docId = docId, displayName = "Pavilion.obj", viewpoints = listOf(vp1, vp2)))

        val loaded = store.load(docId)
        assertEquals(2, loaded.viewpoints.size)
        assertEquals("West Facade Cut", loaded.viewpoints[0].name)
        assertEquals(125.5f, loaded.viewpoints[0].yawDeg, 0.01f)
        assertEquals(setOf(1, 3, 7), loaded.viewpoints[0].visiblePartIds)
        assertEquals("Roof Plan | Level 2", loaded.viewpoints[1].name)
        assertEquals(setOf(2, 4), loaded.viewpoints[1].visiblePartIds)
    }

    @Test
    fun englishAndDutchStringsAreNonBlankAndFormatParityMatches() {
        val newEn = listOf(
            EnglishStrings.aiNonPdfHint,
            EnglishStrings.autoBadge,
            EnglishStrings.snapshotMetaFormat,
            EnglishStrings.storyPrefix,
            EnglishStrings.issueDefaultTitleFormat,
            EnglishStrings.gpsPermissionOptionalToast,
            EnglishStrings.gpsNoFixToast,
            EnglishStrings.projectionPerspective,
            EnglishStrings.projectionOrtho,
            EnglishStrings.lightingStudio,
            EnglishStrings.lightingDaylight,
            EnglishStrings.lightingWarm,
            EnglishStrings.lightingContrast,
            EnglishStrings.viewpointSavedToast,
            EnglishStrings.viewpointDefaultFormat,
            EnglishStrings.keyboardShortcutsTitle,
            EnglishStrings.keyboardShortcutsBody,
            EnglishStrings.sectionAxisPlan,
            EnglishStrings.sectionAxisFront,
            EnglishStrings.sectionAxisSide,
            EnglishStrings.measure3dTapTwoHint,
            EnglishStrings.measure3dTapSecondHint,
            EnglishStrings.measure3dResetBtn,
            EnglishStrings.cat3dWalls,
            EnglishStrings.cat3dSlabs,
            EnglishStrings.cat3dRoofs,
            EnglishStrings.cat3dWindows,
            EnglishStrings.cat3dDoors,
            EnglishStrings.cat3dStairs,
            EnglishStrings.cat3dStructure,
            EnglishStrings.cat3dSite,
            EnglishStrings.cat3dObjects,
            EnglishStrings.filterAll,
            EnglishStrings.filterVisible,
            EnglishStrings.filterHidden,
            EnglishStrings.expandAllBtn,
            EnglishStrings.collapseAllBtn,
            EnglishStrings.searchElementsHint,
            EnglishStrings.fileInfoBtn,
            EnglishStrings.fileInfoTitle,
            EnglishStrings.fileInfoCopyReport,
            EnglishStrings.fileInfoCopiedToast,
            EnglishStrings.aiAssistantBtn,
            EnglishStrings.aiAssistantTitle,
            EnglishStrings.aiAssistantSubtitle,
            EnglishStrings.aiInputPlaceholder,
            EnglishStrings.aiClearChatBtn,
            EnglishStrings.aiThinkingLabel,
            EnglishStrings.aiOfflineBadge,
            EnglishStrings.aiCloudFallbackNote,
            EnglishStrings.aiSettingsTitle,
            EnglishStrings.aiProviderLabel,
            EnglishStrings.aiProviderOffline,
            EnglishStrings.aiProviderGemini,
            EnglishStrings.aiProviderOpenAi,
            EnglishStrings.aiApiKeyLabel,
            EnglishStrings.aiModelLabel,
            EnglishStrings.aiEndpointLabel,
            EnglishStrings.aiOfflineNote,
            EnglishStrings.comingSoonBadge
        )
        val newNl = listOf(
            DutchStrings.aiNonPdfHint,
            DutchStrings.autoBadge,
            DutchStrings.snapshotMetaFormat,
            DutchStrings.storyPrefix,
            DutchStrings.issueDefaultTitleFormat,
            DutchStrings.gpsPermissionOptionalToast,
            DutchStrings.gpsNoFixToast,
            DutchStrings.projectionPerspective,
            DutchStrings.projectionOrtho,
            DutchStrings.lightingStudio,
            DutchStrings.lightingDaylight,
            DutchStrings.lightingWarm,
            DutchStrings.lightingContrast,
            DutchStrings.viewpointSavedToast,
            DutchStrings.viewpointDefaultFormat,
            DutchStrings.keyboardShortcutsTitle,
            DutchStrings.keyboardShortcutsBody,
            DutchStrings.sectionAxisPlan,
            DutchStrings.sectionAxisFront,
            DutchStrings.sectionAxisSide,
            DutchStrings.measure3dTapTwoHint,
            DutchStrings.measure3dTapSecondHint,
            DutchStrings.measure3dResetBtn,
            DutchStrings.cat3dWalls,
            DutchStrings.cat3dSlabs,
            DutchStrings.cat3dRoofs,
            DutchStrings.cat3dWindows,
            DutchStrings.cat3dDoors,
            DutchStrings.cat3dStairs,
            DutchStrings.cat3dStructure,
            DutchStrings.cat3dSite,
            DutchStrings.cat3dObjects,
            DutchStrings.filterAll,
            DutchStrings.filterVisible,
            DutchStrings.filterHidden,
            DutchStrings.expandAllBtn,
            DutchStrings.collapseAllBtn,
            DutchStrings.searchElementsHint,
            DutchStrings.fileInfoBtn,
            DutchStrings.fileInfoTitle,
            DutchStrings.fileInfoCopyReport,
            DutchStrings.fileInfoCopiedToast,
            DutchStrings.aiAssistantBtn,
            DutchStrings.aiAssistantTitle,
            DutchStrings.aiAssistantSubtitle,
            DutchStrings.aiInputPlaceholder,
            DutchStrings.aiClearChatBtn,
            DutchStrings.aiThinkingLabel,
            DutchStrings.aiOfflineBadge,
            DutchStrings.aiCloudFallbackNote,
            DutchStrings.aiSettingsTitle,
            DutchStrings.aiProviderLabel,
            DutchStrings.aiProviderOffline,
            DutchStrings.aiProviderGemini,
            DutchStrings.aiProviderOpenAi,
            DutchStrings.aiApiKeyLabel,
            DutchStrings.aiModelLabel,
            DutchStrings.aiEndpointLabel,
            DutchStrings.aiOfflineNote,
            DutchStrings.comingSoonBadge
        )
        newEn.forEach { assertTrue("Blank EN string", it.isNotBlank()) }
        newNl.forEach { assertTrue("Blank NL string", it.isNotBlank()) }

        // Check formatted strings execute without MissingFormatArgumentException
        assertEquals("5 strokes · p.2", String.format(EnglishStrings.snapshotMetaFormat, 5, 2))
        assertEquals("5 lijnen · p.2", String.format(DutchStrings.snapshotMetaFormat, 5, 2))
        assertEquals("Issue #3", String.format(EnglishStrings.issueDefaultTitleFormat, 3))
        assertEquals("Punt #3", String.format(DutchStrings.issueDefaultTitleFormat, 3))
        assertEquals("View 1", String.format(EnglishStrings.viewpointDefaultFormat, 1))
        assertEquals("Standpunt 1", String.format(DutchStrings.viewpointDefaultFormat, 1))
    }

    @Test
    fun fileInspectorBuildsStructured3DAnd2DReportsWithKpisAndBreakdown() {
        val parts = listOf(
            MeshPart(
                id = 0,
                name = "Walls · Light Concrete",
                positions = floatArrayOf(
                    0f, 0f, 0f, 10f, 0f, 0f, 10f, 3f, 0f,
                    0f, 0f, 0f, 10f, 3f, 0f, 0f, 3f, 0f
                ),
                normals = floatArrayOf(
                    0f, 0f, 1f, 0f, 0f, 1f, 0f, 0f, 1f,
                    0f, 0f, 1f, 0f, 0f, 1f, 0f, 0f, 1f
                ),
                colorRgba = floatArrayOf(0.85f, 0.85f, 0.85f, 1f),
                triangleCount = 2
            ),
            MeshPart(
                id = 1,
                name = "Windows · Glass",
                positions = floatArrayOf(2f, 1f, 0f, 4f, 1f, 0f, 4f, 2f, 0f),
                normals = floatArrayOf(0f, 0f, 1f, 0f, 0f, 1f, 0f, 0f, 1f),
                colorRgba = floatArrayOf(0.55f, 0.78f, 0.95f, 0.35f),
                triangleCount = 1
            )
        )
        val model = Model3DDocument(
            title = "Villa Test",
            sourceFormatLabel = "COLLADA .dae",
            parts = parts,
            totalVertices = 9,
            totalTriangles = 3,
            boundsMin = floatArrayOf(0f, 0f, -4f),
            boundsMax = floatArrayOf(10f, 3f, 4f),
            center = floatArrayOf(5f, 1.5f, 0f),
            radius = 7f,
            fileSizeBytes = 250_000L,
            metadataNotes = listOf("Layers" to "1846 → 2")
        )
        val snapshot3d = ProjectContextSnapshot(
            document = LoadedDesignDocument.Model3D("Villa.dae", model),
            fileSizeBytes = 250_000L,
            language = AppLanguage.NL,
            visible3dPartIds = setOf(0, 1)
        )
        val report3d = ProjectIntelligenceBuilder.buildInspectorReport(snapshot3d)
        assertEquals(4, report3d.kpis.size)
        assertTrue(report3d.sections.any { it.id == "dimensions" })
        val structSec = report3d.sections.first { it.id == "structure" }
        assertTrue(structSec.breakdown.isNotEmpty())
        assertTrue(report3d.plainTextExport.contains("Villa.dae"))

        val psdDoc = PsdDocument(
            header = PsdHeader(width = 2400, height = 1600, channels = 4, depth = 8, colorMode = PsdColorMode.RGB),
            layers = listOf(
                PsdLayer(0, "Base", 0, 0, 100, 100, 255, "norm", true, null),
                PsdLayer(1, "Overlay", 0, 0, 100, 100, 200, "mult", true, null)
            ),
            compositeImage = null
        )
        val reportPsd = ProjectIntelligenceBuilder.buildInspectorReport(
            ProjectContextSnapshot(
                document = LoadedDesignDocument.Psd("Plan.psd", psdDoc),
                fileSizeBytes = 1_200_000L,
                language = AppLanguage.EN,
                psdVisibleLayerIds = setOf(0),
                psdTotalLayers = 2
            )
        )
        assertEquals(4, reportPsd.kpis.size)
        assertTrue(reportPsd.plainTextExport.contains("2400"))
    }

    @Test
    fun projectAssistantOfflineAnswersDimensionsWindowsAndOverviewCleanly() {
        val parts = listOf(
            MeshPart(
                id = 0,
                name = "Brick Facade Wall",
                positions = floatArrayOf(0f, 0f, 0f, 12f, 0f, 0f, 12f, 4f, 0f),
                normals = floatArrayOf(0f, 0f, 1f, 0f, 0f, 1f, 0f, 0f, 1f),
                colorRgba = floatArrayOf(0.8f, 0.4f, 0.3f, 1f),
                triangleCount = 120
            ),
            MeshPart(
                id = 1,
                name = "Windows · Glass",
                positions = floatArrayOf(3f, 1f, 0f, 5f, 1f, 0f, 5f, 2f, 0f),
                normals = floatArrayOf(0f, 0f, 1f, 0f, 0f, 1f, 0f, 0f, 1f),
                colorRgba = floatArrayOf(0.4f, 0.7f, 0.95f, 0.35f),
                triangleCount = 24
            )
        )
        val model = Model3DDocument(
            title = "House",
            sourceFormatLabel = "COLLADA .dae",
            parts = parts,
            totalVertices = 6,
            totalTriangles = 144,
            boundsMin = floatArrayOf(0f, 0f, -5f),
            boundsMax = floatArrayOf(12f, 4f, 5f),
            center = floatArrayOf(6f, 2f, 0f),
            radius = 8f,
            fileSizeBytes = 180_000L
        )
        val snapEn = ProjectContextSnapshot(
            document = LoadedDesignDocument.Model3D("House.dae", model),
            fileSizeBytes = 180_000L,
            language = AppLanguage.EN,
            visible3dPartIds = setOf(0, 1)
        )
        val welcome = ProjectAssistantEngine.welcomeMessage(snapEn)
        assertTrue(welcome.text.contains("House.dae"))
        assertTrue(ProjectAssistantEngine.quickPrompts(snapEn).size >= 4)

        val dimAns = ProjectAssistantEngine.answerOffline("What are the dimensions and footprint?", snapEn)
        assertTrue(dimAns.text.contains("12.00") && dimAns.text.contains("4.00"))

        val glassAns = ProjectAssistantEngine.answerOffline("Explain the glass windows", snapEn)
        assertTrue(glassAns.actions.any { it is AssistantAction.Solo3DCategory && it.category == Arch3DCategory.WINDOWS_GLASS })

        val snapNl = snapEn.copy(language = AppLanguage.NL)
        val overviewNl = ProjectAssistantEngine.answerOffline("Geef een samenvatting van het project", snapNl)
        assertTrue(overviewNl.text.contains("House.dae"))
        assertTrue(overviewNl.actions.any { it is AssistantAction.OpenFileInspector })
    }
}
