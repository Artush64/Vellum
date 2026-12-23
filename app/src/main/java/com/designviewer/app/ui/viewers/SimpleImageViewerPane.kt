package com.designviewer.app.ui.viewers

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.designviewer.app.model.AnnotationStroke
import com.designviewer.app.model.AnnotationToolType
import com.designviewer.app.model.AppLanguage
import com.designviewer.app.model.CanvasBackdrop
import com.designviewer.app.model.CanvasToolMode
import com.designviewer.app.model.ColorSample
import com.designviewer.app.model.DetectedScaleBar
import com.designviewer.app.model.LoadedDesignDocument
import com.designviewer.app.model.MeasureLine
import com.designviewer.app.model.MeasureMode
import com.designviewer.app.model.MeasureUnit
import com.designviewer.app.model.ReviewIssuePin
import com.designviewer.app.model.ScaleCalibration
import com.designviewer.app.ui.components.CanvasReviewOverlay
import com.designviewer.app.ui.components.DvFloatingSurface
import com.designviewer.app.ui.components.ZoomableCanvas
import com.designviewer.app.ui.i18n.LocalStrings
import com.designviewer.app.ui.theme.DvElevation
import com.designviewer.app.ui.theme.DvShapes
import com.designviewer.app.ui.theme.DvSpacing
import com.designviewer.app.ui.theme.DvType
import com.designviewer.app.ui.theme.LocalDvColors
import com.designviewer.app.ui.theme.LocalDvMotion

@Composable
fun SimpleImageViewerPane(
    document: LoadedDesignDocument,
    renderedBitmap: Bitmap?,
    zoomScale: Float,
    zoomResetCounter: Int,
    isSidePanelOpen: Boolean,
    backdrop: CanvasBackdrop,
    showGrid: Boolean,
    showRulers: Boolean = false,
    toolMode: CanvasToolMode,
    palmRejection: Boolean,
    annotations: List<AnnotationStroke>,
    showAnnotations: Boolean,
    activeColorArgb: Int,
    activeStrokeNorm: Float,
    activeAnnotationTool: AnnotationToolType = AnnotationToolType.PEN,
    isEraser: Boolean,
    measureMode: MeasureMode = MeasureMode.LINE,
    measureLine: MeasureLine?,
    measurePoints: List<Pair<Float, Float>> = emptyList(),
    measureUnit: MeasureUnit = MeasureUnit.M,
    language: AppLanguage = AppLanguage.NL,
    calibration: ScaleCalibration?,
    detectedScaleBar: DetectedScaleBar? = null,
    compareBeforeBitmap: Bitmap?,
    compareSplit: Float = 0.5f,
    reviewOverlay: CanvasReviewOverlay = CanvasReviewOverlay(),
    sampledColor: ColorSample? = null,
    sampledPointNorm: Pair<Float, Float>? = null,
    onZoomScaleChanged: (Float) -> Unit,
    onAddAnnotationStroke: (AnnotationStroke) -> Unit,
    onEraseAt: (Float, Float, Float) -> Unit = { _, _, _ -> },
    onUpdateMeasureLine: (MeasureLine) -> Unit,
    onAddMeasurePoint: (Pair<Float, Float>) -> Unit = {},
    onMoveMeasurePoint: (Int, Pair<Float, Float>) -> Unit = { _, _ -> },
    onAddTakeoffMarker: (Float, Float) -> Unit = { _, _ -> },
    onTapOrPlacePin: (Float, Float, ReviewIssuePin?) -> Unit = { _, _, _ -> },
    onEyedropperSample: (Float, Float) -> Unit,
    onCompareSplitChanged: (Float) -> Unit = {},
    onSingleTapCanvas: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = LocalDvColors.current
    val motion = LocalDvMotion.current
    val strings = LocalStrings.current
    val imageBitmap = remember(renderedBitmap) { renderedBitmap?.asImageBitmap() }
    val beforeImageBitmap = remember(compareBeforeBitmap) { compareBeforeBitmap?.asImageBitmap() }

    Box(modifier = modifier.fillMaxSize()) {
        ZoomableCanvas(
            imageBitmap = imageBitmap,
            contentDescription = document.fileName,
            zoomScale = zoomScale,
            zoomResetCounter = zoomResetCounter,
            showCheckerboard = document is LoadedDesignDocument.Svg,
            backdrop = backdrop,
            showGrid = showGrid,
            showRulers = showRulers,
            toolMode = toolMode,
            palmRejection = palmRejection,
            annotations = annotations,
            showAnnotations = showAnnotations,
            activeColorArgb = activeColorArgb,
            activeStrokeNorm = activeStrokeNorm,
            activeAnnotationTool = activeAnnotationTool,
            isEraser = isEraser,
            measureMode = measureMode,
            measureLine = measureLine,
            measurePoints = measurePoints,
            measureUnit = measureUnit,
            language = language,
            calibration = calibration,
            detectedScaleBar = detectedScaleBar,
            compareBeforeBitmap = beforeImageBitmap,
            compareSplit = compareSplit,
            reviewOverlay = reviewOverlay,
            sampledColor = sampledColor,
            sampledPointNorm = sampledPointNorm,
            onZoomScaleChanged = onZoomScaleChanged,
            onAddAnnotationStroke = onAddAnnotationStroke,
            onEraseAt = onEraseAt,
            onUpdateMeasureLine = onUpdateMeasureLine,
            onAddMeasurePoint = onAddMeasurePoint,
            onMoveMeasurePoint = onMoveMeasurePoint,
            onAddTakeoffMarker = onAddTakeoffMarker,
            onTapOrPlacePin = onTapOrPlacePin,
            onEyedropperSample = onEyedropperSample,
            onCompareSplitChanged = onCompareSplitChanged,
            onSingleTapCanvas = onSingleTapCanvas,
            modifier = Modifier.fillMaxSize()
        )

        // Borderless Floating Right Info Card (Stille Studio)
        AnimatedVisibility(
            visible = isSidePanelOpen,
            enter = fadeIn(motion.enterTween()) + slideInHorizontally(motion.crispSpring()) { it / 6 },
            exit = fadeOut(motion.exitTween()) + slideOutHorizontally(motion.exitTween()) { it / 6 },
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(top = 84.dp, end = DvSpacing.edgeMargin, bottom = DvSpacing.edgeMargin)
        ) {
            DvFloatingSurface(
                shape = DvShapes.panel,
                elevation = DvElevation.floatPrimary,
                modifier = Modifier
                    .width(DvSpacing.panelWidth)
                    .heightIn(max = DvSpacing.panelMaxHeight)
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp)
                ) {
                    Column {
                        Text(
                            text = strings.documentLabel,
                            color = colors.text,
                            style = DvType.title
                        )
                        Text(
                            text = document.fileName,
                            color = colors.text3,
                            style = DvType.hint,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    StilleInfoSection {
                        when (document) {
                            is LoadedDesignDocument.Svg -> {
                                val svg = document.document
                                svg.title?.let { StilleKeyValueRow(strings.titleLabel, it) }
                                StilleKeyValueRow(strings.dimensionsLabel, "${svg.width.toInt()} × ${svg.height.toInt()} px")
                                StilleKeyValueRow(strings.exportFormat, "SVG Vector")
                            }
                            is LoadedDesignDocument.Tiff -> {
                                val tiff = document.document
                                StilleKeyValueRow(strings.dimensionsLabel, "${tiff.width} × ${tiff.height} px")
                                StilleKeyValueRow(strings.sizeLabel, "%.1f KB".format(tiff.rawBytes.size / 1024.0))
                                StilleKeyValueRow(strings.exportFormat, "TIFF (${tiff.compressionLabel})")
                            }
                            is LoadedDesignDocument.Jpeg -> {
                                val jpg = document.document
                                StilleKeyValueRow(strings.dimensionsLabel, "${jpg.uprightWidth} × ${jpg.uprightHeight} px")
                                StilleKeyValueRow(strings.sizeLabel, "%.1f KB".format(jpg.fileSizeBytes / 1024.0))
                                StilleKeyValueRow(strings.exportFormat, "JPEG")
                            }
                            else -> Unit
                        }
                    }
                }
            }
        }
    }
}
