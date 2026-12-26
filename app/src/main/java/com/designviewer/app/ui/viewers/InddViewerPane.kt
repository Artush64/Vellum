package com.designviewer.app.ui.viewers

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.designviewer.app.model.AnnotationStroke
import com.designviewer.app.model.AnnotationToolType
import com.designviewer.app.model.AppLanguage
import com.designviewer.app.model.CanvasBackdrop
import com.designviewer.app.model.CanvasToolMode
import com.designviewer.app.model.ColorSample
import com.designviewer.app.model.DetectedScaleBar
import com.designviewer.app.model.InddDocument
import com.designviewer.app.model.MeasureLine
import com.designviewer.app.model.MeasureMode
import com.designviewer.app.model.MeasureUnit
import com.designviewer.app.model.ReviewIssuePin
import com.designviewer.app.model.ScaleCalibration
import com.designviewer.app.ui.components.CanvasReviewOverlay
import com.designviewer.app.ui.components.DvFloatingSurface
import com.designviewer.app.ui.components.DvSegmented
import com.designviewer.app.ui.components.DvTextButton
import com.designviewer.app.ui.components.ZoomableCanvas
import com.designviewer.app.ui.i18n.LocalStrings
import com.designviewer.app.ui.motion.blurredPageSlide
import com.designviewer.app.ui.theme.DvElevation
import com.designviewer.app.ui.theme.DvShapes
import com.designviewer.app.ui.theme.DvSpacing
import com.designviewer.app.ui.theme.DvType
import com.designviewer.app.ui.theme.LocalDvColors
import com.designviewer.app.ui.theme.LocalDvMotion

private enum class InddInspectorTab {
    OVERVIEW,
    SWATCHES,
    FONTS,
    LINKS
}

@Composable
fun InddViewerPane(
    document: InddDocument,
    previewBitmap: Bitmap?,
    currentPageIndex: Int = 0,
    onSelectPage: (Int) -> Unit = {},
    onCopyInfoToast: (String) -> Unit = {},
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
    val clipboard = LocalClipboardManager.current
    val imageBitmap = remember(previewBitmap) { previewBitmap?.asImageBitmap() }
    val beforeImageBitmap = remember(compareBeforeBitmap) { compareBeforeBitmap?.asImageBitmap() }
    var showRawXmp by remember { mutableStateOf(false) }
    var activeTab by remember { mutableStateOf(InddInspectorTab.OVERVIEW) }

    Box(modifier = modifier.fillMaxSize()) {
        ZoomableCanvas(
            imageBitmap = imageBitmap,
            contentDescription = "InDesign Preview",
            zoomScale = zoomScale,
            zoomResetCounter = zoomResetCounter,
            showCheckerboard = false,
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
            modifier = Modifier
                .fillMaxSize()
                .blurredPageSlide(pageKey = currentPageIndex),
            emptyPlaceholder = {
                DvFloatingSurface(
                    shape = DvShapes.panel,
                    elevation = DvElevation.floatMenu,
                    modifier = Modifier.padding(32.dp)
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = strings.noPreviewInFile,
                            color = colors.text,
                            style = DvType.title
                        )
                        Text(
                            text = strings.inddVectorTipBody,
                            color = colors.text2,
                            style = DvType.body
                        )
                    }
                }
            }
        )

        // Redesigned Tabbed Floating InDesign Studio Inspector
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
            val meta = document.metadata
            val swatchesCount = meta.swatchDetails.size.coerceAtLeast(meta.swatches.size)
            val fontsCount = meta.fontDetails.size.coerceAtLeast(meta.fonts.size)
            val linksCount = meta.linkedAssets.size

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
                        .padding(16.dp)
                ) {
                    // Header
                    Column {
                        Text(
                            text = meta.title ?: strings.documentLabel,
                            color = colors.text,
                            style = DvType.title,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = meta.creatorTool ?: "Adobe InDesign",
                            color = colors.text3,
                            style = DvType.hint
                        )
                    }

                    // Multi-page preview switcher (when file embeds multiple XMP page previews)
                    if (document.pagePreviews.size > 1) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            itemsIndexed(document.pagePreviews) { idx, preview ->
                                val selected = idx == currentPageIndex
                                Surface(
                                    color = if (selected) colors.accentTint else colors.soft,
                                    shape = DvShapes.control,
                                    border = BorderStroke(
                                        1.dp,
                                        if (selected) colors.accent else colors.hairlineBorder
                                    ),
                                    modifier = Modifier
                                        .clip(DvShapes.control)
                                        .clickable { onSelectPage(idx) }
                                ) {
                                    Text(
                                        text = "${strings.pageWord} ${preview.pageNumber}",
                                        color = if (selected) colors.accent else colors.text2,
                                        style = DvType.label,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }

                    // 4 Inspector Tabs (concise labels so all 4 fit cleanly inside 344dp)
                    DvSegmented(
                        options = listOf(
                            InddInspectorTab.OVERVIEW to strings.inddOverviewTab,
                            InddInspectorTab.SWATCHES to if (swatchesCount > 0) "${strings.inddSwatchesTab} ($swatchesCount)" else strings.inddSwatchesTab,
                            InddInspectorTab.FONTS to if (fontsCount > 0) "${strings.inddFontsTab} ($fontsCount)" else strings.inddFontsTab,
                            InddInspectorTab.LINKS to if (linksCount > 0) "${strings.inddLinksTab} ($linksCount)" else strings.inddLinksTab
                        ),
                        selected = activeTab,
                        onSelect = { activeTab = it },
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Scrollable Tab Content
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState())
                    ) {
                        when (activeTab) {
                            InddInspectorTab.OVERVIEW -> {
                                StilleInfoSection {
                                    StilleKeyValueRow(strings.pagesLabel, meta.pageCount?.toString() ?: "—")
                                    val pageSize = if (meta.pageWidth != null && meta.pageHeight != null) {
                                        "${meta.pageWidth} × ${meta.pageHeight} ${meta.pageUnit ?: ""}".trim()
                                    } else {
                                        "—"
                                    }
                                    StilleKeyValueRow(strings.pageSizeLabel, pageSize)
                                    StilleKeyValueRow(strings.createdLabel, prettyDate(meta.createDate))
                                    StilleKeyValueRow(strings.modifiedLabel, prettyDate(meta.modifyDate))
                                }

                                StilleInfoSection {
                                    val activePrev = document.pagePreviews.getOrNull(currentPageIndex)
                                    val w = activePrev?.width ?: document.previewWidth
                                    val h = activePrev?.height ?: document.previewHeight
                                    val ch = activePrev?.colorChannels
                                    val colorSpace = when (ch) {
                                        1 -> "Gray"
                                        3 -> "RGB"
                                        4 -> "CMYK"
                                        else -> ""
                                    }
                                    StilleKeyValueRow(
                                        strings.previewPictureLabel,
                                        if (w != null && h != null) {
                                            listOf("${w} × ${h} px", colorSpace).filter { it.isNotBlank() }.joinToString(" · ")
                                        } else {
                                            "—"
                                        }
                                    )
                                    StilleKeyValueRow(strings.sizeLabel, "%.1f KB".format(document.fileSizeBytes / 1024.0))
                                }

                                // Tailored InDesign preview scope guidance
                                val embeddedCount = document.pagePreviews.size.coerceAtLeast(if (previewBitmap != null) 1 else 0)
                                val reportedPages = meta.pageCount
                                val (tipTitle, tipBody) = when {
                                    reportedPages != null && embeddedCount >= reportedPages && embeddedCount > 1 ->
                                        strings.inddFullPreviewTitle to String.format(strings.inddFullPreviewBody, embeddedCount)
                                    reportedPages != null && reportedPages > embeddedCount && embeddedCount > 0 ->
                                        strings.inddVectorTipTitle to String.format(strings.inddPartialPreviewBody, embeddedCount, reportedPages)
                                    else ->
                                        strings.inddVectorTipTitle to strings.inddVectorTipBody
                                }
                                Row(
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(DvShapes.card)
                                        .background(colors.accentTint.copy(alpha = 0.55f))
                                        .padding(12.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Info,
                                        contentDescription = null,
                                        tint = colors.accent,
                                        modifier = Modifier
                                            .padding(top = 2.dp)
                                            .size(16.dp)
                                    )
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = tipTitle,
                                            color = colors.text,
                                            style = DvType.label
                                        )
                                        Text(
                                            text = tipBody,
                                            color = colors.text2,
                                            style = DvType.hint
                                        )
                                    }
                                }

                                if (!meta.rawXmpXml.isNullOrBlank()) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(DvShapes.card)
                                            .background(colors.soft)
                                            .clickable { showRawXmp = !showRawXmp }
                                            .padding(12.dp)
                                    ) {
                                        Text(
                                            text = if (showRawXmp) "Hide XMP XML" else "Show XMP XML",
                                            color = colors.accent,
                                            style = DvType.label
                                        )
                                        if (showRawXmp) {
                                            Spacer(modifier = Modifier.height(8.dp))
                                            Text(
                                                text = meta.rawXmpXml.take(1800),
                                                color = colors.text2,
                                                style = DvType.hint
                                            )
                                        }
                                    }
                                }
                            }

                            InddInspectorTab.SWATCHES -> {
                                val list = if (meta.swatchDetails.isNotEmpty()) {
                                    meta.swatchDetails
                                } else {
                                    meta.swatches.map {
                                        com.designviewer.app.model.InddSwatch(it, "Swatch", null, it)
                                    }
                                }
                                if (list.isEmpty()) {
                                    EmptyTabState(icon = Icons.Default.Palette, message = strings.inddNoSwatches)
                                } else {
                                    list.forEach { sw ->
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(DvShapes.control)
                                                .background(colors.soft)
                                                .clickable {
                                                    clipboard.setText(AnnotatedString("${sw.name}: ${sw.summary}"))
                                                    onCopyInfoToast(strings.copiedLabel)
                                                }
                                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(26.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        sw.colorArgb?.let { Color(it) } ?: colors.accentTint
                                                    )
                                                    .border(1.dp, colors.hairlineBorder, CircleShape)
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = sw.name,
                                                    color = colors.text,
                                                    style = DvType.label,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = sw.summary,
                                                    color = colors.text3,
                                                    style = DvType.valueSmall,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Icon(
                                                imageVector = Icons.Default.ContentCopy,
                                                contentDescription = strings.copy,
                                                tint = colors.text3,
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            InddInspectorTab.FONTS -> {
                                val list = if (meta.fontDetails.isNotEmpty()) {
                                    meta.fontDetails
                                } else {
                                    meta.fonts.map { com.designviewer.app.model.InddFontInfo(it) }
                                }
                                if (list.isEmpty()) {
                                    EmptyTabState(icon = Icons.Default.TextFields, message = strings.inddNoFonts)
                                } else {
                                    DvTextButton(
                                        text = strings.inddCopyAllFonts,
                                        leadingIcon = Icons.Default.ContentCopy,
                                        fillWidth = true,
                                        onClick = {
                                            clipboard.setText(AnnotatedString(list.joinToString("\n") { it.name }))
                                            onCopyInfoToast(strings.copiedLabel)
                                        }
                                    )
                                    list.forEach { fn ->
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(DvShapes.control)
                                                .background(colors.soft)
                                                .clickable {
                                                    clipboard.setText(AnnotatedString(fn.name))
                                                    onCopyInfoToast(strings.copiedLabel)
                                                }
                                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = fn.family ?: fn.name,
                                                    color = colors.text,
                                                    style = DvType.label,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                val sub = listOfNotNull(fn.style, fn.type)
                                                    .filter { it.isNotBlank() }
                                                    .joinToString(" · ")
                                                    .ifBlank { fn.name }
                                                Text(
                                                    text = sub,
                                                    color = colors.text3,
                                                    style = DvType.hint,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Icon(
                                                imageVector = Icons.Default.ContentCopy,
                                                contentDescription = strings.copy,
                                                tint = colors.text3,
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            InddInspectorTab.LINKS -> {
                                if (meta.linkedAssets.isEmpty()) {
                                    EmptyTabState(icon = Icons.Default.Link, message = strings.inddNoLinks)
                                } else {
                                    meta.linkedAssets.forEach { asset ->
                                        val fileName = asset.substringAfterLast('/').substringAfterLast('\\')
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(DvShapes.control)
                                                .background(colors.soft)
                                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Link,
                                                contentDescription = null,
                                                tint = colors.accent,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = fileName,
                                                    color = colors.text,
                                                    style = DvType.label,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                if (fileName != asset) {
                                                    Text(
                                                        text = asset,
                                                        color = colors.text3,
                                                        style = DvType.hint,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyTabState(icon: ImageVector, message: String) {
    val colors = LocalDvColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(DvShapes.card)
            .background(colors.soft)
            .padding(14.dp)
    ) {
        Icon(icon, contentDescription = null, tint = colors.text3, modifier = Modifier.size(18.dp))
        Text(text = message, color = colors.text2, style = DvType.hint)
    }
}

@Composable
internal fun StilleInfoSection(content: @Composable () -> Unit) {
    val colors = LocalDvColors.current
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(DvShapes.card)
            .background(colors.soft)
            .padding(14.dp)
    ) {
        content()
    }
}

@Composable
internal fun StilleKeyValueRow(label: String, value: String) {
    val colors = LocalDvColors.current
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = label,
            color = colors.text3,
            style = DvType.hint,
            modifier = Modifier.padding(end = 12.dp)
        )
        Text(
            text = value,
            color = colors.text,
            style = DvType.label,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun prettyDate(raw: String?): String {
    if (raw.isNullOrBlank()) return "—"
    return raw.substringBefore('T').ifBlank { raw }
}
