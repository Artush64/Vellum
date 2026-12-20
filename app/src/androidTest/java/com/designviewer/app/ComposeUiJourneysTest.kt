package com.designviewer.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.designviewer.app.android.ExportFormat
import com.designviewer.app.android.ExportScale
import com.designviewer.app.android.ProjectWorkspace
import com.designviewer.app.android.RecentFileEntry
import com.designviewer.app.model.AppLanguage
import com.designviewer.app.model.AppSettings
import com.designviewer.app.model.AppThemeMode
import com.designviewer.app.model.CanvasBackdrop
import com.designviewer.app.model.FileInspectorReport
import com.designviewer.app.model.InspectorEntry
import com.designviewer.app.model.InspectorMetric
import com.designviewer.app.model.InspectorSection
import com.designviewer.app.model.MeshPart
import com.designviewer.app.model.Model3DDocument
import com.designviewer.app.model.WorkspaceProfile
import com.designviewer.app.ui.components.ExportDialog
import com.designviewer.app.ui.components.FileInspectorSheet
import com.designviewer.app.ui.components.SettingsDialog
import com.designviewer.app.ui.home.HomeScreen
import com.designviewer.app.ui.i18n.LocalStrings
import com.designviewer.app.ui.i18n.stringsFor
import com.designviewer.app.ui.layers.FloatingLayersPanel
import com.designviewer.app.ui.layers.LayerEyeState
import com.designviewer.app.ui.layers.PanelLayerItem
import com.designviewer.app.ui.testing.DvTestTags
import com.designviewer.app.ui.theme.DesignViewerTheme
import com.designviewer.app.ui.viewers.Model3DViewerPane
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ComposeUiJourneysTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleRecents(): List<RecentFileEntry> = listOf(
        RecentFileEntry(
            uriString = "content://test/site_plan.ai",
            fileName = "site_plan.ai",
            formatName = "AI",
            lastOpenedMs = 2000L,
            isPinned = true,
            fileSizeBytes = 2048L
        ),
        RecentFileEntry(
            uriString = "content://test/facade_model.psd",
            fileName = "facade_model.psd",
            formatName = "PSD",
            lastOpenedMs = 1000L,
            isPinned = false,
            fileSizeBytes = 4096L
        )
    )

    @Test
    fun journey1_homeAndProjectsNavigation_createsWorkspace() {
        var workspaces by mutableStateOf(emptyList<ProjectWorkspace>())

        composeRule.setContent {
            DesignViewerTheme(themeMode = AppThemeMode.DARK) {
                CompositionLocalProvider(LocalStrings provides stringsFor(AppLanguage.EN)) {
                    HomeScreen(
                        recentFiles = sampleRecents(),
                        thumbnailRevision = 0,
                        currentLanguage = AppLanguage.EN,
                        themeMode = AppThemeMode.DARK,
                        workspaces = workspaces,
                        onCreateWorkspace = { name ->
                            workspaces = workspaces + ProjectWorkspace(id = "ws_1", name = name)
                        },
                        onDeleteWorkspace = {},
                        onAttachRecentToWorkspace = { _, _ -> },
                        onOpenWorkspaceDoc = {},
                        onExportWorkspaceZip = {},
                        onImportWorkspaceZip = {},
                        onRelinkDocument = { _, _ -> },
                        loadThumbnail = { null },
                        onOpenFile = {},
                        onOpenRecent = {},
                        onTogglePinRecent = {},
                        onRemoveRecent = {},
                        onClearRecents = {},
                        onSelectLanguage = {},
                        onToggleTheme = {},
                        onOpenGuide = {},
                        onOpenSettings = {}
                    )
                }
            }
        }

        composeRule.onNodeWithTag(DvTestTags.HOME_SCREEN).assertIsDisplayed()
        composeRule.onNodeWithTag(DvTestTags.HOME_NAV_PROJECTS).performClick()
        composeRule.onNodeWithTag(DvTestTags.HOME_PROJECTS_VIEW).assertIsDisplayed()

        composeRule.onNodeWithTag(DvTestTags.HOME_PROJECT_NAME_INPUT).performTextInput("Villa North")
        composeRule.onNodeWithTag(DvTestTags.HOME_PROJECT_CREATE_BTN).performClick()
        composeRule.waitForIdle()

        assertEquals(1, workspaces.size)
        assertEquals("Villa North", workspaces.first().name)
        composeRule.onNodeWithText("Villa North").assertIsDisplayed()

        composeRule.onNodeWithTag(DvTestTags.HOME_NAV_ALL).performClick()
        composeRule.onNodeWithTag(DvTestTags.HOME_GRID).assertIsDisplayed()
    }

    @Test
    fun journey2_gallerySearchFilterSortViewMode_andReset() {
        composeRule.setContent {
            DesignViewerTheme(themeMode = AppThemeMode.LIGHT) {
                CompositionLocalProvider(LocalStrings provides stringsFor(AppLanguage.EN)) {
                    HomeScreen(
                        recentFiles = sampleRecents(),
                        thumbnailRevision = 0,
                        currentLanguage = AppLanguage.EN,
                        themeMode = AppThemeMode.LIGHT,
                        loadThumbnail = { null },
                        onOpenFile = {},
                        onOpenRecent = {},
                        onTogglePinRecent = {},
                        onRemoveRecent = {},
                        onClearRecents = {},
                        onSelectLanguage = {},
                        onToggleTheme = {},
                        onOpenGuide = {},
                        onOpenSettings = {}
                    )
                }
            }
        }

        composeRule.onNodeWithTag(DvTestTags.HOME_VIEW_LIST).performClick()
        composeRule.onNodeWithTag(DvTestTags.HOME_LIST).assertIsDisplayed()
        composeRule.onNodeWithTag(DvTestTags.HOME_VIEW_GRID).performClick()
        composeRule.onNodeWithTag(DvTestTags.HOME_GRID).assertIsDisplayed()

        composeRule.onNodeWithTag(DvTestTags.HOME_SEARCH_INPUT).performTextInput("nonexistent_xyz")
        composeRule.onNodeWithTag(DvTestTags.HOME_EMPTY_STATE).assertIsDisplayed()
        composeRule.onNodeWithTag(DvTestTags.HOME_RESET_FILTERS_BTN).performClick()
        composeRule.onNodeWithTag(DvTestTags.HOME_GRID).assertIsDisplayed()
        composeRule.onNodeWithTag(DvTestTags.HOME_FILTER_ALL).performClick()
    }

    @Test
    fun journey3_2dStudioChrome_layersInspectorAndExport() {
        var searchQuery by mutableStateOf("")
        var showAllCalled = false
        var hideAllCalled = false
        var undoCalled = false
        var copiedText = ""
        var savedFormat: ExportFormat? = null
        var savedScale: ExportScale? = null

        val items = listOf(
            PanelLayerItem(
                key = "ai_1",
                name = "Walls",
                depth = 0,
                isFolder = false,
                memberIds = setOf(1),
                leafId = 1,
                eyeState = LayerEyeState.ON,
                isEffectivelyVisible = true
            ),
            PanelLayerItem(
                key = "ai_2",
                name = "Dimensions",
                depth = 0,
                isFolder = false,
                memberIds = setOf(2),
                leafId = 2,
                eyeState = LayerEyeState.OFF,
                isEffectivelyVisible = false
            )
        )

        val report = FileInspectorReport(
            fileName = "floorplan.ai",
            formatBadge = "AI",
            subtitle = "Adobe Illustrator",
            kpis = listOf(InspectorMetric(label = "Pages", value = "2", accent = true)),
            sections = listOf(
                InspectorSection(
                    id = "meta",
                    title = "Metadata",
                    summaryBadge = "1",
                    defaultExpanded = true,
                    entries = listOf(InspectorEntry("Creator", "Illustrator"))
                )
            ),
            plainTextExport = "floorplan.ai report"
        )

        var showInspector by mutableStateOf(true)
        var showExport by mutableStateOf(false)

        composeRule.setContent {
            DesignViewerTheme(themeMode = AppThemeMode.DARK) {
                CompositionLocalProvider(LocalStrings provides stringsFor(AppLanguage.EN)) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        FloatingLayersPanel(
                            items = items.filter { searchQuery.isBlank() || it.name.contains(searchQuery, ignoreCase = true) },
                            visibleLeafCount = 1,
                            totalLeafCount = 2,
                            hasFolders = false,
                            isSearching = searchQuery.isNotBlank(),
                            searchQuery = searchQuery,
                            visibleOnlyFilter = false,
                            canUndo = true,
                            canRedo = false,
                            presets = emptyList(),
                            folderDestinations = emptyList(),
                            onSearchQueryChange = { searchQuery = it },
                            onToggleVisibleOnly = {},
                            onToggleExpandFolder = {},
                            onExpandAllFolders = {},
                            onCollapseAllFolders = {},
                            onToggleEye = {},
                            onSoloItem = {},
                            onMoveBlock = { _, _, _ -> },
                            onMoveIntoFolder = { _, _ -> },
                            onShowAll = { showAllCalled = true },
                            onHideAll = { hideAllCalled = true },
                            onInvertLayers = {},
                            onResetLayers = {},
                            onUndo = { undoCalled = true },
                            onRedo = {},
                            onSavePreset = {},
                            onApplyPreset = {},
                            onDeletePreset = {}
                        )
                        if (showInspector) {
                            FileInspectorSheet(
                                report = report,
                                formatColor = Color(0xFFFF9A00),
                                onCopyReport = { copiedText = it },
                                onDismiss = { showInspector = false }
                            )
                        }
                        if (showExport) {
                            ExportDialog(
                                hasAnnotations = false,
                                onDismiss = { showExport = false },
                                onSaveToPictures = { fmt, sc, _ ->
                                    savedFormat = fmt
                                    savedScale = sc
                                },
                                onShare = { _, _, _ -> }
                            )
                        }
                    }
                }
            }
        }

        // Inspector sheet copy & close
        composeRule.onNodeWithTag(DvTestTags.INSPECTOR_SHEET).assertIsDisplayed()
        composeRule.onNodeWithTag(DvTestTags.INSPECTOR_COPY_BTN).performClick()
        assertEquals("floorplan.ai report", copiedText)
        composeRule.onNodeWithTag(DvTestTags.INSPECTOR_CLOSE_BTN).performClick()
        composeRule.waitForIdle()

        // Layers panel search & undo
        composeRule.onNodeWithTag(DvTestTags.LAYERS_PANEL).assertIsDisplayed()
        composeRule.onNodeWithTag(DvTestTags.LAYERS_UNDO).performClick()
        assertTrue(undoCalled)
        composeRule.onNodeWithTag(DvTestTags.LAYERS_SEARCH_INPUT).performTextInput("Walls")
        composeRule.onNodeWithTag(DvTestTags.layerRow(1)).assertIsDisplayed()

        // Open export dialog and select JPG + X2
        showExport = true
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(DvTestTags.EXPORT_DIALOG).assertIsDisplayed()
        composeRule.onNodeWithTag(DvTestTags.exportFormat(ExportFormat.JPEG.name)).performClick()
        composeRule.onNodeWithTag(DvTestTags.exportScale(ExportScale.PRINT_2X.name)).performClick()
        composeRule.onNodeWithTag(DvTestTags.EXPORT_SAVE_BTN).performClick()
        assertEquals(ExportFormat.JPEG, savedFormat)
        assertEquals(ExportScale.PRINT_2X, savedScale)
    }

    @Test
    fun journey4_3dStudioElementsSearchAndSoloBanner() {
        val part1 = MeshPart(
            id = 10,
            name = "Wall_Exterior",
            positions = floatArrayOf(0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f, 0f),
            normals = floatArrayOf(0f, 0f, 1f, 0f, 0f, 1f, 0f, 0f, 1f),
            colorRgba = floatArrayOf(0.8f, 0.8f, 0.8f, 1f),
            triangleCount = 1
        )
        val part2 = MeshPart(
            id = 20,
            name = "Roof_Slab",
            positions = floatArrayOf(0f, 1f, 0f, 1f, 1f, 0f, 0f, 2f, 0f),
            normals = floatArrayOf(0f, 0f, 1f, 0f, 0f, 1f, 0f, 0f, 1f),
            colorRgba = floatArrayOf(0.6f, 0.3f, 0.3f, 1f),
            triangleCount = 1
        )
        val doc = Model3DDocument(
            title = "House.dae",
            sourceFormatLabel = "COLLADA 1.4.1",
            parts = listOf(part1, part2),
            totalVertices = 6,
            totalTriangles = 2,
            boundsMin = floatArrayOf(0f, 0f, 0f),
            boundsMax = floatArrayOf(1f, 2f, 0f),
            center = floatArrayOf(0.5f, 1f, 0f),
            radius = 1.5f,
            fileSizeBytes = 1024L
        )
        var visibleIds by mutableStateOf(setOf(10))
        var isSolo by mutableStateOf(true)

        composeRule.setContent {
            DesignViewerTheme(themeMode = AppThemeMode.DARK) {
                CompositionLocalProvider(LocalStrings provides stringsFor(AppLanguage.EN)) {
                    Model3DViewerPane(
                        document = doc,
                        visiblePartIds = visibleIds,
                        previewBitmap = null,
                        isSidePanelOpen = true,
                        isPresentationMode = false,
                        backdrop = CanvasBackdrop.DARK,
                        showGrid = true,
                        isSoloActive = isSolo,
                        onToggleGrid = {},
                        onTogglePart = { id ->
                            visibleIds = if (id in visibleIds) visibleIds - id else visibleIds + id
                        },
                        onClearSolo = {
                            isSolo = false
                            visibleIds = setOf(10, 20)
                        },
                        onSetAllParts = { all ->
                            isSolo = false
                            visibleIds = if (all) setOf(10, 20) else emptySet()
                        }
                    )
                }
            }
        }

        composeRule.onNodeWithTag(DvTestTags.MODEL3D_PANE).assertIsDisplayed()
        composeRule.onNodeWithTag(DvTestTags.MODEL3D_SOLO_BANNER).assertIsDisplayed()
        composeRule.onNodeWithTag(DvTestTags.MODEL3D_SHOW_ALL).performClick()
        assertEquals(setOf(10, 20), visibleIds)
        composeRule.onNodeWithTag(DvTestTags.MODEL3D_HIDE_ALL).performClick()
        assertEquals(emptySet<Int>(), visibleIds)
        composeRule.onNodeWithTag(DvTestTags.MODEL3D_ELEMENTS_SEARCH).performTextInput("Roof")
        composeRule.onNodeWithTag(DvTestTags.model3dPart(20)).assertIsDisplayed()
    }

    @Test
    fun journey5_settingsDialog_liveLanguageThemeAndProfileSwitch() {
        var settings by mutableStateOf(AppSettings())
        var closed = false

        composeRule.setContent {
            DesignViewerTheme(themeMode = settings.themeMode) {
                CompositionLocalProvider(LocalStrings provides stringsFor(settings.language)) {
                    SettingsDialog(
                        settings = settings,
                        diskCacheSizeBytes = 1024L * 1024L,
                        onUpdateSettings = { settings = it },
                        onApplyProfile = { profile ->
                            settings = settings.copy(activeProfile = profile)
                        },
                        onClearCache = {},
                        onDismiss = { closed = true }
                    )
                }
            }
        }

        composeRule.onNodeWithTag(DvTestTags.SETTINGS_DIALOG).assertIsDisplayed()
        composeRule.onNodeWithTag(DvTestTags.settingsLang(AppLanguage.NL.name)).performClick()
        assertEquals(AppLanguage.NL, settings.language)

        composeRule.onNodeWithTag(DvTestTags.settingsTheme(AppThemeMode.LIGHT.name)).performClick()
        assertEquals(AppThemeMode.LIGHT, settings.themeMode)

        composeRule.onNodeWithTag(DvTestTags.settingsProfile(WorkspaceProfile.FIELD_SITE.name)).performClick()
        assertEquals(WorkspaceProfile.FIELD_SITE, settings.activeProfile)

        composeRule.onNodeWithTag(DvTestTags.SETTINGS_CLOSE_BTN).performClick()
        assertTrue(closed)
    }

    @Test
    fun journey6_stateRestoration_preservesHomeFiltersAcrossRecreation() {
        val restorationTester = StateRestorationTester(composeRule)

        restorationTester.setContent {
            DesignViewerTheme(themeMode = AppThemeMode.DARK) {
                CompositionLocalProvider(LocalStrings provides stringsFor(AppLanguage.EN)) {
                    HomeScreen(
                        recentFiles = sampleRecents(),
                        thumbnailRevision = 0,
                        currentLanguage = AppLanguage.EN,
                        themeMode = AppThemeMode.DARK,
                        loadThumbnail = { null },
                        onOpenFile = {},
                        onOpenRecent = {},
                        onTogglePinRecent = {},
                        onRemoveRecent = {},
                        onClearRecents = {},
                        onSelectLanguage = {},
                        onToggleTheme = {},
                        onOpenGuide = {},
                        onOpenSettings = {}
                    )
                }
            }
        }

        composeRule.onNodeWithTag(DvTestTags.HOME_SEARCH_INPUT).performTextInput("site_plan")
        composeRule.onNodeWithTag(DvTestTags.HOME_VIEW_LIST).performClick()
        composeRule.waitForIdle()

        restorationTester.emulateSavedInstanceStateRestore()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag(DvTestTags.HOME_LIST).assertIsDisplayed()
        composeRule.onAllNodesWithText("site_plan", substring = true, useUnmergedTree = true)[1].assertIsDisplayed()
    }
}
