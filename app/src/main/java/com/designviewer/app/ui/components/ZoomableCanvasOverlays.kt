package com.designviewer.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.designviewer.app.model.AnnotationStroke
import com.designviewer.app.model.AnnotationToolType
import com.designviewer.app.ui.i18n.LocalStrings
import com.designviewer.app.ui.theme.DvElevation
import com.designviewer.app.ui.theme.DvShapes
import com.designviewer.app.ui.theme.DvType
import com.designviewer.app.ui.theme.LocalDvColors
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

internal fun DrawScope.drawAnnotationStrokeOnCanvas(stroke: AnnotationStroke, minDim: Float) {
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
internal fun CompareBadgesOverlay(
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
internal fun MinimapNavigator(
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
internal fun StilleGridOverlay(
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
internal fun StilleRulersOverlay(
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
internal fun TransparencyCheckerboard(modifier: Modifier = Modifier) {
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
