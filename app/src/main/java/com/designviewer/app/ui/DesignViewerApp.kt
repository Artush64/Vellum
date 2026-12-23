package com.designviewer.app.ui

import androidx.activity.compose.BackHandler
import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.designviewer.app.android.ExportFormat
import com.designviewer.app.android.ExportScale
import com.designviewer.app.android.ProjectWorkspace
import com.designviewer.app.android.WorkspaceDocumentRef
import com.designviewer.app.model.CanvasToolMode
import com.designviewer.app.model.LoadedDesignDocument
import com.designviewer.app.model.ReviewIssuePin
import com.designviewer.app.ui.canvas.ActionPill
import com.designviewer.app.ui.canvas.ActiveFloatingMenu
import com.designviewer.app.ui.canvas.FilePill
import com.designviewer.app.ui.canvas.StilleToolBottomBar
import com.designviewer.app.ui.canvas.StudioShortcutAction
import com.designviewer.app.ui.canvas.ToolRail
import com.designviewer.app.ui.canvas.ZoomPillAndMenu
import com.designviewer.app.ui.canvas.resolveStudioShortcut
import com.designviewer.app.ui.components.CanvasReviewOverlay
import com.designviewer.app.ui.components.DesignViewerLogoMark
import com.designviewer.app.ui.components.FileInspectorSheet
import com.designviewer.app.ui.review.GisContextDialog
import com.designviewer.app.ui.review.PageNavigatorDialog
import com.designviewer.app.ui.review.QuantityRegisterSheet
import com.designviewer.app.ui.review.ReviewPinsSheet
import com.designviewer.app.ui.components.BatchExportDialog
import com.designviewer.app.ui.components.DvAnimatedDialogSurface
import com.designviewer.app.ui.components.DvFloatingSurface
import com.designviewer.app.ui.components.DvTextButton
import com.designviewer.app.ui.components.DvToast
import com.designviewer.app.ui.components.ExportDialog
import com.designviewer.app.ui.components.InteractiveWalkthroughDialog
import com.designviewer.app.ui.components.QuickGuideDialog
import com.designviewer.app.ui.components.SettingsDialog
import com.designviewer.app.ui.components.VersionHistorySheet
import com.designviewer.app.ui.home.HomeScreen
import com.designviewer.app.ui.i18n.LocalStrings
import com.designviewer.app.ui.i18n.stringsFor
import com.designviewer.app.ui.theme.DesignViewerTheme
import com.designviewer.app.ui.testing.DvTestTags
import com.designviewer.app.ui.theme.DvElevation
import com.designviewer.app.ui.theme.DvShapes
import com.designviewer.app.ui.theme.formatBadgeColor
import com.designviewer.app.ui.theme.DvSpacing
import com.designviewer.app.ui.theme.DvType
import com.designviewer.app.ui.theme.LocalDvColors
import com.designviewer.app.ui.theme.LocalDvMotion
import com.designviewer.app.ui.viewers.AiViewerPane
import com.designviewer.app.ui.viewers.IdmlViewerPane
import com.designviewer.app.ui.viewers.InddViewerPane
import com.designviewer.app.ui.viewers.Model3DViewerPane
import com.designviewer.app.ui.viewers.PsdViewerPane
import com.designviewer.app.ui.viewers.SimpleImageViewerPane
import kotlinx.coroutines.delay

@Composable
fun DesignViewerApp(
    viewModel: DesignViewerViewModel,
    onRequestOpenFile: () -> Unit,
    onOpenRecentUri: (Uri) -> Unit,
    onRequestOpenRevisionB: () -> Unit = {},
    onRequestAttachPinPhoto: (String) -> Unit = {},
    onRequestImportGeo: () -> Unit = {},
    onRequestExportWorkspaceZip: (ProjectWorkspace) -> Unit = {},
    onRequestImportWorkspaceZip: () -> Unit = {},
    onRequestRelinkDoc: (String, WorkspaceDocumentRef) -> Unit = { _, _ -> },
    onRequestSavePdfCopy: (String) -> Unit = {},
    onRequestExportBackup: (String) -> Unit = {},
    onRequestRestoreBackup: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsState()
    val strings = remember(state.settings.language) { stringsFor(state.settings.language) }

    DesignViewerTheme(themeMode = state.settings.themeMode) {
        CompositionLocalProvider(LocalStrings provides strings) {
            DesignViewerContent(
                state = state,
                viewModel = viewModel,
                onRequestOpenFile = onRequestOpenFile,
                onOpenRecentUri = onOpenRecentUri,
                onRequestOpenRevisionB = onRequestOpenRevisionB,
                onRequestAttachPinPhoto = onRequestAttachPinPhoto,
                onRequestImportGeo = onRequestImportGeo,
                onRequestExportWorkspaceZip = onRequestExportWorkspaceZip,
                onRequestImportWorkspaceZip = onRequestImportWorkspaceZip,
                onRequestRelinkDoc = onRequestRelinkDoc,
                onRequestSavePdfCopy = onRequestSavePdfCopy,
                onRequestExportBackup = onRequestExportBackup,
                onRequestRestoreBackup = onRequestRestoreBackup
            )
        }
    }
}

@Composable
private fun DesignViewerContent(
    state: ViewerUiState,
    viewModel: DesignViewerViewModel,
    onRequestOpenFile: () -> Unit,
    onOpenRecentUri: (Uri) -> Unit,
    onRequestOpenRevisionB: () -> Unit,
    onRequestAttachPinPhoto: (String) -> Unit,
    onRequestImportGeo: () -> Unit,
    onRequestExportWorkspaceZip: (ProjectWorkspace) -> Unit,
    onRequestImportWorkspaceZip: () -> Unit,
    onRequestRelinkDoc: (String, WorkspaceDocumentRef) -> Unit,
    onRequestSavePdfCopy: (String) -> Unit,
    onRequestExportBackup: (String) -> Unit,
    onRequestRestoreBackup: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val colors = LocalDvColors.current
    val motion = LocalDvMotion.current
    val strings = LocalStrings.current

    var showExportDialog by rememberSaveable { mutableStateOf(false) }
    var showSettingsDialog by rememberSaveable { mutableStateOf(false) }
    var showGuideDialog by rememberSaveable { mutableStateOf(false) }
    var showBridgeDialog by rememberSaveable { mutableStateOf<com.designviewer.app.ui.components.BridgeDialogTab?>(null) }
    var showRegisterSheet by rememberSaveable { mutableStateOf(false) }
    var showPinsSheet by rememberSaveable { mutableStateOf(false) }
    var editingPinId by rememberSaveable { mutableStateOf<String?>(null) }
    var showPageNavigator by rememberSaveable { mutableStateOf(false) }
    var showGisDialog by rememberSaveable { mutableStateOf(false) }
    var showWalkthroughDialog by rememberSaveable { mutableStateOf(false) }
    var showBatchExportDialog by rememberSaveable { mutableStateOf(false) }
    var showVersionHistorySheet by rememberSaveable { mutableStateOf(false) }
    var showFileInfoSheet by rememberSaveable { mutableStateOf(false) }
    var firstLaunchGuideTriggered by rememberSaveable { mutableStateOf(false) }
    var activeMenu by rememberSaveable { mutableStateOf(ActiveFloatingMenu.NONE) }

    val hasOpenSheetOrDialog = showExportDialog || showSettingsDialog || showGuideDialog ||
        showBridgeDialog != null || showRegisterSheet || showPinsSheet ||
        editingPinId != null || showPageNavigator || showGisDialog ||
        showWalkthroughDialog || showBatchExportDialog || showVersionHistorySheet ||
        showFileInfoSheet

    BackHandler(
        enabled = state.document != null || hasOpenSheetOrDialog || activeMenu != ActiveFloatingMenu.NONE
    ) {
        when {
            activeMenu != ActiveFloatingMenu.NONE -> activeMenu = ActiveFloatingMenu.NONE
            showExportDialog -> showExportDialog = false
            showSettingsDialog -> showSettingsDialog = false
            showGuideDialog -> showGuideDialog = false
            showBridgeDialog != null -> showBridgeDialog = null
            showRegisterSheet -> showRegisterSheet = false
            showPinsSheet -> showPinsSheet = false
            editingPinId != null -> editingPinId = null
            showPageNavigator -> showPageNavigator = false
            showGisDialog -> showGisDialog = false
            showWalkthroughDialog -> showWalkthroughDialog = false
            showBatchExportDialog -> showBatchExportDialog = false
            showVersionHistorySheet -> showVersionHistorySheet = false
            showFileInfoSheet -> showFileInfoSheet = false
            state.isPresentationMode -> viewModel.setPresentationMode(false)
            state.toolMode != CanvasToolMode.PAN_ZOOM -> viewModel.selectToolMode(CanvasToolMode.PAN_ZOOM)
            state.document != null -> viewModel.closeDocument()
        }
    }

    // Presentation mode exit pill visibility with 3s auto-fade (Spec 4.4)
    var presentationPillVisible by remember { mutableStateOf(true) }
    var presentationTouchCounter by remember { mutableIntStateOf(0) }

    LaunchedEffect(state.isPresentationMode, presentationTouchCounter) {
        if (state.isPresentationMode) {
            presentationPillVisible = true
            delay(3000L)
            presentationPillVisible = false
        } else {
            presentationPillVisible = true
        }
    }

    // Close any open menu/panel when switching documents or entering presentation mode
    LaunchedEffect(state.document, state.isPresentationMode) {
        activeMenu = ActiveFloatingMenu.NONE
        if (state.document == null || state.isPresentationMode) {
            showFileInfoSheet = false
        }
    }

    // First-launch non-blocking QuickGuide (Spec 8)
    LaunchedEffect(state.settings.hasSeenQuickGuide, state.document, state.recentFiles.isEmpty()) {
        if (!firstLaunchGuideTriggered &&
            !state.settings.hasSeenQuickGuide &&
            state.document == null &&
            state.recentFiles.isEmpty()
        ) {
            firstLaunchGuideTriggered = true
            showGuideDialog = true
        }
    }

    // DvToast auto-dismiss (1.8s normal, 3.8s when Undo action is available)
    LaunchedEffect(state.statusMessage, state.toastHasUndoSketches) {
        if (state.statusMessage != null) {
            delay(if (state.toastHasUndoSketches) 3800L else 1800L)
            viewModel.clearStatusMessage()
        }
    }

    val isVisualDocument = state.document != null &&
        state.document !is LoadedDesignDocument.Idml &&
        state.document !is LoadedDesignDocument.Model3D
    val showPageNav = when (state.document) {
        null -> false
        is LoadedDesignDocument.Idml -> state.selectedSpreadIndex != null && state.totalPages > 1
        else -> state.totalPages > 1
    }
    val layerCount = when (val d = state.document) {
        is LoadedDesignDocument.Ai -> state.aiOrderedLayers.ifEmpty { d.document.layers }.size
        is LoadedDesignDocument.Psd -> state.psdOrderedLayers.ifEmpty { d.document.layers }.size
        is LoadedDesignDocument.Model3D -> d.document.parts.size
        else -> 0
    }
    val showToolBottomBar = isVisualDocument &&
        !state.isPresentationMode &&
        state.toolMode != CanvasToolMode.PAN_ZOOM &&
        !state.isToolBarHiddenByPanel

    val onCanvasSingleTap: () -> Unit = {
        if (activeMenu != ActiveFloatingMenu.NONE) {
            activeMenu = ActiveFloatingMenu.NONE
        }
        if (state.isPresentationMode) {
            presentationTouchCounter++
        }
    }

    val canvasReviewOverlay = remember(
        state.currentPageIndex,
        state.compareMode,
        state.compareOverlayAlpha,
        state.compareOffsetNormX,
        state.compareOffsetNormY,
        state.compareDiffBitmap,
        state.reviewBundle,
        state.geoLayer,
        state.showGeoOverlay
    ) {
        CanvasReviewOverlay(
            pageIndex = state.currentPageIndex,
            compareMode = state.compareMode,
            compareOverlayAlpha = state.compareOverlayAlpha,
            compareOffsetNormX = state.compareOffsetNormX,
            compareOffsetNormY = state.compareOffsetNormY,
            compareDiffBitmap = state.compareDiffBitmap,
            savedMeasurements = state.reviewBundle.measurements,
            takeoffMarkers = state.reviewBundle.takeoffMarkers,
            takeoffCategories = state.reviewBundle.takeoffCategories,
            issuePins = state.reviewBundle.issuePins,
            geoOverlayLayer = state.geoLayer,
            showGeoOverlay = state.showGeoOverlay
        )
    }

    val onTapOrPlacePin: (Float, Float, ReviewIssuePin?) -> Unit = { nx, ny, existing ->
        if (existing != null) {
            editingPinId = existing.id
            showPinsSheet = true
        } else {
            val created = viewModel.createIssuePin(nx, ny)
            editingPinId = created.id
            showPinsSheet = true
        }
    }

    val rootFocusRequester = remember { FocusRequester() }
    val anyModalOpen = showExportDialog || showSettingsDialog || showGuideDialog ||
        showBridgeDialog != null || showRegisterSheet || showPinsSheet ||
        showPageNavigator || showGisDialog || showWalkthroughDialog ||
        showBatchExportDialog || showVersionHistorySheet || showFileInfoSheet ||
        state.errorMessage != null

    LaunchedEffect(state.document, anyModalOpen) {
        if (state.document != null && !anyModalOpen) {
            runCatching { rootFocusRequester.requestFocus() }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvasBackground)
            .focusRequester(rootFocusRequester)
            .focusable()
            .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                if (anyModalOpen) return@onPreviewKeyEvent false
                val nativeCode = keyEvent.nativeKeyEvent.keyCode
                val action = resolveStudioShortcut(
                    keyCode = nativeCode,
                    isCtrlPressed = keyEvent.isCtrlPressed,
                    isShiftPressed = keyEvent.isShiftPressed,
                    isAltPressed = keyEvent.isAltPressed,
                    hasDocument = state.document != null,
                    isVisualDoc = isVisualDocument,
                    isPresentationMode = state.isPresentationMode
                ) ?: return@onPreviewKeyEvent false

                when (action) {
                    StudioShortcutAction.TOOL_PAN -> viewModel.selectToolMode(CanvasToolMode.PAN_ZOOM)
                    StudioShortcutAction.TOOL_ANNOTATE -> viewModel.selectToolMode(CanvasToolMode.ANNOTATE)
                    StudioShortcutAction.TOOL_MEASURE -> viewModel.selectToolMode(CanvasToolMode.MEASURE)
                    StudioShortcutAction.TOOL_EYEDROPPER -> viewModel.selectToolMode(CanvasToolMode.EYEDROPPER)
                    StudioShortcutAction.TOOL_COMPARE -> viewModel.selectToolMode(CanvasToolMode.COMPARE)
                    StudioShortcutAction.TOOL_REVIEW_PINS -> viewModel.selectToolMode(CanvasToolMode.REVIEW_PINS)
                    StudioShortcutAction.UNDO -> {
                        if (state.toolMode == CanvasToolMode.ANNOTATE) viewModel.undoAnnotation()
                        else viewModel.undoLayerChange()
                    }
                    StudioShortcutAction.REDO -> {
                        if (state.toolMode == CanvasToolMode.ANNOTATE) viewModel.redoAnnotation()
                        else viewModel.redoLayerChange()
                    }
                    StudioShortcutAction.TOGGLE_PANEL -> viewModel.toggleSidePanel()
                    StudioShortcutAction.TOGGLE_GRID -> viewModel.toggleGrid()
                    StudioShortcutAction.TOGGLE_PRESENTATION -> viewModel.setPresentationMode(!state.isPresentationMode)
                    StudioShortcutAction.FIT_TO_SCREEN -> viewModel.resetZoom()
                    StudioShortcutAction.PREV_PAGE -> {
                        if (state.currentPageIndex > 0) viewModel.selectPage(state.currentPageIndex - 1)
                    }
                    StudioShortcutAction.NEXT_PAGE -> {
                        if (state.currentPageIndex < state.totalPages - 1) viewModel.selectPage(state.currentPageIndex + 1)
                    }
                    StudioShortcutAction.OPEN_VERSION_HISTORY -> showVersionHistorySheet = true
                    StudioShortcutAction.OPEN_GUIDE -> showGuideDialog = true
                    StudioShortcutAction.ESCAPE -> {
                        when {
                            state.isPresentationMode -> viewModel.setPresentationMode(false)
                            activeMenu != ActiveFloatingMenu.NONE -> activeMenu = ActiveFloatingMenu.NONE
                            state.toolMode != CanvasToolMode.PAN_ZOOM -> viewModel.selectToolMode(CanvasToolMode.PAN_ZOOM)
                        }
                    }
                }
                true
            }
    ) {
        // ---- Base Layer: HomeScreen OR Full-Bleed Edge-to-Edge Document Canvas ----
        AnimatedContent(
            targetState = state.document,
            contentKey = { doc -> doc?.let { "${it.format.name}_${it.fileName}" } ?: "home" },
            transitionSpec = {
                (fadeIn(motion.enterTween()) + scaleIn(initialScale = 0.975f, animationSpec = motion.crispSpring())) togetherWith
                    (fadeOut(motion.exitTween()) + scaleOut(targetScale = 0.985f, animationSpec = motion.exitTween()))
            },
            label = "screenTransition",
            modifier = Modifier.fillMaxSize()
        ) { targetDoc ->
            when (targetDoc) {
                null -> {
                    HomeScreen(
                        recentFiles = state.recentFiles,
                        thumbnailRevision = state.thumbnailRevision,
                        currentLanguage = state.settings.language,
                        themeMode = state.settings.themeMode,
                        loadThumbnail = viewModel::loadThumbnailBitmap,
                        onOpenFile = onRequestOpenFile,
                        onOpenRecent = { entry -> onOpenRecentUri(Uri.parse(entry.uriString)) },
                        onTogglePinRecent = viewModel::togglePinRecent,
                        onRemoveRecent = viewModel::removeRecent,
                        onClearRecents = viewModel::clearRecentFiles,
                        onToggleTheme = viewModel::toggleThemeMode,
                        onSelectLanguage = viewModel::setLanguage,
                        onOpenSettings = { showSettingsDialog = true },
                        onOpenGuide = { showGuideDialog = true },
                        onOpenInteractiveTour = { showWalkthroughDialog = true },
                        onOpenBatchExport = { showBatchExportDialog = true },
                        showBridgeSync = state.settings.enableDesktopBridge,
                        onOpenBridgeSync = { showBridgeDialog = com.designviewer.app.ui.components.BridgeDialogTab.SYNC },
                        workspaces = state.workspaces,
                        onCreateWorkspace = viewModel::createWorkspace,
                        onDeleteWorkspace = viewModel::deleteWorkspace,
                        onAttachRecentToWorkspace = { wsId, entry ->
                            viewModel.attachRecentToWorkspace(context, wsId, entry)
                        },
                        onOpenWorkspaceDoc = { ref ->
                            if (ref.uriString.isNotBlank()) onOpenRecentUri(Uri.parse(ref.uriString))
                        },
                        onExportWorkspaceZip = onRequestExportWorkspaceZip,
                        onImportWorkspaceZip = onRequestImportWorkspaceZip,
                        onRelinkDocument = onRequestRelinkDoc
                    )
                }

                is LoadedDesignDocument.Psd -> {
                    PsdViewerPane(
                        document = targetDoc.document,
                        orderedLayers = state.psdOrderedLayers,
                        renderedBitmap = state.psdRenderedBitmap,
                        visibleLayerIds = state.psdVisibleLayerIds,
                        dimmedLayerIds = state.psdDimmedLayerIds,
                        layerOpacities = state.psdLayerOpacities,
                        useMergedPreview = state.psdUseMergedPreview,
                        canUndoLayers = state.canUndoLayers,
                        canRedoLayers = state.canRedoLayers,
                        isSoloActive = state.isSoloActive,
                        presets = state.layerPresets,
                        zoomScale = state.zoomScale,
                        zoomResetCounter = state.zoomResetCounter,
                        isSidePanelOpen = state.isSidePanelOpen && !state.isPresentationMode,
                        toolRailOnRight = state.settings.toolRailOnRight,
                        backdrop = state.settings.backdrop,
                        showGrid = state.settings.showGrid,
                        showRulers = state.settings.showRulers,
                        toolMode = state.toolMode,
                        palmRejection = state.settings.palmRejection,
                        annotations = state.annotations,
                        showAnnotations = state.showAnnotations,
                        activeColorArgb = state.activeColorArgb,
                        activeStrokeNorm = state.activeStrokeNorm,
                        activeAnnotationTool = state.activeAnnotationTool,
                        isEraser = state.isEraser,
                        measureMode = state.measureMode,
                        measureLine = state.measureLine,
                        measurePoints = state.measurePoints,
                        measureUnit = state.measureUnit,
                        language = state.settings.language,
                        calibration = state.calibration,
                        detectedScaleBar = state.detectedScaleBar,
                        compareBeforeBitmap = state.compareBeforeBitmap,
                        compareSplit = state.compareSplit,
                        reviewOverlay = canvasReviewOverlay,
                        sampledColor = state.sampledColor,
                        sampledPointNorm = state.sampledPointNorm,
                        onZoomScaleChanged = viewModel::setZoomScale,
                        onAddAnnotationStroke = viewModel::addAnnotationStroke,
                        onEraseAt = viewModel::eraseAnnotationsNear,
                        onUpdateMeasureLine = viewModel::updateMeasureLine,
                        onAddMeasurePoint = viewModel::addMeasurePoint,
                        onMoveMeasurePoint = viewModel::moveMeasurePoint,
                        onAddTakeoffMarker = viewModel::addTakeoffMarker,
                        onTapOrPlacePin = onTapOrPlacePin,
                        onEyedropperSample = { nx, ny ->
                            viewModel.sampleColorAt(nx, ny)
                            viewModel.sampleGeoCoordinate(nx, ny)
                        },
                        onCompareSplitChanged = viewModel::setCompareSplit,
                        onSingleTapCanvas = onCanvasSingleTap,
                        onToggleLayer = viewModel::togglePsdLayer,
                        onToggleLayerGroup = viewModel::togglePsdLayerGroup,
                        onSetAllLayers = viewModel::setAllPsdLayers,
                        onSoloLayers = viewModel::soloPsdLayers,
                        onExitSolo = viewModel::exitSolo,
                        onMoveLayerBlock = { src, dst, after -> viewModel.movePsdLayerBlock(src, dst, after) },
                        onMoveLayerIntoGroup = viewModel::movePsdLayerIntoGroup,
                        onSetLayerOpacity = viewModel::setPsdLayerOpacity,
                        onInvertLayers = viewModel::invertVisibleLayers,
                        onResetLayers = viewModel::resetLayersToDefault,
                        onUndoLayers = viewModel::undoLayerChange,
                        onRedoLayers = viewModel::redoLayerChange,
                        onToggleMergedPreview = viewModel::togglePsdMergedPreview,
                        onSavePreset = viewModel::saveLayerPreset,
                        onApplyPreset = viewModel::applyLayerPreset,
                        onDeletePreset = viewModel::deleteLayerPreset
                    )
                }

                is LoadedDesignDocument.Ai -> {
                    AiViewerPane(
                        document = targetDoc.document,
                        orderedLayers = state.aiOrderedLayers,
                        currentBitmap = state.aiCurrentBitmap,
                        currentPageIndex = state.currentPageIndex,
                        visibleLayerIds = state.aiVisibleLayerIds,
                        isRendering = state.isAiRendering,
                        canUndoLayers = state.canUndoLayers,
                        canRedoLayers = state.canRedoLayers,
                        isSoloActive = state.isSoloActive,
                        presets = state.layerPresets,
                        zoomScale = state.zoomScale,
                        zoomResetCounter = state.zoomResetCounter,
                        isSidePanelOpen = state.isSidePanelOpen && !state.isPresentationMode,
                        toolRailOnRight = state.settings.toolRailOnRight,
                        backdrop = state.settings.backdrop,
                        showGrid = state.settings.showGrid,
                        showRulers = state.settings.showRulers,
                        toolMode = state.toolMode,
                        palmRejection = state.settings.palmRejection,
                        annotations = state.annotations,
                        showAnnotations = state.showAnnotations,
                        activeColorArgb = state.activeColorArgb,
                        activeStrokeNorm = state.activeStrokeNorm,
                        activeAnnotationTool = state.activeAnnotationTool,
                        isEraser = state.isEraser,
                        measureMode = state.measureMode,
                        measureLine = state.measureLine,
                        measurePoints = state.measurePoints,
                        measureUnit = state.measureUnit,
                        language = state.settings.language,
                        calibration = state.calibration,
                        detectedScaleBar = state.detectedScaleBar,
                        compareBeforeBitmap = state.compareBeforeBitmap,
                        compareSplit = state.compareSplit,
                        reviewOverlay = canvasReviewOverlay,
                        sampledColor = state.sampledColor,
                        sampledPointNorm = state.sampledPointNorm,
                        highResRegion = state.highResRegion,
                        onZoomScaleChanged = viewModel::setZoomScale,
                        onAddAnnotationStroke = viewModel::addAnnotationStroke,
                        onEraseAt = viewModel::eraseAnnotationsNear,
                        onUpdateMeasureLine = viewModel::updateMeasureLine,
                        onAddMeasurePoint = viewModel::addMeasurePoint,
                        onMoveMeasurePoint = viewModel::moveMeasurePoint,
                        onAddTakeoffMarker = viewModel::addTakeoffMarker,
                        onTapOrPlacePin = onTapOrPlacePin,
                        onEyedropperSample = { nx, ny ->
                            viewModel.sampleColorAt(nx, ny)
                            viewModel.sampleGeoCoordinate(nx, ny)
                        },
                        onCompareSplitChanged = viewModel::setCompareSplit,
                        onSingleTapCanvas = onCanvasSingleTap,
                        onViewportSettled = viewModel::onViewportSettled,
                        onSelectArtboard = viewModel::selectPage,
                        onToggleLayer = viewModel::toggleAiLayer,
                        onSetAllLayers = viewModel::setAllAiLayers,
                        onToggleLayerGroup = viewModel::toggleAiLayerGroup,
                        onSoloLayers = viewModel::soloAiLayers,
                        onExitSolo = viewModel::exitSolo,
                        onMoveLayerBlock = { src, dst, after -> viewModel.moveAiLayerBlock(src, dst, after) },
                        onMoveLayerIntoGroup = viewModel::moveAiLayerIntoGroup,
                        onInvertLayers = viewModel::invertVisibleLayers,
                        onResetLayers = viewModel::resetLayersToDefault,
                        onUndoLayers = viewModel::undoLayerChange,
                        onRedoLayers = viewModel::redoLayerChange,
                        onSavePreset = viewModel::saveLayerPreset,
                        onApplyPreset = viewModel::applyLayerPreset,
                        onDeletePreset = viewModel::deleteLayerPreset
                    )
                }

                is LoadedDesignDocument.Indd -> {
                    InddViewerPane(
                        document = targetDoc.document,
                        previewBitmap = state.inddPreviewBitmap,
                        currentPageIndex = state.currentPageIndex,
                        onSelectPage = viewModel::selectPage,
                        onCopyInfoToast = { msg -> viewModel.showTransientToast(msg) },
                        zoomScale = state.zoomScale,
                        zoomResetCounter = state.zoomResetCounter,
                        isSidePanelOpen = state.isSidePanelOpen && !state.isPresentationMode,
                        backdrop = state.settings.backdrop,
                        showGrid = state.settings.showGrid,
                        showRulers = state.settings.showRulers,
                        toolMode = state.toolMode,
                        palmRejection = state.settings.palmRejection,
                        annotations = state.annotations,
                        showAnnotations = state.showAnnotations,
                        activeColorArgb = state.activeColorArgb,
                        activeStrokeNorm = state.activeStrokeNorm,
                        activeAnnotationTool = state.activeAnnotationTool,
                        isEraser = state.isEraser,
                        measureMode = state.measureMode,
                        measureLine = state.measureLine,
                        measurePoints = state.measurePoints,
                        measureUnit = state.measureUnit,
                        language = state.settings.language,
                        calibration = state.calibration,
                        detectedScaleBar = state.detectedScaleBar,
                        compareBeforeBitmap = state.compareBeforeBitmap,
                        compareSplit = state.compareSplit,
                        reviewOverlay = canvasReviewOverlay,
                        sampledColor = state.sampledColor,
                        sampledPointNorm = state.sampledPointNorm,
                        onZoomScaleChanged = viewModel::setZoomScale,
                        onAddAnnotationStroke = viewModel::addAnnotationStroke,
                        onEraseAt = viewModel::eraseAnnotationsNear,
                        onUpdateMeasureLine = viewModel::updateMeasureLine,
                        onAddMeasurePoint = viewModel::addMeasurePoint,
                        onMoveMeasurePoint = viewModel::moveMeasurePoint,
                        onAddTakeoffMarker = viewModel::addTakeoffMarker,
                        onTapOrPlacePin = onTapOrPlacePin,
                        onEyedropperSample = { nx, ny ->
                            viewModel.sampleColorAt(nx, ny)
                            viewModel.sampleGeoCoordinate(nx, ny)
                        },
                        onCompareSplitChanged = viewModel::setCompareSplit,
                        onSingleTapCanvas = onCanvasSingleTap
                    )
                }

                is LoadedDesignDocument.Idml -> {
                    IdmlViewerPane(
                        document = targetDoc.document,
                        selectedSpreadIndex = state.selectedSpreadIndex,
                        isSidePanelOpen = state.isSidePanelOpen && !state.isPresentationMode,
                        onSelectSpread = viewModel::selectIdmlSpread,
                        onCopiedNotice = viewModel::notifyStatus
                    )
                }

                is LoadedDesignDocument.Svg, is LoadedDesignDocument.Tiff, is LoadedDesignDocument.Jpeg -> {
                    SimpleImageViewerPane(
                        document = targetDoc,
                        renderedBitmap = state.simpleImageBitmap,
                        zoomScale = state.zoomScale,
                        zoomResetCounter = state.zoomResetCounter,
                        isSidePanelOpen = state.isSidePanelOpen && !state.isPresentationMode,
                        backdrop = state.settings.backdrop,
                        showGrid = state.settings.showGrid,
                        showRulers = state.settings.showRulers,
                        toolMode = state.toolMode,
                        palmRejection = state.settings.palmRejection,
                        annotations = state.annotations,
                        showAnnotations = state.showAnnotations,
                        activeColorArgb = state.activeColorArgb,
                        activeStrokeNorm = state.activeStrokeNorm,
                        activeAnnotationTool = state.activeAnnotationTool,
                        isEraser = state.isEraser,
                        measureMode = state.measureMode,
                        measureLine = state.measureLine,
                        measurePoints = state.measurePoints,
                        measureUnit = state.measureUnit,
                        language = state.settings.language,
                        calibration = state.calibration,
                        detectedScaleBar = state.detectedScaleBar,
                        compareBeforeBitmap = state.compareBeforeBitmap,
                        compareSplit = state.compareSplit,
                        reviewOverlay = canvasReviewOverlay,
                        sampledColor = state.sampledColor,
                        sampledPointNorm = state.sampledPointNorm,
                        onZoomScaleChanged = viewModel::setZoomScale,
                        onAddAnnotationStroke = viewModel::addAnnotationStroke,
                        onEraseAt = viewModel::eraseAnnotationsNear,
                        onUpdateMeasureLine = viewModel::updateMeasureLine,
                        onAddMeasurePoint = viewModel::addMeasurePoint,
                        onMoveMeasurePoint = viewModel::moveMeasurePoint,
                        onAddTakeoffMarker = viewModel::addTakeoffMarker,
                        onTapOrPlacePin = onTapOrPlacePin,
                        onEyedropperSample = { nx, ny ->
                            viewModel.sampleColorAt(nx, ny)
                            viewModel.sampleGeoCoordinate(nx, ny)
                        },
                        onCompareSplitChanged = viewModel::setCompareSplit,
                        onSingleTapCanvas = onCanvasSingleTap
                    )
                }

                is LoadedDesignDocument.Model3D -> {
                    Model3DViewerPane(
                        document = targetDoc.document,
                        visiblePartIds = state.model3dVisiblePartIds,
                        previewBitmap = state.model3dPreviewBitmap,
                        isSidePanelOpen = state.isSidePanelOpen && !state.isPresentationMode,
                        toolRailOnRight = state.settings.toolRailOnRight,
                        isPresentationMode = state.isPresentationMode,
                        backdrop = state.settings.backdrop,
                        showGrid = state.settings.showGrid,
                        isSoloActive = state.model3dSoloActive,
                        savedViewpoints = state.reviewBundle.viewpoints,
                        onToggleGrid = viewModel::toggleGrid,
                        onTogglePart = viewModel::toggleModel3dPart,
                        onTogglePartGroup = viewModel::toggleModel3dPartGroup,
                        onSoloParts = viewModel::soloModel3dParts,
                        onClearSolo = viewModel::clearModel3dSolo,
                        onSetAllParts = viewModel::setAllModel3dParts,
                        onApplyVisibleParts = viewModel::applyModel3dVisibleParts,
                        onSaveViewpoint = viewModel::saveModel3dViewpoint,
                        onDeleteViewpoint = viewModel::deleteModel3dViewpoint,
                        onOpenFileInfo = {
                            activeMenu = ActiveFloatingMenu.NONE
                            showFileInfoSheet = true
                        },
                        onOpenBridgeSetup = { showBridgeDialog = com.designviewer.app.ui.components.BridgeDialogTab.SETUP },
                        onSingleTapCanvas = onCanvasSingleTap
                    )
                }
            }
        }

        // ---- Floating Top-Left FilePill (4.2) ----
        AnimatedVisibility(
            visible = state.document != null && !state.isPresentationMode,
            enter = fadeIn(motion.enterTween()) + slideInVertically(motion.crispSpring()) { -it / 2 },
            exit = fadeOut(motion.exitTween()) + slideOutVertically(motion.exitTween()) { -it / 2 },
            modifier = Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .padding(start = DvSpacing.edgeMargin, top = 14.dp)
        ) {
            state.document?.let { doc ->
                FilePill(
                    document = doc,
                    currentPageIndex = state.currentPageIndex,
                    totalPages = state.totalPages,
                    layerCount = layerCount,
                    showPageNav = showPageNav,
                    onGoHome = {
                        activeMenu = ActiveFloatingMenu.NONE
                        viewModel.closeDocument()
                    },
                    onPreviousPage = viewModel::previousPage,
                    onNextPage = viewModel::nextPage,
                    onOpenPageNavigator = if (showPageNav) { { showPageNavigator = true } } else null,
                    onOpenFileInfo = {
                        activeMenu = ActiveFloatingMenu.NONE
                        showFileInfoSheet = true
                    }
                )
            }
        }

        // ---- Floating Top-Right ActionPill (4.2) ----
        AnimatedVisibility(
            visible = state.document != null && !state.isPresentationMode,
            enter = fadeIn(motion.enterTween()) + slideInVertically(motion.crispSpring()) { -it / 2 },
            exit = fadeOut(motion.exitTween()) + slideOutVertically(motion.exitTween()) { -it / 2 },
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(end = DvSpacing.edgeMargin, top = 14.dp)
        ) {
            ActionPill(
                isSidePanelOpen = state.isSidePanelOpen,
                canExport = state.canExportPng,
                themeMode = state.settings.themeMode,
                activeMenu = activeMenu,
                onSetActiveMenu = { activeMenu = it },
                onToggleSidePanel = viewModel::toggleSidePanel,
                isAssistantOpen = false,
                onToggleAssistant = null,
                onOpenFile = onRequestOpenFile,
                onSaveToFile = {
                    val fileName = state.document?.fileName ?: "document.pdf"
                    viewModel.saveCurrentDocumentInPlace(
                        context = context,
                        onNeedsCreateDocumentFallback = {
                            onRequestSavePdfCopy(
                                com.designviewer.app.android.DocumentSaver.suggestedPdfCopyName(fileName)
                            )
                        }
                    )
                },
                onSaveCopyAs = {
                    val fileName = state.document?.fileName ?: "document.pdf"
                    onRequestSavePdfCopy(
                        com.designviewer.app.android.DocumentSaver.suggestedPdfCopyName(fileName)
                    )
                },
                onExportPng = {
                    viewModel.exportCurrentView(
                        context = context,
                        format = ExportFormat.PNG,
                        scale = ExportScale.PRINT_2X,
                        includeAnnotations = state.showAnnotations
                    )
                },
                onExportJpg = {
                    viewModel.exportCurrentView(
                        context = context,
                        format = ExportFormat.JPEG,
                        scale = ExportScale.PRINT_2X,
                        includeAnnotations = state.showAnnotations
                    )
                },
                onExportPdf = {
                    viewModel.exportCurrentViewAsPdf(
                        context = context,
                        includeAnnotations = state.showAnnotations
                    )
                },
                onOpenExportOptions = { showExportDialog = true },
                onShareQuick = {
                    viewModel.shareCurrentView(
                        context = context,
                        format = ExportFormat.PNG,
                        scale = ExportScale.PRINT_2X,
                        includeAnnotations = state.showAnnotations
                    )
                },
                onToggleTheme = viewModel::toggleThemeMode,
                onEnterPresentation = { viewModel.setPresentationMode(true) },
                onOpenGuide = { showGuideDialog = true },
                onOpenSettings = { showSettingsDialog = true },
                onOpenGisContext = { showGisDialog = true },
                onOpenVersionHistory = if (state.document != null) ({ showVersionHistorySheet = true }) else null
            )
        }

        // ---- Floating ToolRail (mirrored Left/Right per setting; hidden while ZoomMenu is open) ----
        val toolRailOnRight = state.settings.toolRailOnRight
        AnimatedVisibility(
            visible = isVisualDocument && !state.isPresentationMode && activeMenu != ActiveFloatingMenu.ZOOM,
            enter = fadeIn(motion.enterTween()) + slideInHorizontally(motion.crispSpring()) { if (toolRailOnRight) it / 2 else -it / 2 },
            exit = fadeOut(motion.exitTween()) + slideOutHorizontally(motion.exitTween()) { if (toolRailOnRight) it / 2 else -it / 2 },
            modifier = Modifier
                .align(if (toolRailOnRight) Alignment.CenterEnd else Alignment.CenterStart)
                .padding(
                    start = if (toolRailOnRight) 0.dp else DvSpacing.edgeMargin,
                    end = if (toolRailOnRight) DvSpacing.edgeMargin else 0.dp
                )
        ) {
            ToolRail(
                activeTool = state.toolMode,
                onRightSide = toolRailOnRight,
                onSelectTool = { mode ->
                    activeMenu = ActiveFloatingMenu.NONE
                    viewModel.selectToolMode(mode)
                }
            )
        }

        // ---- Floating Bottom-Left ZoomPill & ZoomMenu (auto-hidden when tool bottom bar is active) ----
        @OptIn(ExperimentalLayoutApi::class)
        val safeBottomInsets = Modifier.windowInsetsPadding(
            WindowInsets.navigationBarsIgnoringVisibility.union(WindowInsets.displayCutout)
        )

        AnimatedVisibility(
            visible = isVisualDocument && !state.isPresentationMode && !showToolBottomBar,
            enter = fadeIn(motion.enterTween()) + slideInVertically(motion.crispSpring()) { it / 2 },
            exit = fadeOut(motion.exitTween()) + slideOutVertically(motion.exitTween()) { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomStart)
                .then(safeBottomInsets)
                .padding(start = DvSpacing.edgeMargin, bottom = 28.dp)
        ) {
            ZoomPillAndMenu(
                zoomScale = state.zoomScale,
                showGrid = state.settings.showGrid,
                showRulers = state.settings.showRulers,
                backdrop = state.settings.backdrop,
                backdropFollowsTheme = state.settings.backdropFollowsTheme,
                isMenuOpen = activeMenu == ActiveFloatingMenu.ZOOM,
                onSetMenuOpen = { open ->
                    activeMenu = if (open) ActiveFloatingMenu.ZOOM else ActiveFloatingMenu.NONE
                },
                onResetZoom = viewModel::resetZoom,
                onSelectZoomScale = viewModel::setZoomScale,
                onToggleGrid = viewModel::toggleGrid,
                onToggleRulers = viewModel::toggleRulers,
                onSelectBackdrop = viewModel::setBackdrop,
                onToggleBackdropFollowsTheme = viewModel::setBackdropFollowsTheme,
                onEnterPresentation = { viewModel.setPresentationMode(true) }
            )
        }

        // ---- Floating Bottom-Center Per-Tool Bar (safe clearance above One UI taskbar) ----
        AnimatedVisibility(
            visible = showToolBottomBar,
            enter = fadeIn(motion.enterTween()) + slideInVertically(motion.crispSpring()) { it / 2 },
            exit = fadeOut(motion.exitTween()) + slideOutVertically(motion.exitTween()) { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .then(safeBottomInsets)
                .padding(start = DvSpacing.edgeMargin, end = DvSpacing.edgeMargin, bottom = 28.dp)
        ) {
            StilleToolBottomBar(
                toolMode = state.toolMode,
                language = state.settings.language,
                activeColorArgb = state.activeColorArgb,
                activeStrokeNorm = state.activeStrokeNorm,
                activeAnnotationTool = state.activeAnnotationTool,
                isEraser = state.isEraser,
                showAnnotations = state.showAnnotations,
                hasAnnotations = state.annotations.isNotEmpty(),
                canUndoAnnotations = state.canUndoAnnotations,
                canRedoAnnotations = state.canRedoAnnotations,
                onSelectColor = viewModel::setActiveStrokeColor,
                onSelectStrokeNorm = viewModel::setActiveStrokeWidthNorm,
                onSelectAnnotationTool = viewModel::setAnnotationTool,
                onToggleEraser = viewModel::toggleEraser,
                onUndoAnnotation = viewModel::undoAnnotation,
                onRedoAnnotation = viewModel::redoAnnotation,
                onClearAnnotations = viewModel::clearAnnotations,
                onToggleShowAnnotations = viewModel::toggleShowAnnotations,
                measureMode = state.measureMode,
                measureLine = state.measureLine,
                measurePoints = state.measurePoints,
                measureUnit = state.measureUnit,
                calibration = state.calibration,
                detectedScaleBar = state.detectedScaleBar,
                isDetectingScale = state.isDetectingScale,
                pageWidthPt = state.currentPageWidthPt,
                canvasAspectRatio = state.canvasAspectRatio,
                onSelectMeasureMode = viewModel::setMeasureMode,
                onSelectMeasureUnit = viewModel::setMeasureUnit,
                onSetCalibration = viewModel::setCalibration,
                onApplyScaleRatio = viewModel::applyScaleRatio,
                onDetectScaleBar = viewModel::detectScaleBarOrRatio,
                onUndoMeasurePoint = viewModel::undoMeasurePoint,
                onClearMeasure = viewModel::clearMeasure,
                onSaveMeasurement = {
                    viewModel.saveCurrentMeasurement("M${state.reviewBundle.measurements.size + 1}")
                },
                onOpenRegister = { showRegisterSheet = true },
                takeoffCategories = state.reviewBundle.takeoffCategories,
                activeTakeoffCategoryId = state.activeTakeoffCategoryId,
                onSelectTakeoffCategory = viewModel::selectTakeoffCategory,
                onUndoTakeoffMarker = viewModel::undoLastTakeoffMarker,
                sampledColor = state.sampledColor,
                onCopyValue = { value ->
                    clipboard.setText(AnnotatedString(value))
                },
                compareSplit = state.compareSplit,
                compareMode = state.compareMode,
                hasRevisionB = state.revisionBBitmap != null,
                compareOverlayAlpha = state.compareOverlayAlpha,
                onCompareSplitChanged = viewModel::setCompareSplit,
                onSnapshotCompareBefore = viewModel::snapshotCompareBefore,
                onSelectCompareMode = viewModel::setCompareMode,
                onCompareOverlayAlphaChanged = viewModel::setCompareOverlayAlpha,
                onNudgeCompareOffset = viewModel::nudgeCompareOffset,
                onResetCompareAlign = viewModel::resetCompareAlign,
                onOpenRevisionB = onRequestOpenRevisionB,
                pinsCount = state.reviewBundle.issuePins.size,
                onOpenPinsList = {
                    editingPinId = null
                    showPinsSheet = true
                },
                onExitTool = { viewModel.selectToolMode(CanvasToolMode.PAN_ZOOM) }
            )
        }

        // ---- Presentation Mode Bottom Tap-Wake Zone & Auto-Fading Exit Pill (4.4) ----
        if (state.isPresentationMode) {
            // Invisible bottom zone to wake the faded exit pill with a tap at the bottom
            if (!presentationPillVisible) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(92.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { presentationTouchCounter++ }
                        )
                )
            }

            AnimatedVisibility(
                visible = presentationPillVisible,
                enter = fadeIn(motion.enterTween()) + slideInVertically(motion.crispSpring()) { it / 3 },
                exit = fadeOut(tween(if (motion.reduced) 0 else 360)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .then(safeBottomInsets)
                    .padding(bottom = 28.dp)
            ) {
                DvFloatingSurface(
                    shape = DvShapes.full,
                    tint = colors.glass.copy(alpha = 0.76f),
                    elevation = DvElevation.floatPrimary,
                    modifier = Modifier
                        .height(48.dp)
                        .clip(DvShapes.full)
                        .clickable(role = Role.Button) { viewModel.setPresentationMode(false) }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 20.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.FullscreenExit,
                            contentDescription = strings.exitPresentation,
                            tint = colors.accent,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = strings.exitPresentation,
                            color = colors.text,
                            style = DvType.bodyMedium
                        )
                    }
                }
            }
        }

        // ---- Centered DvToast above Bottom Bar (Spec 3.10) ----
        AnimatedVisibility(
            visible = state.statusMessage != null,
            enter = fadeIn(motion.fastTween()) +
                scaleIn(motion.snappySpring(), initialScale = 0.95f) +
                slideInVertically(motion.snappySpring()) { it / 2 },
            exit = fadeOut(motion.exitTween()) + scaleOut(motion.exitTween(), targetScale = 0.96f),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .then(safeBottomInsets)
                .padding(bottom = if (showToolBottomBar) 104.dp else 28.dp)
        ) {
            state.statusMessage?.let { msg ->
                DvToast(
                    message = msg,
                    actionLabel = if (state.toastHasUndoSketches) strings.undo else null,
                    onAction = if (state.toastHasUndoSketches) {
                        {
                            viewModel.undoAnnotation()
                            viewModel.clearStatusMessage()
                        }
                    } else {
                        null
                    },
                    modifier = Modifier.testTag(DvTestTags.DV_TOAST)
                )
            }
        }

        // ---- Calm Borderless Loading Overlay ----
        AnimatedVisibility(
            visible = state.isLoading,
            enter = fadeIn(tween(motion.enterMs)),
            exit = fadeOut(tween(motion.exitMs))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.canvasBackground.copy(alpha = 0.74f))
                    .testTag(DvTestTags.STUDIO_LOADING_OVERLAY),
                contentAlignment = Alignment.Center
            ) {
                DvFloatingSurface(
                    shape = DvShapes.panel,
                    elevation = DvElevation.floatMenu
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(horizontal = 36.dp, vertical = 28.dp)
                    ) {
                        DesignViewerLogoMark(size = 50.dp)
                        Spacer(modifier = Modifier.height(16.dp))
                        CircularProgressIndicator(
                            color = colors.accent,
                            strokeWidth = 3.dp,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = strings.loadingDocument,
                            color = colors.text,
                            style = DvType.bodyMedium
                        )
                    }
                }
            }
        }
    }

    if (showExportDialog) {
        ExportDialog(
            hasAnnotations = state.annotations.isNotEmpty(),
            onDismiss = { showExportDialog = false },
            onSaveToPictures = { format, scale, incAnn ->
                viewModel.exportCurrentView(context, format, scale, incAnn)
            },
            onShare = { format, scale, incAnn ->
                viewModel.shareCurrentView(context, format, scale, incAnn)
            }
        )
    }

    if (showSettingsDialog) {
        SettingsDialog(
            settings = state.settings,
            diskCacheSizeBytes = state.diskCacheSizeBytes,
            onUpdateSettings = viewModel::updateSettings,
            onApplyProfile = viewModel::applyWorkspaceProfile,
            onSaveCustomProfile = viewModel::saveCurrentAsCustomProfile,
            onExportBackup = {
                onRequestExportBackup(com.designviewer.app.android.BackupManager.suggestedBackupName())
            },
            onRestoreBackup = onRequestRestoreBackup,
            onOpenInteractiveTour = {
                showSettingsDialog = false
                showWalkthroughDialog = true
            },
            onClearCache = viewModel::clearDiskCache,
            onOpenBridgeSetup = { showBridgeDialog = com.designviewer.app.ui.components.BridgeDialogTab.SETUP },
            onDismiss = { showSettingsDialog = false }
        )
    }

    if (showGuideDialog) {
        QuickGuideDialog(
            onOpenBridgeSetup = { showBridgeDialog = com.designviewer.app.ui.components.BridgeDialogTab.SETUP },
            onOpenInteractiveTour = { showWalkthroughDialog = true },
            onDismiss = {
                showGuideDialog = false
                if (!state.settings.hasSeenQuickGuide) {
                    viewModel.markQuickGuideSeen()
                }
            }
        )
    }

    showBridgeDialog?.let { startTab ->
        com.designviewer.app.ui.components.BridgeSyncDialog(
            initialTab = startTab,
            initialHostUrl = state.settings.bridgeHostUrl,
            initialPin = state.settings.bridgePin,
            isBridgeEnabled = state.settings.enableDesktopBridge,
            onSaveCredentials = { host, pin ->
                viewModel.updateSettings(
                    state.settings.copy(
                        enableDesktopBridge = true,
                        bridgeHostUrl = host,
                        bridgePin = pin
                    )
                )
            },
            onEnableBridge = {
                viewModel.updateSettings(state.settings.copy(enableDesktopBridge = true))
            },
            onOpenSyncedFile = { baseUrl, pin, fileName ->
                viewModel.openSyncedBridgeFile(context, baseUrl, pin, fileName)
            },
            onPullLiveArchicad3D = { baseUrl, pin, onDone ->
                viewModel.pullLiveArchicad3D(context, baseUrl, pin, onDone)
            },
            onDismiss = { showBridgeDialog = null }
        )
    }

    if (showRegisterSheet) {
        state.document?.let { doc ->
            QuantityRegisterSheet(
                documentName = doc.fileName,
                bundle = state.reviewBundle,
                onDeleteMeasurement = viewModel::deleteSavedMeasurement,
                onDeleteTakeoffMarker = viewModel::deleteTakeoffMarker,
                onJumpToPage = viewModel::selectPage,
                onExportCsv = { viewModel.exportReviewCsv(context) },
                onExportPdfReport = { viewModel.exportReviewPdf(context) },
                onExportGeoJson = { viewModel.exportReviewGeoJson(context) },
                onDismiss = { showRegisterSheet = false }
            )
        }
    }

    if (showPinsSheet) {
        ReviewPinsSheet(
            pins = state.reviewBundle.issuePins,
            selectedPinId = editingPinId,
            onSelectPin = { pin -> editingPinId = pin?.id },
            onSavePin = viewModel::saveIssuePin,
            onDeletePin = viewModel::deleteIssuePin,
            onAttachPhoto = { pinId -> onRequestAttachPinPhoto(pinId) },
            onCaptureGps = { pinId -> viewModel.capturePassiveGpsForPin(context, pinId) },
            onJumpToPage = viewModel::selectPage,
            onDismiss = { showPinsSheet = false }
        )
    }

    if (showPageNavigator && state.totalPages > 1) {
        PageNavigatorDialog(
            totalPages = state.totalPages,
            currentPageIndex = state.currentPageIndex,
            bundle = state.reviewBundle,
            loadPageThumbnail = viewModel::renderPageThumbnailForNavigator,
            onSelectPage = viewModel::selectPage,
            onToggleBookmark = viewModel::togglePageBookmark,
            onDismiss = { showPageNavigator = false }
        )
    }

    if (showGisDialog) {
        GisContextDialog(
            activeCrs = state.activeCrs,
            geoLayer = state.geoLayer,
            showGeoOverlay = state.showGeoOverlay,
            lastSampledLonLat = state.lastGeoLonLat,
            hasAffineTransform = state.geoAffineTransform != null,
            onSelectCrs = viewModel::setGeoCrs,
            onToggleOverlay = viewModel::toggleGeoOverlay,
            onImportGeoFile = onRequestImportGeo,
            onSetDefaultNlGeoref = viewModel::setDefaultNlGeoreference,
            onExportGeoJson = { viewModel.exportReviewGeoJson(context) },
            onDismiss = { showGisDialog = false }
        )
    }

    if (showWalkthroughDialog) {
        InteractiveWalkthroughDialog(
            onDismiss = { showWalkthroughDialog = false }
        )
    }

    if (showBatchExportDialog) {
        BatchExportDialog(
            recentFiles = state.recentFiles,
            onDismiss = { showBatchExportDialog = false }
        )
    }

    if (showFileInfoSheet) {
        val activeDoc = state.document
        val report = remember(
            activeDoc,
            state.settings.language,
            state.currentPageIndex,
            state.model3dVisiblePartIds,
            state.model3dSoloActive,
            state.aiVisibleLayerIds,
            state.psdVisibleLayerIds,
            state.psdDimmedLayerIds,
            state.calibration,
            state.annotations.size,
            state.reviewBundle,
            state.versionSnapshots.size
        ) {
            viewModel.buildFileInspectorReport()
        }
        if (activeDoc != null && report != null) {
            FileInspectorSheet(
                report = report,
                formatColor = formatBadgeColor(activeDoc.format),
                onCopyReport = { mdText ->
                    clipboard.setText(AnnotatedString(mdText))
                    viewModel.notifyStatus(strings.fileInfoCopiedToast)
                },
                onDismiss = { showFileInfoSheet = false }
            )
        }
    }

    if (showVersionHistorySheet) {
        state.document?.let { doc ->
            VersionHistorySheet(
                documentName = doc.fileName,
                snapshots = state.versionSnapshots,
                onSaveSnapshot = { label -> viewModel.saveVersionSnapshot(context, label) },
                onRestoreSnapshot = { snapshot -> viewModel.restoreVersionSnapshot(context, snapshot) },
                onDeleteSnapshot = viewModel::deleteVersionSnapshot,
                onDismiss = { showVersionHistorySheet = false }
            )
        }
    }

    state.errorMessage?.let { error ->
        Dialog(
            onDismissRequest = viewModel::clearError,
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            DvAnimatedDialogSurface(
                modifier = Modifier
                    .widthIn(min = 320.dp, max = 440.dp)
                    .testTag(DvTestTags.STUDIO_ERROR_DIALOG)
            ) {
                Column(modifier = Modifier.padding(24.dp)) {
                    Text(
                        text = strings.unableToOpen,
                        color = colors.text,
                        style = DvType.title
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = error,
                        color = colors.text2,
                        style = DvType.body
                    )
                    Spacer(modifier = Modifier.height(20.dp))
                    Box(
                        contentAlignment = Alignment.CenterEnd,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        DvTextButton(
                            text = strings.ok,
                            primary = true,
                            onClick = viewModel::clearError,
                            modifier = Modifier.testTag(DvTestTags.STUDIO_ERROR_OK_BTN)
                        )
                    }
                }
            }
        }
    }
}
