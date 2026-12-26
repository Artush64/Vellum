package com.designviewer.app.ui

import android.content.ComponentCallbacks2
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.SystemClock
import android.provider.OpenableColumns
import android.util.LruCache
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.designviewer.app.android.AiPdfRenderer
import com.designviewer.app.android.AnnotationStore
import com.designviewer.app.android.AppPreferences
import com.designviewer.app.android.BitmapConverter
import com.designviewer.app.android.DiskRenderCache
import com.designviewer.app.android.DocumentIdentity
import com.designviewer.app.android.DocumentLoader
import com.designviewer.app.android.ExportFormat
import com.designviewer.app.android.ExportScale
import com.designviewer.app.android.JpegImageDecoder
import com.designviewer.app.android.LayerPreset
import com.designviewer.app.android.PngExporter
import com.designviewer.app.android.ProjectDataStore
import com.designviewer.app.android.ProjectWorkspace
import com.designviewer.app.android.ProjectWorkspaceStore
import com.designviewer.app.android.RecentFileEntry
import com.designviewer.app.android.ReviewPackageExporter
import com.designviewer.app.android.ReviewReportExporter
import com.designviewer.app.android.SvgAndroidRenderer
import com.designviewer.app.android.ThumbnailStore
import com.designviewer.app.android.VersionHistoryStore
import com.designviewer.app.android.DocumentVersionSnapshot
import com.designviewer.app.android.BackupManager
import com.designviewer.app.android.WorkspaceDocumentRef
import com.designviewer.app.model.WorkspaceProfile
import com.designviewer.app.model.applyWorkspaceProfile
import com.designviewer.app.model.AffineGeoTransform
import com.designviewer.app.model.CompareMode
import com.designviewer.app.model.DocumentReviewBundle
import com.designviewer.app.model.GeoControlPoint
import com.designviewer.app.model.GeoCrs
import com.designviewer.app.model.GeoReferenceMath
import com.designviewer.app.model.Model3DViewpoint
import com.designviewer.app.model.PageBookmark
import com.designviewer.app.model.ReviewIssuePin
import com.designviewer.app.model.SavedMeasurement
import com.designviewer.app.model.TakeoffMarker
import com.designviewer.app.parser.GeoOverlayLayer
import com.designviewer.app.parser.GeoOverlayParser
import com.designviewer.app.model.AiDocument
import com.designviewer.app.model.AiAssistantProvider
import com.designviewer.app.model.AiLayer
import com.designviewer.app.model.AnnotationStroke
import com.designviewer.app.model.AnnotationToolType
import com.designviewer.app.model.AppLanguage
import com.designviewer.app.model.AppSettings
import com.designviewer.app.model.AppThemeMode
import com.designviewer.app.model.AssistantAction
import com.designviewer.app.model.AssistantMessage
import com.designviewer.app.model.CanvasBackdrop
import com.designviewer.app.model.CanvasToolMode
import com.designviewer.app.model.ColorSample
import com.designviewer.app.model.DetectedScaleBar
import com.designviewer.app.model.FileInspectorReport
import com.designviewer.app.model.LayerHierarchyOps
import com.designviewer.app.model.LoadedDesignDocument
import com.designviewer.app.model.MeasureLine
import com.designviewer.app.model.MeasureMode
import com.designviewer.app.model.MeasureShape
import com.designviewer.app.model.MeasureUnit
import com.designviewer.app.model.Model3DGrouping
import com.designviewer.app.model.ProjectAssistantEngine
import com.designviewer.app.model.ProjectContextSnapshot
import com.designviewer.app.model.ProjectIntelligenceBuilder
import com.designviewer.app.model.PsdLayer
import com.designviewer.app.model.ScaleCalibration
import com.designviewer.app.model.ScaleDetector
import com.designviewer.app.model.ToolMath
import com.designviewer.app.parser.AiPdfLayerPatcher
import com.designviewer.app.ui.i18n.stringsFor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

data class ViewerUiState(
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val statusMessage: String? = null,
    val document: LoadedDesignDocument? = null,
    val currentPageIndex: Int = 0,
    val totalPages: Int = 1,
    val isSidePanelOpen: Boolean = false,
    val isPresentationMode: Boolean = false,
    val zoomScale: Float = 1f,
    val zoomResetCounter: Int = 0,
    // Settings, recents & presets
    val settings: AppSettings = AppSettings(),
    val recentFiles: List<RecentFileEntry> = emptyList(),
    val layerPresets: List<LayerPreset> = emptyList(),
    val diskCacheSizeBytes: Long = 0L,
    val thumbnailRevision: Int = 0,
    // Tools
    val toolMode: CanvasToolMode = CanvasToolMode.PAN_ZOOM,
    val isToolBarHiddenByPanel: Boolean = false,
    val annotations: List<AnnotationStroke> = emptyList(),
    val canUndoAnnotations: Boolean = false,
    val canRedoAnnotations: Boolean = false,
    val toastHasUndoSketches: Boolean = false,
    val showAnnotations: Boolean = true,
    val activeColorArgb: Int = 0xFFE5484D.toInt(),
    val activeStrokeNorm: Float = 0.0045f,
    val activeAnnotationTool: AnnotationToolType = AnnotationToolType.PEN,
    val isEraser: Boolean = false,
    val measureMode: MeasureMode = MeasureMode.LINE,
    val measureLine: MeasureLine? = null,
    val measurePoints: List<Pair<Float, Float>> = emptyList(),
    val measureUnit: MeasureUnit = MeasureUnit.M,
    val calibration: ScaleCalibration? = null,
    val detectedScaleBar: DetectedScaleBar? = null,
    val isDetectingScale: Boolean = false,
    val sampledColor: ColorSample? = null,
    val sampledPointNorm: Pair<Float, Float>? = null,
    val compareBeforeBitmap: Bitmap? = null,
    val compareSplit: Float = 0.5f,
    // PSD state
    val psdOrderedLayers: List<PsdLayer> = emptyList(),
    val psdVisibleLayerIds: Set<Int> = emptySet(),
    val psdDimmedLayerIds: Set<Int> = emptySet(),
    val psdLayerOpacities: Map<Int, Int> = emptyMap(),
    val psdUseMergedPreview: Boolean = false,
    val psdRenderedBitmap: Bitmap? = null,
    // Layer history QoL (shared for AI & PSD)
    val canUndoLayers: Boolean = false,
    val canRedoLayers: Boolean = false,
    val isSoloActive: Boolean = false,
    // Solo state snapshot for restoring layers after exiting solo mode
    val soloLayersSnapshot: com.designviewer.app.model.LayerManager.SoloStateSnapshot? = null,
    // AI / PDF state
    val aiCurrentBitmap: Bitmap? = null,
    val aiOrderedLayers: List<AiLayer> = emptyList(),
    val aiVisibleLayerIds: Set<Int> = emptySet(),
    val isAiRendering: Boolean = false,
    val highResRegion: com.designviewer.app.ui.components.HighResRegion? = null,
    // INDD state
    val inddPreviewBitmap: Bitmap? = null,
    // SVG / TIFF state
    val simpleImageBitmap: Bitmap? = null,
    // IDML state (null = All Spreads)
    val selectedSpreadIndex: Int? = null,
    // 3D Archicad model state
    val model3dVisiblePartIds: Set<Int> = emptySet(),
    val model3dPreviewBitmap: Bitmap? = null,
    val model3dSoloActive: Boolean = false,
    // Phase 0-4 Offline Review, Takeoffs, Compare Revisions, GIS & Project Workspaces
    val currentUri: Uri? = null,
    val currentDocId: String = "",
    val reviewBundle: DocumentReviewBundle = DocumentReviewBundle(""),
    val workspaces: List<ProjectWorkspace> = emptyList(),
    val activeTakeoffCategoryId: String = "trees",
    val compareMode: CompareMode = CompareMode.SPLIT,
    val revisionBBitmap: Bitmap? = null,
    val revisionBName: String? = null,
    val compareOverlayAlpha: Float = 0.5f,
    val compareOffsetNormX: Float = 0f,
    val compareOffsetNormY: Float = 0f,
    val compareDiffBitmap: Bitmap? = null,
    val geoLayer: GeoOverlayLayer? = null,
    val showGeoOverlay: Boolean = true,
    val activeCrs: GeoCrs = GeoCrs.WGS84,
    val geoAffineTransform: AffineGeoTransform? = null,
    val lastGeoLonLat: Pair<Double, Double>? = null,
    val versionSnapshots: List<DocumentVersionSnapshot> = emptyList(),
    val assistantMessages: List<AssistantMessage> = emptyList(),
    val isAssistantThinking: Boolean = false
) {
    val activeVisualBitmap: Bitmap?
        get() = when (document) {
            is LoadedDesignDocument.Psd -> psdRenderedBitmap
            is LoadedDesignDocument.Ai -> aiCurrentBitmap
            is LoadedDesignDocument.Indd -> inddPreviewBitmap
            is LoadedDesignDocument.Svg, is LoadedDesignDocument.Tiff, is LoadedDesignDocument.Jpeg -> simpleImageBitmap
            is LoadedDesignDocument.Model3D -> model3dPreviewBitmap
            is LoadedDesignDocument.Idml, null -> null
        }

    val canExportPng: Boolean
        get() = when (document) {
            is LoadedDesignDocument.Idml -> true
            null -> false
            else -> activeVisualBitmap != null
        }

    val currentPageWidthPt: Float?
        get() = when (val d = document) {
            is LoadedDesignDocument.Ai -> d.document.artboards.getOrNull(currentPageIndex)?.widthPt
                ?: d.document.artboards.firstOrNull()?.widthPt
            else -> null
        }

    val canvasAspectRatio: Float
        get() = when (val d = document) {
            is LoadedDesignDocument.Jpeg -> {
                val upH = d.document.uprightHeight
                if (upH > 0) d.document.uprightWidth.toFloat() / upH.toFloat() else 1f
            }
            else -> activeVisualBitmap?.let {
                if (it.height > 0) it.width.toFloat() / it.height.toFloat() else 1f
            } ?: 1f
        }
}

class DesignViewerViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(ViewerUiState())
    val uiState: StateFlow<ViewerUiState> = _uiState.asStateFlow()

    private data class AiRenderCacheKey(
        val pageIndex: Int,
        val visibleLayers: Set<Int>,
        val orderSignature: Int = 0
    )

    private data class LayerHistorySnapshot(
        val visibleIds: Set<Int>,
        val dimmedIds: Set<Int> = emptySet(),
        val aiLayers: List<AiLayer>? = null,
        val psdLayers: List<PsdLayer>? = null
    )

    // Strictly RAM-capped LruCache (at most 48 MB or 1/8 of heap) so tablet RAM stays low
    private val aiBitmapCache: LruCache<AiRenderCacheKey, Bitmap> = run {
        val maxKb = minOf(
            48 * 1024,
            (Runtime.getRuntime().maxMemory() / 1024L / 8L).toInt()
        ).coerceAtLeast(12 * 1024)
        object : LruCache<AiRenderCacheKey, Bitmap>(maxKb) {
            override fun sizeOf(key: AiRenderCacheKey, value: Bitmap): Int {
                return (value.allocationByteCount / 1024).coerceAtLeast(1)
            }
        }
    }

    private var appPrefs: AppPreferences? = null
    private var diskCache: DiskRenderCache? = null
    private var thumbnailStore: ThumbnailStore? = null
    private var annotationStore: AnnotationStore? = null
    private var projectDataStore: ProjectDataStore? = null
    private var workspaceStore: ProjectWorkspaceStore? = null
    private var versionHistoryStore: VersionHistoryStore? = null

    private var activeAiRenderer: AiPdfRenderer? = null
    private var activeJpegSession: JpegImageDecoder.JpegSession? = null
    /**
     * Cleanup scope for JPEG session resources. Uses parent job from [viewModelScope] with
     * [NonCancellable] to guarantee temp-file deletion and native decoder release while
     * maintaining structured concurrency. Must never be used for UI state updates.
     */
    private val jpegCleanupScope = CoroutineScope(viewModelScope.coroutineContext + NonCancellable)
    
    /**
     * Parent job for all format-specific rendering jobs. Replaces 9 manual Job? fields
     * with a structured hierarchy. All child jobs are launched under this parent, so they
     * cancel together on ViewModel clear.
     */
    private var documentRenderingParentJob: Job? = null
    private var openDocumentJob: Job? = null
    private var aiRenderJob: Job? = null
    private var tileRenderJob: Job? = null
    private var prefetchJob: Job? = null
    private var psdRenderJob: Job? = null
    private var inddDecodeJob: Job? = null
    private var revisionBJob: Job? = null
    private var diffJob: Job? = null
    private var scaleDetectJob: Job? = null
    private var lastAiRenderDurationMs: Long = 0L
    private val diskCacheGeneration = java.util.concurrent.atomic.AtomicLong(0L)
    private val navigatorThumbCache = object : android.util.LruCache<Int, Bitmap>(16) {}

    private var preSoloLayersSnapshot: Set<Int>? = null
    private var preSoloModel3dParts: Set<Int>? = null
    private var panelWasOpenBeforeTool: Boolean = false
    private val layerHistory = com.designviewer.app.model.UndoRedoHistory<com.designviewer.app.model.LayerManager.LayerHistorySnapshot>(maxDepth = 30)
    private val annotationHistory = com.designviewer.app.model.UndoRedoHistory<List<AnnotationStroke>>(maxDepth = 40)
    private val layerManager = com.designviewer.app.model.LayerManager(
        layerHistory = layerHistory
    )

    private fun clearLayerHistory() {
        layerHistory.clear()
        annotationHistory.clear()
    }

    private fun orderSignatureFor(doc: AiDocument, orderedLayers: List<AiLayer>): Int =
        com.designviewer.app.model.CanvasDomainOps.orderSignatureFor(doc, orderedLayers)

    private fun collectAncestorOcgIds(layers: List<AiLayer>, targetIds: Set<Int>): Set<Int> =
        com.designviewer.app.model.CanvasDomainOps.collectAncestorOcgIds(layers, targetIds)

    fun initStorage(context: Context) {
        if (appPrefs != null) return
        val appContext = context.applicationContext
        val prefs = AppPreferences(appContext)
        val cache = DiskRenderCache(appContext)
        val thumbs = ThumbnailStore(appContext)
        val annStore = AnnotationStore(appContext)
        val projStore = ProjectDataStore(appContext)
        val wsStore = ProjectWorkspaceStore(appContext)
        val vhStore = VersionHistoryStore(appContext)
        appPrefs = prefs
        diskCache = cache
        thumbnailStore = thumbs
        annotationStore = annStore
        projectDataStore = projStore
        workspaceStore = wsStore
        versionHistoryStore = vhStore
        _uiState.update {
            it.copy(
                settings = prefs.loadSettings(),
                recentFiles = prefs.getRecentFiles()
            )
        }
        viewModelScope.launch {
            val activeJpegPaths = buildSet {
                activeJpegSession?.tempFile?.absolutePath?.let(::add)
                (_uiState.value.document as? LoadedDesignDocument.Jpeg)?.document?.filePath?.let(::add)
            }
            val (workspaces, cacheBytes) = withContext(Dispatchers.IO) {
                JpegImageDecoder.cleanupOrphanTempFiles(
                    cacheDir = appContext.cacheDir,
                    activeFilePaths = activeJpegPaths,
                    onDeleteFailed = { name ->
                        android.util.Log.w("VellumJpeg", "Failed to delete orphaned JPEG temp file: $name")
                    }
                )
                wsStore.listWorkspaces() to (cache.getCacheSizeBytes() + thumbs.getCacheSizeBytes())
            }
            _uiState.update {
                it.copy(
                    workspaces = workspaces,
                    diskCacheSizeBytes = cacheBytes
                )
            }
        }
    }

    fun loadThumbnailBitmap(uriString: String): Bitmap? = thumbnailStore?.loadThumbnail(uriString)

    private fun saveThumbnailAsync(uriString: String, bitmap: Bitmap?) {
        val store = thumbnailStore ?: return
        val bmp = bitmap ?: return
        viewModelScope.launch(Dispatchers.IO) {
            if (store.saveThumbnail(uriString, bmp)) {
                val totalCache = (diskCache?.getCacheSizeBytes() ?: 0L) + store.getCacheSizeBytes()
                _uiState.update {
                    it.copy(
                        thumbnailRevision = it.thumbnailRevision + 1,
                        diskCacheSizeBytes = totalCache
                    )
                }
            }
        }
    }

    fun refreshDiskCacheSize() {
        val cache = diskCache ?: return
        val thumbs = thumbnailStore
        viewModelScope.launch {
            val bytes = withContext(Dispatchers.IO) {
                cache.getCacheSizeBytes() + (thumbs?.getCacheSizeBytes() ?: 0L)
            }
            _uiState.update { it.copy(diskCacheSizeBytes = bytes) }
        }
    }

    fun clearDiskCache() {
        val cache = diskCache ?: return
        val thumbs = thumbnailStore
        diskCacheGeneration.incrementAndGet()
        aiBitmapCache.evictAll()
        navigatorThumbCache.evictAll()
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                cache.clearAll()
                thumbs?.clearAll()
            }
            _uiState.update {
                it.copy(
                    diskCacheSizeBytes = 0L,
                    thumbnailRevision = it.thumbnailRevision + 1
                )
            }
        }
    }

    private fun persistToDiskAsync(key: String?, bitmap: Bitmap) {
        if (key == null) return
        val cache = diskCache ?: return
        val thumbs = thumbnailStore
        val gen = diskCacheGeneration.get()
        viewModelScope.launch(Dispatchers.IO) {
            if (diskCacheGeneration.get() != gen) return@launch
            cache.put(key, bitmap)
            if (diskCacheGeneration.get() != gen) {
                cache.clearAll()
                return@launch
            }
            val updatedSize = cache.getCacheSizeBytes() + (thumbs?.getCacheSizeBytes() ?: 0L)
            _uiState.update { it.copy(diskCacheSizeBytes = updatedSize) }
        }
    }

    fun updateSettings(newSettings: AppSettings) {
        val adjusted = if (newSettings.backdropFollowsTheme) {
            newSettings.copy(
                backdrop = if (newSettings.themeMode == AppThemeMode.DARK) CanvasBackdrop.DARK else CanvasBackdrop.LIGHT
            )
        } else {
            newSettings
        }
        appPrefs?.saveSettings(adjusted)
        _uiState.update { it.copy(settings = adjusted) }
    }

    fun setLanguage(lang: AppLanguage) {
        updateSettings(_uiState.value.settings.copy(language = lang))
    }

    fun toggleThemeMode() {
        val cur = _uiState.value.settings
        val nextTheme = if (cur.themeMode == AppThemeMode.DARK) AppThemeMode.LIGHT else AppThemeMode.DARK
        updateSettings(cur.copy(themeMode = nextTheme))
    }

    fun markQuickGuideSeen() {
        val cur = _uiState.value.settings
        if (!cur.hasSeenQuickGuide) {
            updateSettings(cur.copy(hasSeenQuickGuide = true))
        }
    }

    fun toggleGrid() {
        val cur = _uiState.value.settings
        updateSettings(cur.copy(showGrid = !cur.showGrid))
    }

    fun toggleRulers() {
        val cur = _uiState.value.settings
        updateSettings(cur.copy(showRulers = !cur.showRulers))
    }

    fun setBackdrop(backdrop: CanvasBackdrop) {
        val cur = _uiState.value.settings
        updateSettings(cur.copy(backdrop = backdrop, backdropFollowsTheme = false))
    }

    fun setBackdropFollowsTheme(follows: Boolean) {
        val cur = _uiState.value.settings
        updateSettings(cur.copy(backdropFollowsTheme = follows))
    }

    fun cycleBackdrop() {
        val cur = _uiState.value.settings
        val nextBackdrop = when (cur.backdrop) {
            CanvasBackdrop.DARK -> CanvasBackdrop.MID_GRAY
            CanvasBackdrop.MID_GRAY -> CanvasBackdrop.LIGHT
            CanvasBackdrop.LIGHT -> CanvasBackdrop.WHITE
            CanvasBackdrop.WHITE -> CanvasBackdrop.DARK
        }
        updateSettings(cur.copy(backdrop = nextBackdrop, backdropFollowsTheme = false))
    }

    fun togglePinRecent(uriString: String) {
        val updated = appPrefs?.togglePinRecent(uriString) ?: return
        _uiState.update { it.copy(recentFiles = updated) }
    }

    fun removeRecent(uriString: String) {
        val updated = appPrefs?.removeRecent(uriString) ?: return
        viewModelScope.launch(Dispatchers.IO) { thumbnailStore?.deleteThumbnail(uriString) }
        _uiState.update { it.copy(recentFiles = updated, thumbnailRevision = it.thumbnailRevision + 1) }
    }

    fun clearRecentFiles() {
        val updated = appPrefs?.clearUnpinnedRecentFiles() ?: return
        val keepUris = updated.mapTo(HashSet()) { it.uriString }
        viewModelScope.launch(Dispatchers.IO) { thumbnailStore?.retainOnly(keepUris) }
        _uiState.update { it.copy(recentFiles = updated, thumbnailRevision = it.thumbnailRevision + 1) }
    }

    fun closeDocument() {
        // Cancel parent job first, which cancels all child jobs
        documentRenderingParentJob?.cancel()
        documentRenderingParentJob = null
        
        openDocumentJob?.cancel()
        openDocumentJob = null
        revisionBJob?.cancel()
        revisionBJob = null
        diffJob?.cancel()
        diffJob = null
        scaleDetectJob?.cancel()
        scaleDetectJob = null
        closeAiRenderer()
        closeJpegSession()
        preSoloLayersSnapshot = null
        preSoloModel3dParts = null
        clearLayerHistory()
        val cur = _uiState.value
        _uiState.value = ViewerUiState(
            settings = cur.settings,
            recentFiles = cur.recentFiles,
            workspaces = cur.workspaces,
            diskCacheSizeBytes = cur.diskCacheSizeBytes,
            thumbnailRevision = cur.thumbnailRevision
        )
    }

    fun openUri(context: Context, uri: Uri, defaultSidePanelOpen: Boolean = false) {
        initStorage(context)
        val appContext = context.applicationContext
        
        // Cancel parent job first, which cancels all child jobs
        documentRenderingParentJob?.cancel()
        documentRenderingParentJob = null
        
        // Create new parent job for all format-specific rendering jobs
        documentRenderingParentJob = Job(viewModelScope.coroutineContext[Job])
        
        openDocumentJob?.cancel()
        openDocumentJob = null
        revisionBJob?.cancel()
        revisionBJob = null
        diffJob?.cancel()
        diffJob = null
        scaleDetectJob?.cancel()
        scaleDetectJob = null
        openDocumentJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, statusMessage = null) }
            var unownedJpegTempFile: File? = null
            try {
                val loaded = withContext(Dispatchers.IO) {
                    DocumentLoader.loadFromUri(appContext, uri)
                }
                if (loaded is LoadedDesignDocument.Jpeg) {
                    unownedJpegTempFile = File(loaded.document.filePath)
                }
                val docId = withContext(Dispatchers.IO) {
                    DocumentIdentity.computeFingerprint(appContext, uri)
                }
                val loadedBundle = withContext(Dispatchers.IO) {
                    val base = projectDataStore?.load(docId) ?: DocumentReviewBundle(docId = docId)
                    if (base.displayName.isBlank()) base.copy(displayName = loaded.fileName) else base
                }
                val fileSizeBytes = withContext(Dispatchers.IO) {
                    queryUriFileSize(appContext, uri).takeIf { it > 0L } ?: estimateLoadedFileSize(loaded)
                }

                closeAiRenderer()
                closeJpegSession()
                preSoloLayersSnapshot = null
                preSoloModel3dParts = null
                clearLayerHistory()

                val updatedRecents = appPrefs?.recordRecentFile(
                    uriString = uri.toString(),
                    fileName = loaded.fileName,
                    formatName = loaded.format.displayName,
                    fileSizeBytes = fileSizeBytes
                ) ?: _uiState.value.recentFiles
                val presets = appPrefs?.getPresetsForFile(loaded.fileName) ?: emptyList()
                val savedCalibration = appPrefs?.getCalibrationForDocId(docId)
                val savedAnnotations = withContext(Dispatchers.IO) {
                    annotationStore?.loadForDocument(docId, loaded.fileName, 0).orEmpty()
                }
                val allWorkspaces = withContext(Dispatchers.IO) { workspaceStore?.listWorkspaces() ?: emptyList() }
                val vhKey = docId.ifBlank { loaded.fileName }
                val docSnapshots = withContext(Dispatchers.IO) {
                    val primary = versionHistoryStore?.listSnapshots(vhKey).orEmpty()
                    if (primary.isNotEmpty() || docId.isBlank()) primary
                    else versionHistoryStore?.listSnapshots(loaded.fileName).orEmpty()
                }

                val curSettings = _uiState.value.settings
                val nextReset = _uiState.value.zoomResetCounter + 1

                when (loaded) {
                    is LoadedDesignDocument.Psd -> {
                        val psdDoc = loaded.document
                        val initialVisible = psdDoc.layers
                            .filter { it.initiallyVisible }
                            .map { it.id }
                            .toSet()
                        val useMergedOnly = psdDoc.layers.isEmpty() && psdDoc.compositeImage != null
                        val bmp = withContext(Dispatchers.Default) {
                            if (useMergedOnly) {
                                psdDoc.compositeImage?.let(BitmapConverter::toBitmap)
                            } else {
                                BitmapConverter.toBitmap(psdDoc.renderComposite(initialVisible))
                            }
                        }
                        _uiState.value = ViewerUiState(
                            document = loaded,
                            currentPageIndex = 0,
                            totalPages = 1,
                            isSidePanelOpen = defaultSidePanelOpen,
                            zoomScale = 1f,
                            zoomResetCounter = nextReset,
                            settings = curSettings,
                            recentFiles = updatedRecents,
                            layerPresets = presets,
                            calibration = savedCalibration,
                            annotations = savedAnnotations,
                            diskCacheSizeBytes = _uiState.value.diskCacheSizeBytes,
                            thumbnailRevision = _uiState.value.thumbnailRevision,
                            psdOrderedLayers = psdDoc.layers,
                            psdVisibleLayerIds = initialVisible,
                            psdUseMergedPreview = useMergedOnly,
                            psdRenderedBitmap = bmp
                        )
                        saveThumbnailAsync(uri.toString(), bmp)
                    }

                    is LoadedDesignDocument.Ai -> {
                        val aiDoc = loaded.document
                        var renderer: AiPdfRenderer? = null
                        var firstPageBmp: Bitmap? = null
                        var actualPages = aiDoc.pageCount.coerceAtLeast(1)
                        val initialAiVisible = aiDoc.layers
                            .filter { it.initiallyVisible }
                            .map { it.objectNumber }
                            .toSet()

                        var cacheKeyToPersist: String? = null
                        val filePath = aiDoc.pdfFilePath
                        if (aiDoc.isPdfCompatible && (filePath != null || aiDoc.pdfBytes.isNotEmpty())) {
                            withContext(Dispatchers.IO) {
                                val r = if (filePath != null) {
                                    AiPdfRenderer(File(filePath), deleteFileOnClose = true)
                                } else {
                                    AiPdfRenderer(appContext, aiDoc.pdfBytes)
                                }
                                renderer = r
                                actualPages = r.pageCount.coerceAtLeast(1)

                                val cacheKeyStr = diskCache?.buildKey(
                                    loaded.fileName,
                                    aiDoc.pdfByteLength,
                                    0,
                                    initialAiVisible
                                )
                                firstPageBmp = cacheKeyStr?.let { diskCache?.get(it) }
                                if (firstPageBmp == null) {
                                    val t0 = SystemClock.elapsedRealtime()
                                    firstPageBmp = r.renderPage(0, targetMaxDimPx = 2200)
                                    lastAiRenderDurationMs = SystemClock.elapsedRealtime() - t0
                                    cacheKeyToPersist = cacheKeyStr
                                }
                            }
                        }
                        firstPageBmp?.let { bmp ->
                            aiBitmapCache.put(AiRenderCacheKey(0, initialAiVisible), bmp)
                            persistToDiskAsync(cacheKeyToPersist, bmp)
                        }
                        activeAiRenderer = renderer
                        val curCacheBytes = _uiState.value.diskCacheSizeBytes
                        _uiState.value = ViewerUiState(
                            document = loaded,
                            currentPageIndex = 0,
                            totalPages = actualPages,
                            isSidePanelOpen = defaultSidePanelOpen,
                            zoomScale = 1f,
                            zoomResetCounter = nextReset,
                            settings = curSettings,
                            recentFiles = updatedRecents,
                            layerPresets = presets,
                            calibration = savedCalibration,
                            annotations = savedAnnotations,
                            diskCacheSizeBytes = curCacheBytes,
                            thumbnailRevision = _uiState.value.thumbnailRevision,
                            aiCurrentBitmap = firstPageBmp,
                            aiOrderedLayers = aiDoc.layers,
                            aiVisibleLayerIds = initialAiVisible,
                            isAiRendering = false
                        )
                        saveThumbnailAsync(uri.toString(), firstPageBmp)
                        if (savedCalibration == null) {
                            autoDetectPdfScaleRatioSilent(loaded)
                        }
                        if (actualPages > 1) {
                            prefetchNextAiPage(loaded, 0, actualPages, initialAiVisible)
                        }
                    }

                    is LoadedDesignDocument.Indd -> {
                        val inddDoc = loaded.document
                        val pageBytes = inddDoc.pagePreviews.firstOrNull()?.jpegBytes ?: inddDoc.jpegPreviewBytes
                        val previewBmp = withContext(Dispatchers.IO) {
                            pageBytes?.let { bytes ->
                                val opts = BitmapFactory.Options().apply {
                                    inPreferredConfig = Bitmap.Config.ARGB_8888
                                }
                                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                            }
                        }
                        val pageTotal = inddDoc.pagePreviews.size.coerceAtLeast(1)
                        _uiState.value = ViewerUiState(
                            document = loaded,
                            currentPageIndex = 0,
                            totalPages = pageTotal,
                            isSidePanelOpen = defaultSidePanelOpen || previewBmp == null,
                            zoomScale = 1f,
                            zoomResetCounter = nextReset,
                            settings = curSettings,
                            recentFiles = updatedRecents,
                            layerPresets = presets,
                            calibration = savedCalibration,
                            annotations = savedAnnotations,
                            diskCacheSizeBytes = _uiState.value.diskCacheSizeBytes,
                            thumbnailRevision = _uiState.value.thumbnailRevision,
                            inddPreviewBitmap = previewBmp
                        )
                        saveThumbnailAsync(uri.toString(), previewBmp)
                    }

                    is LoadedDesignDocument.Idml -> {
                        val idmlDoc = loaded.document
                        val spreadCount = idmlDoc.spreads.size.coerceAtLeast(1)
                        _uiState.value = ViewerUiState(
                            document = loaded,
                            currentPageIndex = 0,
                            totalPages = spreadCount,
                            isSidePanelOpen = defaultSidePanelOpen,
                            zoomScale = 1f,
                            zoomResetCounter = nextReset,
                            settings = curSettings,
                            recentFiles = updatedRecents,
                            layerPresets = presets,
                            diskCacheSizeBytes = _uiState.value.diskCacheSizeBytes,
                            thumbnailRevision = _uiState.value.thumbnailRevision,
                            selectedSpreadIndex = null
                        )
                        val thumbBmp = withContext(Dispatchers.Default) {
                            runCatching {
                                BitmapConverter.renderIdmlSummaryBitmap(
                                    loaded.fileName,
                                    idmlDoc,
                                    idmlDoc.textFrames.take(3)
                                )
                            }.getOrNull()
                        }
                        saveThumbnailAsync(uri.toString(), thumbBmp)
                    }

                    is LoadedDesignDocument.Svg -> {
                        val bmp = withContext(Dispatchers.Default) {
                            SvgAndroidRenderer.render(loaded.document)
                        }
                        _uiState.value = ViewerUiState(
                            document = loaded,
                            currentPageIndex = 0,
                            totalPages = 1,
                            isSidePanelOpen = defaultSidePanelOpen,
                            zoomScale = 1f,
                            zoomResetCounter = nextReset,
                            settings = curSettings,
                            recentFiles = updatedRecents,
                            layerPresets = presets,
                            calibration = savedCalibration,
                            annotations = savedAnnotations,
                            diskCacheSizeBytes = _uiState.value.diskCacheSizeBytes,
                            thumbnailRevision = _uiState.value.thumbnailRevision,
                            simpleImageBitmap = bmp
                        )
                        saveThumbnailAsync(uri.toString(), bmp)
                    }

                    is LoadedDesignDocument.Tiff -> {
                        val tiff = loaded.document
                        val bmp = withContext(Dispatchers.Default) {
                            tiff.image?.let(BitmapConverter::toBitmap)
                                ?: BitmapFactory.decodeByteArray(tiff.rawBytes, 0, tiff.rawBytes.size)
                        }
                        _uiState.value = ViewerUiState(
                            document = loaded,
                            currentPageIndex = 0,
                            totalPages = 1,
                            isSidePanelOpen = defaultSidePanelOpen,
                            zoomScale = 1f,
                            zoomResetCounter = nextReset,
                            settings = curSettings,
                            recentFiles = updatedRecents,
                            layerPresets = presets,
                            calibration = savedCalibration,
                            annotations = savedAnnotations,
                            diskCacheSizeBytes = _uiState.value.diskCacheSizeBytes,
                            thumbnailRevision = _uiState.value.thumbnailRevision,
                            simpleImageBitmap = bmp
                        )
                        saveThumbnailAsync(uri.toString(), bmp)
                    }

                    is LoadedDesignDocument.Jpeg -> {
                        val jpg = loaded.document
                        val bmp = withContext(Dispatchers.IO) {
                            try {
                                JpegImageDecoder.decodeBaseBitmap(
                                    filePath = jpg.filePath,
                                    rawWidth = jpg.rawWidth,
                                    rawHeight = jpg.rawHeight,
                                    exifOrientation = jpg.exifOrientation,
                                    maxDimPx = JpegImageDecoder.MAX_BASE_DIM_PX
                                )
                            } catch (_: OutOfMemoryError) {
                                evictMemoryCaches()
                                try {
                                    JpegImageDecoder.decodeBaseBitmap(
                                        filePath = jpg.filePath,
                                        rawWidth = jpg.rawWidth,
                                        rawHeight = jpg.rawHeight,
                                        exifOrientation = jpg.exifOrientation,
                                        maxDimPx = JpegImageDecoder.FALLBACK_OOM_BASE_DIM_PX
                                    )
                                } catch (_: OutOfMemoryError) {
                                    throw IllegalStateException("Not enough memory to open JPEG image '${loaded.fileName}'")
                                }
                            }
                        } ?: throw IllegalStateException("Unable to decode JPEG image '${loaded.fileName}'")
                        val session = JpegImageDecoder.JpegSession(
                            tempFile = File(jpg.filePath),
                            rawWidth = jpg.rawWidth,
                            rawHeight = jpg.rawHeight,
                            exifOrientation = jpg.exifOrientation,
                            deleteFileOnClose = true
                        )
                        activeJpegSession = session
                        unownedJpegTempFile = null
                        _uiState.value = ViewerUiState(
                            document = loaded,
                            currentPageIndex = 0,
                            totalPages = 1,
                            isSidePanelOpen = defaultSidePanelOpen,
                            zoomScale = 1f,
                            zoomResetCounter = nextReset,
                            settings = curSettings,
                            recentFiles = updatedRecents,
                            layerPresets = presets,
                            calibration = savedCalibration,
                            annotations = savedAnnotations,
                            diskCacheSizeBytes = _uiState.value.diskCacheSizeBytes,
                            thumbnailRevision = _uiState.value.thumbnailRevision,
                            simpleImageBitmap = bmp,
                            highResRegion = null
                        )
                        saveThumbnailAsync(uri.toString(), bmp)
                    }

                    is LoadedDesignDocument.Model3D -> {
                        val m3d = loaded.document
                        val initialParts = m3d.parts.map { it.id }.toSet()
                        val previewBmp = m3d.embeddedPreviewBytes?.let { bytes ->
                            withContext(Dispatchers.IO) {
                                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                            }
                        }
                        _uiState.value = ViewerUiState(
                            document = loaded,
                            currentPageIndex = 0,
                            totalPages = 1,
                            isSidePanelOpen = defaultSidePanelOpen,
                            zoomScale = 1f,
                            zoomResetCounter = nextReset,
                            settings = curSettings,
                            recentFiles = updatedRecents,
                            layerPresets = presets,
                            diskCacheSizeBytes = _uiState.value.diskCacheSizeBytes,
                            thumbnailRevision = _uiState.value.thumbnailRevision,
                            model3dVisiblePartIds = initialParts,
                            model3dPreviewBitmap = previewBmp
                        )
                        saveThumbnailAsync(uri.toString(), previewBmp)
                    }
                }
                _uiState.update {
                    it.copy(
                        currentUri = uri,
                        currentDocId = docId,
                        reviewBundle = loadedBundle,
                        workspaces = allWorkspaces,
                        versionSnapshots = docSnapshots
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                val strings = stringsFor(_uiState.value.settings.language)
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = t.message ?: strings.failedToOpenDesignFile
                    )
                }
            } finally {
                val orphan = unownedJpegTempFile
                if (orphan != null) {
                    withContext(NonCancellable + Dispatchers.IO) {
                        runCatching {
                            if (orphan.exists() && !orphan.delete()) {
                                android.util.Log.w("VellumJpeg", "Failed to delete orphan JPEG temp file: ${orphan.name}")
                            }
                        }
                    }
                }
            }
        }
    }

    private fun queryUriFileSize(context: Context, uri: Uri): Long {
        if (uri.scheme == "content") {
            runCatching {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (idx >= 0 && !cursor.isNull(idx)) {
                            return cursor.getLong(idx)
                        }
                    }
                }
            }
        }
        return 0L
    }

    private fun estimateLoadedFileSize(loaded: LoadedDesignDocument): Long =
        com.designviewer.app.model.CanvasDomainOps.estimateLoadedFileSize(loaded)

    fun selectPage(index: Int) {
        val state = _uiState.value
        val doc = state.document ?: return
        val clamped = index.coerceIn(0, (state.totalPages - 1).coerceAtLeast(0))

        when (doc) {
            is LoadedDesignDocument.Ai -> {
                annotationHistory.clear()
                val renderer = activeAiRenderer ?: return
                val activeLayers = state.aiOrderedLayers.ifEmpty { doc.document.layers }
                val orderSig = orderSignatureFor(doc.document, activeLayers)
                val cacheKey = AiRenderCacheKey(clamped, state.aiVisibleLayerIds, orderSig)
                aiRenderJob?.cancel()
                tileRenderJob?.cancel()
                prefetchJob?.cancel()
                viewModelScope.launch {
                    val docId = _uiState.value.currentDocId
                    val pageAnnotations = withContext(Dispatchers.IO) {
                        annotationStore?.loadForDocument(docId, doc.fileName, clamped).orEmpty()
                    }
                    if (_uiState.value.document === doc && _uiState.value.currentPageIndex == clamped) {
                        _uiState.update {
                            it.copy(
                                annotations = pageAnnotations,
                                canUndoAnnotations = false,
                                canRedoAnnotations = false,
                                toastHasUndoSketches = false
                            )
                        }
                    }
                }
                val cached = aiBitmapCache.get(cacheKey)
                if (cached != null) {
                    _uiState.update {
                        it.copy(
                            currentPageIndex = clamped,
                            aiCurrentBitmap = cached,
                            isAiRendering = false,
                            highResRegion = null,
                            measureLine = null,
                            measurePoints = emptyList(),
                            detectedScaleBar = null,
                            zoomScale = 1f,
                            zoomResetCounter = it.zoomResetCounter + 1
                        )
                    }
                    prefetchNextAiPage(doc, clamped, state.totalPages, state.aiVisibleLayerIds)
                    return
                }
                _uiState.update {
                    it.copy(
                        currentPageIndex = clamped,
                        isAiRendering = true,
                        highResRegion = null,
                        measureLine = null,
                        measurePoints = emptyList(),
                        detectedScaleBar = null,
                        zoomScale = 1f,
                        zoomResetCounter = it.zoomResetCounter + 1
                    )
                }
                aiRenderJob = viewModelScope.launch {
                    try {
                        val diskKey = diskCache?.buildKey(
                            doc.fileName,
                            doc.document.pdfByteLength,
                            clamped,
                            state.aiVisibleLayerIds
                        )
                        val diskHit = withContext(Dispatchers.IO) { diskKey?.let { diskCache?.get(it) } }
                        if (diskHit != null && isActive) {
                            aiBitmapCache.put(cacheKey, diskHit)
                            _uiState.update { it.copy(aiCurrentBitmap = diskHit, isAiRendering = false) }
                            prefetchNextAiPage(doc, clamped, state.totalPages, state.aiVisibleLayerIds)
                            return@launch
                        }

                        val fastDoc = lastAiRenderDurationMs in 1L..140L
                        if (!fastDoc) {
                            val preview = withContext(Dispatchers.IO) {
                                renderer.renderPage(clamped, targetMaxDimPx = 900)
                            }
                            if (!isActive) return@launch
                            _uiState.update { it.copy(aiCurrentBitmap = preview) }
                        }

                        val hd = withContext(Dispatchers.IO) {
                            val t0 = SystemClock.elapsedRealtime()
                            renderer.renderPage(clamped, targetMaxDimPx = 2200).also {
                                lastAiRenderDurationMs = SystemClock.elapsedRealtime() - t0
                            }
                        }
                        if (!isActive) return@launch
                        aiBitmapCache.put(cacheKey, hd)
                        _uiState.update { it.copy(aiCurrentBitmap = hd, isAiRendering = false) }
                        persistToDiskAsync(diskKey, hd)
                        prefetchNextAiPage(doc, clamped, state.totalPages, state.aiVisibleLayerIds)
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (t: Throwable) {
                        val strings = stringsFor(_uiState.value.settings.language)
                        _uiState.update {
                            it.copy(
                                isAiRendering = false,
                                statusMessage = t.message ?: strings.failedToRenderPage
                            )
                        }
                    }
                }
            }
            is LoadedDesignDocument.Indd -> {
                val previews = doc.document.pagePreviews
                val bytes = previews.getOrNull(clamped)?.jpegBytes ?: doc.document.jpegPreviewBytes
                val docId = _uiState.value.currentDocId
                inddDecodeJob?.cancel()
                inddDecodeJob = viewModelScope.launch {
                    val (bmp, pageAnnotations) = withContext(Dispatchers.IO) {
                        val decoded = bytes?.let {
                            val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
                            BitmapFactory.decodeByteArray(it, 0, it.size, opts)
                        }
                        val anns = annotationStore?.loadForDocument(docId, doc.fileName, clamped).orEmpty()
                        decoded to anns
                    }
                    if (!isActive) return@launch
                    if (_uiState.value.document === doc && _uiState.value.currentPageIndex == clamped) {
                        _uiState.update {
                            it.copy(
                                inddPreviewBitmap = bmp,
                                annotations = pageAnnotations,
                                canUndoAnnotations = false,
                                canRedoAnnotations = false,
                                toastHasUndoSketches = false
                            )
                        }
                    }
                }
                _uiState.update {
                    it.copy(
                        currentPageIndex = clamped,
                        zoomScale = 1f,
                        zoomResetCounter = it.zoomResetCounter + 1
                    )
                }
            }
            is LoadedDesignDocument.Idml -> {
                _uiState.update {
                    it.copy(
                        currentPageIndex = clamped,
                        selectedSpreadIndex = clamped
                    )
                }
            }
            else -> Unit
        }
    }

    fun onViewportSettled(bounds: com.designviewer.app.ui.components.ViewportBounds) {
        val state = _uiState.value
        val jpegDoc = state.document as? LoadedDesignDocument.Jpeg
        if (jpegDoc != null) {
            val session = activeJpegSession ?: return
            if (bounds.scale < 2.1f) {
                if (state.highResRegion != null) {
                    tileRenderJob?.cancel()
                    tileRenderJob = null
                    _uiState.update { it.copy(highResRegion = null) }
                }
                return
            }
            if (session.isClosed || session.regionDecodeDisabled) return
            val spanW = bounds.normRight - bounds.normLeft
            val spanH = bounds.normBottom - bounds.normTop
            if (spanW <= 0.02f || spanH <= 0.02f || spanW >= 0.96f) return

            val l = (bounds.normLeft - 0.05f).coerceIn(0f, 0.94f)
            val t = (bounds.normTop - 0.05f).coerceIn(0f, 0.94f)
            val r = (bounds.normRight + 0.05f).coerceIn(l + 0.05f, 1f)
            val b = (bounds.normBottom + 0.05f).coerceIn(t + 0.05f, 1f)

            tileRenderJob?.cancel()
            tileRenderJob = viewModelScope.launch {
                try {
                    val result = withContext(Dispatchers.IO) {
                        session.decodeRegionTile(
                            normLeft = l,
                            normTop = t,
                            normRight = r,
                            normBottom = b,
                            maxDimPx = JpegImageDecoder.MAX_TILE_DIM_PX,
                            isStillActive = {
                                isActive && !session.isClosed && _uiState.value.document === jpegDoc
                            }
                        )
                    }
                    when (result) {
                        is JpegImageDecoder.TileDecodeResult.Success -> {
                            val tile = result.tile
                            if (isActive && _uiState.value.document === jpegDoc && _uiState.value.zoomScale >= 2.1f) {
                                _uiState.update {
                                    it.copy(
                                        highResRegion = com.designviewer.app.ui.components.HighResRegion(
                                            imageBitmap = tile.bitmap.asImageBitmap(),
                                            normLeft = tile.normLeft,
                                            normTop = tile.normTop,
                                            normRight = tile.normRight,
                                            normBottom = tile.normBottom
                                        )
                                    )
                                }
                            } else if (!tile.bitmap.isRecycled) {
                                tile.bitmap.recycle()
                            }
                        }
                        JpegImageDecoder.TileDecodeResult.OutOfMemory -> {
                            evictMemoryCaches()
                            val strings = stringsFor(state.settings.language)
                            _uiState.update {
                                it.copy(
                                    highResRegion = null,
                                    statusMessage = strings.lowMemoryJpegZoomDisabled
                                )
                            }
                        }
                        JpegImageDecoder.TileDecodeResult.RegionUnsupported -> {
                            _uiState.update { it.copy(highResRegion = null) }
                        }
                        JpegImageDecoder.TileDecodeResult.Cancelled -> Unit
                    }
                } catch (ce: CancellationException) {
                    throw ce
                }
            }
            return
        }

        val doc = state.document as? LoadedDesignDocument.Ai ?: return
        val renderer = activeAiRenderer ?: return
        if (bounds.scale < 2.1f) {
            if (state.highResRegion != null) {
                tileRenderJob?.cancel()
                _uiState.update { it.copy(highResRegion = null) }
            }
            return
        }
        val spanW = bounds.normRight - bounds.normLeft
        val spanH = bounds.normBottom - bounds.normTop
        if (spanW <= 0.02f || spanH <= 0.02f || spanW >= 0.96f) return

        // Expand slightly for smooth panning margin
        val l = (bounds.normLeft - 0.05f).coerceIn(0f, 0.94f)
        val t = (bounds.normTop - 0.05f).coerceIn(0f, 0.94f)
        val r = (bounds.normRight + 0.05f).coerceIn(l + 0.05f, 1f)
        val b = (bounds.normBottom + 0.05f).coerceIn(t + 0.05f, 1f)

        tileRenderJob?.cancel()
        tileRenderJob = viewModelScope.launch {
            try {
                val tileBmp = withContext(Dispatchers.IO) {
                    renderer.renderViewportRegion(state.currentPageIndex, l, t, r, b, maxDimPx = 1800)
                }
                if (!isActive) return@launch
                if (_uiState.value.document === doc && _uiState.value.zoomScale >= 2.1f) {
                    _uiState.update {
                        it.copy(
                            highResRegion = com.designviewer.app.ui.components.HighResRegion(
                                imageBitmap = tileBmp.asImageBitmap(),
                                normLeft = l,
                                normTop = t,
                                normRight = r,
                                normBottom = b
                            )
                        )
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                // Keep base canvas rendered if tile crop fails
            }
        }
    }

    fun selectIdmlSpread(spreadIndex: Int?) {
        _uiState.update {
            it.copy(
                selectedSpreadIndex = spreadIndex,
                currentPageIndex = spreadIndex ?: 0
            )
        }
    }

    fun nextPage() {
        val state = _uiState.value
        if (state.currentPageIndex + 1 < state.totalPages) {
            selectPage(state.currentPageIndex + 1)
        }
    }

    fun previousPage() {
        val state = _uiState.value
        if (state.currentPageIndex > 0) {
            selectPage(state.currentPageIndex - 1)
        }
    }

    fun toggleSidePanel() {
        _uiState.update { state ->
            val nextOpen = !state.isSidePanelOpen
            val toolActive = state.toolMode != CanvasToolMode.PAN_ZOOM
            if (toolActive) {
                panelWasOpenBeforeTool = false
            }
            state.copy(
                isSidePanelOpen = nextOpen,
                isToolBarHiddenByPanel = toolActive && nextOpen
            )
        }
    }

    fun setPresentationMode(enabled: Boolean) {
        _uiState.update {
            it.copy(
                isPresentationMode = enabled,
                isSidePanelOpen = if (enabled) false else it.isSidePanelOpen
            )
        }
    }

    fun setZoomScale(scale: Float) {
        _uiState.update { it.copy(zoomScale = scale.coerceIn(0.5f, 8f)) }
    }

    fun zoomIn() = setZoomScale(_uiState.value.zoomScale * 1.25f)

    fun zoomOut() = setZoomScale(_uiState.value.zoomScale / 1.25f)

    fun resetZoom() {
        tileRenderJob?.cancel()
        _uiState.update {
            it.copy(
                zoomScale = 1f,
                highResRegion = null,
                zoomResetCounter = it.zoomResetCounter + 1
            )
        }
    }

    // ---- Tools: Annotate, Measure, Eyedropper, Compare ----

    fun selectToolMode(mode: CanvasToolMode) {
        val state = _uiState.value
        val targetMode = if (mode == state.toolMode && mode != CanvasToolMode.PAN_ZOOM) {
            CanvasToolMode.PAN_ZOOM
        } else {
            mode
        }
        var beforeBmp = state.compareBeforeBitmap
        var revBBmp = state.revisionBBitmap
        var diffBmp = state.compareDiffBitmap
        if (targetMode == CanvasToolMode.COMPARE && beforeBmp == null) {
            beforeBmp = state.activeVisualBitmap
        } else if (state.toolMode == CanvasToolMode.COMPARE && targetMode != CanvasToolMode.COMPARE) {
            beforeBmp = null
            revBBmp = null
            diffBmp = null
        }

        val enteringToolFromPan = state.toolMode == CanvasToolMode.PAN_ZOOM && targetMode != CanvasToolMode.PAN_ZOOM
        val leavingToolToPan = state.toolMode != CanvasToolMode.PAN_ZOOM && targetMode == CanvasToolMode.PAN_ZOOM

        var nextPanelOpen = state.isSidePanelOpen
        var nextBarHidden = state.isToolBarHiddenByPanel

        if (enteringToolFromPan) {
            if (state.settings.autoCollapsePanelOnTool && state.isSidePanelOpen) {
                panelWasOpenBeforeTool = true
                nextPanelOpen = false
                nextBarHidden = false
            } else {
                nextBarHidden = state.isSidePanelOpen
            }
        } else if (leavingToolToPan) {
            if (panelWasOpenBeforeTool) {
                nextPanelOpen = true
                panelWasOpenBeforeTool = false
            }
            nextBarHidden = false
        } else if (targetMode != CanvasToolMode.PAN_ZOOM) {
            // Switching directly between two tools while panel might have been reopened
            if (state.settings.autoCollapsePanelOnTool && state.isSidePanelOpen) {
                nextPanelOpen = false
            }
            nextBarHidden = nextPanelOpen
        }

        _uiState.update {
            it.copy(
                toolMode = targetMode,
                isSidePanelOpen = nextPanelOpen,
                isToolBarHiddenByPanel = nextBarHidden,
                compareBeforeBitmap = beforeBmp,
                revisionBBitmap = revBBmp,
                compareDiffBitmap = diffBmp
            )
        }
    }

    fun setCompareSplit(split: Float) {
        _uiState.update { it.copy(compareSplit = split.coerceIn(0.05f, 0.95f)) }
    }

    fun setMeasureUnit(unit: MeasureUnit) {
        _uiState.update { it.copy(measureUnit = unit) }
    }

    private fun persistAnnotationsAsync(fileName: String?, pageIndex: Int, strokes: List<AnnotationStroke>) {
        val store = annotationStore ?: return
        val docId = _uiState.value.currentDocId.ifBlank { fileName }
        if (docId.isNullOrBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            store.saveForDocument(docId, pageIndex, strokes)
        }
    }

    fun eraseAnnotationsNear(normX: Float, normY: Float, radiusNorm: Float) {
        val rSq = radiusNorm * radiusNorm
        var updatedList: List<AnnotationStroke>? = null
        var docName: String? = null
        var pageIdx = 0
        _uiState.update { state ->
            if (state.annotations.isEmpty()) return@update state
            val remaining = state.annotations.filterNot { stroke ->
                com.designviewer.app.model.CanvasDomainOps.strokeHitsPoint(stroke.points, normX, normY, rSq)
            }
            if (remaining.size == state.annotations.size) {
                state
            } else {
                pushAnnotationUndo(state.annotations)
                updatedList = remaining
                docName = state.document?.fileName
                pageIdx = state.currentPageIndex
                state.copy(
                    annotations = remaining,
                    canUndoAnnotations = annotationHistory.canUndo,
                    canRedoAnnotations = annotationHistory.canRedo
                )
            }
        }
        updatedList?.let { persistAnnotationsAsync(docName, pageIdx, it) }
    }

    fun snapshotCompareBefore() {
        val bmp = _uiState.value.activeVisualBitmap ?: return
        val strings = stringsFor(_uiState.value.settings.language)
        _uiState.update { it.copy(compareBeforeBitmap = bmp, statusMessage = strings.beforeSnapshotUpdated) }
    }

    private fun pushAnnotationUndo(current: List<AnnotationStroke>) {
        annotationHistory.push(current)
    }

    fun addAnnotationStroke(stroke: AnnotationStroke) {
        var updatedList: List<AnnotationStroke>? = null
        var docName: String? = null
        var pageIdx = 0
        _uiState.update { state ->
            pushAnnotationUndo(state.annotations)
            val next = state.annotations + stroke
            updatedList = next
            docName = state.document?.fileName
            pageIdx = state.currentPageIndex
            state.copy(
                annotations = next,
                showAnnotations = true,
                canUndoAnnotations = annotationHistory.canUndo,
                canRedoAnnotations = annotationHistory.canRedo
            )
        }
        updatedList?.let { persistAnnotationsAsync(docName, pageIdx, it) }
    }

    fun undoAnnotation() {
        var updatedList: List<AnnotationStroke>? = null
        var docName: String? = null
        var pageIdx = 0
        _uiState.update { state ->
            val prev = annotationHistory.undo(state.annotations) ?: return@update state
            updatedList = prev
            docName = state.document?.fileName
            pageIdx = state.currentPageIndex
            state.copy(
                annotations = prev,
                showAnnotations = true,
                canUndoAnnotations = annotationHistory.canUndo,
                canRedoAnnotations = annotationHistory.canRedo,
                toastHasUndoSketches = false
            )
        }
        updatedList?.let { persistAnnotationsAsync(docName, pageIdx, it) }
    }

    fun redoAnnotation() {
        var updatedList: List<AnnotationStroke>? = null
        var docName: String? = null
        var pageIdx = 0
        _uiState.update { state ->
            val next = annotationHistory.redo(state.annotations) ?: return@update state
            updatedList = next
            docName = state.document?.fileName
            pageIdx = state.currentPageIndex
            state.copy(
                annotations = next,
                showAnnotations = true,
                canUndoAnnotations = annotationHistory.canUndo,
                canRedoAnnotations = annotationHistory.canRedo
            )
        }
        updatedList?.let { persistAnnotationsAsync(docName, pageIdx, it) }
    }

    fun clearAnnotations() {
        val state = _uiState.value
        if (state.annotations.isEmpty()) return
        val strings = stringsFor(state.settings.language)
        if (state.annotations.isNotEmpty()) {
            val docKey = activeVersionHistoryKey(state)
            val pageIdx = state.currentPageIndex
            val visIds = when (state.document) {
                is LoadedDesignDocument.Ai -> state.aiVisibleLayerIds
                is LoadedDesignDocument.Psd -> state.psdVisibleLayerIds
                else -> emptySet()
            }
            val ordIds = when (state.document) {
                is LoadedDesignDocument.Ai -> state.aiOrderedLayers.map { it.objectNumber }
                is LoadedDesignDocument.Psd -> state.psdOrderedLayers.map { it.id }
                else -> emptyList()
            }
            if (!docKey.isNullOrBlank()) {
                val vhStore = versionHistoryStore
                val prevAnnotations = state.annotations
                viewModelScope.launch {
                    val snapList = withContext(Dispatchers.IO) {
                        vhStore?.saveSnapshot(
                            docKey = docKey,
                            label = "Auto before clear",
                            isAutoSave = true,
                            pageIndex = pageIdx,
                            annotations = prevAnnotations,
                            visibleLayerIds = visIds,
                            layerOrder = ordIds
                        )
                    }
                    if (snapList != null && _uiState.value.document === state.document) {
                        _uiState.update { it.copy(versionSnapshots = snapList) }
                    }
                }
            }
        }
        pushAnnotationUndo(state.annotations)
        _uiState.update {
            it.copy(
                annotations = emptyList(),
                canUndoAnnotations = annotationHistory.canUndo,
                canRedoAnnotations = annotationHistory.canRedo,
                statusMessage = strings.sketchesCleared,
                toastHasUndoSketches = true
            )
        }
        persistAnnotationsAsync(state.document?.fileName, state.currentPageIndex, emptyList())
    }

    fun toggleShowAnnotations() {
        _uiState.update { it.copy(showAnnotations = !it.showAnnotations) }
    }

    fun setActiveStrokeColor(argb: Int) {
        _uiState.update { it.copy(activeColorArgb = argb, isEraser = false) }
    }

    fun setActiveStrokeWidthNorm(widthNorm: Float) {
        _uiState.update { it.copy(activeStrokeNorm = widthNorm) }
    }

    fun setAnnotationTool(tool: AnnotationToolType) {
        _uiState.update { it.copy(activeAnnotationTool = tool, isEraser = false) }
    }

    fun toggleEraser() {
        _uiState.update { it.copy(isEraser = !it.isEraser) }
    }

    fun toggleModel3dPart(partId: Int) {
        _uiState.update { state ->
            val updated = if (partId in state.model3dVisiblePartIds) {
                state.model3dVisiblePartIds - partId
            } else {
                state.model3dVisiblePartIds + partId
            }
            state.copy(model3dVisiblePartIds = updated)
        }
    }

    fun toggleModel3dPartGroup(partIds: Set<Int>) {
        if (partIds.isEmpty()) return
        _uiState.update { state ->
            val anyVisible = partIds.any { it in state.model3dVisiblePartIds }
            val updated = if (anyVisible) {
                state.model3dVisiblePartIds - partIds
            } else {
                state.model3dVisiblePartIds + partIds
            }
            state.copy(model3dVisiblePartIds = updated)
        }
    }

    fun soloModel3dParts(targetIds: Set<Int>) {
        val doc = (_uiState.value.document as? LoadedDesignDocument.Model3D)?.document ?: return
        val valid = doc.parts.map { it.id }.toSet()
        val effective = targetIds.intersect(valid)
        if (effective.isEmpty()) return
        _uiState.update { state ->
            val prev = preSoloModel3dParts
            if (prev != null && state.model3dVisiblePartIds == effective) {
                preSoloModel3dParts = null
                state.copy(model3dVisiblePartIds = prev, model3dSoloActive = false)
            } else {
                if (prev == null) {
                    preSoloModel3dParts = state.model3dVisiblePartIds
                }
                state.copy(model3dVisiblePartIds = effective, model3dSoloActive = true)
            }
        }
    }

    fun clearModel3dSolo() {
        val prev = preSoloModel3dParts ?: return
        preSoloModel3dParts = null
        _uiState.update { it.copy(model3dVisiblePartIds = prev, model3dSoloActive = false) }
    }

    fun setAllModel3dParts(visible: Boolean) {
        val doc = (_uiState.value.document as? LoadedDesignDocument.Model3D)?.document ?: return
        val next = if (visible) doc.parts.map { it.id }.toSet() else emptySet()
        preSoloModel3dParts = null
        _uiState.update { it.copy(model3dVisiblePartIds = next, model3dSoloActive = false) }
    }

    fun applyModel3dVisibleParts(partIds: Set<Int>) {
        val doc = (_uiState.value.document as? LoadedDesignDocument.Model3D)?.document ?: return
        val valid = doc.parts.map { it.id }.toSet()
        val filtered = partIds.intersect(valid)
        if (filtered.isNotEmpty()) {
            _uiState.update { it.copy(model3dVisiblePartIds = filtered) }
        }
    }

    fun saveModel3dViewpoint(
        name: String,
        yawDeg: Float,
        pitchDeg: Float,
        distanceFactor: Float,
        panX: Float,
        panY: Float
    ) {
        val state = _uiState.value
        val strings = stringsFor(state.settings.language)
        val cleanName = name.trim().ifBlank {
            String.format(strings.viewpointDefaultFormat, state.reviewBundle.viewpoints.size + 1)
        }
        val vp = Model3DViewpoint(
            id = "vp_${System.currentTimeMillis()}_${state.reviewBundle.viewpoints.size + 1}",
            name = cleanName,
            yawDeg = yawDeg,
            pitchDeg = pitchDeg,
            distanceFactor = distanceFactor,
            panX = panX,
            panY = panY,
            visiblePartIds = state.model3dVisiblePartIds
        )
        updateAndPersistBundle { it.copy(viewpoints = it.viewpoints + vp) }
        _uiState.update { it.copy(statusMessage = "${strings.viewpointSavedToast}: $cleanName") }
    }

    fun deleteModel3dViewpoint(viewpointId: String) {
        updateAndPersistBundle { bundle ->
            bundle.copy(viewpoints = bundle.viewpoints.filterNot { it.id == viewpointId })
        }
    }

    fun setMeasureMode(mode: MeasureMode) {
        _uiState.update {
            it.copy(
                measureMode = mode,
                measureLine = null,
                measurePoints = emptyList(),
                detectedScaleBar = null
            )
        }
    }

    fun updateMeasureLine(line: MeasureLine) {
        _uiState.update {
            it.copy(
                measureLine = line,
                measurePoints = listOf(line.start, line.end),
                detectedScaleBar = null
            )
        }
    }

    fun addMeasurePoint(point: Pair<Float, Float>) {
        _uiState.update { state ->
            if (state.measureMode == MeasureMode.LINE) {
                val updated = (state.measurePoints + point).takeLast(2)
                val line = if (updated.size == 2) MeasureLine(updated[0], updated[1]) else null
                state.copy(measurePoints = updated, measureLine = line, detectedScaleBar = null)
            } else {
                state.copy(measurePoints = state.measurePoints + point, detectedScaleBar = null)
            }
        }
    }

    fun moveMeasurePoint(index: Int, point: Pair<Float, Float>) {
        _uiState.update { state ->
            val currentPts = if (state.measureMode == MeasureMode.LINE && state.measureLine != null && state.measurePoints.size < 2) {
                listOf(state.measureLine.start, state.measureLine.end)
            } else {
                state.measurePoints
            }
            if (index !in currentPts.indices) return@update state
            val mutable = currentPts.toMutableList()
            mutable[index] = point
            val line = if (state.measureMode == MeasureMode.LINE && mutable.size >= 2) {
                MeasureLine(mutable[0], mutable[1])
            } else {
                state.measureLine
            }
            state.copy(measurePoints = mutable, measureLine = line, detectedScaleBar = null)
        }
    }

    fun undoMeasurePoint() {
        _uiState.update { state ->
            if (state.measureMode == MeasureMode.LINE) {
                state.copy(measureLine = null, measurePoints = emptyList(), detectedScaleBar = null)
            } else if (state.measurePoints.isEmpty()) {
                state
            } else {
                val dropped = state.measurePoints.dropLast(1)
                state.copy(measurePoints = dropped, detectedScaleBar = null)
            }
        }
    }

    fun setCalibration(calibration: ScaleCalibration) {
        val state = _uiState.value
        val docName = state.document?.fileName
        val docId = state.currentDocId.ifBlank { docName }
        if (docId != null) {
            appPrefs?.saveCalibrationForDocId(docId, calibration)
        }
        val strings = stringsFor(state.settings.language)
        val toast = calibration.scaleRatio?.let { ratio ->
            strings.scaleRatioDetectedFormat.format(ratio)
        } ?: strings.scaleCalibratedToast
        _uiState.update {
            it.copy(
                calibration = calibration,
                detectedScaleBar = null,
                statusMessage = toast
            )
        }
    }

    fun applyScaleRatio(ratioDenominator: Int) {
        val state = _uiState.value
        val widthPt = state.currentPageWidthPt ?: return
        val cal = ToolMath.calibrationFromRatio(widthPt, ratioDenominator) ?: return
        setCalibration(cal)
    }

    fun clearDetectedScaleBar() {
        _uiState.update { it.copy(detectedScaleBar = null) }
    }

    fun clearMeasure() {
        _uiState.update {
            it.copy(
                measureLine = null,
                measurePoints = emptyList(),
                detectedScaleBar = null
            )
        }
    }

    private fun autoDetectPdfScaleRatioSilent(doc: LoadedDesignDocument.Ai) {
        viewModelScope.launch {
            val widthPt = doc.document.artboards.firstOrNull()?.widthPt ?: return@launch
            val hints = withContext(Dispatchers.IO) {
                ScaleDetector.scanPdfForScaleHints(
                    pdfFile = doc.document.pdfFilePath?.let(::File),
                    pdfBytes = doc.document.pdfBytes,
                    layerNames = doc.document.layers.map { it.name },
                    title = doc.document.title
                )
            }
            val ratio = hints.scaleRatio ?: return@launch
            val cal = ToolMath.calibrationFromRatio(widthPt, ratio) ?: return@launch
            if (_uiState.value.document === doc && _uiState.value.calibration == null) {
                val docId = _uiState.value.currentDocId.ifBlank { doc.fileName }
                appPrefs?.saveCalibrationForDocId(docId, cal)
                _uiState.update { it.copy(calibration = cal) }
            }
        }
    }

    fun detectScaleBarOrRatio() {
        val state = _uiState.value
        if (state.isDetectingScale) return
        val doc = state.document ?: return
        val bitmap = state.activeVisualBitmap
        val strings = stringsFor(state.settings.language)

        _uiState.update { it.copy(isDetectingScale = true, detectedScaleBar = null) }
        scaleDetectJob?.cancel()
        scaleDetectJob = viewModelScope.launch {
            try {
                // 1. Check PDF/AI text, metadata & layer names for scale ratio and scale-bar numbers
                val hints = if (doc is LoadedDesignDocument.Ai) {
                    withContext(Dispatchers.IO) {
                        ScaleDetector.scanPdfForScaleHints(
                            pdfFile = doc.document.pdfFilePath?.let(::File),
                            pdfBytes = doc.document.pdfBytes,
                            layerNames = doc.document.layers.map { it.name },
                            title = doc.document.title
                        )
                    }
                } else {
                    null
                }

                // 2. Run visual scale bar detector on downscaled rendered bitmap (max 1600px on longest side)
                val visualBar = if (bitmap != null && !bitmap.isRecycled && bitmap.width > 0 && bitmap.height > 0) {
                    withContext(Dispatchers.Default) {
                        val maxDim = 1600
                        val maxSide = maxOf(bitmap.width, bitmap.height)
                        val scaleFactor = if (maxSide > maxDim) maxDim.toFloat() / maxSide.toFloat() else 1f
                        val targetW = (bitmap.width * scaleFactor).roundToInt().coerceAtLeast(1)
                        val targetH = (bitmap.height * scaleFactor).roundToInt().coerceAtLeast(1)
                        val sampleBmp = if (targetW < bitmap.width || targetH < bitmap.height) {
                            Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
                        } else {
                            bitmap
                        }
                        try {
                            val pixels = IntArray(sampleBmp.width * sampleBmp.height)
                            sampleBmp.getPixels(pixels, 0, sampleBmp.width, 0, 0, sampleBmp.width, sampleBmp.height)
                            ScaleDetector.detectVisualScaleBar(pixels, sampleBmp.width, sampleBmp.height)
                        } finally {
                            if (sampleBmp !== bitmap) sampleBmp.recycle()
                        }
                    }
                } else {
                    null
                }

                if (_uiState.value.document !== doc) return@launch

                val widthPt = _uiState.value.currentPageWidthPt
                val aspectRatio = _uiState.value.canvasAspectRatio
                val ratioCal = if (hints?.scaleRatio != null && widthPt != null) {
                    ToolMath.calibrationFromRatio(widthPt, hints.scaleRatio)
                } else {
                    null
                }

                val enrichedBar = visualBar?.copy(
                    suggestedRealValue = hints?.barValue,
                    suggestedUnit = hints?.barUnit
                )

                when {
                    enrichedBar != null -> {
                        val snappedLine = MeasureLine(enrichedBar.startNorm, enrichedBar.endNorm)
                        // If PDF also contained an exact 1:N ratio, apply it directly; otherwise if PDF had a scale-bar value, pre-calibrate!
                        val autoCal = ratioCal ?: run {
                            val v = enrichedBar.suggestedRealValue
                            val u = enrichedBar.suggestedUnit
                            val isoLen = snappedLine.isotropicLength(aspectRatio)
                            if (v != null && u != null && v > 0f && isoLen > 0.002f) {
                                ScaleCalibration(
                                    normDistancePerUnit = isoLen / v,
                                    unitLabel = u.label,
                                    sourceLabel = strings.scaleBarLengthTitle
                                )
                            } else {
                                null
                            }
                        }
                        if (autoCal != null) {
                            val docId = state.currentDocId.ifBlank { doc.fileName }
                            appPrefs?.saveCalibrationForDocId(docId, autoCal)
                        }
                        val toastMsg = if (ratioCal != null && hints?.scaleRatio != null) {
                            strings.scaleRatioDetectedFormat.format(hints.scaleRatio)
                        } else {
                            strings.scaleBarFoundToast
                        }
                        _uiState.update {
                            it.copy(
                                isDetectingScale = false,
                                detectedScaleBar = enrichedBar,
                                measureMode = MeasureMode.LINE,
                                measureLine = snappedLine,
                                measurePoints = listOf(enrichedBar.startNorm, enrichedBar.endNorm),
                                measureUnit = enrichedBar.suggestedUnit ?: it.measureUnit,
                                calibration = autoCal ?: it.calibration,
                                statusMessage = toastMsg
                            )
                        }
                    }

                    ratioCal != null && hints?.scaleRatio != null -> {
                        val docId = state.currentDocId.ifBlank { doc.fileName }
                        appPrefs?.saveCalibrationForDocId(docId, ratioCal)
                        _uiState.update {
                            it.copy(
                                isDetectingScale = false,
                                detectedScaleBar = null,
                                calibration = ratioCal,
                                statusMessage = strings.scaleRatioDetectedFormat.format(hints.scaleRatio)
                            )
                        }
                    }

                    else -> {
                        _uiState.update {
                            it.copy(
                                isDetectingScale = false,
                                detectedScaleBar = null,
                                statusMessage = strings.scaleBarNotFoundToast
                            )
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                _uiState.update {
                    it.copy(
                        isDetectingScale = false,
                        statusMessage = strings.scaleBarNotFoundToast
                    )
                }
            } finally {
                if (_uiState.value.document === doc && _uiState.value.isDetectingScale) {
                    _uiState.update { it.copy(isDetectingScale = false) }
                }
            }
        }
    }

    fun sampleColorAt(normX: Float, normY: Float) {
        val bmp = _uiState.value.activeVisualBitmap ?: return
        val px = (normX * (bmp.width - 1)).roundToInt().coerceIn(0, bmp.width - 1)
        val py = (normY * (bmp.height - 1)).roundToInt().coerceIn(0, bmp.height - 1)
        val pixel = bmp.getPixel(px, py)
        _uiState.update {
            it.copy(
                sampledColor = ToolMath.formatColorInfo(pixel),
                sampledPointNorm = normX to normY
            )
        }
    }

    // ---- Layer Toggles, Solo & Presets ----

    fun toggleAiLayer(objectNumber: Int) {
        preSoloLayersSnapshot = null
        val state = _uiState.value
        val doc = (state.document as? LoadedDesignDocument.Ai)?.document ?: return
        val currentLayers = state.aiOrderedLayers.ifEmpty { doc.layers }
        val updated = if (objectNumber in state.aiVisibleLayerIds) {
            state.aiVisibleLayerIds - objectNumber
        } else {
            val ancestors = collectAncestorOcgIds(currentLayers, setOf(objectNumber))
            state.aiVisibleLayerIds + objectNumber + ancestors
        }
        layerManager.pushAiUndoSnapshot(state, doc)
        applyAiLayerState(doc, updated, currentLayers)
    }

    fun setAllAiLayers(visible: Boolean) {
        preSoloLayersSnapshot = null
        val state = _uiState.value
        val doc = (state.document as? LoadedDesignDocument.Ai)?.document ?: return
        val currentLayers = state.aiOrderedLayers.ifEmpty { doc.layers }
        val updated = if (visible) currentLayers.map { it.objectNumber }.toSet() else emptySet()
        if (updated == state.aiVisibleLayerIds) return
        layerManager.pushAiUndoSnapshot(state, doc)
        applyAiLayerState(doc, updated, currentLayers)
    }

    fun toggleAiLayerGroup(objectNumbers: Set<Int>) {
        if (objectNumbers.isEmpty()) return
        preSoloLayersSnapshot = null
        val state = _uiState.value
        val doc = (state.document as? LoadedDesignDocument.Ai)?.document ?: return
        val currentLayers = state.aiOrderedLayers.ifEmpty { doc.layers }
        val allVisible = objectNumbers.all { it in state.aiVisibleLayerIds }
        val updated = if (allVisible) {
            state.aiVisibleLayerIds - objectNumbers
        } else {
            val ancestors = collectAncestorOcgIds(currentLayers, objectNumbers)
            state.aiVisibleLayerIds + objectNumbers + ancestors
        }
        layerManager.pushAiUndoSnapshot(state, doc)
        applyAiLayerState(doc, updated, currentLayers)
    }

    fun exitSolo() {
        val restored = preSoloLayersSnapshot ?: return
        preSoloLayersSnapshot = null
        val state = _uiState.value
        when (val doc = state.document) {
            is LoadedDesignDocument.Ai -> {
                val currentLayers = state.aiOrderedLayers.ifEmpty { doc.document.layers }
                applyAiLayerState(doc.document, restored, currentLayers)
            }
            is LoadedDesignDocument.Psd -> {
                val currentLayers = state.psdOrderedLayers.ifEmpty { doc.document.layers }
                applyPsdLayerState(doc.document, restored, orderedLayers = currentLayers)
            }
            else -> Unit
        }
    }

    fun soloAiLayers(targetIds: Set<Int>) {
        val state = _uiState.value
        val doc = (state.document as? LoadedDesignDocument.Ai)?.document ?: return
        val currentLayers = state.aiOrderedLayers.ifEmpty { doc.layers }
        val effectiveTarget = targetIds + collectAncestorOcgIds(currentLayers, targetIds)
        val prevSolo = preSoloLayersSnapshot
        val next = if (state.aiVisibleLayerIds == effectiveTarget && prevSolo != null) {
            preSoloLayersSnapshot = null
            prevSolo
        } else {
            preSoloLayersSnapshot = state.aiVisibleLayerIds
            effectiveTarget
        }
        layerManager.pushAiUndoSnapshot(state, doc)
        applyAiLayerState(doc, next, currentLayers)
    }

    fun moveAiLayerBlock(
        sourceObjNums: Set<Int>,
        targetObjNums: Set<Int>,
        placeAfterTarget: Boolean,
        adoptTargetPlacement: Boolean = true
    ) {
        val state = _uiState.value
        val doc = (state.document as? LoadedDesignDocument.Ai)?.document ?: return
        val currentLayers = state.aiOrderedLayers.ifEmpty { doc.layers }
        val reordered = LayerHierarchyOps.moveAiBlock(
            layers = currentLayers,
            sourceObjNums = sourceObjNums,
            targetObjNums = targetObjNums,
            placeAfterTarget = placeAfterTarget,
            adoptTargetPlacement = adoptTargetPlacement
        )
        if (reordered == currentLayers) return
        layerManager.pushAiUndoSnapshot(state, doc)
        applyAiLayerState(doc, state.aiVisibleLayerIds, reordered)
        notifyStatus(stringsFor(state.settings.language).movedToast)
    }

    fun moveAiLayerIntoGroup(
        sourceObjNums: Set<Int>,
        targetGroupPath: List<String>,
        targetParentObjNum: Int?
    ) {
        val state = _uiState.value
        val doc = (state.document as? LoadedDesignDocument.Ai)?.document ?: return
        val currentLayers = state.aiOrderedLayers.ifEmpty { doc.layers }
        val reordered = LayerHierarchyOps.moveAiIntoGroup(
            layers = currentLayers,
            sourceObjNums = sourceObjNums,
            targetGroupPath = targetGroupPath,
            targetParentObjNum = targetParentObjNum
        )
        if (reordered == currentLayers) return
        layerManager.pushAiUndoSnapshot(state, doc)
        applyAiLayerState(doc, state.aiVisibleLayerIds, reordered)
        notifyStatus(stringsFor(state.settings.language).movedToast)
    }

    fun invertVisibleLayers() {
        preSoloLayersSnapshot = null
        val state = _uiState.value
        when (val doc = state.document) {
            is LoadedDesignDocument.Ai -> {
                val currentLayers = state.aiOrderedLayers.ifEmpty { doc.document.layers }
                val allIds = currentLayers.map { it.objectNumber }.toSet()
                val inverted = allIds - state.aiVisibleLayerIds
                val withAncestors = inverted + collectAncestorOcgIds(currentLayers, inverted)
                layerManager.pushAiUndoSnapshot(state, doc.document)
                applyAiLayerState(doc.document, withAncestors, currentLayers)
            }
            is LoadedDesignDocument.Psd -> {
                val currentLayers = state.psdOrderedLayers.ifEmpty { doc.document.layers }
                val allIds = currentLayers.map { it.id }.toSet()
                // Spec 5.9: Aan <-> Uit, Gedimd -> Aan
                val fullOn = state.psdVisibleLayerIds - state.psdDimmedLayerIds
                val inverted = (allIds - state.psdVisibleLayerIds) + state.psdDimmedLayerIds
                layerManager.pushPsdUndoSnapshot(state, doc.document)
                applyPsdLayerState(doc.document, inverted, dimmedIds = emptySet(), orderedLayers = currentLayers)
            }
            else -> Unit
        }
    }

    fun resetLayersToDefault() {
        preSoloLayersSnapshot = null
        val state = _uiState.value
        when (val doc = state.document) {
            is LoadedDesignDocument.Ai -> {
                val defaults = doc.document.layers.filter { it.initiallyVisible }.map { it.objectNumber }.toSet()
                val currentLayers = state.aiOrderedLayers.ifEmpty { doc.document.layers }
                if (defaults != state.aiVisibleLayerIds || currentLayers != doc.document.layers) {
                layerManager.pushAiUndoSnapshot(state, doc.document)
                    applyAiLayerState(doc.document, defaults, doc.document.layers)
                }
            }
            is LoadedDesignDocument.Psd -> {
                val defaults = doc.document.layers.filter { it.initiallyVisible }.map { it.id }.toSet()
                val currentLayers = state.psdOrderedLayers.ifEmpty { doc.document.layers }
                if (defaults != state.psdVisibleLayerIds ||
                    state.psdDimmedLayerIds.isNotEmpty() ||
                    state.psdLayerOpacities.isNotEmpty() ||
                    currentLayers != doc.document.layers
                ) {
                layerManager.pushPsdUndoSnapshot(state, doc.document)
                    _uiState.update { it.copy(psdLayerOpacities = emptyMap()) }
                    applyPsdLayerState(
                        doc = doc.document,
                        visibleIds = defaults,
                        dimmedIds = emptySet(),
                        opacityOverrides = emptyMap(),
                        orderedLayers = doc.document.layers
                    )
                }
            }
            else -> Unit
        }
    }

    fun undoLayerChange() {
        if (!layerHistory.canUndo) return
        preSoloLayersSnapshot = null
        val state = _uiState.value
        val currentSnap = when (val doc = state.document) {
            is LoadedDesignDocument.Ai -> com.designviewer.app.model.LayerManager.LayerHistorySnapshot(
                visibleIds = state.aiVisibleLayerIds,
                dimmedIds = state.psdDimmedLayerIds,
                aiLayers = state.aiOrderedLayers.ifEmpty { doc.document.layers },
                psdLayers = null
            )
            is LoadedDesignDocument.Psd -> com.designviewer.app.model.LayerManager.LayerHistorySnapshot(
                visibleIds = state.psdVisibleLayerIds,
                dimmedIds = state.psdDimmedLayerIds,
                aiLayers = null,
                psdLayers = state.psdOrderedLayers.ifEmpty { doc.document.layers }
            )
            else -> return
        }
        val previous = layerHistory.undo(currentSnap) ?: return
        when (val doc = state.document) {
            is LoadedDesignDocument.Ai ->
                applyAiLayerState(doc.document, previous.visibleIds, previous.aiLayers ?: doc.document.layers)
            is LoadedDesignDocument.Psd ->
                applyPsdLayerState(
                    doc = doc.document,
                    visibleIds = previous.visibleIds,
                    dimmedIds = previous.dimmedIds,
                    opacityOverrides = state.psdLayerOpacities,
                    orderedLayers = previous.psdLayers ?: doc.document.layers
                )
            else -> Unit
        }
    }

    fun redoLayerChange() {
        if (!layerHistory.canRedo) return
        preSoloLayersSnapshot = null
        val state = _uiState.value
        val currentSnap = when (val doc = state.document) {
            is LoadedDesignDocument.Ai -> com.designviewer.app.model.LayerManager.LayerHistorySnapshot(
                visibleIds = state.aiVisibleLayerIds,
                dimmedIds = state.psdDimmedLayerIds,
                aiLayers = state.aiOrderedLayers.ifEmpty { doc.document.layers },
                psdLayers = null
            )
            is LoadedDesignDocument.Psd -> com.designviewer.app.model.LayerManager.LayerHistorySnapshot(
                visibleIds = state.psdVisibleLayerIds,
                dimmedIds = state.psdDimmedLayerIds,
                aiLayers = null,
                psdLayers = state.psdOrderedLayers.ifEmpty { doc.document.layers }
            )
            else -> return
        }
        val next = layerHistory.redo(currentSnap) ?: return
        when (val doc = state.document) {
            is LoadedDesignDocument.Ai ->
                applyAiLayerState(doc.document, next.visibleIds, next.aiLayers ?: doc.document.layers)
            is LoadedDesignDocument.Psd ->
                applyPsdLayerState(
                    doc = doc.document,
                    visibleIds = next.visibleIds,
                    dimmedIds = next.dimmedIds,
                    orderedLayers = next.psdLayers ?: doc.document.layers
                )
            else -> Unit
        }
    }

    fun saveLayerPreset(presetName: String) {
        val state = _uiState.value
        val doc = state.document ?: return
        val ids = when (doc) {
            is LoadedDesignDocument.Ai -> state.aiVisibleLayerIds
            is LoadedDesignDocument.Psd -> state.psdVisibleLayerIds
            else -> return
        }
        val updated = appPrefs?.savePreset(doc.fileName, presetName, ids) ?: return
        _uiState.update { it.copy(layerPresets = updated) }
    }

    fun applyLayerPreset(preset: LayerPreset) {
        preSoloLayersSnapshot = null
        val state = _uiState.value
        val doc = state.document ?: return
        val strings = stringsFor(state.settings.language)
        when (doc) {
            is LoadedDesignDocument.Ai -> {
                val currentLayers = state.aiOrderedLayers.ifEmpty { doc.document.layers }
                layerManager.pushAiUndoSnapshot(state, doc.document)
                applyAiLayerState(doc.document, preset.visibleLayerIds, currentLayers)
                notifyStatus("${strings.viewsLabel}: ${preset.name}")
            }
            is LoadedDesignDocument.Psd -> {
                val currentLayers = state.psdOrderedLayers.ifEmpty { doc.document.layers }
                layerManager.pushPsdUndoSnapshot(state, doc.document)
                applyPsdLayerState(doc.document, preset.visibleLayerIds, dimmedIds = emptySet(), orderedLayers = currentLayers)
                notifyStatus("${strings.viewsLabel}: ${preset.name}")
            }
            else -> Unit
        }
    }

    fun deleteLayerPreset(presetId: String) {
        val doc = _uiState.value.document ?: return
        val updated = appPrefs?.deletePreset(doc.fileName, presetId) ?: return
        _uiState.update { it.copy(layerPresets = updated) }
    }

    private fun applyAiLayerState(
        doc: AiDocument,
        visibleLayerIds: Set<Int>,
        orderedLayers: List<AiLayer>
    ) {
        val renderer = activeAiRenderer ?: run {
            _uiState.update {
                it.copy(
                    aiOrderedLayers = orderedLayers,
                    aiVisibleLayerIds = visibleLayerIds,
                    canUndoLayers = layerHistory.canUndo,
                    canRedoLayers = layerHistory.canRedo,
                    isSoloActive = preSoloLayersSnapshot != null
                )
            }
            return
        }
        val patchInfo = doc.ocpPatchInfo ?: run {
            _uiState.update {
                it.copy(
                    aiOrderedLayers = orderedLayers,
                    aiVisibleLayerIds = visibleLayerIds,
                    canUndoLayers = layerHistory.canUndo,
                    canRedoLayers = layerHistory.canRedo,
                    isSoloActive = preSoloLayersSnapshot != null
                )
            }
            return
        }

        val fileName = _uiState.value.document?.fileName ?: ""
        val pageIndex = _uiState.value.currentPageIndex
        val orderSig = orderSignatureFor(doc, orderedLayers)
        val isCustomOrder = orderSig != 0
        val cacheKey = AiRenderCacheKey(pageIndex, visibleLayerIds, orderSig)

        aiRenderJob?.cancel()
        tileRenderJob?.cancel()
        prefetchJob?.cancel()

        val cached = aiBitmapCache.get(cacheKey)
        if (cached != null) {
            _uiState.update {
                it.copy(
                    aiOrderedLayers = orderedLayers,
                    aiVisibleLayerIds = visibleLayerIds,
                    aiCurrentBitmap = cached,
                    highResRegion = null,
                    isAiRendering = false,
                    canUndoLayers = layerHistory.canUndo,
                    canRedoLayers = layerHistory.canRedo,
                    isSoloActive = preSoloLayersSnapshot != null
                )
            }
            return
        }

        _uiState.update {
            it.copy(
                aiOrderedLayers = orderedLayers,
                aiVisibleLayerIds = visibleLayerIds,
                highResRegion = null,
                isAiRendering = true,
                canUndoLayers = layerHistory.canUndo,
                canRedoLayers = layerHistory.canRedo,
                isSoloActive = preSoloLayersSnapshot != null
            )
        }

        aiRenderJob = viewModelScope.launch {
            try {
                delay(80L)
                if (!isActive) return@launch

                val diskKey = if (!isCustomOrder) {
                    diskCache?.buildKey(fileName, doc.pdfByteLength, pageIndex, visibleLayerIds)
                } else {
                    null
                }
                val diskHit = withContext(Dispatchers.IO) { diskKey?.let { diskCache?.get(it) } }
                if (diskHit != null && isActive) {
                    aiBitmapCache.put(cacheKey, diskHit)
                    _uiState.update { it.copy(aiCurrentBitmap = diskHit, isAiRendering = false) }
                    return@launch
                }

                // Brief coalesce window for rapid multi-layer tapping before patching PDF
                delay(140L)
                if (!isActive) return@launch

                val fastDoc = lastAiRenderDurationMs in 1L..140L
                withContext(Dispatchers.IO) {
                    val patch = if (isCustomOrder) {
                        renderer.withBasePdfFile { pdfFile, baseLen ->
                            AiPdfLayerPatcher.buildIncrementalUpdate(
                                basePdfLength = baseLen,
                                patchInfo = patchInfo,
                                visibleObjectNumbers = visibleLayerIds,
                                allLayers = orderedLayers,
                                basePdfFile = pdfFile,
                                activePageIndex = pageIndex,
                                desiredOrderTopToBottom = orderedLayers.map { it.objectNumber }
                            )
                        }
                    } else {
                        AiPdfLayerPatcher.buildIncrementalUpdate(
                            basePdfLength = doc.pdfByteLength,
                            patchInfo = patchInfo,
                            visibleObjectNumbers = visibleLayerIds,
                            allLayers = orderedLayers
                        )
                    }
                    renderer.applyLayerPatch(patch)
                }
                if (!isActive) return@launch

                if (!fastDoc) {
                    val preview = withContext(Dispatchers.IO) {
                        renderer.renderPage(pageIndex, targetMaxDimPx = 900)
                    }
                    if (!isActive) return@launch
                    _uiState.update { it.copy(aiCurrentBitmap = preview) }
                }

                val hd = withContext(Dispatchers.IO) {
                    val t0 = SystemClock.elapsedRealtime()
                    renderer.renderPage(pageIndex, targetMaxDimPx = 2200).also {
                        lastAiRenderDurationMs = SystemClock.elapsedRealtime() - t0
                    }
                }
                if (!isActive) return@launch
                aiBitmapCache.put(cacheKey, hd)
                _uiState.update {
                    it.copy(
                        aiCurrentBitmap = hd,
                        isAiRendering = false
                    )
                }
                persistToDiskAsync(diskKey, hd)
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                val strings = stringsFor(_uiState.value.settings.language)
                _uiState.update {
                    it.copy(
                        isAiRendering = false,
                        statusMessage = t.message ?: strings.failedToUpdateLayerVisibility
                    )
                }
            }
        }
    }

    private fun prefetchNextAiPage(
        doc: LoadedDesignDocument.Ai,
        currentPage: Int,
        totalPages: Int,
        visibleLayerIds: Set<Int>
    ) {
        val nextPage = currentPage + 1
        if (totalPages <= 1 || nextPage >= totalPages) return
        val renderer = activeAiRenderer ?: return
        val nextKey = AiRenderCacheKey(nextPage, visibleLayerIds)
        if (aiBitmapCache.get(nextKey) != null) return

        prefetchJob?.cancel()
        prefetchJob = viewModelScope.launch {
            try {
                delay(350L)
                if (!isActive) return@launch
                val diskKey = diskCache?.buildKey(
                    doc.fileName,
                    doc.document.pdfByteLength,
                    nextPage,
                    visibleLayerIds
                )
                val bmp = withContext(Dispatchers.IO) {
                    diskKey?.let { diskCache?.get(it) }
                        ?: renderer.renderPage(nextPage, targetMaxDimPx = 2200)
                }
                if (!isActive) return@launch
                if (_uiState.value.document === doc && _uiState.value.aiVisibleLayerIds == visibleLayerIds) {
                    aiBitmapCache.put(nextKey, bmp)
                    persistToDiskAsync(diskKey, bmp)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                // Ignore background prefetch errors
            }
        }
    }

    fun togglePsdLayer(layerId: Int) {
        preSoloLayersSnapshot = null
        val state = _uiState.value
        val doc = (state.document as? LoadedDesignDocument.Psd)?.document ?: return
        val currentLayers = state.psdOrderedLayers.ifEmpty { doc.layers }
        val (nextVisible, nextDimmed) = com.designviewer.app.model.CanvasDomainOps.cyclePsdLayerVisibility(
            layerId = layerId,
            visibleIds = state.psdVisibleLayerIds,
            dimmedIds = state.psdDimmedLayerIds
        )
        layerManager.pushPsdUndoSnapshot(state, doc)
        applyPsdLayerState(doc, nextVisible, dimmedIds = nextDimmed, orderedLayers = currentLayers)
    }

    fun togglePsdLayerGroup(layerIds: Set<Int>) {
        if (layerIds.isEmpty()) return
        preSoloLayersSnapshot = null
        val state = _uiState.value
        val doc = (state.document as? LoadedDesignDocument.Psd)?.document ?: return
        val currentLayers = state.psdOrderedLayers.ifEmpty { doc.layers }
        val allFullOn = layerIds.all { it in state.psdVisibleLayerIds && it !in state.psdDimmedLayerIds }
        val anyVisible = layerIds.any { it in state.psdVisibleLayerIds }
        val (nextVisible, nextDimmed) = when {
            allFullOn -> (state.psdVisibleLayerIds + layerIds) to (state.psdDimmedLayerIds + layerIds)
            anyVisible -> (state.psdVisibleLayerIds - layerIds) to (state.psdDimmedLayerIds - layerIds)
            else -> (state.psdVisibleLayerIds + layerIds) to (state.psdDimmedLayerIds - layerIds)
        }
        layerManager.pushPsdUndoSnapshot(state, doc)
        applyPsdLayerState(doc, nextVisible, dimmedIds = nextDimmed, orderedLayers = currentLayers)
    }

    fun setAllPsdLayers(visible: Boolean) {
        preSoloLayersSnapshot = null
        val state = _uiState.value
        val doc = (state.document as? LoadedDesignDocument.Psd)?.document ?: return
        val currentLayers = state.psdOrderedLayers.ifEmpty { doc.layers }
        val updated = if (visible) currentLayers.map { it.id }.toSet() else emptySet()
        if (updated == state.psdVisibleLayerIds && state.psdDimmedLayerIds.isEmpty()) return
        layerManager.pushPsdUndoSnapshot(state, doc)
        applyPsdLayerState(doc, updated, dimmedIds = emptySet(), orderedLayers = currentLayers)
    }

    fun soloPsdLayer(layerId: Int) = soloPsdLayers(setOf(layerId))

    fun soloPsdLayers(target: Set<Int>) {
        val state = _uiState.value
        val doc = (state.document as? LoadedDesignDocument.Psd)?.document ?: return
        val currentLayers = state.psdOrderedLayers.ifEmpty { doc.layers }
        val prevSolo = preSoloLayersSnapshot
        val next = if (state.psdVisibleLayerIds == target && prevSolo != null) {
            preSoloLayersSnapshot = null
            prevSolo
        } else {
            preSoloLayersSnapshot = state.psdVisibleLayerIds
            target
        }
        // Spec 5.4: Solo forces target layers full-on (not dimmed) and is outside undo stack
        applyPsdLayerState(doc, next, dimmedIds = state.psdDimmedLayerIds - target, orderedLayers = currentLayers)
    }

    fun movePsdLayerBlock(
        sourceIds: Set<Int>,
        targetIds: Set<Int>,
        placeAfterInPanel: Boolean,
        adoptTargetGroup: Boolean = true
    ) {
        val state = _uiState.value
        val doc = (state.document as? LoadedDesignDocument.Psd)?.document ?: return
        val currentLayers = state.psdOrderedLayers.ifEmpty { doc.layers }
        val reordered = LayerHierarchyOps.movePsdBlock(
            layersBottomToTop = currentLayers,
            sourceIds = sourceIds,
            targetIds = targetIds,
            placeAfterInPanel = placeAfterInPanel,
            adoptTargetGroup = adoptTargetGroup
        )
        if (reordered == currentLayers) return
        layerManager.pushPsdUndoSnapshot(state, doc)
        applyPsdLayerState(doc, state.psdVisibleLayerIds, orderedLayers = reordered)
        notifyStatus(stringsFor(state.settings.language).movedToast)
    }

    fun movePsdLayerIntoGroup(
        sourceIds: Set<Int>,
        targetGroupPath: List<String>
    ) {
        val state = _uiState.value
        val doc = (state.document as? LoadedDesignDocument.Psd)?.document ?: return
        val currentLayers = state.psdOrderedLayers.ifEmpty { doc.layers }
        val reordered = LayerHierarchyOps.movePsdIntoGroup(
            layersBottomToTop = currentLayers,
            sourceIds = sourceIds,
            targetGroupPath = targetGroupPath
        )
        if (reordered == currentLayers) return
        layerManager.pushPsdUndoSnapshot(state, doc)
        applyPsdLayerState(doc, state.psdVisibleLayerIds, orderedLayers = reordered)
        notifyStatus(stringsFor(state.settings.language).movedToast)
    }

    fun setPsdLayerOpacity(layerId: Int, opacity: Int) {
        val state = _uiState.value
        val doc = (state.document as? LoadedDesignDocument.Psd)?.document ?: return
        val currentLayers = state.psdOrderedLayers.ifEmpty { doc.layers }
        val clamped = opacity.coerceIn(0, 255)
        val updatedOpacities = state.psdLayerOpacities + (layerId to clamped)
        val visibleIds = state.psdVisibleLayerIds + layerId
        applyPsdLayerState(doc, visibleIds, opacityOverrides = updatedOpacities, orderedLayers = currentLayers)
    }

    private fun applyPsdLayerState(
        doc: com.designviewer.app.model.PsdDocument,
        visibleIds: Set<Int>,
        dimmedIds: Set<Int> = _uiState.value.psdDimmedLayerIds,
        opacityOverrides: Map<Int, Int> = _uiState.value.psdLayerOpacities,
        orderedLayers: List<PsdLayer> = _uiState.value.psdOrderedLayers.ifEmpty { doc.layers }
    ) {
        val validDimmed = dimmedIds.intersect(visibleIds)
        _uiState.update {
            it.copy(
                psdOrderedLayers = orderedLayers,
                psdVisibleLayerIds = visibleIds,
                psdDimmedLayerIds = validDimmed,
                psdLayerOpacities = opacityOverrides,
                psdUseMergedPreview = false,
                canUndoLayers = layerHistory.canUndo,
                canRedoLayers = layerHistory.canRedo,
                isSoloActive = preSoloLayersSnapshot != null
            )
        }
        psdRenderJob?.cancel()
        psdRenderJob = viewModelScope.launch {
            val bmp = withContext(Dispatchers.Default) {
                BitmapConverter.toBitmap(
                    doc.renderComposite(visibleIds, opacityOverrides, orderedLayers, validDimmed)
                )
            }
            _uiState.update { it.copy(psdRenderedBitmap = bmp) }
        }
    }

    fun togglePsdMergedPreview(useMerged: Boolean) {
        val state = _uiState.value
        val doc = (state.document as? LoadedDesignDocument.Psd)?.document ?: return
        val currentLayers = state.psdOrderedLayers.ifEmpty { doc.layers }
        _uiState.update { it.copy(psdUseMergedPreview = useMerged) }
        psdRenderJob?.cancel()
        psdRenderJob = viewModelScope.launch {
            val bmp = withContext(Dispatchers.Default) {
                if (useMerged && doc.compositeImage != null) {
                    BitmapConverter.toBitmap(doc.compositeImage)
                } else {
                    BitmapConverter.toBitmap(
                        doc.renderComposite(
                            state.psdVisibleLayerIds,
                            state.psdLayerOpacities,
                            currentLayers,
                            state.psdDimmedLayerIds
                        )
                    )
                }
            }
            _uiState.update { it.copy(psdRenderedBitmap = bmp) }
        }
    }

    // ---- Export & Share ----

    fun exportCurrentView(
        context: Context,
        format: ExportFormat,
        scale: ExportScale,
        includeAnnotations: Boolean
    ) {
        val state = _uiState.value
        val doc = state.document ?: return
        val appContext = context.applicationContext

        viewModelScope.launch {
            val result = com.designviewer.app.android.DocumentExportCoordinator.exportImage(
                appContext = appContext,
                doc = doc,
                activeVisualBitmap = state.activeVisualBitmap,
                selectedSpreadIndex = state.selectedSpreadIndex,
                totalPages = state.totalPages,
                currentPageIndex = state.currentPageIndex,
                annotations = state.annotations,
                format = format,
                scale = scale,
                includeAnnotations = includeAnnotations
            )
            if (result == null) {
                val strings = stringsFor(state.settings.language)
                _uiState.update { it.copy(statusMessage = strings.nothingRenderedToExport) }
                return@launch
            }
            _uiState.update {
                it.copy(
                    statusMessage = if (result.success) {
                        "Saved to ${result.displayPath}"
                    } else {
                        "Export failed: ${result.errorMessage}"
                    }
                )
            }
        }
    }

    fun exportCurrentViewAsPdf(
        context: Context,
        includeAnnotations: Boolean = true
    ) {
        val state = _uiState.value
        val doc = state.document ?: return
        val appContext = context.applicationContext

        viewModelScope.launch {
            val result = com.designviewer.app.android.DocumentExportCoordinator.exportPdf(
                appContext = appContext,
                doc = doc,
                activeVisualBitmap = state.activeVisualBitmap,
                selectedSpreadIndex = state.selectedSpreadIndex,
                totalPages = state.totalPages,
                currentPageIndex = state.currentPageIndex,
                annotations = state.annotations,
                includeAnnotations = includeAnnotations
            )
            if (result == null) {
                val strings = stringsFor(state.settings.language)
                _uiState.update { it.copy(statusMessage = strings.nothingRenderedToExport) }
                return@launch
            }
            _uiState.update {
                it.copy(
                    statusMessage = if (result.success) {
                        "Saved to ${result.displayPath}"
                    } else {
                        "Export failed: ${result.errorMessage}"
                    }
                )
            }
        }
    }

    fun shareCurrentView(
        context: Context,
        format: ExportFormat,
        scale: ExportScale,
        includeAnnotations: Boolean
    ) {
        val state = _uiState.value
        val doc = state.document ?: return

        viewModelScope.launch {
            val uri = com.designviewer.app.android.DocumentExportCoordinator.exportForShare(
                appContext = context.applicationContext,
                doc = doc,
                activeVisualBitmap = state.activeVisualBitmap,
                selectedSpreadIndex = state.selectedSpreadIndex,
                totalPages = state.totalPages,
                currentPageIndex = state.currentPageIndex,
                annotations = state.annotations,
                format = format,
                scale = scale,
                includeAnnotations = includeAnnotations
            )
            if (uri == null) {
                val strings = stringsFor(state.settings.language)
                _uiState.update { it.copy(statusMessage = strings.nothingRenderedToShare) }
                return@launch
            }
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = format.mime
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(shareIntent, doc.fileName))
        }
    }

    fun notifyStatus(message: String) {
        _uiState.update { it.copy(statusMessage = message) }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null, toastHasUndoSketches = false) }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    private fun closeAiRenderer() {
        aiRenderJob?.cancel()
        aiRenderJob = null
        tileRenderJob?.cancel()
        tileRenderJob = null
        prefetchJob?.cancel()
        prefetchJob = null
        psdRenderJob?.cancel()
        psdRenderJob = null
        inddDecodeJob?.cancel()
        inddDecodeJob = null
        lastAiRenderDurationMs = 0L
        aiBitmapCache.evictAll()
        navigatorThumbCache.evictAll()
        val oldRenderer = activeAiRenderer
        activeAiRenderer = null
        if (oldRenderer != null) {
            viewModelScope.launch(Dispatchers.IO) {
                runCatching { oldRenderer.close() }
            }
        }
    }

    private fun evictMemoryCaches() {
        aiBitmapCache.evictAll()
        navigatorThumbCache.evictAll()
        thumbnailStore?.evictMemoryCache()
    }

    private fun closeJpegSession() {
        tileRenderJob?.cancel()
        tileRenderJob = null
        val oldSession = activeJpegSession
        activeJpegSession = null
        if (oldSession != null) {
            oldSession.markClosing()
            jpegCleanupScope.launch {
                oldSession.releaseResourcesAndDelete()
            }
        }
    }

    @Suppress("DEPRECATION")
    fun onTrimMemory(level: Int) {
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
            level == ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN
        ) {
            tileRenderJob?.cancel()
            tileRenderJob = null
            evictMemoryCaches()
            _uiState.update { state ->
                if (state.toolMode != CanvasToolMode.COMPARE) {
                    state.copy(
                        highResRegion = null,
                        compareBeforeBitmap = null,
                        revisionBBitmap = null,
                        compareDiffBitmap = null
                    )
                } else {
                    state.copy(highResRegion = null)
                }
            }
        }
    }

    // ---- Phase 1-4: Persistent Measurements, Takeoffs, Issue Pins, Page Navigator, 2-File Compare, GIS & Workspaces ----

    private fun updateAndPersistBundle(transform: (DocumentReviewBundle) -> DocumentReviewBundle) {
        val store = projectDataStore
        var toSave: DocumentReviewBundle? = null
        _uiState.update { state ->
            val updated = transform(state.reviewBundle)
            toSave = updated
            state.copy(reviewBundle = updated)
        }
        val finalBundle = toSave
        if (store != null && finalBundle != null && finalBundle.docId.isNotBlank()) {
            viewModelScope.launch(Dispatchers.IO) { store.save(finalBundle) }
        }
    }

    fun saveCurrentMeasurement(name: String, category: String = "Measure") {
        val state = _uiState.value
        val pts = if (state.measureMode == MeasureMode.LINE && state.measureLine != null) {
            listOf(state.measureLine.start, state.measureLine.end)
        } else {
            state.measurePoints
        }
        if (pts.size < 2) return
        val ratio = state.canvasAspectRatio
        val shape = MeasureShape(state.measureMode, pts)
        val primaryText = ToolMath.formatShapePrimary(shape, state.calibration, state.measureUnit, state.settings.language, ratio)
        val perimText = if (state.measureMode == MeasureMode.AREA && pts.size >= 3) {
            ToolMath.formatLength(shape.totalIsotropicLength(ratio, closed = true), state.calibration, state.measureUnit, state.settings.language)
        } else null
        val saved = SavedMeasurement(
            id = "m_${System.currentTimeMillis()}_${pts.size}",
            pageIndex = state.currentPageIndex,
            name = name.ifBlank { "${state.measureMode.name} ${state.reviewBundle.measurements.size + 1}" },
            category = category,
            mode = state.measureMode,
            points = pts,
            valueText = primaryText,
            perimeterText = perimText,
            calibrationRatio = state.calibration?.scaleRatio,
            calibrationUnit = state.measureUnit.label,
            normDistancePerUnit = state.calibration?.normDistancePerUnit ?: 0f
        )
        updateAndPersistBundle { it.copy(measurements = it.measurements + saved) }
        _uiState.update { it.copy(statusMessage = "${saved.name}: ${saved.valueText}") }
    }

    fun deleteSavedMeasurement(id: String) {
        updateAndPersistBundle { it.copy(measurements = it.measurements.filterNot { m -> m.id == id }) }
    }

    fun selectTakeoffCategory(categoryId: String) {
        _uiState.update { it.copy(activeTakeoffCategoryId = categoryId) }
    }

    fun addTakeoffMarker(xNorm: Float, yNorm: Float) {
        val state = _uiState.value
        val catId = state.activeTakeoffCategoryId
        val catLabel = state.reviewBundle.takeoffCategories.firstOrNull { it.id == catId }?.label ?: catId
        val marker = TakeoffMarker(
            id = "tk_${System.currentTimeMillis()}_${state.reviewBundle.takeoffMarkers.size}",
            pageIndex = state.currentPageIndex,
            xNorm = xNorm.coerceIn(0f, 1f),
            yNorm = yNorm.coerceIn(0f, 1f),
            categoryId = catId,
            label = catLabel
        )
        updateAndPersistBundle { it.copy(takeoffMarkers = it.takeoffMarkers + marker) }
    }

    fun undoLastTakeoffMarker() {
        val page = _uiState.value.currentPageIndex
        updateAndPersistBundle { bundle ->
            val lastIdx = bundle.takeoffMarkers.indexOfLast { it.pageIndex == page }
            if (lastIdx < 0) bundle
            else bundle.copy(takeoffMarkers = bundle.takeoffMarkers.filterIndexed { idx, _ -> idx != lastIdx })
        }
    }

    fun deleteTakeoffMarker(id: String) {
        updateAndPersistBundle { it.copy(takeoffMarkers = it.takeoffMarkers.filterNot { t -> t.id == id }) }
    }

    fun createIssuePin(xNorm: Float, yNorm: Float): ReviewIssuePin {
        val state = _uiState.value
        val strings = stringsFor(state.settings.language)
        val nextNum = (state.reviewBundle.issuePins.maxOfOrNull { it.number } ?: 0) + 1
        val pin = ReviewIssuePin(
            id = "pin_${System.currentTimeMillis()}_$nextNum",
            number = nextNum,
            pageIndex = state.currentPageIndex,
            xNorm = xNorm.coerceIn(0f, 1f),
            yNorm = yNorm.coerceIn(0f, 1f),
            title = String.format(strings.issueDefaultTitleFormat, nextNum)
        )
        updateAndPersistBundle { it.copy(issuePins = it.issuePins + pin) }
        return pin
    }

    fun saveIssuePin(updated: ReviewIssuePin) {
        updateAndPersistBundle { bundle ->
            val exists = bundle.issuePins.any { it.id == updated.id }
            val next = if (exists) bundle.issuePins.map { if (it.id == updated.id) updated else it }
            else bundle.issuePins + updated
            bundle.copy(issuePins = next)
        }
    }

    fun deleteIssuePin(pinId: String) {
        updateAndPersistBundle { it.copy(issuePins = it.issuePins.filterNot { p -> p.id == pinId }) }
    }

    fun attachPhotoToPin(context: Context, pinId: String, uri: Uri) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        updateAndPersistBundle { bundle ->
            bundle.copy(
                issuePins = bundle.issuePins.map { pin ->
                    if (pin.id == pinId) pin.copy(photoUris = pin.photoUris + uri.toString()) else pin
                }
            )
        }
    }

    fun capturePassiveGpsForPin(context: Context, pinId: String) {
        val hasFine = androidx.core.content.ContextCompat.checkSelfPermission(
            context, android.Manifest.permission.ACCESS_FINE_LOCATION
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        val hasCoarse = androidx.core.content.ContextCompat.checkSelfPermission(
            context, android.Manifest.permission.ACCESS_COARSE_LOCATION
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        val strings = stringsFor(_uiState.value.settings.language)
        if (!hasFine && !hasCoarse) {
            _uiState.update { it.copy(statusMessage = strings.gpsPermissionOptionalToast) }
            return
        }
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? android.location.LocationManager ?: return
        val loc = runCatching {
            lm.getLastKnownLocation(android.location.LocationManager.GPS_PROVIDER)
                ?: lm.getLastKnownLocation(android.location.LocationManager.NETWORK_PROVIDER)
        }.getOrNull()
        if (loc == null) {
            _uiState.update { it.copy(statusMessage = strings.gpsNoFixToast) }
            return
        }
        updateAndPersistBundle { bundle ->
            bundle.copy(
                issuePins = bundle.issuePins.map { pin ->
                    if (pin.id == pinId) pin.copy(lat = loc.latitude, lon = loc.longitude) else pin
                }
            )
        }
    }

    fun togglePageBookmark(pageIndex: Int) {
        updateAndPersistBundle { bundle ->
            val exists = bundle.bookmarks.any { it.pageIndex == pageIndex }
            val next = if (exists) bundle.bookmarks.filterNot { it.pageIndex == pageIndex }
            else bundle.bookmarks + PageBookmark(pageIndex, "P${pageIndex + 1}")
            bundle.copy(bookmarks = next)
        }
    }

    suspend fun renderPageThumbnailForNavigator(pageIndex: Int): Bitmap? {
        val doc = _uiState.value.document ?: return null
        if (doc is LoadedDesignDocument.Ai) {
            navigatorThumbCache.get(pageIndex)?.takeIf { !it.isRecycled }?.let { return it }
            val renderer = activeAiRenderer ?: return null
            val vis = _uiState.value.aiVisibleLayerIds
            val diskKey = diskCache?.buildKey(doc.fileName, doc.document.pdfByteLength, pageIndex, vis)
            val diskHit = withContext(Dispatchers.IO) { diskKey?.let { diskCache?.getSampled(it, 420) } }
            if (diskHit != null) {
                navigatorThumbCache.put(pageIndex, diskHit)
                return diskHit
            }
            val rendered = withContext(Dispatchers.IO) {
                runCatching { renderer.renderPage(pageIndex, targetMaxDimPx = 420) }.getOrNull()
            }
            if (rendered != null) {
                navigatorThumbCache.put(pageIndex, rendered)
            }
            return rendered
        }
        return _uiState.value.activeVisualBitmap
    }

    fun setCompareMode(mode: CompareMode) {
        val state = _uiState.value
        _uiState.update { it.copy(compareMode = mode) }
        if (mode == CompareMode.DIFF && state.compareDiffBitmap == null) {
            val a = state.activeVisualBitmap
            val b = state.revisionBBitmap ?: state.compareBeforeBitmap
            if (a != null && b != null) recomputeDiffBitmapAsync(a, b)
        }
    }

    fun setCompareOverlayAlpha(alpha: Float) {
        _uiState.update { it.copy(compareOverlayAlpha = alpha.coerceIn(0f, 1f)) }
    }

    fun nudgeCompareOffset(dxNorm: Float, dyNorm: Float) {
        _uiState.update {
            it.copy(
                compareOffsetNormX = (it.compareOffsetNormX + dxNorm).coerceIn(-0.25f, 0.25f),
                compareOffsetNormY = (it.compareOffsetNormY + dyNorm).coerceIn(-0.25f, 0.25f)
            )
        }
    }

    fun resetCompareAlign() {
        _uiState.update { it.copy(compareOffsetNormX = 0f, compareOffsetNormY = 0f) }
    }

    fun openRevisionB(context: Context, uri: Uri) {
        val appContext = context.applicationContext
        revisionBJob?.cancel()
        revisionBJob = viewModelScope.launch {
            val loadedB = withContext(Dispatchers.IO) {
                try {
                    DocumentLoader.loadFromUri(appContext, uri)
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Throwable) {
                    null
                }
            } ?: return@launch
            try {
                val pageIdx = _uiState.value.currentPageIndex
                val bmpB = withContext(Dispatchers.IO) {
                    when (loadedB) {
                        is LoadedDesignDocument.Ai -> {
                            val fPath = loadedB.document.pdfFilePath
                            val r = if (fPath != null) AiPdfRenderer(File(fPath), deleteFileOnClose = true)
                            else AiPdfRenderer(appContext, loadedB.document.pdfBytes)
                            r.use { renderer ->
                                val p = pageIdx.coerceIn(0, (renderer.pageCount - 1).coerceAtLeast(0))
                                renderer.renderPage(p, 2000)
                            }
                        }
                        is LoadedDesignDocument.Psd -> BitmapConverter.toBitmap(loadedB.document.renderComposite(loadedB.document.layers.filter { it.initiallyVisible }.map { it.id }.toSet()))
                        is LoadedDesignDocument.Indd -> loadedB.document.jpegPreviewBytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
                        is LoadedDesignDocument.Svg -> SvgAndroidRenderer.render(loadedB.document)
                        is LoadedDesignDocument.Tiff -> loadedB.document.image?.let(BitmapConverter::toBitmap)
                            ?: BitmapFactory.decodeByteArray(loadedB.document.rawBytes, 0, loadedB.document.rawBytes.size)
                        is LoadedDesignDocument.Jpeg -> {
                            val jpgB = loadedB.document
                            JpegImageDecoder.decodeBaseBitmap(
                                filePath = jpgB.filePath,
                                rawWidth = jpgB.rawWidth,
                                rawHeight = jpgB.rawHeight,
                                exifOrientation = jpgB.exifOrientation,
                                maxDimPx = JpegImageDecoder.MAX_BASE_DIM_PX
                            )
                        }
                        else -> null
                    }
                }
                if (bmpB != null) {
                    val baseA = _uiState.value.activeVisualBitmap
                    val strings = stringsFor(_uiState.value.settings.language)
                    _uiState.update {
                        it.copy(
                            revisionBBitmap = bmpB,
                            revisionBName = loadedB.fileName,
                            compareBeforeBitmap = bmpB,
                            compareDiffBitmap = null,
                            statusMessage = strings.revisionBLoaded.format(loadedB.fileName)
                        )
                    }
                    if (_uiState.value.compareMode == CompareMode.DIFF && baseA != null) {
                        recomputeDiffBitmapAsync(baseA, bmpB)
                    }
                }
            } finally {
                if (loadedB is LoadedDesignDocument.Jpeg) {
                    withContext(NonCancellable + Dispatchers.IO) {
                        runCatching { File(loadedB.document.filePath).delete() }
                    }
                }
            }
        }
    }

    private fun recomputeDiffBitmapAsync(a: Bitmap, b: Bitmap) {
        diffJob?.cancel()
        diffJob = viewModelScope.launch {
            val diff = withContext(Dispatchers.Default) { buildRevisionDiffBitmap(a, b) }
            _uiState.update { it.copy(compareDiffBitmap = diff) }
        }
    }

    fun exportReviewCsv(context: Context) {
        val state = _uiState.value
        val docName = state.document?.fileName ?: "DesignViewer"
        viewModelScope.launch {
            val strings = stringsFor(_uiState.value.settings.language)
            val res = withContext(Dispatchers.IO) {
                ReviewReportExporter.exportCsv(context.applicationContext, docName, state.reviewBundle)
            }
            _uiState.update {
                it.copy(statusMessage = if (res.success) res.displayPath else res.errorMessage ?: strings.exportFailed)
            }
        }
    }

    fun exportReviewPdf(context: Context) {
        val state = _uiState.value
        val docName = state.document?.fileName ?: "DesignViewer"
        val strings = stringsFor(state.settings.language)
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                ReviewReportExporter.exportPdfReport(context.applicationContext, docName, state.reviewBundle, state.activeVisualBitmap)
            }
            _uiState.update {
                it.copy(statusMessage = if (res.success) res.displayPath else res.errorMessage ?: strings.exportFailed)
            }
        }
    }

    fun exportReviewGeoJson(context: Context) {
        val state = _uiState.value
        val docName = (state.document?.fileName ?: "DesignViewer").substringBeforeLast('.')
        val json = GeoReferenceMath.exportGeoJson(state.reviewBundle, state.geoAffineTransform)
        viewModelScope.launch {
            val msg = withContext(Dispatchers.IO) {
                val out = File(context.getExternalFilesDir(android.os.Environment.DIRECTORY_DOCUMENTS) ?: context.filesDir, "${docName}_export.geojson")
                out.writeText(json, Charsets.UTF_8)
                out.name
            }
            _uiState.update { it.copy(statusMessage = msg) }
        }
    }

    fun setGeoCrs(crs: GeoCrs) {
        _uiState.update { it.copy(activeCrs = crs) }
    }

    fun toggleGeoOverlay() {
        _uiState.update { it.copy(showGeoOverlay = !it.showGeoOverlay) }
    }

    fun setDefaultNlGeoreference() {
        val ratio = _uiState.value.canvasAspectRatio
        val p1 = GeoControlPoint(0.2f, 0.8f, 5.3820, 52.1520)
        val p2 = GeoControlPoint(0.8f, 0.2f, 5.3920, 52.1580)
        val tf = GeoReferenceMath.fitFromTwoControlPoints(p1, p2, ratio)
        val lang = _uiState.value.settings.language
        val strings = stringsFor(lang)
        _uiState.update { it.copy(geoAffineTransform = tf, statusMessage = strings.georeferenceOk) }
    }

    fun importGeoFile(context: Context, uri: Uri) {
        val appContext = context.applicationContext
        val name = DocumentLoader.resolveDisplayName(appContext, uri)
        viewModelScope.launch {
            val layer = withContext(Dispatchers.IO) {
                if (name.endsWith(".gpkg", ignoreCase = true)) {
                    val tmp = File.createTempFile("gis_import_", ".gpkg", appContext.cacheDir)
                    try {
                        appContext.contentResolver.openInputStream(uri)?.use { input ->
                            tmp.outputStream().use { input.copyTo(it) }
                        }
                        GeoOverlayParser.parseGeoPackageFile(appContext, tmp)
                    } finally {
                        tmp.delete()
                    }
                } else {
                    val raw = appContext.contentResolver.openInputStream(uri)?.use { input ->
                        val out = java.io.ByteArrayOutputStream()
                        val buf = ByteArray(16_384)
                        val maxBytes = 16 * 1024 * 1024
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            if (n == 0) continue
                            require(out.size() + n <= maxBytes) { "GeoJSON exceeds 16 MB limit" }
                            out.write(buf, 0, n)
                        }
                        String(out.toByteArray(), Charsets.UTF_8)
                    }.orEmpty()
                    GeoOverlayParser.parseGeoJson(name, raw, _uiState.value.activeCrs)
                }
            }
            val strings = stringsFor(_uiState.value.settings.language)
            _uiState.update {
                it.copy(
                    geoLayer = layer,
                    showGeoOverlay = true,
                    statusMessage = strings.layerFeatureInfo.format(layer.name, layer.features.size)
                )
            }
        }
    }

    fun sampleGeoCoordinate(nx: Float, ny: Float) {
        val tf = _uiState.value.geoAffineTransform ?: return
        val ll = tf.normToLonLat(nx, ny)
        _uiState.update { it.copy(lastGeoLonLat = ll) }
    }

    fun createWorkspace(name: String) {
        val store = workspaceStore ?: return
        val ws = ProjectWorkspace(
            id = "ws_${System.currentTimeMillis()}",
            name = name.trim()
        )
        viewModelScope.launch {
            val updated = withContext(Dispatchers.IO) {
                store.saveWorkspace(ws)
                store.listWorkspaces()
            }
            _uiState.update { it.copy(workspaces = updated) }
        }
    }

    fun deleteWorkspace(id: String) {
        val store = workspaceStore ?: return
        viewModelScope.launch {
            val updated = withContext(Dispatchers.IO) {
                store.deleteWorkspace(id)
                store.listWorkspaces()
            }
            _uiState.update { it.copy(workspaces = updated) }
        }
    }

    fun attachRecentToWorkspace(context: Context, workspaceId: String, entry: RecentFileEntry) {
        val store = workspaceStore ?: return
        val appContext = context.applicationContext
        viewModelScope.launch {
            val docId = withContext(Dispatchers.IO) {
                runCatching { DocumentIdentity.computeFingerprint(appContext, Uri.parse(entry.uriString)) }
                    .getOrDefault(entry.fileName.hashCode().toString(16))
            }
            val ref = WorkspaceDocumentRef(docId, entry.fileName, entry.uriString, entry.formatName)
            val updated = withContext(Dispatchers.IO) {
                val target = store.listWorkspaces().firstOrNull { it.id == workspaceId } ?: return@withContext store.listWorkspaces()
                val nextRefs = (target.documents.filterNot { it.docId == docId } + ref)
                store.saveWorkspace(target.copy(documents = nextRefs, updatedAtMs = System.currentTimeMillis()))
                store.listWorkspaces()
            }
            _uiState.update { it.copy(workspaces = updated) }
        }
    }

    fun relinkWorkspaceDocument(context: Context, workspaceId: String, oldDocId: String, newUri: Uri) {
        val store = workspaceStore ?: return
        val appContext = context.applicationContext
        viewModelScope.launch {
            val newName = withContext(Dispatchers.IO) { DocumentLoader.resolveDisplayName(appContext, newUri) }
            val updated = withContext(Dispatchers.IO) {
                val target = store.listWorkspaces().firstOrNull { it.id == workspaceId } ?: return@withContext store.listWorkspaces()
                val nextRefs = target.documents.map { d ->
                    if (d.docId == oldDocId) d.copy(uriString = newUri.toString(), fileName = newName) else d
                }
                store.saveWorkspace(target.copy(documents = nextRefs, updatedAtMs = System.currentTimeMillis()))
                store.listWorkspaces()
            }
            _uiState.update { it.copy(workspaces = updated) }
        }
    }

    fun exportWorkspaceZip(context: Context, ws: ProjectWorkspace, destUri: Uri) {
        val projStore = projectDataStore ?: return
        val annStore = annotationStore ?: return
        val strings = stringsFor(_uiState.value.settings.language)
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                ReviewPackageExporter.exportToUri(context.applicationContext, destUri, ws, projStore, annStore)
            }
            _uiState.update {
                it.copy(statusMessage = if (res.success) res.displayPath else res.errorMessage ?: strings.exportFailed)
            }
        }
    }

    fun importWorkspaceZip(context: Context, srcUri: Uri) {
        val wsStore = workspaceStore ?: return
        val projStore = projectDataStore ?: return
        val annStore = annotationStore ?: return
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                val existingIds = wsStore.listWorkspaces().flatMap { it.documents }.filter { it.uriString.isNotBlank() }.map { it.docId }.toSet()
                ReviewPackageExporter.importFromUri(context.applicationContext, srcUri, wsStore, projStore, annStore, existingIds)
            }
            val list = withContext(Dispatchers.IO) { wsStore.listWorkspaces() }
            _uiState.update {
                it.copy(
                    workspaces = list,
                    statusMessage = if (res.success) "${res.workspaceName} (${res.missingDocuments.size} relink)" else res.errorMessage
                )
            }
        }
    }

    private fun buildRevisionDiffBitmap(a: Bitmap, b: Bitmap): Bitmap {
        val w = minOf(a.width, 1024).coerceAtLeast(1)
        val h = ((a.height.toLong() * w) / a.width.coerceAtLeast(1)).toInt().coerceAtLeast(1)
        val sa = if (a.width == w && a.height == h) a else Bitmap.createScaledBitmap(a, w, h, true)
        val sb = if (b.width == w && b.height == h) b else Bitmap.createScaledBitmap(b, w, h, true)
        val pixA = IntArray(w * h)
        val pixB = IntArray(w * h)
        sa.getPixels(pixA, 0, w, 0, 0, w, h)
        sb.getPixels(pixB, 0, w, 0, 0, w, h)
        if (sa !== a) sa.recycle()
        if (sb !== b) sb.recycle()
        val outPix = com.designviewer.app.model.RevisionDiffMath.computeDiffPixels(pixA, pixB)
        return Bitmap.createBitmap(outPix, w, h, Bitmap.Config.ARGB_8888)
    }

    fun showTransientToast(message: String) {
        _uiState.update { it.copy(statusMessage = message, toastHasUndoSketches = false) }
    }

    fun openSyncedBridgeFile(context: Context, baseUrl: String, pin: String, fileName: String) {
        val appContext = context.applicationContext
        val strings = stringsFor(_uiState.value.settings.language)
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                val destDir = File(appContext.filesDir, "bridge_sync")
                com.designviewer.app.android.VellumBridgeClient.downloadToLocalFile(baseUrl, pin, fileName, destDir)
            }
            res.onSuccess { file ->
                val uri = androidx.core.content.FileProvider.getUriForFile(
                    appContext,
                    "${appContext.packageName}.fileprovider",
                    file
                )
                openUri(appContext, uri, defaultSidePanelOpen = false)
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = err.message ?: strings.saveFailedToast) }
            }
        }
    }

    fun pullLiveArchicad3D(
        context: Context,
        baseUrl: String,
        pin: String,
        onFinished: (Result<String>) -> Unit
    ) {
        val appContext = context.applicationContext
        val strings = stringsFor(_uiState.value.settings.language)
        viewModelScope.launch {
            val pullRes = withContext(Dispatchers.IO) {
                runCatching {
                    val pulled = com.designviewer.app.android.VellumBridgeClient
                        .pullLiveArchicad3D(baseUrl, pin)
                        .getOrThrow()
                    val destDir = File(appContext.filesDir, "bridge_sync")
                    val localFile = com.designviewer.app.android.VellumBridgeClient
                        .downloadToLocalFile(baseUrl, pin, pulled.fileName, destDir)
                        .getOrThrow()
                    pulled to localFile
                }
            }
            pullRes.onSuccess { (pulled, file) ->
                val uri = androidx.core.content.FileProvider.getUriForFile(
                    appContext,
                    "${appContext.packageName}.fileprovider",
                    file
                )
                openUri(appContext, uri, defaultSidePanelOpen = false)
                onFinished(Result.success(pulled.message))
            }.onFailure { err ->
                val msg = err.message ?: strings.saveFailedToast
                _uiState.update { it.copy(statusMessage = msg) }
                onFinished(Result.failure(err))
            }
        }
    }

    fun saveCurrentDocumentInPlace(
        context: Context,
        onNeedsCreateDocumentFallback: () -> Unit
    ) {
        val state = _uiState.value
        val doc = state.document ?: return
        val sourceUri = state.currentUri
        val strings = stringsFor(state.settings.language)
        val appContext = context.applicationContext

        // Protect proprietary Adobe Illustrator .ai source & closed container formats by exporting
        // a laptop-ready copy via Android's document picker with current layers & markups applied.
        if (doc !is LoadedDesignDocument.Ai || !doc.fileName.endsWith(".pdf", ignoreCase = true) || sourceUri == null) {
            if (doc is LoadedDesignDocument.Ai && !doc.fileName.endsWith(".pdf", ignoreCase = true)) {
                _uiState.update { it.copy(statusMessage = strings.saveCopyAiHint) }
            }
            onNeedsCreateDocumentFallback()
            return
        }

        val renderer = activeAiRenderer
        viewModelScope.launch {
            val savedOk = withContext(Dispatchers.IO) {
                com.designviewer.app.android.DocumentSaveCoordinator.stageAndWriteDocumentPdf(
                    appContext = appContext,
                    doc = doc,
                    renderer = renderer,
                    visibleObjectNumbers = state.aiVisibleLayerIds,
                    orderedLayersTopToBottom = state.aiOrderedLayers,
                    activePageIndex = state.currentPageIndex,
                    annotations = state.annotations,
                    showAnnotations = state.showAnnotations,
                    activeVisualBitmap = state.activeVisualBitmap,
                    targetUri = sourceUri,
                    tempPrefix = "vellum_save_"
                )
            }
            if (savedOk) {
                _uiState.update { it.copy(statusMessage = "${strings.savedToFileToast}: ${doc.fileName}") }
            } else {
                onNeedsCreateDocumentFallback()
            }
        }
    }

    fun saveDocumentCopyToUri(context: Context, destUri: Uri) {
        val state = _uiState.value
        val doc = state.document ?: return
        val strings = stringsFor(state.settings.language)
        val appContext = context.applicationContext
        val renderer = activeAiRenderer

        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                com.designviewer.app.android.DocumentSaveCoordinator.stageAndWriteDocumentPdf(
                    appContext = appContext,
                    doc = doc,
                    renderer = renderer,
                    visibleObjectNumbers = state.aiVisibleLayerIds,
                    orderedLayersTopToBottom = state.aiOrderedLayers,
                    activePageIndex = state.currentPageIndex,
                    annotations = state.annotations,
                    showAnnotations = state.showAnnotations,
                    activeVisualBitmap = state.activeVisualBitmap,
                    targetUri = destUri,
                    tempPrefix = "vellum_copy_"
                )
            }
            _uiState.update {
                it.copy(
                    statusMessage = if (ok) strings.savedToFileToast else strings.saveFailedToast
                )
            }
            if (ok && _uiState.value.settings.autoBackupEnabled) {
                runLocalAutoBackupQuietly(appContext)
            }
        }
    }

    // ---- Workspace Profiles, Version History & Automated Backups ----

    fun applyWorkspaceProfile(profile: WorkspaceProfile) {
        val custom = if (profile == WorkspaceProfile.CUSTOM) appPrefs?.loadCustomProfile() else null
        val updated = _uiState.value.settings.applyWorkspaceProfile(profile, custom)
        updateSettings(updated)
    }

    fun saveCurrentAsCustomProfile() {
        val cur = _uiState.value.settings
        val strings = stringsFor(cur.language)
        appPrefs?.saveCustomProfile(cur)
        val updated = cur.copy(activeProfile = WorkspaceProfile.CUSTOM)
        updateSettings(updated)
        _uiState.update { it.copy(statusMessage = strings.customProfileSavedToast, toastHasUndoSketches = false) }
    }

    private fun activeVersionHistoryKey(state: ViewerUiState = _uiState.value): String? {
        return state.currentDocId.ifBlank { state.document?.fileName ?: "" }.ifBlank { null }
    }

    fun saveVersionSnapshot(context: Context, label: String, isAutoSave: Boolean = false) {
        initStorage(context)
        val state = _uiState.value
        val doc = state.document ?: return
        val docKey = activeVersionHistoryKey(state) ?: return
        val strings = stringsFor(state.settings.language)
        val visIds = when (doc) {
            is LoadedDesignDocument.Ai -> state.aiVisibleLayerIds
            is LoadedDesignDocument.Psd -> state.psdVisibleLayerIds
            is LoadedDesignDocument.Model3D -> state.model3dVisiblePartIds
            else -> emptySet()
        }
        val ordIds = when (doc) {
            is LoadedDesignDocument.Ai -> state.aiOrderedLayers.map { it.objectNumber }
            is LoadedDesignDocument.Psd -> state.psdOrderedLayers.map { it.id }
            else -> emptyList()
        }
        viewModelScope.launch {
            val list = withContext(Dispatchers.IO) {
                versionHistoryStore?.saveSnapshot(
                    docKey = docKey,
                    label = label,
                    isAutoSave = isAutoSave,
                    pageIndex = state.currentPageIndex,
                    annotations = state.annotations,
                    visibleLayerIds = visIds,
                    layerOrder = ordIds
                )
            } ?: return@launch
            _uiState.update {
                it.copy(
                    versionSnapshots = list,
                    statusMessage = "${strings.snapshotSavedToast}: ${list.firstOrNull()?.label.orEmpty()}",
                    toastHasUndoSketches = false
                )
            }
            if (state.settings.autoBackupEnabled) {
                runLocalAutoBackupQuietly(context.applicationContext)
            }
        }
    }

    fun restoreVersionSnapshot(context: Context, snapshot: DocumentVersionSnapshot) {
        initStorage(context)
        val state = _uiState.value
        val doc = state.document ?: return
        val strings = stringsFor(state.settings.language)
        pushAnnotationUndo(state.annotations)
        _uiState.update {
            it.copy(
                annotations = snapshot.annotations,
                canUndoAnnotations = annotationHistory.canUndo,
                canRedoAnnotations = annotationHistory.canRedo,
                statusMessage = "${strings.snapshotRestoredToast}: ${snapshot.label}",
                toastHasUndoSketches = true
            )
        }
        persistAnnotationsAsync(doc.fileName, snapshot.pageIndex, snapshot.annotations)
        if (snapshot.pageIndex != state.currentPageIndex) {
            selectPage(snapshot.pageIndex)
        }
        if (snapshot.visibleLayerIds.isNotEmpty()) {
            when (doc) {
                is LoadedDesignDocument.Ai -> {
                    layerManager.pushAiUndoSnapshot(_uiState.value, doc.document)
                    val ordered = if (snapshot.layerOrder.isNotEmpty()) {
                        val byId = doc.document.layers.associateBy { it.objectNumber }
                        val mapped = snapshot.layerOrder.mapNotNull { byId[it] }
                        val remaining = doc.document.layers.filterNot { it.objectNumber in snapshot.layerOrder }
                        mapped + remaining
                    } else state.aiOrderedLayers.ifEmpty { doc.document.layers }
                    applyAiLayerState(doc.document, snapshot.visibleLayerIds, ordered)
                }
                is LoadedDesignDocument.Psd -> {
                    layerManager.pushPsdUndoSnapshot(_uiState.value, doc.document)
                    val ordered = if (snapshot.layerOrder.isNotEmpty()) {
                        val byId = doc.document.layers.associateBy { it.id }
                        val mapped = snapshot.layerOrder.mapNotNull { byId[it] }
                        val remaining = doc.document.layers.filterNot { it.id in snapshot.layerOrder }
                        mapped + remaining
                    } else state.psdOrderedLayers.ifEmpty { doc.document.layers }
                    applyPsdLayerState(
                        doc = doc.document,
                        visibleIds = snapshot.visibleLayerIds,
                        orderedLayers = ordered
                    )
                }
                is LoadedDesignDocument.Model3D -> {
                    _uiState.update { it.copy(model3dVisiblePartIds = snapshot.visibleLayerIds) }
                }
                else -> Unit
            }
        }
    }

    fun deleteVersionSnapshot(snapshotId: String) {
        val docKey = activeVersionHistoryKey() ?: return
        viewModelScope.launch {
            val list = withContext(Dispatchers.IO) {
                versionHistoryStore?.deleteSnapshot(docKey, snapshotId)
            } ?: return@launch
            _uiState.update { it.copy(versionSnapshots = list) }
        }
    }

    private fun runLocalAutoBackupQuietly(appContext: Context) {
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) { BackupManager.runRollingLocalAutoBackup(appContext) }
            res.onSuccess { summary ->
                updateSettings(_uiState.value.settings.copy(lastBackupMs = summary.timestampMs))
            }
        }
    }

    fun exportFullBackup(context: Context, destUri: Uri) {
        val appContext = context.applicationContext
        val strings = stringsFor(_uiState.value.settings.language)
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) { BackupManager.exportBackupToUri(appContext, destUri) }
            res.onSuccess { summary ->
                updateSettings(_uiState.value.settings.copy(lastBackupMs = summary.timestampMs))
                _uiState.update {
                    it.copy(statusMessage = "${strings.backupSavedToast} (${summary.entryCount})", toastHasUndoSketches = false)
                }
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = err.message ?: strings.saveFailedToast) }
            }
        }
    }

    fun restoreFullBackup(context: Context, srcUri: Uri) {
        val appContext = context.applicationContext
        val strings = stringsFor(_uiState.value.settings.language)
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) { BackupManager.restoreBackupFromUri(appContext, srcUri) }
            res.onSuccess { count ->
                val allWorkspaces = withContext(Dispatchers.IO) { workspaceStore?.listWorkspaces() ?: emptyList() }
                val recents = appPrefs?.getRecentFiles() ?: _uiState.value.recentFiles
                val reloadedSettings = appPrefs?.loadSettings() ?: _uiState.value.settings
                _uiState.update {
                    it.copy(
                        settings = reloadedSettings,
                        recentFiles = recents,
                        workspaces = allWorkspaces,
                        statusMessage = String.format(strings.backupRestoredToast, count),
                        toastHasUndoSketches = false
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = err.message ?: strings.saveFailedToast) }
            }
        }
    }

    // ---- Structured File Inspector & Project AI Assistant ----

    fun buildProjectContextSnapshot(): ProjectContextSnapshot? {
        val state = _uiState.value
        val doc = state.document ?: return null
        val matchedSize = state.recentFiles.firstOrNull { it.fileName == doc.fileName }?.fileSizeBytes
            ?: estimateLoadedFileSize(doc)
        return ProjectContextSnapshot(
            document = doc,
            fileSizeBytes = matchedSize,
            language = state.settings.language,
            currentPageIndex = state.currentPageIndex,
            totalPages = state.totalPages,
            visible3dPartIds = state.model3dVisiblePartIds,
            is3dSoloActive = state.model3dSoloActive,
            saved3dViewpointsCount = state.reviewBundle.viewpoints.size,
            aiVisibleLayerIds = state.aiVisibleLayerIds,
            aiTotalLayers = state.aiOrderedLayers.size,
            psdVisibleLayerIds = state.psdVisibleLayerIds,
            psdDimmedLayerIds = state.psdDimmedLayerIds,
            psdTotalLayers = state.psdOrderedLayers.count { !it.isGroupDivider },
            calibration = state.calibration,
            currentPageWidthPt = state.currentPageWidthPt,
            canvasAspectRatio = state.canvasAspectRatio,
            annotationsCount = state.annotations.size,
            reviewBundle = state.reviewBundle,
            versionSnapshotsCount = state.versionSnapshots.size,
            activeCrsCode = state.activeCrs.epsg,
            hasGeoLayer = state.geoLayer != null
        )
    }

    fun buildFileInspectorReport(): FileInspectorReport? {
        val snap = buildProjectContextSnapshot() ?: return null
        return ProjectIntelligenceBuilder.buildInspectorReport(snap)
    }

    fun ensureAssistantInitialized() {
        val state = _uiState.value
        if (state.assistantMessages.isNotEmpty()) return
        val snap = buildProjectContextSnapshot() ?: return
        val welcome = ProjectAssistantEngine.welcomeMessage(snap)
        _uiState.update { it.copy(assistantMessages = listOf(welcome)) }
    }

    fun clearAssistantChat() {
        val snap = buildProjectContextSnapshot()
        val initial = if (snap != null) listOf(ProjectAssistantEngine.welcomeMessage(snap)) else emptyList()
        _uiState.update { it.copy(assistantMessages = initial, isAssistantThinking = false) }
    }

    fun sendAssistantQuery(rawQuery: String) {
        val query = rawQuery.trim()
        if (query.isEmpty()) return
        val snap = buildProjectContextSnapshot() ?: return
        val state = _uiState.value
        val strings = stringsFor(state.settings.language)
        val userMsg = AssistantMessage(isUser = true, text = query)
        val baseHistory = state.assistantMessages.ifEmpty {
            listOf(ProjectAssistantEngine.welcomeMessage(snap))
        }
        _uiState.update {
            it.copy(
                assistantMessages = baseHistory + userMsg,
                isAssistantThinking = true
            )
        }

        viewModelScope.launch {
            val useCloud = state.settings.aiProvider != AiAssistantProvider.OFFLINE_LOCAL &&
                (state.settings.aiApiKey.isNotBlank() || state.settings.aiCustomEndpoint.isNotBlank())

            val replyMsg = if (useCloud) {
                val contextPrompt = withContext(Dispatchers.Default) {
                    ProjectIntelligenceBuilder.buildAiContextPrompt(snap)
                }
                val cloudRes = com.designviewer.app.android.ProjectAiCloudClient.askCloudAssistant(
                    settings = state.settings,
                    contextBriefing = contextPrompt,
                    history = baseHistory,
                    userQuery = query,
                    language = state.settings.language
                )
                val offlineCompanion = withContext(Dispatchers.Default) {
                    ProjectAssistantEngine.answerOffline(query, snap)
                }
                cloudRes.fold(
                    onSuccess = { (cloudText, providerBadge) ->
                        AssistantMessage(
                            isUser = false,
                            text = cloudText,
                            sourceBadge = providerBadge,
                            actions = offlineCompanion.actions
                        )
                    },
                    onFailure = {
                        offlineCompanion.copy(
                            text = "${strings.aiCloudFallbackNote}\n\n${offlineCompanion.text}"
                        )
                    }
                )
            } else {
                withContext(Dispatchers.Default) {
                    ProjectAssistantEngine.answerOffline(query, snap)
                }
            }

            _uiState.update { cur ->
                if (cur.document != snap.document) {
                    cur.copy(isAssistantThinking = false)
                } else {
                    cur.copy(
                        assistantMessages = cur.assistantMessages + replyMsg,
                        isAssistantThinking = false
                    )
                }
            }
        }
    }

    fun executeAssistantAction(
        action: AssistantAction,
        onOpenFileInfo: () -> Unit
    ) {
        val state = _uiState.value
        val doc = state.document ?: return
        when (action) {
            is AssistantAction.OpenFileInspector -> onOpenFileInfo()
            is AssistantAction.OpenLayersPanel -> {
                _uiState.update { it.copy(isSidePanelOpen = true) }
            }
            is AssistantAction.ShowAll3DParts -> {
                if (state.model3dSoloActive) clearModel3dSolo() else setAllModel3dParts(true)
            }
            is AssistantAction.Solo3DCategory -> {
                if (doc is LoadedDesignDocument.Model3D) {
                    val groups = Model3DGrouping.buildCategoryGroups(doc.document)
                    val targetIds = groups.firstOrNull { it.category == action.category }?.partIds
                    if (!targetIds.isNullOrEmpty()) {
                        soloModel3dParts(targetIds)
                    }
                }
            }
            is AssistantAction.Hide3DCategory -> {
                if (doc is LoadedDesignDocument.Model3D) {
                    val groups = Model3DGrouping.buildCategoryGroups(doc.document)
                    val targetIds = groups.firstOrNull { it.category == action.category }?.partIds
                    if (!targetIds.isNullOrEmpty()) {
                        applyModel3dVisibleParts(state.model3dVisiblePartIds - targetIds)
                    }
                }
            }
            is AssistantAction.Switch2DTool -> {
                if (doc !is LoadedDesignDocument.Model3D && doc !is LoadedDesignDocument.Idml) {
                    selectToolMode(action.toolMode)
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        closeAiRenderer()
        closeJpegSession()
    }
}
