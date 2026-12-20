package com.designviewer.app.ui.viewers

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.FilterCenterFocus
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.UnfoldLess
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.designviewer.app.model.Arch3DCategory
import com.designviewer.app.model.Camera3DPreset
import com.designviewer.app.model.CanvasBackdrop
import com.designviewer.app.model.Lighting3DPreset
import com.designviewer.app.model.Model3DDocument
import com.designviewer.app.model.Model3DGrouping
import com.designviewer.app.model.Model3DRaycast
import com.designviewer.app.model.Model3DViewpoint
import com.designviewer.app.model.Projection3DMode
import com.designviewer.app.model.RaycastHit3D
import com.designviewer.app.model.Render3DMode
import com.designviewer.app.model.Vec3
import com.designviewer.app.ui.components.DvChip
import com.designviewer.app.ui.components.DvFloatingSurface
import com.designviewer.app.ui.components.DvIconButton
import com.designviewer.app.ui.components.DvIconButtonSize
import com.designviewer.app.ui.components.DvSearchField
import com.designviewer.app.ui.components.DvSegmented
import com.designviewer.app.ui.components.DvSlider
import com.designviewer.app.ui.components.DvTextButton
import com.designviewer.app.ui.i18n.LocalStrings
import com.designviewer.app.ui.theme.DvElevation
import com.designviewer.app.ui.theme.DvShapes
import com.designviewer.app.ui.theme.DvSpacing
import com.designviewer.app.ui.theme.DvType
import com.designviewer.app.ui.theme.LocalDvColors
import com.designviewer.app.ui.testing.DvTestTags
import com.designviewer.app.ui.theme.LocalDvMotion
import com.designviewer.app.ui.theme.MeasureAmber
import com.designviewer.app.ui.theme.toColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

private enum class Elements3DFilter {
    ALL,
    VISIBLE,
    HIDDEN
}

private enum class PartVisState {
    VISIBLE,
    PARTIAL,
    HIDDEN
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Model3DViewerPane(
    document: Model3DDocument,
    visiblePartIds: Set<Int>,
    previewBitmap: Bitmap?,
    isSidePanelOpen: Boolean,
    toolRailOnRight: Boolean = false,
    isPresentationMode: Boolean,
    backdrop: CanvasBackdrop,
    showGrid: Boolean,
    isSoloActive: Boolean = false,
    savedViewpoints: List<Model3DViewpoint> = emptyList(),
    onToggleGrid: () -> Unit,
    onTogglePart: (Int) -> Unit,
    onTogglePartGroup: (Set<Int>) -> Unit = { ids -> ids.forEach(onTogglePart) },
    onSoloParts: (Set<Int>) -> Unit = {},
    onClearSolo: () -> Unit = {},
    onSetAllParts: (Boolean) -> Unit,
    onApplyVisibleParts: (Set<Int>) -> Unit = {},
    onSaveViewpoint: (name: String, yawDeg: Float, pitchDeg: Float, distanceFactor: Float, panX: Float, panY: Float) -> Unit = { _, _, _, _, _, _ -> },
    onDeleteViewpoint: (String) -> Unit = {},
    onOpenFileInfo: () -> Unit = {},
    onOpenBridgeSetup: () -> Unit = {},
    onSingleTapCanvas: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = LocalDvColors.current
    val motion = LocalDvMotion.current
    val strings = LocalStrings.current
    val scope = rememberCoroutineScope()

    val cameraState = remember(document) { Model3DCameraState() }
    var renderMode by remember(document) { mutableStateOf(Render3DMode.SHADED) }
    var projectionMode by remember(document) { mutableStateOf(Projection3DMode.PERSPECTIVE) }
    var lightingPreset by remember(document) { mutableStateOf(Lighting3DPreset.STUDIO) }
    var activePreset by remember(document) { mutableStateOf<Camera3DPreset?>(Camera3DPreset.ISO) }
    var resetTrigger by remember(document) { mutableIntStateOf(0) }
    var cameraTarget by remember(document) { mutableStateOf<Camera3DTarget?>(null) }

    // Camera angles mirrored smoothly for ViewCube
    var cubeYaw by remember(document) { mutableFloatStateOf(38f) }
    var cubePitch by remember(document) { mutableFloatStateOf(26f) }

    // Section Plane state (GLES 2.0 clip shader)
    var clipEnabled by remember(document) { mutableStateOf(false) }
    var clipAxis by remember(document) { mutableIntStateOf(1) } // 0=X, 1=Y, 2=Z
    var clipNormalized by remember(document) { mutableFloatStateOf(0.55f) }
    var clipInvert by remember(document) { mutableStateOf(false) }

    // Inspect / 3D Measure state
    var measure3dActive by remember(document) { mutableStateOf(false) }
    var selectedHit by remember(document) { mutableStateOf<RaycastHit3D?>(null) }
    var measurePtA by remember(document) { mutableStateOf<Vec3?>(null) }
    var measurePtB by remember(document) { mutableStateOf<Vec3?>(null) }
    val mvpMatrix = remember { FloatArray(16) }
    var glViewport by remember { mutableStateOf(IntSize.Zero) }
    var matrixRev by remember { mutableIntStateOf(0) }

    // 3-second first-time orbit gesture HUD hint
    var showOrbitHint by remember(document) { mutableStateOf(document.parts.isNotEmpty()) }
    LaunchedEffect(document) {
        if (document.parts.isNotEmpty()) {
            delay(3200L)
            showOrbitHint = false
        }
    }

    val isArchicadPlaceholder = document.parts.isEmpty()
    val safeBottomInsets = Modifier.windowInsetsPadding(
        WindowInsets.navigationBarsIgnoringVisibility.union(WindowInsets.displayCutout)
    )
    val textMeasurer = rememberTextMeasurer()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(backdrop.toColor())
            .testTag(DvTestTags.MODEL3D_PANE)
    ) {
        if (isArchicadPlaceholder) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp)
            ) {
                if (previewBitmap != null) {
                    DvFloatingSurface(
                        shape = DvShapes.panel,
                        elevation = DvElevation.floatPrimary,
                        modifier = Modifier
                            .widthIn(max = 680.dp)
                            .heightIn(max = 380.dp)
                    ) {
                        Image(
                            bitmap = previewBitmap.asImageBitmap(),
                            contentDescription = document.title ?: document.sourceFormatLabel,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .padding(14.dp)
                                .fillMaxWidth()
                        )
                    }
                    Spacer(modifier = Modifier.height(20.dp))
                }
                DvFloatingSurface(
                    shape = DvShapes.panel,
                    elevation = DvElevation.floatPrimary,
                    modifier = Modifier.widthIn(max = 520.dp)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ViewInAr,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(34.dp)
                        )
                        Text(
                            text = strings.archicadPlnTitle,
                            color = colors.text,
                            style = DvType.title,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = strings.archicadPlnHint,
                            color = colors.text2,
                            style = DvType.body,
                            textAlign = TextAlign.Center
                        )
                        Column(
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(DvShapes.card)
                                .background(colors.soft)
                                .padding(12.dp)
                        ) {
                            Text(
                                text = strings.archicadDaeTitle,
                                color = colors.accent,
                                style = DvType.label
                            )
                            Text(
                                text = strings.archicadDaeSteps,
                                color = colors.text2,
                                style = DvType.hint
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            com.designviewer.app.ui.components.DvTextButton(
                                text = strings.bridgeOpenSetupBtn,
                                primary = true,
                                onClick = onOpenBridgeSetup
                            )
                        }
                    }
                }
            }
        } else {
            // Live Interactive OpenGL ES 2.0 VBO 3D Viewport
            Model3DGlSurface(
                document = document,
                cameraState = cameraState,
                visiblePartIds = visiblePartIds,
                renderMode = renderMode,
                projectionMode = projectionMode,
                lightingPreset = lightingPreset,
                showGrid = showGrid,
                backdropColor = backdrop.toColor(),
                resetTrigger = resetTrigger,
                cameraTarget = cameraTarget,
                selectedPartId = selectedHit?.partId,
                clipEnabled = clipEnabled,
                clipAxis = clipAxis,
                clipNormalized = clipNormalized,
                clipInvert = clipInvert,
                suppressSingleTap = measure3dActive,
                onManualOrbitStart = { activePreset = null },
                onCameraChanged = { y, p ->
                    cubeYaw = y
                    cubePitch = p
                    matrixRev++
                },
                onTapRay = { ray ->
                    val spanX = ((document.boundsMax[0] - document.boundsMin[0]) * 0.5f).coerceAtLeast(0.05f)
                    val spanY = ((document.boundsMax[1] - document.boundsMin[1]) * 0.5f).coerceAtLeast(0.05f)
                    val spanZ = ((document.boundsMax[2] - document.boundsMin[2]) * 0.5f).coerceAtLeast(0.05f)
                    val t = (clipNormalized * 2f) - 1f
                    val sign = if (clipInvert) -1f else 1f
                    val (clipNorm, clipOff) = when (clipAxis) {
                        0 -> Vec3(sign, 0f, 0f) to -(sign * t * spanX)
                        2 -> Vec3(0f, 0f, sign) to -(sign * t * spanZ)
                        else -> Vec3(0f, sign, 0f) to -(sign * t * spanY)
                    }
                    scope.launch {
                        val hit = withContext(Dispatchers.Default) {
                            Model3DRaycast.pickMeshPart(
                                ray = ray,
                                document = document,
                                visiblePartIds = visiblePartIds,
                                clipEnabled = clipEnabled,
                                clipNormal = clipNorm,
                                clipOffset = clipOff
                            )
                        }
                        if (measure3dActive) {
                            if (hit != null) {
                                val pt = hit.snappedVertex
                                if (measurePtA == null || (measurePtA != null && measurePtB != null)) {
                                    measurePtA = pt
                                    measurePtB = null
                                } else {
                                    measurePtB = pt
                                }
                            }
                        } else {
                            selectedHit = hit
                        }
                    }
                },
                onSingleTap = onSingleTapCanvas,
                mvpMatrixOut = mvpMatrix,
                viewportOut = { size ->
                    glViewport = size
                    matrixRev++
                },
                modifier = Modifier.fillMaxSize()
            )

            // 3D Measure screen-projected dimension line & ΔZ label overlay
            if (measurePtA != null && glViewport.width > 0 && glViewport.height > 0) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    @Suppress("UNUSED_EXPRESSION")
                    matrixRev
                    fun project(p: Vec3): Offset? {
                        val x = mvpMatrix[0] * p.x + mvpMatrix[4] * p.y + mvpMatrix[8] * p.z + mvpMatrix[12]
                        val y = mvpMatrix[1] * p.x + mvpMatrix[5] * p.y + mvpMatrix[9] * p.z + mvpMatrix[13]
                        val w = mvpMatrix[3] * p.x + mvpMatrix[7] * p.y + mvpMatrix[11] * p.z + mvpMatrix[15]
                        if (w <= 0.001f) return null
                        val sx = ((x / w) * 0.5f + 0.5f) * size.width
                        val sy = (0.5f - (y / w) * 0.5f) * size.height
                        return Offset(sx, sy)
                    }
                    val a = measurePtA
                    val b = measurePtB
                    val sa = a?.let { project(it) }
                    val sb = b?.let { project(it) }
                    if (a != null && b != null && sa != null && sb != null) {
                        drawLine(Color(0xCC14161A), sa, sb, strokeWidth = 5.dp.toPx())
                        drawLine(MeasureAmber, sa, sb, strokeWidth = 2.5.dp.toPx())
                        drawCircle(MeasureAmber, radius = 6.dp.toPx(), center = sa)
                        drawCircle(MeasureAmber, radius = 6.dp.toPx(), center = sb)

                        val res = Model3DRaycast.measureBetween(a, b)
                        val label = String.format(Locale.US, "%.2f m · ΔZ %.2f m", res.totalDistance, res.deltaZ)
                        val measured = textMeasurer.measure(
                            text = label,
                            style = DvType.valueSmall.copy(color = MeasureAmber)
                        )
                        val mid = Offset((sa.x + sb.x) * 0.5f, (sa.y + sb.y) * 0.5f)
                        val boxW = measured.size.width + 20.dp.toPx()
                        val boxH = measured.size.height + 10.dp.toPx()
                        val bx = (mid.x - boxW * 0.5f).coerceIn(12f, (size.width - boxW - 12f).coerceAtLeast(12f))
                        val by = (mid.y - boxH - 12.dp.toPx()).coerceIn(12f, (size.height - boxH - 12f).coerceAtLeast(12f))
                        drawRoundRect(
                            color = Color(0xEB14161A),
                            topLeft = Offset(bx, by),
                            size = Size(boxW, boxH),
                            cornerRadius = CornerRadius(boxH * 0.5f, boxH * 0.5f)
                        )
                        drawText(measured, topLeft = Offset(bx + 10.dp.toPx(), by + 5.dp.toPx()))
                    } else if (sa != null) {
                        drawCircle(Color.White, radius = 7.dp.toPx(), center = sa)
                        drawCircle(MeasureAmber, radius = 5.dp.toPx(), center = sa)
                    }
                }
            }

            // Synced interactive 64dp ViewCube (top-right below ActionPill when panel is closed)
            AnimatedVisibility(
                visible = !isPresentationMode && !isSidePanelOpen,
                enter = fadeIn(motion.enterTween()),
                exit = fadeOut(motion.exitTween()),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(top = 82.dp, end = DvSpacing.edgeMargin)
            ) {
                ViewCubeWidget(
                    yawDeg = cubeYaw,
                    pitchDeg = cubePitch,
                    onSelectPreset = { preset ->
                        activePreset = preset
                        val nextRev = resetTrigger + 1
                        cameraTarget = cameraState.targetForPreset(preset, nextRev)
                        resetTrigger = nextRev
                    }
                )
            }

            // 3-second fading first-time orbit gesture HUD hint
            AnimatedVisibility(
                visible = showOrbitHint && !measure3dActive && !isPresentationMode,
                enter = fadeIn(motion.enterTween()),
                exit = fadeOut(motion.exitTween()),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 82.dp)
            ) {
                DvFloatingSurface(shape = DvShapes.full, elevation = DvElevation.floatPrimary) {
                    Text(
                        text = strings.model3dOrbitHint,
                        color = colors.text2,
                        style = DvType.hintMedium,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }

            // 3D Measure Live HUD Status Pill (prompts tap 1 -> tap 2 -> full readout + Reset/Close)
            AnimatedVisibility(
                visible = measure3dActive && !isPresentationMode,
                enter = fadeIn(motion.enterTween()),
                exit = fadeOut(motion.exitTween()),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 82.dp)
            ) {
                val ptA = measurePtA
                val ptB = measurePtB
                val hudText = when {
                    ptA == null -> strings.measure3dTapTwoHint
                    ptB == null -> strings.measure3dTapSecondHint
                    else -> {
                        val res = Model3DRaycast.measureBetween(ptA, ptB)
                        String.format(Locale.US, "%.2f m  ·  ↔ %.2f m  ·  ΔZ %.2f m", res.totalDistance, res.horizontalDistance, res.deltaZ)
                    }
                }
                DvFloatingSurface(shape = DvShapes.pill, elevation = DvElevation.floatPrimary) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Straighten,
                            contentDescription = null,
                            tint = MeasureAmber,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = hudText,
                            color = if (ptA != null && ptB != null) MeasureAmber else colors.text,
                            style = DvType.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (ptA != null) {
                            DvChip(
                                label = strings.measure3dResetBtn,
                                selected = false,
                                onClick = {
                                    measurePtA = null
                                    measurePtB = null
                                }
                            )
                        }
                        DvIconButton(
                            icon = Icons.Default.Close,
                            contentDescription = strings.close,
                            size = DvIconButtonSize.COMPACT,
                            onClick = {
                                measure3dActive = false
                                measurePtA = null
                                measurePtB = null
                            }
                        )
                    }
                }
            }

            // Inspected 3D Part Floating Card (with Isolate / Show All + Clear)
            val hit = selectedHit
            AnimatedVisibility(
                visible = hit != null && !measure3dActive && !isPresentationMode,
                enter = fadeIn(motion.enterTween()),
                exit = fadeOut(motion.exitTween()),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 82.dp)
            ) {
                if (hit != null) {
                    DvFloatingSurface(shape = DvShapes.pill, elevation = DvElevation.floatPrimary) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "${hit.partName} · %,d Δ".format(hit.triangleCount),
                                color = colors.text,
                                style = DvType.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val isIsolated = visiblePartIds.size == 1 && hit.partId in visiblePartIds
                            Layer3DSoloButton(
                                isSolo = isIsolated,
                                compactIconOnly = false,
                                label = if (isIsolated) strings.showAllPartsBtn else strings.isolateBtn,
                                onClick = {
                                    if (isIsolated) {
                                        if (isSoloActive) onClearSolo() else onSetAllParts(true)
                                    } else {
                                        onSoloParts(setOf(hit.partId))
                                    }
                                }
                            )
                            DvIconButton(
                                icon = Icons.Default.Close,
                                contentDescription = strings.close,
                                size = DvIconButtonSize.COMPACT,
                                onClick = { selectedHit = null }
                            )
                        }
                    }
                }
            }

            // Section Plane Floating Controls Strip (when clipEnabled is active)
            AnimatedVisibility(
                visible = clipEnabled && !isPresentationMode,
                enter = fadeIn(motion.enterTween()),
                exit = fadeOut(motion.exitTween()),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .then(safeBottomInsets)
                    .padding(start = DvSpacing.edgeMargin, end = DvSpacing.edgeMargin, bottom = 100.dp)
            ) {
                DvFloatingSurface(
                    shape = DvShapes.menu,
                    elevation = DvElevation.floatMenu,
                    tint = colors.solid
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                            .widthIn(max = 580.dp)
                    ) {
                        DvSegmented(
                            options = listOf(
                                1 to strings.sectionAxisPlan,
                                2 to strings.sectionAxisFront,
                                0 to strings.sectionAxisSide
                            ),
                            selected = clipAxis,
                            onSelect = { clipAxis = it }
                        )
                        DvChip(
                            label = strings.clipInvert,
                            leadingIcon = Icons.Default.Flip,
                            selected = clipInvert,
                            onClick = { clipInvert = !clipInvert }
                        )
                        DvSlider(
                            value = clipNormalized * 100f,
                            onValueChange = { clipNormalized = (it / 100f).coerceIn(0.02f, 0.98f) },
                            valueRange = 2f..98f,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Floating bottom-center 3D Camera, Shading, Section & 3D Measure Bar
            AnimatedVisibility(
                visible = !isPresentationMode,
                enter = fadeIn(motion.enterTween()),
                exit = fadeOut(motion.exitTween()),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .then(safeBottomInsets)
                    .padding(start = DvSpacing.edgeMargin, end = DvSpacing.edgeMargin, bottom = 28.dp)
            ) {
                DvFloatingSurface(
                    shape = DvShapes.bar,
                    elevation = DvElevation.floatPrimary,
                    modifier = Modifier.height(DvSpacing.barHeight)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxHeight()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp)
                    ) {
                        val presets = listOf(
                            Camera3DPreset.ISO to strings.model3dIso,
                            Camera3DPreset.TOP to strings.model3dTop,
                            Camera3DPreset.FRONT to strings.model3dFront,
                            Camera3DPreset.SIDE to strings.model3dSide
                        )
                        presets.forEach { (preset, label) ->
                            DvChip(
                                label = label,
                                selected = activePreset == preset,
                                onClick = {
                                    activePreset = preset
                                    val nextRev = resetTrigger + 1
                                    cameraTarget = cameraState.targetForPreset(preset, nextRev)
                                    resetTrigger = nextRev
                                }
                            )
                        }

                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(26.dp)
                                .background(colors.hairlineBorder)
                        )

                        DvSegmented(
                            options = listOf(
                                Render3DMode.SHADED to strings.model3dShaded,
                                Render3DMode.CLAY to strings.model3dClay,
                                Render3DMode.WIREFRAME to strings.model3dWire
                            ),
                            selected = renderMode,
                            onSelect = { renderMode = it }
                        )

                        DvSegmented(
                            options = listOf(
                                Projection3DMode.PERSPECTIVE to strings.projectionPerspective,
                                Projection3DMode.ORTHOGRAPHIC to strings.projectionOrtho
                            ),
                            selected = projectionMode,
                            onSelect = { projectionMode = it }
                        )

                        val lightingLabel = when (lightingPreset) {
                            Lighting3DPreset.STUDIO -> strings.lightingStudio
                            Lighting3DPreset.DAYLIGHT -> strings.lightingDaylight
                            Lighting3DPreset.WARM -> strings.lightingWarm
                            Lighting3DPreset.HIGH_CONTRAST -> strings.lightingContrast
                        }
                        DvChip(
                            label = lightingLabel,
                            leadingIcon = Icons.Default.WbSunny,
                            selected = lightingPreset != Lighting3DPreset.STUDIO,
                            onClick = { lightingPreset = lightingPreset.next() }
                        )

                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(26.dp)
                                .background(colors.hairlineBorder)
                        )

                        DvChip(
                            label = strings.sectionPlane,
                            leadingIcon = Icons.Default.ContentCut,
                            selected = clipEnabled,
                            onClick = { clipEnabled = !clipEnabled }
                        )

                        DvChip(
                            label = strings.measure3dBtn,
                            leadingIcon = Icons.Default.Straighten,
                            selected = measure3dActive,
                            onClick = {
                                measure3dActive = !measure3dActive
                                if (!measure3dActive) {
                                    measurePtA = null
                                    measurePtB = null
                                }
                            }
                        )

                        DvIconButton(
                            icon = Icons.Default.GridOn,
                            contentDescription = strings.gridLabel,
                            selected = showGrid,
                            onClick = onToggleGrid
                        )
                    }
                }
            }
        }

        // Floating 3D Elements, Viewpoints & Metadata Panel (responsive bottom-sheet on compact screens)
        val config = LocalConfiguration.current
        val isCompactPanel = config.screenWidthDp < 720
        AnimatedVisibility(
            visible = isSidePanelOpen && !isPresentationMode,
            enter = fadeIn(motion.enterTween()) + slideInHorizontally(motion.crispSpring()) { if (toolRailOnRight) -it / 6 else it / 6 },
            exit = fadeOut(motion.exitTween()) + slideOutHorizontally(motion.exitTween()) { if (toolRailOnRight) -it / 6 else it / 6 },
            modifier = Modifier
                .align(
                    when {
                        isCompactPanel -> Alignment.BottomCenter
                        toolRailOnRight -> Alignment.TopStart
                        else -> Alignment.TopEnd
                    }
                )
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(
                    top = if (isCompactPanel) 12.dp else 84.dp,
                    start = if (isCompactPanel) 12.dp else if (toolRailOnRight) DvSpacing.edgeMargin else 0.dp,
                    end = if (isCompactPanel) 12.dp else if (toolRailOnRight) 0.dp else DvSpacing.edgeMargin,
                    bottom = DvSpacing.edgeMargin
                )
        ) {
            DvFloatingSurface(
                shape = DvShapes.panel,
                elevation = DvElevation.floatPrimary,
                modifier = if (isCompactPanel) {
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = (config.screenHeightDp * 0.48f).dp)
                } else {
                    Modifier
                        .width(360.dp)
                        .heightIn(max = DvSpacing.panelMaxHeight)
                }
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (document.parts.isNotEmpty()) strings.model3dElements else strings.documentLabel,
                                color = colors.text,
                                style = DvType.title
                            )
                            Text(
                                text = "${document.sourceFormatLabel} · ${visiblePartIds.size}/${document.parts.size}",
                                color = colors.text2,
                                style = DvType.hint
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(DvShapes.button)
                                    .border(1.dp, colors.hairlineBorder, DvShapes.button)
                            ) {
                                DvIconButton(
                                    icon = Icons.Outlined.Info,
                                    contentDescription = strings.fileInfoBtn,
                                    size = DvIconButtonSize.COMPACT,
                                    tintOverride = colors.text,
                                    backgroundOverride = colors.solid,
                                    onClick = onOpenFileInfo
                                )
                            }
                            if (!isArchicadPlaceholder) {
                                DvTextButton(
                                    text = strings.saveViewpointBtn,
                                    leadingIcon = Icons.Default.BookmarkAdd,
                                    height = 38.dp,
                                    onClick = {
                                        val idx = savedViewpoints.size + 1
                                        val name = String.format(strings.viewpointDefaultFormat, idx)
                                        onSaveViewpoint(
                                            name,
                                            cameraState.yawDeg,
                                            cameraState.pitchDeg,
                                            cameraState.distanceFactor,
                                            cameraState.panX,
                                            cameraState.panY
                                        )
                                    }
                                )
                            }
                        }
                    }

                    if (savedViewpoints.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = strings.viewpointsLabel,
                                color = colors.text2,
                                style = DvType.hintMedium
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.horizontalScroll(rememberScrollState())
                            ) {
                                savedViewpoints.forEach { vp ->
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .clip(DvShapes.pill)
                                            .background(colors.solid)
                                            .border(1.dp, colors.hairlineBorder, DvShapes.pill)
                                            .clickable(role = Role.Button) {
                                                activePreset = null
                                                val nextRev = resetTrigger + 1
                                                cameraTarget = Camera3DTarget(
                                                    yawDeg = vp.yawDeg,
                                                    pitchDeg = vp.pitchDeg,
                                                    distanceFactor = vp.distanceFactor,
                                                    panX = vp.panX,
                                                    panY = vp.panY,
                                                    revision = nextRev
                                                )
                                                resetTrigger = nextRev
                                                if (vp.visiblePartIds.isNotEmpty()) {
                                                    onApplyVisibleParts(vp.visiblePartIds)
                                                }
                                            }
                                            .padding(start = 12.dp, end = 6.dp, top = 5.dp, bottom = 5.dp)
                                    ) {
                                        Text(
                                            text = vp.name,
                                            color = colors.text,
                                            style = DvType.hintMedium,
                                            maxLines = 1
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .size(22.dp)
                                                .clip(CircleShape)
                                                .clickable(role = Role.Button) { onDeleteViewpoint(vp.id) }
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Close,
                                                contentDescription = strings.deleteBtn,
                                                tint = colors.text2,
                                                modifier = Modifier.size(13.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (document.parts.isEmpty()) {
                        DvTextButton(
                            text = strings.fileInfoBtn,
                            leadingIcon = Icons.Outlined.Info,
                            fillWidth = true,
                            onClick = onOpenFileInfo
                        )
                    }

                    if (document.parts.isNotEmpty()) {
                        val categoryGroups = remember(document) {
                            Model3DGrouping.buildCategoryGroups(document)
                        }
                        var searchQuery by remember(document) { mutableStateOf("") }
                        var partFilter by remember(document) { mutableStateOf(Elements3DFilter.ALL) }
                        var expandedCategories by remember(document) {
                            mutableStateOf(
                                if (document.parts.size <= 14) categoryGroups.map { it.category }.toSet()
                                else emptySet()
                            )
                        }

                        fun categoryLabel(cat: Arch3DCategory): String = when (cat) {
                            Arch3DCategory.WALLS -> strings.cat3dWalls
                            Arch3DCategory.SLABS_FLOORS -> strings.cat3dSlabs
                            Arch3DCategory.ROOFS -> strings.cat3dRoofs
                            Arch3DCategory.WINDOWS_GLASS -> strings.cat3dWindows
                            Arch3DCategory.DOORS -> strings.cat3dDoors
                            Arch3DCategory.STAIRS_RAILINGS -> strings.cat3dStairs
                            Arch3DCategory.STRUCTURE -> strings.cat3dStructure
                            Arch3DCategory.SITE_TERRAIN -> strings.cat3dSite
                            Arch3DCategory.OBJECTS_DETAILS -> strings.cat3dObjects
                        }

                        if (isSoloActive) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .testTag(DvTestTags.MODEL3D_SOLO_BANNER)
                                    .fillMaxWidth()
                                    .clip(DvShapes.control)
                                    .background(colors.accentTint)
                                    .clickable(role = Role.Button) { onClearSolo() }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = strings.soloActiveBadge,
                                    color = colors.accent,
                                    style = DvType.label
                                )
                                Text(
                                    text = strings.clearSelectionBtn,
                                    color = colors.accent,
                                    style = DvType.hintMedium
                                )
                            }
                        }

                        DvSearchField(
                            query = searchQuery,
                            placeholder = strings.searchElementsHint,
                            onQueryChange = { searchQuery = it },
                            inputTag = DvTestTags.MODEL3D_ELEMENTS_SEARCH
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                        ) {
                            DvChip(
                                label = strings.filterAll,
                                selected = partFilter == Elements3DFilter.ALL,
                                onClick = { partFilter = Elements3DFilter.ALL }
                            )
                            DvChip(
                                label = strings.filterVisible,
                                selected = partFilter == Elements3DFilter.VISIBLE,
                                onClick = { partFilter = Elements3DFilter.VISIBLE }
                            )
                            DvChip(
                                label = strings.filterHidden,
                                selected = partFilter == Elements3DFilter.HIDDEN,
                                onClick = { partFilter = Elements3DFilter.HIDDEN }
                            )
                            DvChip(
                                label = strings.showAll,
                                selected = false,
                                onClick = { onSetAllParts(true) },
                                modifier = Modifier.testTag(DvTestTags.MODEL3D_SHOW_ALL)
                            )
                            DvChip(
                                label = strings.hideAll,
                                selected = false,
                                onClick = { onSetAllParts(false) },
                                modifier = Modifier.testTag(DvTestTags.MODEL3D_HIDE_ALL)
                            )
                            if (categoryGroups.size > 1) {
                                val allExpanded = expandedCategories.size == categoryGroups.size
                                DvIconButton(
                                    icon = if (allExpanded) Icons.Default.UnfoldLess else Icons.Default.UnfoldMore,
                                    contentDescription = if (allExpanded) strings.collapseAllBtn else strings.expandAllBtn,
                                    size = DvIconButtonSize.COMPACT,
                                    onClick = {
                                        expandedCategories = if (allExpanded) {
                                            emptySet()
                                        } else {
                                            categoryGroups.map { it.category }.toSet()
                                        }
                                    }
                                )
                            }
                        }

                        val q = searchQuery.trim()
                        val filteredGroups = remember(categoryGroups, q, partFilter, visiblePartIds, strings) {
                            categoryGroups.mapNotNull { grp ->
                                val grpNameMatches = q.isEmpty() || categoryLabel(grp.category).contains(q, ignoreCase = true)
                                val matchingParts = grp.parts.filter { p ->
                                    val visOk = when (partFilter) {
                                        Elements3DFilter.ALL -> true
                                        Elements3DFilter.VISIBLE -> p.id in visiblePartIds
                                        Elements3DFilter.HIDDEN -> p.id !in visiblePartIds
                                    }
                                    val textOk = grpNameMatches || p.name.contains(q, ignoreCase = true)
                                    visOk && textOk
                                }
                                if (matchingParts.isEmpty()) null else grp to matchingParts
                            }
                        }

                        LazyColumn(
                            contentPadding = PaddingValues(vertical = 2.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false)
                        ) {
                            filteredGroups.forEach { (grp, filteredParts) ->
                                val isExpanded = q.isNotEmpty() || grp.category in expandedCategories
                                val visibleCount = grp.partIds.count { it in visiblePartIds }
                                val totalInGrp = grp.parts.size
                                val grpVisState = when {
                                    visibleCount == totalInGrp -> PartVisState.VISIBLE
                                    visibleCount > 0 -> PartVisState.PARTIAL
                                    else -> PartVisState.HIDDEN
                                }
                                val isGrpSolo = isSoloActive && visiblePartIds == grp.partIds

                                item(key = "grp_${grp.category.name}") {
                                    val arrowRot by animateFloatAsState(
                                        targetValue = if (isExpanded) 90f else 0f,
                                        animationSpec = motion.fastTween(),
                                        label = "grpChevron"
                                    )
                                    val grpColor = Color(
                                        red = grp.swatchRgba[0],
                                        green = grp.swatchRgba[1],
                                        blue = grp.swatchRgba[2],
                                        alpha = 1f
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .clip(DvShapes.button)
                                            .background(colors.cardSurface)
                                            .border(
                                                width = 1.dp,
                                                color = if (isGrpSolo) colors.accent else colors.hairlineBorder,
                                                shape = DvShapes.button
                                            )
                                            .clickable(role = Role.Button) {
                                                expandedCategories = if (grp.category in expandedCategories) {
                                                    expandedCategories - grp.category
                                                } else {
                                                    expandedCategories + grp.category
                                                }
                                            }
                                            .padding(horizontal = 8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                            contentDescription = null,
                                            tint = colors.text2,
                                            modifier = Modifier
                                                .size(18.dp)
                                                .rotate(arrowRot)
                                        )
                                        Icon(
                                            imageVector = Icons.Default.Folder,
                                            contentDescription = null,
                                            tint = grpColor,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = categoryLabel(grp.category),
                                            color = if (grpVisState != PartVisState.HIDDEN) colors.text else colors.text2,
                                            style = DvType.bodySemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .clip(DvShapes.control)
                                                .background(
                                                    if (grpVisState == PartVisState.PARTIAL) colors.accentTint else colors.solid
                                                )
                                                .border(
                                                    width = 1.dp,
                                                    color = if (grpVisState == PartVisState.PARTIAL) {
                                                        colors.accent.copy(alpha = 0.45f)
                                                    } else {
                                                        colors.hairlineBorder
                                                    },
                                                    shape = DvShapes.control
                                                )
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                text = "$visibleCount/$totalInGrp",
                                                color = if (grpVisState == PartVisState.PARTIAL) colors.accent else colors.text2,
                                                style = DvType.valueSmall
                                            )
                                        }
                                        Layer3DSoloButton(
                                            isSolo = isGrpSolo,
                                            compactIconOnly = false,
                                            label = strings.solo,
                                            onClick = { onSoloParts(grp.partIds) }
                                        )
                                        Layer3DVisibilityButton(
                                            visState = grpVisState,
                                            contentDescription = categoryLabel(grp.category),
                                            onClick = { onTogglePartGroup(grp.partIds) }
                                        )
                                    }
                                }

                                if (isExpanded) {
                                    items(filteredParts, key = { "part_${it.id}" }) { part ->
                                        val visible = part.id in visiblePartIds
                                        val isSel = selectedHit?.partId == part.id
                                        val isPartSolo = isSoloActive && visiblePartIds == setOf(part.id)
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier
                                                .testTag(DvTestTags.model3dPart(part.id))
                                                .fillMaxWidth()
                                                .padding(start = 14.dp, top = 2.dp)
                                                .height(42.dp)
                                                .clip(DvShapes.button)
                                                .background(
                                                    when {
                                                        isPartSolo || isSel -> colors.accentTint
                                                        else -> colors.cardSurface.copy(alpha = 0.48f)
                                                    }
                                                )
                                                .border(
                                                    width = 1.dp,
                                                    color = if (isPartSolo || isSel) colors.accent.copy(alpha = 0.55f) else colors.hairlineBorder,
                                                    shape = DvShapes.button
                                                )
                                                .clickable(role = Role.Button) { onTogglePart(part.id) }
                                                .padding(horizontal = 8.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(10.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        Color(
                                                            red = part.colorRgba[0],
                                                            green = part.colorRgba[1],
                                                            blue = part.colorRgba[2],
                                                            alpha = 1f
                                                        )
                                                    )
                                                    .border(1.dp, colors.text3.copy(alpha = 0.5f), CircleShape)
                                            )
                                            Text(
                                                text = part.name,
                                                color = if (visible) colors.text else colors.text3,
                                                style = DvType.body,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Layer3DSoloButton(
                                                isSolo = isPartSolo,
                                                compactIconOnly = true,
                                                label = "${strings.solo} ${part.name}",
                                                onClick = { onSoloParts(setOf(part.id)) }
                                            )
                                            Layer3DVisibilityButton(
                                                visState = if (visible) PartVisState.VISIBLE else PartVisState.HIDDEN,
                                                contentDescription = part.name,
                                                onClick = { onTogglePart(part.id) }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Text(
                            text = strings.model3dOrbitHint,
                            color = colors.text3,
                            style = DvType.hint
                        )
                    }
                }
            }
        }
    }
}

/**
 * Compact 64dp interactive 3D orientation cube mirroring the live GL camera yaw & pitch.
 * Tap cycles ISO -> TOP -> FRONT -> SIDE cleanly.
 */
@Composable
private fun ViewCubeWidget(
    yawDeg: Float,
    pitchDeg: Float,
    onSelectPreset: (Camera3DPreset) -> Unit
) {
    val colors = LocalDvColors.current
    var cycleIdx by remember { mutableIntStateOf(0) }
    DvFloatingSurface(
        shape = DvShapes.card,
        elevation = DvElevation.floatPrimary,
        modifier = Modifier
            .size(64.dp)
            .clip(DvShapes.card)
            .clickable(role = Role.Button) {
                val order = listOf(
                    Camera3DPreset.TOP,
                    Camera3DPreset.FRONT,
                    Camera3DPreset.SIDE,
                    Camera3DPreset.ISO
                )
                onSelectPreset(order[cycleIdx % order.size])
                cycleIdx++
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(10.dp)) {
            val yaw = Math.toRadians((-yawDeg).toDouble())
            val pitch = Math.toRadians(pitchDeg.toDouble())
            val cy = cos(yaw).toFloat(); val sy = sin(yaw).toFloat()
            val cp = cos(pitch).toFloat(); val sp = sin(pitch).toFloat()
            val cxScreen = size.width * 0.5f
            val cyScreen = size.height * 0.5f
            val scale = size.minDimension * 0.34f

            fun proj(vx: Float, vy: Float, vz: Float): Offset {
                val rx = vx * cy - vz * sy
                val rz0 = vx * sy + vz * cy
                val ry = vy * cp - rz0 * sp
                return Offset(cxScreen + rx * scale, cyScreen - ry * scale)
            }

            val corners = listOf(
                proj(-1f, -1f, -1f), proj(1f, -1f, -1f),
                proj(1f, 1f, -1f), proj(-1f, 1f, -1f),
                proj(-1f, -1f, 1f), proj(1f, -1f, 1f),
                proj(1f, 1f, 1f), proj(-1f, 1f, 1f)
            )
            val edges = listOf(
                0 to 1, 1 to 2, 2 to 3, 3 to 0,
                4 to 5, 5 to 6, 6 to 7, 7 to 4,
                0 to 4, 1 to 5, 2 to 6, 3 to 7
            )
            edges.forEach { (a, b) ->
                val isTopEdge = a in listOf(2, 3, 6, 7) && b in listOf(2, 3, 6, 7)
                drawLine(
                    color = if (isTopEdge) colors.accent else colors.text2,
                    start = corners[a],
                    end = corners[b],
                    strokeWidth = if (isTopEdge) 2.dp.toPx() else 1.4.dp.toPx()
                )
            }
        }
    }
}

@Composable
private fun Layer3DSoloButton(
    isSolo: Boolean,
    compactIconOnly: Boolean,
    label: String,
    onClick: () -> Unit
) {
    val colors = LocalDvColors.current
    val bgColor = if (isSolo) colors.accent else colors.solid
    val fgColor = if (isSolo) colors.onAccent else colors.accent
    val borderColor = if (isSolo) {
        colors.accent
    } else {
        colors.accent.copy(alpha = if (colors.isDark) 0.55f else 0.45f)
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = Modifier
            .height(30.dp)
            .clip(DvShapes.control)
            .background(bgColor)
            .border(1.dp, borderColor, DvShapes.control)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = if (compactIconOnly) 7.dp else 9.dp)
    ) {
        Icon(
            imageVector = Icons.Default.FilterCenterFocus,
            contentDescription = label,
            tint = fgColor,
            modifier = Modifier.size(14.dp)
        )
        if (!compactIconOnly) {
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                color = fgColor,
                style = DvType.label,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun Layer3DVisibilityButton(
    visState: PartVisState,
    contentDescription: String,
    onClick: () -> Unit
) {
    val colors = LocalDvColors.current
    val bgColor = when (visState) {
        PartVisState.VISIBLE -> colors.solid
        PartVisState.PARTIAL -> colors.accentTint
        PartVisState.HIDDEN -> colors.homeBg
    }
    val fgColor = when (visState) {
        PartVisState.VISIBLE -> colors.text
        PartVisState.PARTIAL -> colors.accent
        PartVisState.HIDDEN -> colors.warnText
    }
    val borderColor = when (visState) {
        PartVisState.VISIBLE -> if (colors.isDark) Color.White.copy(alpha = 0.24f) else Color(0x3614181F)
        PartVisState.PARTIAL -> colors.accent.copy(alpha = 0.65f)
        PartVisState.HIDDEN -> colors.warnText.copy(alpha = 0.50f)
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(32.dp)
            .clip(DvShapes.control)
            .background(bgColor)
            .border(1.dp, borderColor, DvShapes.control)
            .clickable(role = Role.Button, onClick = onClick)
    ) {
        Icon(
            imageVector = if (visState == PartVisState.HIDDEN) Icons.Default.VisibilityOff else Icons.Default.Visibility,
            contentDescription = contentDescription,
            tint = fgColor,
            modifier = Modifier.size(17.dp)
        )
    }
}
