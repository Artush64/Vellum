package com.designviewer.app.ui.i18n

import androidx.compose.runtime.staticCompositionLocalOf
import com.designviewer.app.model.AppLanguage

data class ProToolStrings(
    val sketchToolPen: String,
    val sketchToolHighlighter: String,
    val sketchToolLine: String,
    val sketchToolArrow: String,
    val measureModeLine: String,
    val measureModePath: String,
    val measureModeArea: String,
    val areaLabel: String,
    val perimeterLabel: String,
    val undoPoint: String,
    val tapPointsHint: String,
    val annotationsRestoredToast: String
)

data class Model3DStrings(
    val iso: String,
    val top: String,
    val front: String,
    val side: String,
    val shaded: String,
    val clay: String,
    val wire: String,
    val elements: String,
    val triangles: String,
    val orbitHint: String,
    val archicadPlnTitle: String,
    val archicadPlnHint: String
)

data class UiPolishStrings(
    val noPreviewInFile: String,
    val clearFilters: String,
    val projectsNav: String,
    val uncalibratedLabel: String,
    val calibratedLabel: String,
    val registerBtn: String,
    val toolRailRightLabel: String,
    val toolRailRightSub: String,
    val sectionPlane: String,
    val clipInvert: String,
    val inspectPart: String,
    val measure3dBtn: String,
    val isolateBtn: String,
    val showAllPartsBtn: String,
    val saveViewpointBtn: String,
    val viewpointsLabel: String,
    val reviewPinsNav: String,
    val addIssuePin: String,
    val issueOpen: String,
    val issueInProgress: String,
    val issueResolved: String,
    val catQuestion: String,
    val catChange: String,
    val catSiteVerify: String,
    val catConflict: String,
    val attachPhoto: String,
    val recordGps: String,
    val exportCsv: String,
    val exportPdfReport: String,
    val pageNavigatorTitle: String,
    val bookmarkPage: String,
    val takeoffCountMode: String,
    val takeoffTrees: String,
    val takeoffBenches: String,
    val takeoffParking: String,
    val takeoffLights: String,
    val revisionCompareTitle: String,
    val openRevisionB: String,
    val compareModeSplit: String,
    val compareModeOverlay: String,
    val compareModeBlink: String,
    val compareModeDiff: String,
    val alignManual: String,
    val gisOverlayTitle: String,
    val importGeoFile: String,
    val calibrateGps2Pt: String,
    val exportGeoJson: String,
    val newProjectBtn: String,
    val exportReviewPackZip: String,
    val importReviewPackZip: String,
    val relinkMissingFile: String,
    val projectEmptyTitle: String,
    val layerQuickHint: String,
    val archicadDaeTitle: String,
    val archicadDaeSteps: String,
    val inddOverviewTab: String,
    val inddSwatchesTab: String,
    val inddFontsTab: String,
    val inddLinksTab: String,
    val inddCopyAllFonts: String,
    val inddNoSwatches: String,
    val inddNoFonts: String,
    val inddNoLinks: String,
    val inddVectorTipTitle: String,
    val inddVectorTipBody: String,
    val inddFullPreviewTitle: String,
    val inddFullPreviewBody: String,
    val inddPartialPreviewBody: String,
    val saveToFile: String,
    val saveCopyAs: String,
    val savedToFileToast: String,
    val saveCopyAiHint: String,
    val saveFailedToast: String,
    val bridgeEnableLabel: String,
    val bridgeEnableSub: String,
    val bridgeOpenSetupBtn: String,
    val bridgeSidebarNav: String,
    val bridgeTitle: String,
    val bridgeTabSync: String,
    val bridgeTabSetup: String,
    val bridgeTabManual: String,
    val bridgeHostHint: String,
    val bridgePinHint: String,
    val bridgeConnectBtn: String,
    val bridgePullLive3dBtn: String,
    val bridgePulling3dStatus: String,
    val bridgeScanWifiBtn: String,
    val bridgeScanningWifi: String,
    val bridgeDiscoveredHeading: String,
    val bridgeTapToConnect: String,
    val bridgeManualToggle: String,
    val bridgeOfflineSavedHint: String,
    val bridgeTapirMissingHint: String,
    val bridgeConnectedStatus: String,
    val bridgeDisconnectedStatus: String,
    val bridgeNoFilesYet: String,
    val bridgeOpenInVellum: String,
    val bridgeOfflineExportTip: String,
    val bridgeOptimizeInddBtn: String,
    val bridgeCopyTapirLink: String,
    val bridgeStep1Title: String,
    val bridgeStep1Body: String,
    val bridgeStep2Title: String,
    val bridgeStep2Body: String,
    val bridgeStep3Title: String,
    val bridgeStep3Body: String,
    val workspaceProfileLabel: String,
    val profileCad: String,
    val profileSite: String,
    val profilePresent: String,
    val profileCustom: String,
    val saveCustomProfileBtn: String,
    val customProfileSavedToast: String,
    val backupSectionTitle: String,
    val autoBackupLabel: String,
    val autoBackupSub: String,
    val backupNowBtn: String,
    val restoreBackupBtn: String,
    val lastBackupLabel: String,
    val backupNeverLabel: String,
    val backupSavedToast: String,
    val backupRestoredToast: String,
    val versionHistoryTitle: String,
    val versionHistoryBtn: String,
    val snapshotLabelHint: String,
    val saveSnapshotBtn: String,
    val restoreBtn: String,
    val deleteBtn: String,
    val noSnapshotsYet: String,
    val snapshotSavedToast: String,
    val snapshotRestoredToast: String,
    val batchExportTitle: String,
    val batchExportSub: String,
    val batchExportBtn: String,
    val batchModeCombinedPdf: String,
    val batchModeIndividualPdfs: String,
    val batchModePngs: String,
    val selectAllBtn: String,
    val clearSelectionBtn: String,
    val batchEmptyHint: String,
    val batchDoneSummary: String,
    val batchStartBtn: String,
    val shareBtn: String,
    val walkthroughTitle: String,
    val walkthroughSubtitle: String,
    val watchInteractiveTourBtn: String,
    val interactiveTourNav: String,
    val wt1Title: String,
    val wt1Body: String,
    val wt2Title: String,
    val wt2Body: String,
    val wt3Title: String,
    val wt3Body: String,
    val wt4Title: String,
    val wt4Body: String,
    val wt5Title: String,
    val wt5Body: String,
    val wt6Title: String,
    val wt6Body: String,
    val aiNonPdfHint: String,
    val autoBadge: String,
    val snapshotMetaFormat: String,
    val storyPrefix: String,
    val issueDefaultTitleFormat: String,
    val gpsPermissionOptionalToast: String,
    val gpsNoFixToast: String,
    val projectionPerspective: String,
    val projectionOrtho: String,
    val lightingStudio: String,
    val lightingDaylight: String,
    val lightingWarm: String,
    val lightingContrast: String,
    val viewpointSavedToast: String,
    val viewpointDefaultFormat: String,
    val keyboardShortcutsTitle: String,
    val keyboardShortcutsBody: String,
    val sectionAxisPlan: String,
    val sectionAxisFront: String,
    val sectionAxisSide: String,
    val measure3dTapTwoHint: String,
    val measure3dTapSecondHint: String,
    val measure3dResetBtn: String,
    val cat3dWalls: String,
    val cat3dSlabs: String,
    val cat3dRoofs: String,
    val cat3dWindows: String,
    val cat3dDoors: String,
    val cat3dStairs: String,
    val cat3dStructure: String,
    val cat3dSite: String,
    val cat3dObjects: String,
    val filterAll: String,
    val filterVisible: String,
    val filterHidden: String,
    val expandAllBtn: String,
    val collapseAllBtn: String,
    val searchElementsHint: String,
    val fileInfoBtn: String,
    val fileInfoTitle: String,
    val fileInfoCopyReport: String,
    val fileInfoCopiedToast: String,
    val aiAssistantBtn: String,
    val aiAssistantTitle: String,
    val aiAssistantSubtitle: String,
    val aiInputPlaceholder: String,
    val aiClearChatBtn: String,
    val aiThinkingLabel: String,
    val aiOfflineBadge: String,
    val aiCloudFallbackNote: String,
    val aiSettingsTitle: String,
    val aiProviderLabel: String,
    val aiProviderOffline: String,
    val aiProviderGemini: String,
    val aiProviderOpenAi: String,
    val aiApiKeyLabel: String,
    val aiModelLabel: String,
    val aiEndpointLabel: String,
    val aiOfflineNote: String,
    val comingSoonBadge: String,
    val clearUnpinnedRecents: String = "Clear unpinned",
    val noGeoFileLoaded: String = "No GeoJSON / GeoPackage loaded",
    val registerSummaryFormat: String = "%d measurements · %d counts · %d pins",
    val georeferenceOk: String = "Map alignment saved",
    val lowMemoryJpegZoomDisabled: String = "Low memory — sharp zoom paused for this image",
    val beforeSnapshotUpdated: String = "Before (A) snapshot updated",
    val nothingRenderedToExport: String = "Nothing rendered to export yet",
    val nothingRenderedToShare: String = "Nothing rendered to share yet",
    val revisionBLoaded: String = "B: %s",
    val layerFeatureInfo: String = "%s: %d features",
    val failedToOpenDesignFile: String = "Failed to open design file",
    val failedToRenderPage: String = "Failed to render page",
    val failedToUpdateLayerVisibility: String = "Failed to update layer visibility",
    val exportFailed: String = "Export failed"
)

data class AppStrings(
    val appName: String,
    val openFile: String,
    val openDesignFile: String,
    val openFileHint: String,
    val welcomeSubtitle: String,
    val gestureTips: String,
    val recentFiles: String,
    val pinned: String,
    val remove: String,
    val exportTitle: String,
    val exportSave: String,
    val exportShare: String,
    val exportBtn: String,
    val exportFormat: String,
    val exportResolution: String,
    val includeAnnotations: String,
    val settingsTitle: String,
    val languageLabel: String,
    val themeLabel: String,
    val themeDark: String,
    val themeLight: String,
    val backdropLabel: String,
    val backdropDark: String,
    val backdropGray: String,
    val backdropLight: String,
    val backdropWhite: String,
    val showGridLabel: String,
    val palmRejectionLabel: String,
    val palmRejectionSub: String,
    val toolPan: String,
    val toolAnnotate: String,
    val toolMeasure: String,
    val toolEyedropper: String,
    val toolCompare: String,
    val presentationMode: String,
    val exitPresentation: String,
    val layers: String,
    val layersAndArtboards: String,
    val artboards: String,
    val searchLayers: String,
    val searchText: String,
    val showAll: String,
    val hideAll: String,
    val saveView: String,
    val presetNamePlaceholder: String,
    val save: String,
    val cancel: String,
    val solo: String,
    val updating: String,
    val calibrateScale: String,
    val calibratePrompt: String,
    val realDistanceLabel: String,
    val unitLabel: String,
    val apply: String,
    val clear: String,
    val undo: String,
    val eraser: String,
    val showSketches: String,
    val hideSketches: String,
    val copyHex: String,
    val updateBeforeSnapshot: String,
    val compareHint: String,
    val close: String,
    val copy: String,
    val copyAllText: String,
    val allSpreads: String,
    val textInDocument: String,
    val pickArtboard: String,
    val zoomIn: String,
    val zoomOut: String,
    val resetZoom: String,
    val toggleInspector: String,
    val settingsTooltip: String,
    val unableToOpen: String,
    val ok: String,
    val titleLabel: String,
    val createdWithLabel: String,
    val pagesLabel: String,
    val pageSizeLabel: String,
    val createdLabel: String,
    val modifiedLabel: String,
    val documentLabel: String,
    val previewPictureLabel: String,
    val fileLabel: String,
    val sizeLabel: String,
    val dimensionsLabel: String,
    // Navigation & top bar labels
    val homeTooltip: String,
    val helpBtn: String,
    val panelBtn: String,
    val fitToScreen: String,
    val pageWord: String,
    val artboardWord: String,
    val spreadWord: String,
    // Left Studio Tool Rail labels
    val railPan: String,
    val railSketch: String,
    val railMeasure: String,
    val railColor: String,
    val railCompare: String,
    val railGrid: String,
    val railBackdrop: String,
    // Active tool helper banners
    val hintAnnotate: String,
    val hintMeasure: String,
    val hintEyedropper: String,
    val hintCompare: String,
    val doneBtn: String,
    val tapArtworkToPick: String,
    val copiedPrefix: String,
    // Welcome Screen QoL
    val quickStartTitle: String,
    val step1Title: String,
    val step1Desc: String,
    val step2Title: String,
    val step2Desc: String,
    val step3Title: String,
    val step3Desc: String,
    val searchRecent: String,
    val clearRecents: String,
    val noMatchingFiles: String,
    val quickGuideBtn: String,
    // Inspector QoL
    val docDetails: String,
    val expandAll: String,
    val collapseAll: String,
    val noLayersMatch: String,
    val clearSearch: String,
    // Quick Guide Dialog
    val guideTitle: String,
    val guideSubtitle: String,
    val guideNavTitle: String,
    val guideNavBody: String,
    val guideLayersTitle: String,
    val guideLayersBody: String,
    val guideToolsTitle: String,
    val guideToolsBody: String,
    val guideExportTitle: String,
    val guideExportBody: String,
    val loadingDocument: String,
    val renderCacheLabel: String,
    val clearCacheBtn: String,
    val cacheClearedMsg: String,
    // Sublayer & Layer QOL strings
    val invertLayers: String,
    val resetLayers: String,
    val visibleOnly: String,
    val redo: String,
    val opacityLabel: String,
    val sublayersWord: String,
    val reorderLayers: String,
    val reorderHint: String,
    val moveToFolder: String,
    val topLevelLabel: String,
    val moveUp: String,
    val moveDown: String,
    // Stille Studio UI Spec Section 9 strings
    val moreMenuTooltip: String,
    val recentSection: String,
    val allFormatsFilter: String,
    val emptyHomeTitle: String,
    val supportedFormatsPlain: String,
    val clearRecentListMenu: String,
    val pinAction: String,
    val unpinAction: String,
    val quickFilters: String,
    val viewsLabel: String,
    val saveCurrentView: String,
    val moveToLabel: String,
    val movedToast: String,
    val clearAllConfirm: String,
    val sketchesCleared: String,
    val distanceLabel: String,
    val knownDistance: String,
    val copiedLabel: String,
    val gridLabel: String,
    val rulersLabel: String,
    val followsThemeLabel: String,
    val autoCollapsePanelLabel: String,
    val autoCollapsePanelSub: String,
    val themeToLight: String,
    val themeToDark: String,
    val exportAsPng: String,
    val exportAsJpg: String,
    val exportAsPdf: String,
    val exportOptions: String,
    val shareWith: String,
    val aCurrentLabel: String,
    val bSolutionLabel: String,
    val layerReorderDragHint: String,
    val layersVisibleFormat: String,
    // Scale bar & auto-scale detection strings
    val detectScaleBtn: String,
    val detectingScale: String,
    val scaleRatioDetectedFormat: String,
    val scaleBarFoundToast: String,
    val scaleBarNotFoundToast: String,
    val scaleBarLengthTitle: String,
    val drawingScaleTitle: String,
    val scaleCalibratedToast: String,
    // Studio Home Gallery strings
    val allFilesNav: String,
    val collapseSidebar: String,
    val expandSidebar: String,
    val openFilePrimary: String,
    val openAFile: String,
    val sortLabel: String,
    val sortLastOpened: String,
    val sortName: String,
    val sortFileType: String,
    val viewGrid: String,
    val viewCompactList: String,
    val recentFilesSection: String,
    val pinnedFilesSection: String,
    val noPinnedFilesYet: String,
    val removeFromList: String,
    val todayLabel: String,
    val yesterdayLabel: String,
    val fileOptionsTooltip: String,
    val clearFilterBtn: String,
    // Polish round strings
    val backToFiles: String,
    val darkShort: String,
    val lightShort: String,
    val soloActiveBadge: String,
    val toolPanHint: String,
    val toolSketchHint: String,
    val toolMeasureHint: String,
    val toolPipetteHint: String,
    val toolCompareHint: String,
    val strokeThin: String,
    val strokeMedium: String,
    val strokeThick: String,
    val proTools: ProToolStrings,
    val model3d: Model3DStrings,
    val polish: UiPolishStrings
) {
    val sketchToolPen: String get() = proTools.sketchToolPen
    val sketchToolHighlighter: String get() = proTools.sketchToolHighlighter
    val sketchToolLine: String get() = proTools.sketchToolLine
    val sketchToolArrow: String get() = proTools.sketchToolArrow
    val measureModeLine: String get() = proTools.measureModeLine
    val measureModePath: String get() = proTools.measureModePath
    val measureModeArea: String get() = proTools.measureModeArea
    val areaLabel: String get() = proTools.areaLabel
    val perimeterLabel: String get() = proTools.perimeterLabel
    val undoPoint: String get() = proTools.undoPoint
    val tapPointsHint: String get() = proTools.tapPointsHint
    val annotationsRestoredToast: String get() = proTools.annotationsRestoredToast

    val model3dIso: String get() = model3d.iso
    val model3dTop: String get() = model3d.top
    val model3dFront: String get() = model3d.front
    val model3dSide: String get() = model3d.side
    val model3dShaded: String get() = model3d.shaded
    val model3dClay: String get() = model3d.clay
    val model3dWire: String get() = model3d.wire
    val model3dElements: String get() = model3d.elements
    val model3dTriangles: String get() = model3d.triangles
    val model3dOrbitHint: String get() = model3d.orbitHint
    val archicadPlnTitle: String get() = model3d.archicadPlnTitle
    val archicadPlnHint: String get() = model3d.archicadPlnHint

    val noPreviewInFile: String get() = polish.noPreviewInFile
    val clearFilters: String get() = polish.clearFilters
    val projectsNav: String get() = polish.projectsNav
    val uncalibratedLabel: String get() = polish.uncalibratedLabel
    val calibratedLabel: String get() = polish.calibratedLabel
    val registerBtn: String get() = polish.registerBtn
    val toolRailRightLabel: String get() = polish.toolRailRightLabel
    val toolRailRightSub: String get() = polish.toolRailRightSub
    val sectionPlane: String get() = polish.sectionPlane
    val clipInvert: String get() = polish.clipInvert
    val inspectPart: String get() = polish.inspectPart
    val measure3dBtn: String get() = polish.measure3dBtn
    val isolateBtn: String get() = polish.isolateBtn
    val showAllPartsBtn: String get() = polish.showAllPartsBtn
    val saveViewpointBtn: String get() = polish.saveViewpointBtn
    val viewpointsLabel: String get() = polish.viewpointsLabel
    val reviewPinsNav: String get() = polish.reviewPinsNav
    val addIssuePin: String get() = polish.addIssuePin
    val issueOpen: String get() = polish.issueOpen
    val issueInProgress: String get() = polish.issueInProgress
    val issueResolved: String get() = polish.issueResolved
    val catQuestion: String get() = polish.catQuestion
    val catChange: String get() = polish.catChange
    val catSiteVerify: String get() = polish.catSiteVerify
    val catConflict: String get() = polish.catConflict
    val attachPhoto: String get() = polish.attachPhoto
    val recordGps: String get() = polish.recordGps
    val exportCsv: String get() = polish.exportCsv
    val exportPdfReport: String get() = polish.exportPdfReport
    val pageNavigatorTitle: String get() = polish.pageNavigatorTitle
    val bookmarkPage: String get() = polish.bookmarkPage
    val takeoffCountMode: String get() = polish.takeoffCountMode
    val takeoffTrees: String get() = polish.takeoffTrees
    val takeoffBenches: String get() = polish.takeoffBenches
    val takeoffParking: String get() = polish.takeoffParking
    val takeoffLights: String get() = polish.takeoffLights
    val revisionCompareTitle: String get() = polish.revisionCompareTitle
    val openRevisionB: String get() = polish.openRevisionB
    val compareModeSplit: String get() = polish.compareModeSplit
    val compareModeOverlay: String get() = polish.compareModeOverlay
    val compareModeBlink: String get() = polish.compareModeBlink
    val compareModeDiff: String get() = polish.compareModeDiff
    val alignManual: String get() = polish.alignManual
    val gisOverlayTitle: String get() = polish.gisOverlayTitle
    val importGeoFile: String get() = polish.importGeoFile
    val calibrateGps2Pt: String get() = polish.calibrateGps2Pt
    val exportGeoJson: String get() = polish.exportGeoJson
    val newProjectBtn: String get() = polish.newProjectBtn
    val exportReviewPackZip: String get() = polish.exportReviewPackZip
    val importReviewPackZip: String get() = polish.importReviewPackZip
    val relinkMissingFile: String get() = polish.relinkMissingFile
    val projectEmptyTitle: String get() = polish.projectEmptyTitle
    val layerQuickHint: String get() = polish.layerQuickHint
    val archicadDaeTitle: String get() = polish.archicadDaeTitle
    val archicadDaeSteps: String get() = polish.archicadDaeSteps
    val inddOverviewTab: String get() = polish.inddOverviewTab
    val inddSwatchesTab: String get() = polish.inddSwatchesTab
    val inddFontsTab: String get() = polish.inddFontsTab
    val inddLinksTab: String get() = polish.inddLinksTab
    val inddCopyAllFonts: String get() = polish.inddCopyAllFonts
    val inddNoSwatches: String get() = polish.inddNoSwatches
    val inddNoFonts: String get() = polish.inddNoFonts
    val inddNoLinks: String get() = polish.inddNoLinks
    val inddVectorTipTitle: String get() = polish.inddVectorTipTitle
    val inddVectorTipBody: String get() = polish.inddVectorTipBody
    val inddFullPreviewTitle: String get() = polish.inddFullPreviewTitle
    val inddFullPreviewBody: String get() = polish.inddFullPreviewBody
    val inddPartialPreviewBody: String get() = polish.inddPartialPreviewBody
    val saveToFile: String get() = polish.saveToFile
    val saveCopyAs: String get() = polish.saveCopyAs
    val savedToFileToast: String get() = polish.savedToFileToast
    val saveCopyAiHint: String get() = polish.saveCopyAiHint
    val saveFailedToast: String get() = polish.saveFailedToast
    val bridgeEnableLabel: String get() = polish.bridgeEnableLabel
    val bridgeEnableSub: String get() = polish.bridgeEnableSub
    val bridgeOpenSetupBtn: String get() = polish.bridgeOpenSetupBtn
    val bridgeSidebarNav: String get() = polish.bridgeSidebarNav
    val bridgeTitle: String get() = polish.bridgeTitle
    val bridgeTabSync: String get() = polish.bridgeTabSync
    val bridgeTabSetup: String get() = polish.bridgeTabSetup
    val bridgeTabManual: String get() = polish.bridgeTabManual
    val bridgeHostHint: String get() = polish.bridgeHostHint
    val bridgePinHint: String get() = polish.bridgePinHint
    val bridgeConnectBtn: String get() = polish.bridgeConnectBtn
    val bridgePullLive3dBtn: String get() = polish.bridgePullLive3dBtn
    val bridgePulling3dStatus: String get() = polish.bridgePulling3dStatus
    val bridgeScanWifiBtn: String get() = polish.bridgeScanWifiBtn
    val bridgeScanningWifi: String get() = polish.bridgeScanningWifi
    val bridgeDiscoveredHeading: String get() = polish.bridgeDiscoveredHeading
    val bridgeTapToConnect: String get() = polish.bridgeTapToConnect
    val bridgeManualToggle: String get() = polish.bridgeManualToggle
    val bridgeOfflineSavedHint: String get() = polish.bridgeOfflineSavedHint
    val bridgeTapirMissingHint: String get() = polish.bridgeTapirMissingHint
    val bridgeConnectedStatus: String get() = polish.bridgeConnectedStatus
    val bridgeDisconnectedStatus: String get() = polish.bridgeDisconnectedStatus
    val bridgeNoFilesYet: String get() = polish.bridgeNoFilesYet
    val bridgeOpenInVellum: String get() = polish.bridgeOpenInVellum
    val bridgeOfflineExportTip: String get() = polish.bridgeOfflineExportTip
    val bridgeOptimizeInddBtn: String get() = polish.bridgeOptimizeInddBtn
    val bridgeCopyTapirLink: String get() = polish.bridgeCopyTapirLink
    val bridgeStep1Title: String get() = polish.bridgeStep1Title
    val bridgeStep1Body: String get() = polish.bridgeStep1Body
    val bridgeStep2Title: String get() = polish.bridgeStep2Title
    val bridgeStep2Body: String get() = polish.bridgeStep2Body
    val bridgeStep3Title: String get() = polish.bridgeStep3Title
    val bridgeStep3Body: String get() = polish.bridgeStep3Body
    val workspaceProfileLabel: String get() = polish.workspaceProfileLabel
    val profileCad: String get() = polish.profileCad
    val profileSite: String get() = polish.profileSite
    val profilePresent: String get() = polish.profilePresent
    val profileCustom: String get() = polish.profileCustom
    val saveCustomProfileBtn: String get() = polish.saveCustomProfileBtn
    val customProfileSavedToast: String get() = polish.customProfileSavedToast
    val backupSectionTitle: String get() = polish.backupSectionTitle
    val autoBackupLabel: String get() = polish.autoBackupLabel
    val autoBackupSub: String get() = polish.autoBackupSub
    val backupNowBtn: String get() = polish.backupNowBtn
    val restoreBackupBtn: String get() = polish.restoreBackupBtn
    val lastBackupLabel: String get() = polish.lastBackupLabel
    val backupNeverLabel: String get() = polish.backupNeverLabel
    val backupSavedToast: String get() = polish.backupSavedToast
    val backupRestoredToast: String get() = polish.backupRestoredToast
    val versionHistoryTitle: String get() = polish.versionHistoryTitle
    val versionHistoryBtn: String get() = polish.versionHistoryBtn
    val snapshotLabelHint: String get() = polish.snapshotLabelHint
    val saveSnapshotBtn: String get() = polish.saveSnapshotBtn
    val restoreBtn: String get() = polish.restoreBtn
    val deleteBtn: String get() = polish.deleteBtn
    val noSnapshotsYet: String get() = polish.noSnapshotsYet
    val snapshotSavedToast: String get() = polish.snapshotSavedToast
    val snapshotRestoredToast: String get() = polish.snapshotRestoredToast
    val batchExportTitle: String get() = polish.batchExportTitle
    val batchExportSub: String get() = polish.batchExportSub
    val batchExportBtn: String get() = polish.batchExportBtn
    val batchModeCombinedPdf: String get() = polish.batchModeCombinedPdf
    val batchModeIndividualPdfs: String get() = polish.batchModeIndividualPdfs
    val batchModePngs: String get() = polish.batchModePngs
    val selectAllBtn: String get() = polish.selectAllBtn
    val clearSelectionBtn: String get() = polish.clearSelectionBtn
    val batchEmptyHint: String get() = polish.batchEmptyHint
    val batchDoneSummary: String get() = polish.batchDoneSummary
    val batchStartBtn: String get() = polish.batchStartBtn
    val shareBtn: String get() = polish.shareBtn
    val walkthroughTitle: String get() = polish.walkthroughTitle
    val walkthroughSubtitle: String get() = polish.walkthroughSubtitle
    val watchInteractiveTourBtn: String get() = polish.watchInteractiveTourBtn
    val interactiveTourNav: String get() = polish.interactiveTourNav
    val wt1Title: String get() = polish.wt1Title
    val wt1Body: String get() = polish.wt1Body
    val wt2Title: String get() = polish.wt2Title
    val wt2Body: String get() = polish.wt2Body
    val wt3Title: String get() = polish.wt3Title
    val wt3Body: String get() = polish.wt3Body
    val wt4Title: String get() = polish.wt4Title
    val wt4Body: String get() = polish.wt4Body
    val wt5Title: String get() = polish.wt5Title
    val wt5Body: String get() = polish.wt5Body
    val wt6Title: String get() = polish.wt6Title
    val wt6Body: String get() = polish.wt6Body
    val aiNonPdfHint: String get() = polish.aiNonPdfHint
    val autoBadge: String get() = polish.autoBadge
    val snapshotMetaFormat: String get() = polish.snapshotMetaFormat
    val storyPrefix: String get() = polish.storyPrefix
    val issueDefaultTitleFormat: String get() = polish.issueDefaultTitleFormat
    val gpsPermissionOptionalToast: String get() = polish.gpsPermissionOptionalToast
    val gpsNoFixToast: String get() = polish.gpsNoFixToast
    val projectionPerspective: String get() = polish.projectionPerspective
    val projectionOrtho: String get() = polish.projectionOrtho
    val lightingStudio: String get() = polish.lightingStudio
    val lightingDaylight: String get() = polish.lightingDaylight
    val lightingWarm: String get() = polish.lightingWarm
    val lightingContrast: String get() = polish.lightingContrast
    val viewpointSavedToast: String get() = polish.viewpointSavedToast
    val viewpointDefaultFormat: String get() = polish.viewpointDefaultFormat
    val keyboardShortcutsTitle: String get() = polish.keyboardShortcutsTitle
    val keyboardShortcutsBody: String get() = polish.keyboardShortcutsBody
    val sectionAxisPlan: String get() = polish.sectionAxisPlan
    val sectionAxisFront: String get() = polish.sectionAxisFront
    val sectionAxisSide: String get() = polish.sectionAxisSide
    val measure3dTapTwoHint: String get() = polish.measure3dTapTwoHint
    val measure3dTapSecondHint: String get() = polish.measure3dTapSecondHint
    val measure3dResetBtn: String get() = polish.measure3dResetBtn
    val cat3dWalls: String get() = polish.cat3dWalls
    val cat3dSlabs: String get() = polish.cat3dSlabs
    val cat3dRoofs: String get() = polish.cat3dRoofs
    val cat3dWindows: String get() = polish.cat3dWindows
    val cat3dDoors: String get() = polish.cat3dDoors
    val cat3dStairs: String get() = polish.cat3dStairs
    val cat3dStructure: String get() = polish.cat3dStructure
    val cat3dSite: String get() = polish.cat3dSite
    val cat3dObjects: String get() = polish.cat3dObjects
    val filterAll: String get() = polish.filterAll
    val filterVisible: String get() = polish.filterVisible
    val filterHidden: String get() = polish.filterHidden
    val expandAllBtn: String get() = polish.expandAllBtn
    val collapseAllBtn: String get() = polish.collapseAllBtn
    val searchElementsHint: String get() = polish.searchElementsHint
    val fileInfoBtn: String get() = polish.fileInfoBtn
    val fileInfoTitle: String get() = polish.fileInfoTitle
    val fileInfoCopyReport: String get() = polish.fileInfoCopyReport
    val fileInfoCopiedToast: String get() = polish.fileInfoCopiedToast
    val aiAssistantBtn: String get() = polish.aiAssistantBtn
    val aiAssistantTitle: String get() = polish.aiAssistantTitle
    val aiAssistantSubtitle: String get() = polish.aiAssistantSubtitle
    val aiInputPlaceholder: String get() = polish.aiInputPlaceholder
    val aiClearChatBtn: String get() = polish.aiClearChatBtn
    val aiThinkingLabel: String get() = polish.aiThinkingLabel
    val aiOfflineBadge: String get() = polish.aiOfflineBadge
    val aiCloudFallbackNote: String get() = polish.aiCloudFallbackNote
    val aiSettingsTitle: String get() = polish.aiSettingsTitle
    val aiProviderLabel: String get() = polish.aiProviderLabel
    val aiProviderOffline: String get() = polish.aiProviderOffline
    val aiProviderGemini: String get() = polish.aiProviderGemini
    val aiProviderOpenAi: String get() = polish.aiProviderOpenAi
    val aiApiKeyLabel: String get() = polish.aiApiKeyLabel
    val aiModelLabel: String get() = polish.aiModelLabel
    val aiEndpointLabel: String get() = polish.aiEndpointLabel
    val aiOfflineNote: String get() = polish.aiOfflineNote
    val comingSoonBadge: String get() = polish.comingSoonBadge
    val clearUnpinnedRecents: String get() = polish.clearUnpinnedRecents
    val noGeoFileLoaded: String get() = polish.noGeoFileLoaded
    val registerSummaryFormat: String get() = polish.registerSummaryFormat
    val georeferenceOk: String get() = polish.georeferenceOk
    val lowMemoryJpegZoomDisabled: String get() = polish.lowMemoryJpegZoomDisabled
    val beforeSnapshotUpdated: String get() = polish.beforeSnapshotUpdated
    val nothingRenderedToExport: String get() = polish.nothingRenderedToExport
    val nothingRenderedToShare: String get() = polish.nothingRenderedToShare
    val revisionBLoaded: String get() = polish.revisionBLoaded
    val layerFeatureInfo: String get() = polish.layerFeatureInfo
    val failedToOpenDesignFile: String get() = polish.failedToOpenDesignFile
    val failedToRenderPage: String get() = polish.failedToRenderPage
    val failedToUpdateLayerVisibility: String get() = polish.failedToUpdateLayerVisibility
    val exportFailed: String get() = polish.exportFailed
}

fun stringsFor(language: AppLanguage): AppStrings = when (language) {
    AppLanguage.EN -> EnglishStrings
    AppLanguage.NL -> DutchStrings
}

val LocalStrings = staticCompositionLocalOf { DutchStrings }
