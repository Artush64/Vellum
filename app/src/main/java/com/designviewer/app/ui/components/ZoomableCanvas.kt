package com.designviewer.app.ui.components

import android.os.SystemClock
import android.view.MotionEvent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.designviewer.app.model.AnnotationStroke
import com.designviewer.app.model.AnnotationToolType
import com.designviewer.app.model.AppLanguage
import com.designviewer.app.model.CanvasBackdrop
import com.designviewer.app.model.CanvasToolMode
import com.designviewer.app.model.ColorSample
import com.designviewer.app.model.CompareMode
import com.designviewer.app.model.DetectedScaleBar
import com.designviewer.app.model.MeasureLine
import com.designviewer.app.model.MeasureMode
import com.designviewer.app.model.MeasureShape
import com.designviewer.app.model.MeasureUnit
import com.designviewer.app.model.ReviewIssuePin
import com.designviewer.app.model.SavedMeasurement
import com.designviewer.app.model.ScaleCalibration
import com.designviewer.app.model.TakeoffCategory
import com.designviewer.app.model.TakeoffMarker
import com.designviewer.app.model.ToolMath
import com.designviewer.app.parser.GeoFeatureType
import com.designviewer.app.parser.GeoOverlayLayer
import androidx.compose.ui.graphics.asImageBitmap
import com.designviewer.app.ui.i18n.LocalStrings
import com.designviewer.app.ui.theme.DvElevation
import com.designviewer.app.ui.theme.DvShapes
import com.designviewer.app.ui.theme.DvType
import com.designviewer.app.ui.theme.LocalDvColors
import com.designviewer.app.ui.theme.MeasureAmber
import com.designviewer.app.ui.theme.toColor
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

private const val MIN_SCALE = 0.5f
private const val MAX_SCALE = 8f

data class HighResRegion(
    val imageBitmap: ImageBitmap,
    val normLeft: Float,
    val normTop: Float,
    val normRight: Float,
    val normBottom: Float
)

data class ViewportBounds(
    val scale: Float,
    val normLeft: Float,
    val normTop: Float,
    val normRight: Float,
    val normBottom: Float
)

data class CanvasReviewOverlay(
    val pageIndex: Int = 0,
    val compareMode: CompareMode = CompareMode.SPLIT,
    val compareOverlayAlpha: Float = 0.5f,
    val compareOffsetNormX: Float = 0f,
    val compareOffsetNormY: Float = 0f,
    val compareDiffBitmap: android.graphics.Bitmap? = null,
    val savedMeasurements: List<SavedMeasurement> = emptyList(),
    val takeoffMarkers: List<TakeoffMarker> = emptyList(),
    val takeoffCategories: List<TakeoffCategory> = emptyList(),
    val issuePins: List<ReviewIssuePin> = emptyList(),
    val geoOverlayLayer: GeoOverlayLayer? = null,
    val showGeoOverlay: Boolean = false
)

@Composable
fun ZoomableCanvas(
    imageBitmap: ImageBitmap?,
    contentDescription: String,
    zoomScale: Float,
    zoomResetCounter: Int,
    showCheckerboard: Boolean = false,
    backdrop: CanvasBackdrop = CanvasBackdrop.DARK,
    showGrid: Boolean = false,
    showRulers: Boolean = false,
    toolMode: CanvasToolMode = CanvasToolMode.PAN_ZOOM,
    palmRejection: Boolean = true,
    annotations: List<AnnotationStroke> = emptyList(),
    showAnnotations: Boolean = true,
    activeColorArgb: Int = 0xFFE5484D.toInt(),
    activeStrokeNorm: Float = 0.0045f,
    activeAnnotationTool: AnnotationToolType = AnnotationToolType.PEN,
    isEraser: Boolean = false,
    measureMode: MeasureMode = MeasureMode.LINE,
    measureLine: MeasureLine? = null,
    measurePoints: List<Pair<Float, Float>> = emptyList(),
    measureUnit: MeasureUnit = MeasureUnit.M,
    language: AppLanguage = AppLanguage.NL,
    calibration: ScaleCalibration? = null,
    detectedScaleBar: DetectedScaleBar? = null,
    compareBeforeBitmap: ImageBitmap? = null,
    compareSplit: Float = 0.5f,
    reviewOverlay: CanvasReviewOverlay = CanvasReviewOverlay(),
    sampledColor: ColorSample? = null,
    sampledPointNorm: Pair<Float, Float>? = null,
    highResRegion: HighResRegion? = null,
    onZoomScaleChanged: (Float) -> Unit,
    onAddAnnotationStroke: (AnnotationStroke) -> Unit = {},
    onEraseAt: (normX: Float, normY: Float, radiusNorm: Float) -> Unit = { _, _, _ -> },
    onUpdateMeasureLine: (MeasureLine) -> Unit = {},
    onAddMeasurePoint: (Pair<Float, Float>) -> Unit = {},
    onMoveMeasurePoint: (index: Int, point: Pair<Float, Float>) -> Unit = { _, _ -> },
    onAddTakeoffMarker: (Float, Float) -> Unit = { _, _ -> },
    onTapOrPlacePin: (Float, Float, ReviewIssuePin?) -> Unit = { _, _, _ -> },
    onEyedropperSample: (normX: Float, normY: Float) -> Unit = { _, _ -> },
    onCompareSplitChanged: (Float) -> Unit = {},
    onSingleTapCanvas: () -> Unit = {},
    onViewportSettled: (ViewportBounds) -> Unit = {},
    modifier: Modifier = Modifier,
    emptyPlaceholder: @Composable () -> Unit = {}
) {
    val dvColors = LocalDvColors.current
    val strings = LocalStrings.current
    val density = LocalDensity.current

    var scale by remember { mutableFloatStateOf(zoomScale) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var viewport by remember { mutableStateOf(IntSize.Zero) }
    var artSize by remember { mutableStateOf(IntSize.Zero) }

    val activeStrokePoints = remember { mutableListOf<Pair<Float, Float>>() }
    var activeStrokeTick by remember { mutableStateOf(0) }
    val loupeClipPath = remember { Path() }
    var lastStylusUptimeMs by remember { mutableLongStateOf(0L) }
    var lastHardwarePalmUptimeMs by remember { mutableLongStateOf(0L) }
    var hardwareSideButtonPressed by remember { mutableStateOf(false) }
    var seenStylusInSession by remember { mutableStateOf(false) }
    var hoverScreenPos by remember { mutableStateOf<Offset?>(null) }
    var activeTouchLoupePos by remember { mutableStateOf<Offset?>(null) }
    var marqueeRect by remember { mutableStateOf<Pair<Offset, Offset>?>(null) }
    val textMeasurer = rememberTextMeasurer()
    val palmMajorPx = remember(density) { PointerInputUtils.palmMajorPx(density.density) }

    val compareMode = reviewOverlay.compareMode
    val compareOverlayAlpha = reviewOverlay.compareOverlayAlpha
    val compareOffsetNormX = reviewOverlay.compareOffsetNormX
    val compareOffsetNormY = reviewOverlay.compareOffsetNormY
    val compareDiffBitmap = remember(reviewOverlay.compareDiffBitmap) {
        reviewOverlay.compareDiffBitmap?.asImageBitmap()
    }
    val savedMeasurements = remember(reviewOverlay.savedMeasurements, reviewOverlay.pageIndex) {
        reviewOverlay.savedMeasurements.filter { it.pageIndex == reviewOverlay.pageIndex }
    }
    val takeoffMarkers = remember(reviewOverlay.takeoffMarkers, reviewOverlay.pageIndex) {
        reviewOverlay.takeoffMarkers.filter { it.pageIndex == reviewOverlay.pageIndex }
    }
    val takeoffCategories = reviewOverlay.takeoffCategories
    val issuePins = remember(reviewOverlay.issuePins, reviewOverlay.pageIndex) {
        reviewOverlay.issuePins.filter { it.pageIndex == reviewOverlay.pageIndex }
    }
    val geoOverlayLayer = reviewOverlay.geoOverlayLayer
    val showGeoOverlay = reviewOverlay.showGeoOverlay

    val currentOnZoom by rememberUpdatedState(onZoomScaleChanged)
    val currentTool by rememberUpdatedState(toolMode)
    val currentPalmRejection by rememberUpdatedState(palmRejection)
    val currentColor by rememberUpdatedState(activeColorArgb)
    val currentStrokeWidth by rememberUpdatedState(activeStrokeNorm)
    val currentAnnotationTool by rememberUpdatedState(activeAnnotationTool)
    val currentEraser by rememberUpdatedState(isEraser)
    val currentOnAddStroke by rememberUpdatedState(onAddAnnotationStroke)
    val currentOnEraseAt by rememberUpdatedState(onEraseAt)
    val currentMeasureMode by rememberUpdatedState(measureMode)
    val currentMeasureLine by rememberUpdatedState(measureLine)
    val currentMeasurePoints by rememberUpdatedState(measurePoints)
    val currentOnMeasure by rememberUpdatedState(onUpdateMeasureLine)
    val currentOnAddMeasurePoint by rememberUpdatedState(onAddMeasurePoint)
    val currentOnMoveMeasurePoint by rememberUpdatedState(onMoveMeasurePoint)
    val currentOnAddTakeoffMarker by rememberUpdatedState(onAddTakeoffMarker)
    val currentOnTapOrPlacePin by rememberUpdatedState(onTapOrPlacePin)
    val currentIssuePins by rememberUpdatedState(issuePins)
    val currentOnSample by rememberUpdatedState(onEyedropperSample)
    val currentCompareSplit by rememberUpdatedState(compareSplit)
    val currentOnCompareSplitChanged by rememberUpdatedState(onCompareSplitChanged)
    val currentOnSingleTap by rememberUpdatedState(onSingleTapCanvas)
    val currentOnViewport by rememberUpdatedState(onViewportSettled)

    val padStartPx = with(density) { 80.dp.toPx() }
    val padTopPx = with(density) { 76.dp.toPx() }
    val padEndPx = with(density) { 24.dp.toPx() }
    val padBottomPx = with(density) { 76.dp.toPx() }

    fun artCenter(): Offset {
        val innerW = (viewport.width - padStartPx - padEndPx).coerceAtLeast(1f)
        val innerH = (viewport.height - padTopPx - padBottomPx).coerceAtLeast(1f)
        return Offset(padStartPx + innerW * 0.5f, padTopPx + innerH * 0.5f)
    }

    fun clampOffset(candidate: Offset, forScale: Float): Offset {
        val maxX = viewport.width * forScale / 2f
        val maxY = viewport.height * forScale / 2f
        return Offset(
            candidate.x.coerceIn(-maxX, maxX),
            candidate.y.coerceIn(-maxY, maxY)
        )
    }

    fun applyTransform(centroid: Offset, pan: Offset, zoom: Float) {
        val newScale = (scale * zoom).coerceIn(MIN_SCALE, MAX_SCALE)
        val ratio = newScale / scale
        val center = artCenter()
        val rel = centroid - center
        offset = clampOffset(rel - (rel - offset) * ratio + pan, newScale)
        scale = newScale
        currentOnZoom(newScale)
    }

    fun screenToNorm(pos: Offset): Pair<Float, Float>? {
        if (viewport.width <= 0 || viewport.height <= 0 || artSize.width <= 0 || artSize.height <= 0) return null
        val vpCenter = artCenter()
        val unscaled = (pos - vpCenter - offset) / scale
        val nx = (unscaled.x + artSize.width / 2f) / artSize.width.toFloat()
        val ny = (unscaled.y + artSize.height / 2f) / artSize.height.toFloat()
        return Pair(nx.coerceIn(0f, 1f), ny.coerceIn(0f, 1f))
    }

    fun normToScreen(pt: Pair<Float, Float>): Offset? {
        if (viewport.width <= 0 || viewport.height <= 0 || artSize.width <= 0 || artSize.height <= 0) return null
        val vpCenter = artCenter()
        val unscaledX = pt.first * artSize.width.toFloat() - artSize.width / 2f
        val unscaledY = pt.second * artSize.height.toFloat() - artSize.height / 2f
        return Offset(
            unscaledX * scale + vpCenter.x + offset.x,
            unscaledY * scale + vpCenter.y + offset.y
        )
    }

    fun eraserRadiusNorm(): Float {
        val px = with(density) { 16.dp.toPx() }
        val minArt = minOf(artSize.width, artSize.height).coerceAtLeast(1).toFloat()
        return (px / (minArt * scale)).coerceIn(0.005f, 0.08f)
    }

    fun currentViewportNormRect(): ViewportBounds {
        val tl = screenToNorm(Offset.Zero) ?: Pair(0f, 0f)
        val br = screenToNorm(Offset(viewport.width.toFloat(), viewport.height.toFloat())) ?: Pair(1f, 1f)
        return ViewportBounds(
            scale = scale,
            normLeft = tl.first.coerceIn(0f, 1f),
            normTop = tl.second.coerceIn(0f, 1f),
            normRight = br.first.coerceIn(0f, 1f),
            normBottom = br.second.coerceIn(0f, 1f)
        )
    }

    LaunchedEffect(zoomResetCounter) {
        scale = 1f
        offset = Offset.Zero
    }

    LaunchedEffect(zoomScale) {
        if (abs(scale - zoomScale) > 0.01f) {
            applyTransform(artCenter(), Offset.Zero, zoomScale / scale)
        }
    }

    // Debounced viewport notification for high-DPI region rendering
    LaunchedEffect(scale, offset, viewport, artSize) {
        if (viewport.width > 0 && artSize.width > 0) {
            delay(220L)
            currentOnViewport(currentViewportNormRect())
        }
    }

    val canvasBgColor = backdrop.toColor()
    val isLightBackdrop = backdrop == CanvasBackdrop.LIGHT || backdrop == CanvasBackdrop.WHITE

    @OptIn(ExperimentalComposeUiApi::class)
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(canvasBgColor)
            .clipToBounds()
            .onSizeChanged { viewport = it }
            .pointerInteropFilter { motion ->
                if (currentPalmRejection && PointerInputUtils.isHardwarePalmEvent(motion, palmMajorPx)) {
                    lastHardwarePalmUptimeMs = SystemClock.uptimeMillis()
                }
                val isStylusMotion = motion.pointerCount > 0 &&
                    (motion.getToolType(0) == MotionEvent.TOOL_TYPE_STYLUS ||
                        motion.getToolType(0) == MotionEvent.TOOL_TYPE_ERASER)
                hardwareSideButtonPressed = isStylusMotion &&
                    (motion.buttonState and (MotionEvent.BUTTON_STYLUS_PRIMARY or MotionEvent.BUTTON_SECONDARY)) != 0
                false
            }
            // Lightweight passive stylus hover listener (120Hz cursor, magnetic handle ring, live pipette)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    var lastHoverSampleMs = 0L
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        val ch = event.changes.firstOrNull() ?: continue
                        val isStylus = ch.type == PointerType.Stylus || ch.type == PointerType.Eraser
                        if (isStylus) {
                            lastStylusUptimeMs = SystemClock.uptimeMillis()
                            seenStylusInSession = true
                        }
                        when (event.type) {
                            PointerEventType.Enter, PointerEventType.Move -> {
                                if (isStylus && !ch.pressed) {
                                    hoverScreenPos = ch.position
                                    if (currentTool == CanvasToolMode.EYEDROPPER) {
                                        val now = SystemClock.uptimeMillis()
                                        if (now - lastHoverSampleMs >= 45L) {
                                            lastHoverSampleMs = now
                                            screenToNorm(ch.position)?.let { (nx, ny) ->
                                                currentOnSample(nx, ny)
                                            }
                                        }
                                    }
                                } else if (ch.pressed) {
                                    hoverScreenPos = null
                                }
                            }
                            PointerEventType.Exit -> hoverScreenPos = null
                            else -> Unit
                        }
                    }
                }
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val firstEvent = currentEvent
                    if (currentPalmRejection && PointerInputUtils.isPalmOrCanceled(firstEvent, lastStylusUptimeMs, lastHardwarePalmUptimeMs)) {
                        down.consume()
                        return@awaitEachGesture
                    }

                    val mode = currentTool
                    val isStylus = down.type == PointerType.Stylus || down.type == PointerType.Eraser
                    if (isStylus) {
                        lastStylusUptimeMs = SystemClock.uptimeMillis()
                        seenStylusInSession = true
                    }

                    // 1. Marquee zoom with S Pen side button + drag in PAN_ZOOM
                    if (mode == CanvasToolMode.PAN_ZOOM && isStylus && PointerInputUtils.isStylusSideButtonPressed(firstEvent, hardwareSideButtonPressed)) {
                        val startPos = down.position
                        var endPos = startPos
                        marqueeRect = startPos to endPos
                        down.consume()
                        while (true) {
                            val ev = awaitPointerEvent()
                            val ch = ev.changes.firstOrNull { it.id == down.id } ?: ev.changes.firstOrNull()
                            if (ch == null || !ch.pressed) break
                            endPos = ch.position
                            marqueeRect = startPos to endPos
                            ch.consume()
                        }
                        marqueeRect = null
                        val boxW = abs(endPos.x - startPos.x)
                        val boxH = abs(endPos.y - startPos.y)
                        if (boxW > 24f && boxH > 24f && viewport.width > 0 && viewport.height > 0) {
                            val zoomFactor = minOf(viewport.width / boxW, viewport.height / boxH).coerceIn(1.2f, 4.0f)
                            val boxCenter = Offset((startPos.x + endPos.x) * 0.5f, (startPos.y + endPos.y) * 0.5f)
                            applyTransform(boxCenter, artCenter() - boxCenter, zoomFactor)
                        }
                        return@awaitEachGesture
                    }

                    // 2. Single-pointer S Pen / Sketch & Eraser (side button OR physical eraser flips temporarily to Erase)
                    val canDrawWithPointer = isStylus || (!currentPalmRejection && !seenStylusInSession)
                    if (mode == CanvasToolMode.ANNOTATE && canDrawWithPointer) {
                        val firstNorm = screenToNorm(down.position)
                        if (firstNorm != null) {
                            val erasing = currentEraser ||
                                down.type == PointerType.Eraser ||
                                (isStylus && PointerInputUtils.isStylusSideButtonPressed(firstEvent, hardwareSideButtonPressed))
                            val activeType = currentAnnotationTool
                            val artRatio = if (artSize.height > 0) artSize.width.toFloat() / artSize.height.toFloat() else 1f
                            if (erasing) {
                                currentOnEraseAt(firstNorm.first, firstNorm.second, eraserRadiusNorm())
                            } else {
                                activeStrokePoints.clear()
                                activeStrokePoints.add(firstNorm)
                                activeStrokeTick++
                            }
                            down.consume()
                            var abortedToMultiTouch = false
                            while (true) {
                                val event = awaitPointerEvent()
                                val pressedCount = event.changes.count { it.pressed }
                                if (pressedCount > 1 && !isStylus) {
                                    abortedToMultiTouch = true
                                    activeStrokePoints.clear()
                                    activeStrokeTick++
                                    val zoom = event.calculateZoom()
                                    val pan = event.calculatePan()
                                    val centroid = event.calculateCentroid()
                                    if (zoom != 1f || pan != Offset.Zero) {
                                        applyTransform(centroid, pan, zoom)
                                        event.changes.forEach { if (it.positionChanged()) it.consume() }
                                    }
                                    if (event.changes.none { it.pressed }) break
                                } else {
                                    // Simultaneous 1-finger / 2-finger pan/zoom while S Pen draws!
                                    val touchChanges = event.changes.filter {
                                        it.pressed && it.type == PointerType.Touch &&
                                            !(currentPalmRejection && PointerInputUtils.isPalmOrCanceled(event, lastStylusUptimeMs, lastHardwarePalmUptimeMs))
                                    }
                                    if (isStylus && touchChanges.isNotEmpty()) {
                                        val pan = event.calculatePan()
                                        val zoom = if (touchChanges.size >= 2) event.calculateZoom() else 1f
                                        if (zoom != 1f || pan != Offset.Zero) {
                                            applyTransform(event.calculateCentroid(), pan, zoom)
                                        }
                                    }
                                    val ch = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                                    if (ch == null || !ch.pressed) break
                                    if (isStylus) lastStylusUptimeMs = SystemClock.uptimeMillis()
                                    screenToNorm(ch.position)?.let { pt ->
                                        val activeEraseNow = erasing ||
                                            ch.type == PointerType.Eraser ||
                                            (isStylus && PointerInputUtils.isStylusSideButtonPressed(event, hardwareSideButtonPressed))
                                        if (activeEraseNow) {
                                            currentOnEraseAt(pt.first, pt.second, eraserRadiusNorm())
                                        } else if (activeType == AnnotationToolType.LINE || activeType == AnnotationToolType.ARROW) {
                                            val snapped = ToolMath.snapLineEndpoint(firstNorm, pt, artRatio)
                                            activeStrokePoints.clear()
                                            activeStrokePoints.add(firstNorm)
                                            activeStrokePoints.add(snapped)
                                            activeStrokeTick++
                                        } else {
                                            val last = activeStrokePoints.lastOrNull()
                                            if (last == null || hypot((pt.first - last.first).toDouble(), (pt.second - last.second).toDouble()) >= 0.0012) {
                                                activeStrokePoints.add(pt)
                                                activeStrokeTick++
                                            }
                                        }
                                    }
                                    ch.consume()
                                }
                            }
                            if (!erasing && !abortedToMultiTouch && activeStrokePoints.isNotEmpty()) {
                                currentOnAddStroke(
                                    AnnotationStroke(
                                        points = activeStrokePoints.toList(),
                                        colorArgb = currentColor,
                                        strokeWidthNorm = currentStrokeWidth,
                                        isEraser = false,
                                        toolType = activeType
                                    )
                                )
                            }
                            activeStrokePoints.clear()
                            activeStrokeTick++
                            return@awaitEachGesture
                        }
                    }

                    // 3. Measure mode: 2-handed pan+measure when stylus seen; touch handle drag opens 2.5x loupe; S Pen side-button forces 45°/90° ortho snap
                    val canMeasureWithPointer = isStylus || !seenStylusInSession
                    if (mode == CanvasToolMode.MEASURE && canMeasureWithPointer) {
                        val mMode = currentMeasureMode
                        val line = currentMeasureLine
                        val activePts = if (mMode == MeasureMode.LINE && line != null) {
                            listOf(line.start, line.end)
                        } else {
                            currentMeasurePoints
                        }
                        val hitRadiusPx = with(density) { (if (isStylus) 24.dp else 32.dp).toPx() }
                        var hitHandleIdx = -1
                        var bestDist = hitRadiusPx
                        activePts.forEachIndexed { idx, pt ->
                            val sp = normToScreen(pt) ?: return@forEachIndexed
                            val d = hypot((sp.x - down.position.x).toDouble(), (sp.y - down.position.y).toDouble()).toFloat()
                            if (d <= bestDist) {
                                bestDist = d
                                hitHandleIdx = idx
                            }
                        }

                        if (hitHandleIdx >= 0) {
                            val isTouchLoupe = down.type == PointerType.Touch
                            if (isTouchLoupe) activeTouchLoupePos = down.position
                            down.consume()
                            val anchorPt = activePts.getOrNull(if (hitHandleIdx > 0) hitHandleIdx - 1 else 1)
                            val artRatio = if (artSize.height > 0) artSize.width.toFloat() / artSize.height.toFloat() else 1f
                            while (true) {
                                val event = awaitPointerEvent()
                                if (event.changes.count { it.pressed } > 1 && !isStylus) {
                                    activeTouchLoupePos = null
                                    val zoom = event.calculateZoom()
                                    val pan = event.calculatePan()
                                    val centroid = event.calculateCentroid()
                                    if (zoom != 1f || pan != Offset.Zero) {
                                        applyTransform(centroid, pan, zoom)
                                        event.changes.forEach { if (it.positionChanged()) it.consume() }
                                    }
                                    if (event.changes.none { it.pressed }) break
                                } else {
                                    val ch = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                                    if (ch == null || !ch.pressed) break
                                    if (isTouchLoupe) activeTouchLoupePos = ch.position
                                    screenToNorm(ch.position)?.let { rawNorm ->
                                        val snapped = if (anchorPt != null && isStylus && PointerInputUtils.isStylusSideButtonPressed(event, hardwareSideButtonPressed)) {
                                            ToolMath.snapLineEndpoint(anchorPt, rawNorm, artRatio, snapThresholdDeg = 22.5f)
                                        } else {
                                            rawNorm
                                        }
                                        currentOnMoveMeasurePoint(hitHandleIdx, snapped)
                                    }
                                    ch.consume()
                                }
                            }
                            activeTouchLoupePos = null
                            return@awaitEachGesture
                        }

                        val startNorm = screenToNorm(down.position)
                        if (mMode == MeasureMode.COUNT && startNorm != null) {
                            val tapSlopPx = with(density) { 10.dp.toPx() }
                            var dragMoved = false
                            while (true) {
                                val ev = awaitPointerEvent()
                                val ch = ev.changes.firstOrNull { it.id == down.id } ?: ev.changes.firstOrNull()
                                if (ch == null || !ch.pressed) break
                                if (hypot((ch.position.x - down.position.x).toDouble(), (ch.position.y - down.position.y).toDouble()) > tapSlopPx) {
                                    dragMoved = true
                                }
                            }
                            if (!dragMoved) {
                                currentOnAddTakeoffMarker(startNorm.first, startNorm.second)
                            }
                            return@awaitEachGesture
                        } else if (mMode == MeasureMode.LINE && startNorm != null) {
                            val startScreen = down.position
                            var draggingLine = false
                            val isTouchLoupe = down.type == PointerType.Touch
                            val artRatio = if (artSize.height > 0) artSize.width.toFloat() / artSize.height.toFloat() else 1f
                            down.consume()
                            while (true) {
                                val event = awaitPointerEvent()
                                if (event.changes.count { it.pressed } > 1 && !isStylus) {
                                    activeTouchLoupePos = null
                                    val zoom = event.calculateZoom()
                                    val pan = event.calculatePan()
                                    val centroid = event.calculateCentroid()
                                    if (zoom != 1f || pan != Offset.Zero) {
                                        applyTransform(centroid, pan, zoom)
                                        event.changes.forEach { if (it.positionChanged()) it.consume() }
                                    }
                                    if (event.changes.none { it.pressed }) break
                                } else {
                                    val ch = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                                    if (ch == null || !ch.pressed) break
                                    if (!draggingLine) {
                                        val movedPx = hypot((ch.position.x - startScreen.x).toDouble(), (ch.position.y - startScreen.y).toDouble())
                                        if (movedPx >= 6.0) draggingLine = true
                                    }
                                    if (draggingLine) {
                                        if (isTouchLoupe) activeTouchLoupePos = ch.position
                                        screenToNorm(ch.position)?.let { rawEnd ->
                                            val endNorm = if (isStylus && PointerInputUtils.isStylusSideButtonPressed(event, hardwareSideButtonPressed)) {
                                                ToolMath.snapLineEndpoint(startNorm, rawEnd, artRatio, snapThresholdDeg = 22.5f)
                                            } else {
                                                rawEnd
                                            }
                                            currentOnMeasure(MeasureLine(startNorm, endNorm))
                                        }
                                    }
                                    ch.consume()
                                }
                            }
                            activeTouchLoupePos = null
                            return@awaitEachGesture
                        } else if ((mMode == MeasureMode.PATH || mMode == MeasureMode.AREA) && startNorm != null) {
                            val startScreen = down.position
                            val tapSlopPx = with(density) { 10.dp.toPx() }
                            var exceededTapSlop = false
                            var switchedToMultiTouch = false
                            while (true) {
                                val event = awaitPointerEvent()
                                if (event.changes.count { it.pressed } > 1) {
                                    switchedToMultiTouch = true
                                    val zoom = event.calculateZoom()
                                    val pan = event.calculatePan()
                                    val centroid = event.calculateCentroid()
                                    if (zoom != 1f || pan != Offset.Zero) {
                                        applyTransform(centroid, pan, zoom)
                                        event.changes.forEach { if (it.positionChanged()) it.consume() }
                                    }
                                    if (event.changes.none { it.pressed }) break
                                } else {
                                    val ch = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                                    if (ch == null || !ch.pressed) break
                                    val distPx = hypot((ch.position.x - startScreen.x).toDouble(), (ch.position.y - startScreen.y).toDouble()).toFloat()
                                    if (!exceededTapSlop && distPx > tapSlopPx) {
                                        exceededTapSlop = true
                                    }
                                    if (exceededTapSlop) {
                                        val pan = event.calculatePan()
                                        if (pan != Offset.Zero) {
                                            applyTransform(ch.position, pan, 1f)
                                            ch.consume()
                                        }
                                    }
                                }
                            }
                            if (!exceededTapSlop && !switchedToMultiTouch) {
                                currentOnAddMeasurePoint(startNorm)
                            }
                            return@awaitEachGesture
                        }
                    }

                    if (mode == CanvasToolMode.REVIEW_PINS && (isStylus || !seenStylusInSession)) {
                        val tapNorm = screenToNorm(down.position)
                        if (tapNorm != null) {
                            val hitR = with(density) { 26.dp.toPx() }
                            val hitPin = currentIssuePins.firstOrNull { pin ->
                                val sp = normToScreen(pin.xNorm to pin.yNorm) ?: return@firstOrNull false
                                hypot((sp.x - down.position.x).toDouble(), (sp.y - down.position.y).toDouble()) <= hitR
                            }
                            var moved = false
                            while (true) {
                                val ev = awaitPointerEvent()
                                val ch = ev.changes.firstOrNull { it.id == down.id } ?: ev.changes.firstOrNull()
                                if (ch == null || !ch.pressed) break
                                if (hypot((ch.position.x - down.position.x).toDouble(), (ch.position.y - down.position.y).toDouble()) > 12.0) {
                                    moved = true
                                }
                            }
                            if (!moved) {
                                currentOnTapOrPlacePin(tapNorm.first, tapNorm.second, hitPin)
                            }
                            return@awaitEachGesture
                        }
                    }

                    if (mode == CanvasToolMode.EYEDROPPER && (isStylus || !seenStylusInSession)) {
                        down.consume()
                        screenToNorm(down.position)?.let { (nx, ny) ->
                            currentOnSample(nx, ny)
                        }
                        while (true) {
                            val event = awaitPointerEvent()
                            val ch = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                            if (ch == null || !ch.pressed) break
                            screenToNorm(ch.position)?.let { (nx, ny) ->
                                currentOnSample(nx, ny)
                            }
                            ch.consume()
                        }
                        return@awaitEachGesture
                    }

                    // Default: pinch-zoom & pan (includes single-finger pan while S Pen mode is active)
                    while (true) {
                        val event = awaitPointerEvent()
                        if (currentPalmRejection && PointerInputUtils.isPalmOrCanceled(event, lastStylusUptimeMs, lastHardwarePalmUptimeMs)) {
                            if (event.changes.none { it.pressed }) break
                            continue
                        }
                        val zoom = event.calculateZoom()
                        val pan = event.calculatePan()
                        val centroid = event.calculateCentroid(useCurrent = false)
                        if (zoom != 1f || pan != Offset.Zero) {
                            applyTransform(centroid, pan, zoom)
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                        if (event.changes.none { it.pressed }) break
                    }
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = {
                        currentOnSingleTap()
                    },
                    onDoubleTap = { tap ->
                        if (currentTool != CanvasToolMode.PAN_ZOOM) return@detectTapGestures
                        if (scale > 1.2f) {
                            scale = 1f
                            offset = Offset.Zero
                            currentOnZoom(1f)
                        } else {
                            applyTransform(tap, Offset.Zero, 2.5f / scale)
                        }
                    }
                )
            }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.type == PointerEventType.Scroll) {
                            val change = event.changes.firstOrNull() ?: continue
                            val dy = change.scrollDelta.y
                            if (dy != 0f) {
                                val factor = if (dy < 0f) 1.12f else 1f / 1.12f
                                applyTransform(change.position, Offset.Zero, factor)
                                change.consume()
                            }
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        // Optional full-viewport Stille Studio grid behind/over canvas (Spec 2.3: 40dp cells)
        if (showGrid) {
            StilleGridOverlay(
                isLightBackdrop = isLightBackdrop,
                modifier = Modifier.fillMaxSize()
            )
        }

        if (imageBitmap == null) {
            emptyPlaceholder()
        } else {
            val ratio = imageBitmap.width.toFloat() / imageBitmap.height.toFloat()
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 80.dp, top = 76.dp, end = 24.dp, bottom = 76.dp)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offset.x
                        translationY = offset.y
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .aspectRatio(ratio)
                        .onSizeChanged { artSize = it }
                        .shadow(elevation = 18.dp, shape = RoundedCornerShape(2.dp), clip = false)
                ) {
                    if (showCheckerboard) {
                        TransparencyCheckerboard(modifier = Modifier.matchParentSize())
                    }

                    // Main artwork (or 4-mode A/B & 2-file Revision Compare)
                    if (toolMode == CanvasToolMode.COMPARE && compareBeforeBitmap != null) {
                        var blinkShowB by remember { mutableStateOf(true) }
                        if (compareMode == CompareMode.BLINK) {
                            LaunchedEffect(compareMode) {
                                while (true) {
                                    delay(700L)
                                    blinkShowB = !blinkShowB
                                }
                            }
                        }
                        Image(
                            bitmap = imageBitmap,
                            contentDescription = contentDescription,
                            contentScale = ContentScale.FillBounds,
                            filterQuality = FilterQuality.High,
                            modifier = Modifier.matchParentSize()
                        )
                        Canvas(modifier = Modifier.matchParentSize()) {
                            val dx = (compareOffsetNormX * size.width).roundToInt()
                            val dy = (compareOffsetNormY * size.height).roundToInt()
                            val dstW = size.width.roundToInt()
                            val dstH = size.height.roundToInt()
                            when (compareMode) {
                                CompareMode.SPLIT -> {
                                    val splitX = compareSplit.coerceIn(0.05f, 0.95f) * size.width
                                    clipRect(left = 0f, top = 0f, right = splitX, bottom = size.height) {
                                        drawImage(
                                            image = compareBeforeBitmap,
                                            dstOffset = IntOffset(dx, dy),
                                            dstSize = IntSize(dstW, dstH),
                                            filterQuality = FilterQuality.High
                                        )
                                    }
                                    val lineWidth = (2.dp.toPx() / scale).coerceAtLeast(1.5f)
                                    val handleR = (13.dp.toPx() / scale).coerceAtLeast(6f)
                                    drawLine(Color(0x55000000), Offset(splitX, 0f), Offset(splitX, size.height), lineWidth * 2f)
                                    drawLine(Color.White, Offset(splitX, 0f), Offset(splitX, size.height), lineWidth)
                                    drawCircle(Color(0x44000000), handleR + 2f, Offset(splitX, size.height / 2f))
                                    drawCircle(Color.White, handleR, Offset(splitX, size.height / 2f))
                                    drawCircle(dvColors.accent, handleR * 0.34f, Offset(splitX, size.height / 2f))
                                }
                                CompareMode.OVERLAY -> {
                                    drawImage(
                                        image = compareBeforeBitmap,
                                        dstOffset = IntOffset(dx, dy),
                                        dstSize = IntSize(dstW, dstH),
                                        alpha = compareOverlayAlpha.coerceIn(0f, 1f),
                                        filterQuality = FilterQuality.High
                                    )
                                }
                                CompareMode.BLINK -> {
                                    if (blinkShowB) {
                                        drawImage(
                                            image = compareBeforeBitmap,
                                            dstOffset = IntOffset(dx, dy),
                                            dstSize = IntSize(dstW, dstH),
                                            filterQuality = FilterQuality.High
                                        )
                                    }
                                }
                                CompareMode.DIFF -> {
                                    val diffBmp = compareDiffBitmap
                                    if (diffBmp != null) {
                                        drawImage(
                                            image = diffBmp,
                                            dstOffset = IntOffset(dx, dy),
                                            dstSize = IntSize(dstW, dstH),
                                            alpha = 0.88f,
                                            filterQuality = FilterQuality.High
                                        )
                                    } else {
                                        drawImage(
                                            image = compareBeforeBitmap,
                                            dstOffset = IntOffset(dx, dy),
                                            dstSize = IntSize(dstW, dstH),
                                            alpha = 0.55f,
                                            filterQuality = FilterQuality.High
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        Image(
                            bitmap = imageBitmap,
                            contentDescription = contentDescription,
                            contentScale = ContentScale.FillBounds,
                            filterQuality = FilterQuality.High,
                            modifier = Modifier.matchParentSize()
                        )
                        if (highResRegion != null && scale >= 2.1f) {
                            Canvas(modifier = Modifier.matchParentSize()) {
                                val dstX = (highResRegion.normLeft * size.width).roundToInt()
                                val dstY = (highResRegion.normTop * size.height).roundToInt()
                                val dstW = ((highResRegion.normRight - highResRegion.normLeft) * size.width).roundToInt()
                                val dstH = ((highResRegion.normBottom - highResRegion.normTop) * size.height).roundToInt()
                                if (dstW > 0 && dstH > 0) {
                                    drawImage(
                                        image = highResRegion.imageBitmap,
                                        dstOffset = IntOffset(dstX, dstY),
                                        dstSize = IntSize(dstW, dstH),
                                        filterQuality = FilterQuality.High
                                    )
                                }
                            }
                        }
                    }

                    // S Pen Annotations overlay (Highlighter underneath, then smooth Pen / Line / Arrow)
                    val hasActiveStroke = activeStrokeTick >= 0 && activeStrokePoints.isNotEmpty()
                    if (showAnnotations && (annotations.isNotEmpty() || hasActiveStroke)) {
                        Canvas(modifier = Modifier.matchParentSize()) {
                            @Suppress("UNUSED_EXPRESSION")
                            activeStrokeTick
                            val minDim = minOf(size.width, size.height)
                            val allStrokes = if (activeStrokePoints.isNotEmpty()) {
                                annotations + AnnotationStroke(
                                    points = activeStrokePoints.toList(),
                                    colorArgb = activeColorArgb,
                                    strokeWidthNorm = activeStrokeNorm,
                                    isEraser = false,
                                    toolType = activeAnnotationTool
                                )
                            } else {
                                annotations
                            }
                            for (stroke in allStrokes) {
                                if (!stroke.isEraser && stroke.toolType == AnnotationToolType.HIGHLIGHTER) {
                                    drawAnnotationStrokeOnCanvas(stroke, minDim)
                                }
                            }
                            for (stroke in allStrokes) {
                                if (!stroke.isEraser && stroke.toolType != AnnotationToolType.HIGHLIGHTER) {
                                    drawAnnotationStrokeOnCanvas(stroke, minDim)
                                }
                            }
                        }
                    }

                    // Detected scale bar highlight frame (when ScaleDetector finds a scale bar)
                    if (toolMode == CanvasToolMode.MEASURE && detectedScaleBar != null) {
                        Canvas(modifier = Modifier.matchParentSize()) {
                            val padX = (8.dp.toPx() / scale).coerceAtLeast(3f)
                            val padY = (8.dp.toPx() / scale).coerceAtLeast(3f)
                            val left = (detectedScaleBar.startNorm.first * size.width - padX).coerceAtLeast(0f)
                            val right = (detectedScaleBar.endNorm.first * size.width + padX).coerceAtMost(size.width)
                            val top = (detectedScaleBar.topNorm * size.height - padY).coerceAtLeast(0f)
                            val bottom = (detectedScaleBar.bottomNorm * size.height + padY).coerceAtMost(size.height)
                            val boxW = (right - left).coerceAtLeast(6f)
                            val boxH = (bottom - top).coerceAtLeast(6f)
                            val strokeW = (2.dp.toPx() / scale).coerceAtLeast(1.2f)
                            drawRect(
                                color = MeasureAmber.copy(alpha = 0.14f),
                                topLeft = Offset(left, top),
                                size = Size(boxW, boxH)
                            )
                            drawRect(
                                color = MeasureAmber,
                                topLeft = Offset(left, top),
                                size = Size(boxW, boxH),
                                style = Stroke(width = strokeW)
                            )
                        }
                    }

                    // Measure overlay supporting Line, Multi-point Path, and Closed Polygon Area
                    val renderMeasurePts = if (measureMode == MeasureMode.LINE && measureLine != null) {
                        listOf(measureLine.start, measureLine.end)
                    } else {
                        measurePoints
                    }
                    if (renderMeasurePts.isNotEmpty() && (toolMode == CanvasToolMode.MEASURE || renderMeasurePts.size >= 2)) {
                        Canvas(modifier = Modifier.matchParentSize()) {
                            val lineW = (3.dp.toPx() / scale).coerceAtLeast(1.2f)
                            val casingW = (6.dp.toPx() / scale).coerceAtLeast(2.4f)
                            val r = (6.dp.toPx() / scale).coerceAtLeast(2.8f)

                            if (measureMode == MeasureMode.AREA && renderMeasurePts.size >= 3) {
                                val poly = Path().apply {
                                    moveTo(renderMeasurePts[0].first * size.width, renderMeasurePts[0].second * size.height)
                                    for (i in 1 until renderMeasurePts.size) {
                                        lineTo(renderMeasurePts[i].first * size.width, renderMeasurePts[i].second * size.height)
                                    }
                                    close()
                                }
                                drawPath(path = poly, color = MeasureAmber.copy(alpha = 0.18f))

                                val pFirst = Offset(renderMeasurePts.first().first * size.width, renderMeasurePts.first().second * size.height)
                                val pLast = Offset(renderMeasurePts.last().first * size.width, renderMeasurePts.last().second * size.height)
                                drawLine(
                                    color = Color(0xCC14161A),
                                    start = pLast,
                                    end = pFirst,
                                    strokeWidth = casingW,
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(lineW * 3f, lineW * 2.5f))
                                )
                                drawLine(
                                    color = MeasureAmber.copy(alpha = 0.90f),
                                    start = pLast,
                                    end = pFirst,
                                    strokeWidth = lineW,
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(lineW * 3f, lineW * 2.5f))
                                )
                            }

                            if (renderMeasurePts.size >= 2) {
                                for (i in 0 until renderMeasurePts.size - 1) {
                                    val p1 = Offset(renderMeasurePts[i].first * size.width, renderMeasurePts[i].second * size.height)
                                    val p2 = Offset(renderMeasurePts[i + 1].first * size.width, renderMeasurePts[i + 1].second * size.height)
                                    drawLine(color = Color(0xCC14161A), start = p1, end = p2, strokeWidth = casingW, cap = StrokeCap.Round)
                                    drawLine(color = MeasureAmber, start = p1, end = p2, strokeWidth = lineW, cap = StrokeCap.Round)
                                }
                            }

                            renderMeasurePts.forEach { pt ->
                                val c = Offset(pt.first * size.width, pt.second * size.height)
                                drawCircle(color = Color(0xCC14161A), radius = r + (2.dp.toPx() / scale), center = c)
                                drawCircle(color = Color.White, radius = r + (0.8.dp.toPx() / scale), center = c)
                                drawCircle(color = MeasureAmber, radius = r, center = c)
                            }
                        }
                    }

                    // Subtle persistent saved measurements, takeoff markers, numbered review pins & offline GIS vector overlay
                    val projectedGeo = remember(showGeoOverlay, geoOverlayLayer) {
                        if (showGeoOverlay && geoOverlayLayer != null) geoOverlayLayer.projectToNormalized(null) else emptyList()
                    }
                    if (savedMeasurements.isNotEmpty() || takeoffMarkers.isNotEmpty() || issuePins.isNotEmpty() || projectedGeo.isNotEmpty()) {
                        Canvas(modifier = Modifier.matchParentSize()) {
                            val invScale = (1f / scale).coerceAtLeast(0.25f)
                            // GIS vector overlay
                            if (projectedGeo.isNotEmpty()) {
                                val projected = projectedGeo
                                val geoStroke = (2.dp.toPx() * invScale).coerceAtLeast(1f)
                                val geoCol = Color(0xFF28B8C5)
                                projected.forEach { (gType, pts) ->
                                    when (gType) {
                                        GeoFeatureType.POINT -> pts.forEach { pt ->
                                            drawCircle(geoCol, radius = 4.5.dp.toPx() * invScale, center = Offset(pt.first * size.width, pt.second * size.height))
                                        }
                                        GeoFeatureType.LINE -> {
                                            for (i in 0 until pts.size - 1) {
                                                drawLine(
                                                    geoCol.copy(alpha = 0.78f),
                                                    Offset(pts[i].first * size.width, pts[i].second * size.height),
                                                    Offset(pts[i + 1].first * size.width, pts[i + 1].second * size.height),
                                                    strokeWidth = geoStroke
                                                )
                                            }
                                        }
                                        GeoFeatureType.POLYGON -> if (pts.size >= 3) {
                                            val path = Path().apply {
                                                moveTo(pts[0].first * size.width, pts[0].second * size.height)
                                                for (i in 1 until pts.size) lineTo(pts[i].first * size.width, pts[i].second * size.height)
                                                close()
                                            }
                                            drawPath(path, color = geoCol.copy(alpha = 0.14f))
                                            drawPath(path, color = geoCol.copy(alpha = 0.75f), style = Stroke(width = geoStroke))
                                        }
                                    }
                                }
                            }

                            // Persistent saved measurements (restrained amber)
                            val savedLineW = (2.dp.toPx() * invScale).coerceAtLeast(1f)
                            savedMeasurements.forEach { m ->
                                val pts = m.points
                                for (i in 0 until pts.size - 1) {
                                    drawLine(
                                        MeasureAmber.copy(alpha = 0.55f),
                                        Offset(pts[i].first * size.width, pts[i].second * size.height),
                                        Offset(pts[i + 1].first * size.width, pts[i + 1].second * size.height),
                                        strokeWidth = savedLineW
                                    )
                                }
                            }

                            // Takeoff markers
                            val tkR = (7.dp.toPx() * invScale).coerceAtLeast(3f)
                            takeoffMarkers.forEach { mk ->
                                val catCol = Color(takeoffCategories.firstOrNull { it.id == mk.categoryId }?.colorArgb ?: 0xFF2FB67C.toInt())
                                val c = Offset(mk.xNorm * size.width, mk.yNorm * size.height)
                                drawCircle(Color(0xCC14161A), radius = tkR + 1.5.dp.toPx() * invScale, center = c)
                                drawCircle(catCol, radius = tkR, center = c)
                            }

                            // Numbered Review Issue Pins
                            val pinR = (11.dp.toPx() * invScale).coerceAtLeast(5f)
                            issuePins.forEach { pin ->
                                val c = Offset(pin.xNorm * size.width, pin.yNorm * size.height)
                                drawCircle(Color(0xD914161A), radius = pinR + 2.dp.toPx() * invScale, center = c)
                                drawCircle(MeasureAmber, radius = pinR, center = c)
                                val labelLayout = textMeasurer.measure(
                                    text = pin.number.toString(),
                                    style = DvType.cardMeta.copy(color = Color(0xFF14161A))
                                )
                                drawText(
                                    labelLayout,
                                    topLeft = Offset(c.x - labelLayout.size.width * 0.5f, c.y - labelLayout.size.height * 0.5f)
                                )
                            }
                        }
                    }

                    // Pipette color loupe overlay (Spec 5.11)
                    if (toolMode == CanvasToolMode.EYEDROPPER && sampledPointNorm != null && sampledColor != null) {
                        Canvas(modifier = Modifier.matchParentSize()) {
                            val cx = sampledPointNorm.first * size.width
                            val cy = sampledPointNorm.second * size.height
                            val outerR = (26.dp.toPx() / scale).coerceIn(10f, 36f)
                            val ringW = (5.dp.toPx() / scale).coerceIn(2f, 8f)
                            val cross = (6.dp.toPx() / scale).coerceIn(3f, 10f)
                            drawCircle(
                                color = Color(0x66000000),
                                radius = outerR + ringW * 0.6f,
                                center = Offset(cx, cy),
                                style = Stroke(width = ringW * 1.4f)
                            )
                            drawCircle(
                                color = Color(sampledColor.argb),
                                radius = outerR,
                                center = Offset(cx, cy),
                                style = Stroke(width = ringW)
                            )
                            drawCircle(
                                color = Color.White,
                                radius = outerR - ringW * 0.5f,
                                center = Offset(cx, cy),
                                style = Stroke(width = (1.5.dp.toPx() / scale).coerceAtLeast(1f))
                            )
                            val crossW = (1.5.dp.toPx() / scale).coerceAtLeast(1f)
                            drawLine(Color.White, Offset(cx - cross, cy), Offset(cx + cross, cy), strokeWidth = crossW)
                            drawLine(Color.White, Offset(cx, cy - cross), Offset(cx, cy + cross), strokeWidth = crossW)
                        }
                    }
                }
            }

            // Optional separate border rulers (Spec 2.3)
            if (showRulers) {
                StilleRulersOverlay(
                    isLightBackdrop = isLightBackdrop,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Draggable split handle overlay when in COMPARE SPLIT mode (synced bidirectionally with CompareBar)
            if (toolMode == CanvasToolMode.COMPARE && compareBeforeBitmap != null && compareMode == CompareMode.SPLIT) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectDragGestures { change, dragAmount ->
                                change.consume()
                                val w = viewport.width.coerceAtLeast(1)
                                currentOnCompareSplitChanged(
                                    (currentCompareSplit + dragAmount.x / w).coerceIn(0.05f, 0.95f)
                                )
                            }
                        }
                ) {
                    CompareBadgesOverlay(
                        labelA = strings.aCurrentLabel,
                        labelB = strings.bSolutionLabel
                    )
                }
            }

            // Single crisp high-contrast midpoint Measure pill on canvas + S Pen Hover Ring + Touch 2.5x Loupe + Marquee Box
            val pillMeasurePts = if (measureMode == MeasureMode.LINE && measureLine != null) {
                listOf(measureLine.start, measureLine.end)
            } else {
                measurePoints
            }
            val measureShape = MeasureShape(measureMode, pillMeasurePts)
            val hasMeasurableShape = when (measureMode) {
                MeasureMode.LINE -> measureShape.totalIsotropicLength(ratio, closed = false) > 0.002f
                MeasureMode.PATH -> pillMeasurePts.size >= 2 && measureShape.totalIsotropicLength(ratio, closed = false) > 0.002f
                MeasureMode.AREA -> pillMeasurePts.size >= 2
                MeasureMode.COUNT -> false
            }
            val singleMeasureLabel = if (toolMode == CanvasToolMode.MEASURE && hasMeasurableShape) {
                val primaryText = ToolMath.formatShapePrimary(measureShape, calibration, measureUnit, language, ratio)
                when (measureMode) {
                    MeasureMode.LINE -> {
                        val angleText = ToolMath.formatAngle(measureShape.angleDegrees(ratio), language)
                        if (angleText != null) "$primaryText · $angleText" else primaryText
                    }
                    MeasureMode.PATH -> "$primaryText · ${pillMeasurePts.size} pt"
                    MeasureMode.AREA -> {
                        if (pillMeasurePts.size >= 3) {
                            val perimText = ToolMath.formatLength(measureShape.totalIsotropicLength(ratio, closed = true), calibration, measureUnit, language)
                            "$primaryText · ${strings.perimeterLabel.lowercase()} $perimText"
                        } else {
                            "$primaryText · ${pillMeasurePts.size} pt"
                        }
                    }
                    MeasureMode.COUNT -> primaryText
                }
            } else null

            Canvas(modifier = Modifier.fillMaxSize()) {
                // 1. Midpoint live measure pill on canvas (120fps, zero overlap with top chrome)
                if (singleMeasureLabel != null && pillMeasurePts.isNotEmpty()) {
                    val anchorNorm = if (measureMode == MeasureMode.AREA && pillMeasurePts.size >= 3) {
                        val mx = pillMeasurePts.map { it.first }.average().toFloat()
                        val my = pillMeasurePts.map { it.second }.average().toFloat()
                        mx to my
                    } else if (pillMeasurePts.size >= 2) {
                        val a = pillMeasurePts[pillMeasurePts.size - 2]
                        val b = pillMeasurePts.last()
                        ((a.first + b.first) * 0.5f) to ((a.second + b.second) * 0.5f)
                    } else {
                        pillMeasurePts.first()
                    }
                    val anchorScreen = normToScreen(anchorNorm)
                    if (anchorScreen != null) {
                        val measured = textMeasurer.measure(
                            text = singleMeasureLabel,
                            style = DvType.valueSmall.copy(color = MeasureAmber)
                        )
                        val padH = 12.dp.toPx()
                        val padV = 6.dp.toPx()
                        val boxW = measured.size.width + padH * 2f
                        val boxH = measured.size.height + padV * 2f
                        val bx = (anchorScreen.x - boxW * 0.5f).coerceIn(12f, (size.width - boxW - 12f).coerceAtLeast(12f))
                        val by = (anchorScreen.y - boxH - 14.dp.toPx()).coerceIn(12f, (size.height - boxH - 12f).coerceAtLeast(12f))
                        drawRoundRect(
                            color = Color(0xEB14161A),
                            topLeft = Offset(bx, by),
                            size = Size(boxW, boxH),
                            cornerRadius = CornerRadius(boxH * 0.5f, boxH * 0.5f)
                        )
                        drawRoundRect(
                            color = MeasureAmber.copy(alpha = 0.72f),
                            topLeft = Offset(bx, by),
                            size = Size(boxW, boxH),
                            cornerRadius = CornerRadius(boxH * 0.5f, boxH * 0.5f),
                            style = Stroke(width = 1.dp.toPx())
                        )
                        drawText(
                            textLayoutResult = measured,
                            topLeft = Offset(bx + padH, by + padV)
                        )
                    }
                }

                // 2. Marquee Zoom box (S Pen side button + drag in PAN_ZOOM)
                marqueeRect?.let { (a, b) ->
                    val left = minOf(a.x, b.x)
                    val top = minOf(a.y, b.y)
                    val w = abs(b.x - a.x)
                    val h = abs(b.y - a.y)
                    drawRect(color = dvColors.accent.copy(alpha = 0.14f), topLeft = Offset(left, top), size = Size(w, h))
                    drawRect(
                        color = dvColors.accent,
                        topLeft = Offset(left, top),
                        size = Size(w, h),
                        style = Stroke(width = 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f)))
                    )
                }

                // 3. S Pen Hover cursor feedback
                hoverScreenPos?.let { hp ->
                    when (toolMode) {
                        CanvasToolMode.ANNOTATE -> {
                            val minArt = minOf(artSize.width, artSize.height).coerceAtLeast(1).toFloat()
                            val rPx = if (isEraser) {
                                16.dp.toPx()
                            } else {
                                ((activeStrokeNorm * minArt * scale) * 0.5f).coerceAtLeast(3.dp.toPx())
                            }
                            drawCircle(
                                color = if (isEraser) Color(0xFFE5484D) else Color(activeColorArgb).copy(alpha = 0.85f),
                                radius = rPx,
                                center = hp,
                                style = Stroke(width = 1.4.dp.toPx())
                            )
                        }
                        CanvasToolMode.MEASURE -> {
                            val cross = 10.dp.toPx()
                            drawLine(MeasureAmber, Offset(hp.x - cross, hp.y), Offset(hp.x + cross, hp.y), strokeWidth = 1.3.dp.toPx())
                            drawLine(MeasureAmber, Offset(hp.x, hp.y - cross), Offset(hp.x, hp.y + cross), strokeWidth = 1.3.dp.toPx())
                            val nearHandle = pillMeasurePts.any { pt ->
                                val sp = normToScreen(pt) ?: return@any false
                                hypot((sp.x - hp.x).toDouble(), (sp.y - hp.y).toDouble()) <= 24.dp.toPx()
                            }
                            if (nearHandle) {
                                drawCircle(
                                    color = MeasureAmber,
                                    radius = 14.dp.toPx(),
                                    center = hp,
                                    style = Stroke(width = 2.dp.toPx())
                                )
                            }
                        }
                        else -> Unit
                    }
                }

                // 4. Touch 2.5x Magnifying Loupe while dragging Measure handles with finger
                activeTouchLoupePos?.let { tp ->
                    val loupeR = 58.dp.toPx()
                    val flipY = 160.dp.toPx()
                    val offsetDist = 96.dp.toPx()
                    val cx = tp.x.coerceIn(loupeR + 12f, (size.width - loupeR - 12f).coerceAtLeast(loupeR + 12f))
                    val cy = ToolMath.clampLoupeCenterY(
                        pointerY = tp.y,
                        viewportHeight = size.height,
                        loupeRadiusPx = loupeR,
                        flipThresholdPx = flipY,
                        offsetDistPx = offsetDist,
                        marginPx = 12f
                    )
                    val center = Offset(cx, cy)

                    screenToNorm(tp)?.let { norm ->
                        val mapping = ToolMath.computeLoupeMapping(
                            normX = norm.first,
                            normY = norm.second,
                            bitmapWidth = imageBitmap.width,
                            bitmapHeight = imageBitmap.height,
                            artWidthPx = artSize.width.toFloat(),
                            artHeightPx = artSize.height.toFloat(),
                            zoomScale = scale,
                            loupeCenterX = center.x,
                            loupeCenterY = center.y,
                            loupeRadiusPx = loupeR,
                            magnification = 2.5f
                        ) ?: return@let

                        loupeClipPath.reset()
                        loupeClipPath.addOval(Rect(center.x - loupeR, center.y - loupeR, center.x + loupeR, center.y + loupeR))
                        val clipCircle = loupeClipPath
                        drawCircle(color = canvasBgColor, radius = loupeR, center = center)
                        clipPath(clipCircle) {
                            drawImage(
                                image = imageBitmap,
                                srcOffset = IntOffset(mapping.srcLeft, mapping.srcTop),
                                srcSize = IntSize(mapping.srcWidth, mapping.srcHeight),
                                dstOffset = IntOffset(mapping.dstLeft, mapping.dstTop),
                                dstSize = IntSize(mapping.dstWidth, mapping.dstHeight),
                                filterQuality = FilterQuality.Medium
                            )
                        }
                        val chLen = 12.dp.toPx()
                        drawLine(MeasureAmber, Offset(center.x - chLen, center.y), Offset(center.x + chLen, center.y), strokeWidth = 1.5.dp.toPx())
                        drawLine(MeasureAmber, Offset(center.x, center.y - chLen), Offset(center.x, center.y + chLen), strokeWidth = 1.5.dp.toPx())
                        drawCircle(color = MeasureAmber, radius = 3.dp.toPx(), center = center)
                        drawCircle(
                            color = Color(0xCC14161A),
                            radius = loupeR + 1.5.dp.toPx(),
                            center = center,
                            style = Stroke(width = 3.dp.toPx())
                        )
                        drawCircle(
                            color = MeasureAmber,
                            radius = loupeR,
                            center = center,
                            style = Stroke(width = 2.dp.toPx())
                        )
                    }
                }
            }

            // Minimap Navigator when zoomed in (cleared above Samsung Air Command)
            if (scale > 1.35f && viewport.width > 0 && artSize.width > 0) {
                val vpRect = currentViewportNormRect()
                MinimapNavigator(
                    imageBitmap = imageBitmap,
                    viewportBounds = vpRect,
                    onJumpToNorm = { targetNormX, targetNormY ->
                        val dx = (0.5f - targetNormX) * artSize.width * scale
                        val dy = (0.5f - targetNormY) * artSize.height * scale
                        offset = clampOffset(Offset(dx, dy), scale)
                    },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .navigationBarsPadding()
                        .padding(end = 16.dp, bottom = 88.dp)
                )
            }
        }
    }
}

private fun DrawScope.drawAnnotationStrokeOnCanvas(stroke: AnnotationStroke, minDim: Float) {
    val pts = stroke.points
    if (pts.isEmpty() || stroke.isEraser) return
    val isHighlighter = stroke.toolType == AnnotationToolType.HIGHLIGHTER
    val drawColor = Color(stroke.colorArgb).let { if (isHighlighter) it.copy(alpha = 0.34f) else it }
    val baseSw = (stroke.strokeWidthNorm * minDim).coerceAtLeast(1.5f)
    val sw = if (isHighlighter) baseSw * 2.8f else baseSw

    if (pts.size == 1) {
        val p = pts[0]
        drawCircle(
            color = drawColor,
            radius = sw / 2f,
            center = Offset(p.first * size.width, p.second * size.height)
        )
        return
    }

    when (stroke.toolType) {
        AnnotationToolType.LINE -> {
            val p0 = pts.first()
            val p1 = pts.last()
            drawLine(
                color = drawColor,
                start = Offset(p0.first * size.width, p0.second * size.height),
                end = Offset(p1.first * size.width, p1.second * size.height),
                strokeWidth = sw,
                cap = StrokeCap.Round
            )
        }
        AnnotationToolType.ARROW -> {
            val sx = pts.first().first * size.width
            val sy = pts.first().second * size.height
            val ex = pts.last().first * size.width
            val ey = pts.last().second * size.height
            drawLine(
                color = drawColor,
                start = Offset(sx, sy),
                end = Offset(ex, ey),
                strokeWidth = sw,
                cap = StrokeCap.Round
            )
            val segLen = hypot((ex - sx).toDouble(), (ey - sy).toDouble()).toFloat()
            if (segLen > 4f) {
                val angle = atan2((ey - sy).toDouble(), (ex - sx).toDouble())
                val headLen = minOf(segLen * 0.42f, maxOf(sw * 4.2f, minDim * 0.015f))
                val wingRad = Math.toRadians(28.0)
                val x1 = ex - headLen * cos(angle - wingRad).toFloat()
                val y1 = ey - headLen * sin(angle - wingRad).toFloat()
                val x2 = ex - headLen * cos(angle + wingRad).toFloat()
                val y2 = ey - headLen * sin(angle + wingRad).toFloat()
                val headPath = Path().apply {
                    moveTo(x1, y1)
                    lineTo(ex, ey)
                    lineTo(x2, y2)
                }
                drawPath(
                    path = headPath,
                    color = drawColor,
                    style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }
        }
        AnnotationToolType.PEN, AnnotationToolType.HIGHLIGHTER -> {
            val path = Path().apply {
                moveTo(pts[0].first * size.width, pts[0].second * size.height)
                if (pts.size == 2) {
                    lineTo(pts[1].first * size.width, pts[1].second * size.height)
                } else {
                    for (k in 1 until pts.size - 1) {
                        val x1 = pts[k].first * size.width
                        val y1 = pts[k].second * size.height
                        val x2 = pts[k + 1].first * size.width
                        val y2 = pts[k + 1].second * size.height
                        quadraticTo(x1, y1, (x1 + x2) * 0.5f, (y1 + y2) * 0.5f)
                    }
                    val last = pts.last()
                    lineTo(last.first * size.width, last.second * size.height)
                }
            }
            drawPath(
                path = path,
                color = drawColor,
                style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
    }
}

@Composable
private fun CompareBadgesOverlay(
    labelA: String,
    labelB: String
) {
    val colors = LocalDvColors.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(top = 86.dp, start = 20.dp, end = 20.dp)
    ) {
        DvFloatingSurface(
            shape = DvShapes.control,
            elevation = DvElevation.floatPrimary,
            modifier = Modifier.align(Alignment.TopStart)
        ) {
            Text(
                text = labelA,
                color = colors.text,
                style = DvType.label,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }
        DvFloatingSurface(
            shape = DvShapes.control,
            elevation = DvElevation.floatPrimary,
            modifier = Modifier.align(Alignment.TopEnd)
        ) {
            Text(
                text = labelB,
                color = colors.accent,
                style = DvType.label,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }
    }
}

@Composable
private fun MinimapNavigator(
    imageBitmap: ImageBitmap,
    viewportBounds: ViewportBounds,
    onJumpToNorm: (Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalDvColors.current
    val ratio = (imageBitmap.width.toFloat() / imageBitmap.height.toFloat()).coerceIn(0.5f, 2f)
    val boxW = 144.dp
    val boxH = (144f / ratio).dp
    var miniSize by remember { mutableStateOf(IntSize.Zero) }

    DvFloatingSurface(
        shape = DvShapes.control,
        tint = colors.glass,
        elevation = DvElevation.floatPrimary,
        modifier = modifier
            .width(boxW)
            .height(boxH)
            .onSizeChanged { miniSize = it }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val d = awaitFirstDown()
                    d.consume()
                    if (miniSize.width > 0 && miniSize.height > 0) {
                        onJumpToNorm(
                            (d.position.x / miniSize.width).coerceIn(0f, 1f),
                            (d.position.y / miniSize.height).coerceIn(0f, 1f)
                        )
                    }
                    while (true) {
                        val ev = awaitPointerEvent()
                        val ch = ev.changes.firstOrNull() ?: break
                        if (!ch.pressed) break
                        if (miniSize.width > 0 && miniSize.height > 0) {
                            onJumpToNorm(
                                (ch.position.x / miniSize.width).coerceIn(0f, 1f),
                                (ch.position.y / miniSize.height).coerceIn(0f, 1f)
                            )
                        }
                        ch.consume()
                    }
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawImage(
                image = imageBitmap,
                dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
                filterQuality = FilterQuality.Medium
            )
            val l = viewportBounds.normLeft * size.width
            val t = viewportBounds.normTop * size.height
            val r = viewportBounds.normRight * size.width
            val b = viewportBounds.normBottom * size.height
            drawRect(
                color = colors.accent.copy(alpha = 0.22f),
                topLeft = Offset(l, t),
                size = Size((r - l).coerceAtLeast(4f), (b - t).coerceAtLeast(4f))
            )
            drawRect(
                color = colors.accent,
                topLeft = Offset(l, t),
                size = Size((r - l).coerceAtLeast(4f), (b - t).coerceAtLeast(4f)),
                style = Stroke(width = 2.dp.toPx())
            )
        }
    }
}

/**
 * Spec 2.3: Hulpraster — 40dp cells, `#1E325A @ 13%` on light backgrounds, `white @ 12%` on dark backgrounds.
 */
@Composable
private fun StilleGridOverlay(
    isLightBackdrop: Boolean,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val gridColor = if (isLightBackdrop) Color(0x211E325A) else Color(0x1FFFFFFF)
        val cellPx = 40.dp.toPx()
        val strokePx = 1.dp.toPx()

        var x = cellPx
        while (x < size.width) {
            drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = strokePx)
            x += cellPx
        }
        var y = cellPx
        while (y < size.height) {
            drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = strokePx)
            y += cellPx
        }
    }
}

/**
 * Spec 2.3: Randlinialen — subtle edge ticks along top & left borders (`white @ 30%` dark, `#14181F @ 35%` light).
 */
@Composable
private fun StilleRulersOverlay(
    isLightBackdrop: Boolean,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val tickColor = if (isLightBackdrop) Color(0x5914181F) else Color(0x4DFFFFFF)
        val minorStep = 20.dp.toPx()
        val majorLen = 12.dp.toPx()
        val minorLen = 6.dp.toPx()
        val strokePx = 1.dp.toPx()

        var idx = 0
        var x = 0f
        while (x <= size.width) {
            val len = if (idx % 5 == 0) majorLen else minorLen
            drawLine(tickColor, Offset(x, 0f), Offset(x, len), strokeWidth = strokePx)
            x += minorStep
            idx++
        }
        idx = 0
        var y = 0f
        while (y <= size.height) {
            val len = if (idx % 5 == 0) majorLen else minorLen
            drawLine(tickColor, Offset(0f, y), Offset(len, y), strokeWidth = strokePx)
            y += minorStep
            idx++
        }
    }
}

@Composable
private fun TransparencyCheckerboard(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val tile = 12.dp.toPx()
        val base = Color(0xFF3A404C)
        val accent = Color(0xFF2C313B)
        drawRect(color = base, size = size)
        val cols = (size.width / tile).toInt() + 1
        val rows = (size.height / tile).toInt() + 1
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                if ((r + c) % 2 == 0) continue
                drawRect(
                    color = accent,
                    topLeft = Offset(c * tile, r * tile),
                    size = Size(
                        minOf(tile, size.width - c * tile),
                        minOf(tile, size.height - r * tile)
                    )
                )
            }
        }
    }
}
