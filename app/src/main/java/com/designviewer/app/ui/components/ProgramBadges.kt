package com.designviewer.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.designviewer.app.R
import com.designviewer.app.model.DesignFormat
import com.designviewer.app.ui.theme.LocalDvColors
import com.designviewer.app.ui.theme.formatBadgeColor

fun formatFromName(formatName: String): DesignFormat {
    return when (formatName.trim().uppercase()) {
        "PSD" -> DesignFormat.PSD
        "AI" -> DesignFormat.AI
        "PDF" -> DesignFormat.PDF
        "INDD" -> DesignFormat.INDD
        "IDML" -> DesignFormat.IDML
        "SVG" -> DesignFormat.SVG
        "TIFF", "TIF" -> DesignFormat.TIFF
        "JPG", "JPEG" -> DesignFormat.JPEG
        "3D", "OBJ", "STL", "GLB", "DAE", "PLN", "PLA", "ARCHICAD" -> DesignFormat.ARCHICAD_3D
        else -> DesignFormat.PDF
    }
}

fun shortFormatCode(format: DesignFormat): String = when (format) {
    DesignFormat.AI -> "AI"
    DesignFormat.PDF -> "PDF"
    DesignFormat.PSD -> "PSD"
    DesignFormat.INDD -> "INDD"
    DesignFormat.IDML -> "IDML"
    DesignFormat.SVG -> "SVG"
    DesignFormat.TIFF -> "TIF"
    DesignFormat.JPEG -> "JPG"
    DesignFormat.ARCHICAD_3D -> "3D"
}

@Composable
fun ProgramLogoBadge(
    formatName: String,
    size: Dp = 44.dp,
    modifier: Modifier = Modifier
) {
    ProgramLogoBadge(
        format = formatFromName(formatName),
        size = size,
        modifier = modifier
    )
}

/**
 * Custom original vector file-format icon (trademark-safe, resolution-independent):
 * Folded-corner studio document sheet + format-specific vector glyph + colored extension band.
 */
@Composable
fun ProgramLogoBadge(
    format: DesignFormat,
    size: Dp = 48.dp,
    muted: Boolean = false,
    modifier: Modifier = Modifier
) {
    val colors = LocalDvColors.current
    val rawAccent = formatBadgeColor(format)
    val accent = if (muted) {
        if (colors.isDark) Color(0x52C8D0DC) else Color(0x4F4A5568)
    } else {
        rawAccent
    }
    val label = shortFormatCode(format)
    val sheetBg = if (muted) {
        if (colors.isDark) Color(0xFF20232B) else Color(0xFFE3E7EE)
    } else {
        if (colors.isDark) Color(0xFF262A33) else Color(0xFFFFFFFF)
    }
    val sheetBorder = if (muted) {
        if (colors.isDark) Color(0x1EFFFFFF) else Color(0x1C14181F)
    } else {
        if (colors.isDark) rawAccent.copy(alpha = 0.42f) else rawAccent.copy(alpha = 0.36f)
    }
    val foldFill = if (muted) {
        if (colors.isDark) Color(0xFF2B2F39) else Color(0xFFD7DCE6)
    } else {
        if (colors.isDark) Color(0xFF343A46) else Color(0xFFE7EBF2)
    }
    val showRibbonText = size >= 34.dp && !muted

    val sheetW = size * 0.84f
    val sheetH = size

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.size(width = sheetW, height = sheetH)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = this.size.width
            val h = this.size.height
            val r = w * 0.14f
            val fold = w * 0.27f
            val strokeW = (w * 0.032f).coerceIn(1.dp.toPx(), 2.dp.toPx())

            // Document sheet path with dog-ear top-right fold
            val docPath = Path().apply {
                moveTo(r, 0f)
                lineTo(w - fold, 0f)
                lineTo(w, fold)
                lineTo(w, h - r)
                quadraticTo(w, h, w - r, h)
                lineTo(r, h)
                quadraticTo(0f, h, 0f, h - r)
                lineTo(0f, r)
                quadraticTo(0f, 0f, r, 0f)
                close()
            }

            // Subtle sheet fill + gentle accent top glow
            drawPath(docPath, color = sheetBg)
            if (!muted) {
                drawPath(
                    docPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(accent.copy(alpha = if (colors.isDark) 0.14f else 0.08f), Color.Transparent),
                        startY = 0f,
                        endY = h * 0.58f
                    )
                )
            }

            // Bottom extension ribbon (subtle in muted mode, vibrant in normal mode)
            val ribbonH = if (showRibbonText) h * 0.30f else h * 0.18f
            val ribbonTop = h - ribbonH
            if (!muted) {
                val ribbonPath = Path().apply {
                    moveTo(0f, ribbonTop)
                    lineTo(w, ribbonTop)
                    lineTo(w, h - r)
                    quadraticTo(w, h, w - r, h)
                    lineTo(r, h)
                    quadraticTo(0f, h, 0f, h - r)
                    close()
                }
                drawPath(ribbonPath, color = accent)
            }

            // Dog-ear folded corner triangle
            val foldPath = Path().apply {
                moveTo(w - fold, 0f)
                lineTo(w - fold, fold - r * 0.35f)
                quadraticTo(w - fold, fold, w - fold + r * 0.35f, fold)
                lineTo(w, fold)
                close()
            }
            drawPath(foldPath, color = foldFill)

            // Crisp hairline outline
            drawPath(
                path = docPath,
                color = sheetBorder,
                style = Stroke(width = strokeW, join = StrokeJoin.Round)
            )

            // Format-specific crisp vector emblem in the upper sheet area
            val glyphSize = w * 0.48f
            val gx = (w - glyphSize) * 0.5f
            val gy = (ribbonTop - glyphSize) * 0.56f
            drawFormatEmblem(
                format = format,
                topLeft = Offset(gx, gy),
                boxSize = glyphSize,
                tint = accent
            )
        }

        if (showRibbonText) {
            val fontRatio = when {
                label.length <= 2 -> 0.24f
                label.length == 3 -> 0.20f
                else -> 0.17f
            }
            Text(
                text = label,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = (size.value * fontRatio).sp,
                letterSpacing = 0.3.sp,
                maxLines = 1,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = size * 0.045f)
            )
        }
    }
}

/**
 * Compact standalone vector glyph for format filter pills and card badges (14dp–18dp).
 */
@Composable
fun FormatMiniIcon(
    format: DesignFormat,
    tint: Color,
    size: Dp = 15.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        drawFormatEmblem(
            format = format,
            topLeft = Offset.Zero,
            boxSize = this.size.minDimension,
            tint = tint
        )
    }
}

private fun DrawScope.drawFormatEmblem(
    format: DesignFormat,
    topLeft: Offset,
    boxSize: Float,
    tint: Color
) {
    val x = topLeft.x
    val y = topLeft.y
    val s = boxSize
    val strokeW = (s * 0.105f).coerceAtLeast(1.2.dp.toPx())
    val stroke = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round)

    when (format) {
        DesignFormat.AI -> {
            // Vector pen nib + anchor node
            val nib = Path().apply {
                moveTo(x + s * 0.50f, y + s * 0.08f)
                lineTo(x + s * 0.84f, y + s * 0.52f)
                lineTo(x + s * 0.67f, y + s * 0.86f)
                lineTo(x + s * 0.33f, y + s * 0.86f)
                lineTo(x + s * 0.16f, y + s * 0.52f)
                close()
            }
            drawPath(nib, color = tint, style = stroke)
            drawLine(
                color = tint,
                start = Offset(x + s * 0.50f, y + s * 0.08f),
                end = Offset(x + s * 0.50f, y + s * 0.48f),
                strokeWidth = strokeW,
                cap = StrokeCap.Round
            )
            drawCircle(
                color = tint,
                radius = s * 0.085f,
                center = Offset(x + s * 0.50f, y + s * 0.54f)
            )
        }

        DesignFormat.PSD -> {
            // 3 stacked isometric layers
            val topLayer = Path().apply {
                moveTo(x + s * 0.50f, y + s * 0.10f)
                lineTo(x + s * 0.92f, y + s * 0.32f)
                lineTo(x + s * 0.50f, y + s * 0.54f)
                lineTo(x + s * 0.08f, y + s * 0.32f)
                close()
            }
            drawPath(topLayer, color = tint.copy(alpha = 0.24f))
            drawPath(topLayer, color = tint, style = stroke)

            val midLayer = Path().apply {
                moveTo(x + s * 0.12f, y + s * 0.54f)
                lineTo(x + s * 0.50f, y + s * 0.74f)
                lineTo(x + s * 0.88f, y + s * 0.54f)
            }
            drawPath(midLayer, color = tint, style = stroke)

            val botLayer = Path().apply {
                moveTo(x + s * 0.12f, y + s * 0.74f)
                lineTo(x + s * 0.50f, y + s * 0.94f)
                lineTo(x + s * 0.88f, y + s * 0.74f)
            }
            drawPath(botLayer, color = tint, style = stroke)
        }

        DesignFormat.INDD -> {
            // Editorial 2-column magazine layout grid
            drawRoundRect(
                color = tint,
                topLeft = Offset(x + s * 0.08f, y + s * 0.12f),
                size = Size(s * 0.84f, s * 0.76f),
                cornerRadius = CornerRadius(s * 0.12f),
                style = stroke
            )
            // Left image block
            drawRoundRect(
                color = tint.copy(alpha = 0.32f),
                topLeft = Offset(x + s * 0.19f, y + s * 0.24f),
                size = Size(s * 0.26f, s * 0.52f),
                cornerRadius = CornerRadius(s * 0.05f)
            )
            // Right column text lines
            drawLine(tint, Offset(x + s * 0.55f, y + s * 0.30f), Offset(x + s * 0.80f, y + s * 0.30f), strokeW, StrokeCap.Round)
            drawLine(tint, Offset(x + s * 0.55f, y + s * 0.50f), Offset(x + s * 0.80f, y + s * 0.50f), strokeW, StrokeCap.Round)
            drawLine(tint, Offset(x + s * 0.55f, y + s * 0.70f), Offset(x + s * 0.72f, y + s * 0.70f), strokeW, StrokeCap.Round)
        }

        DesignFormat.IDML -> {
            // Open two-page editorial spread
            val spread = Path().apply {
                moveTo(x + s * 0.50f, y + s * 0.22f)
                lineTo(x + s * 0.50f, y + s * 0.84f)
            }
            drawRoundRect(
                color = tint,
                topLeft = Offset(x + s * 0.08f, y + s * 0.18f),
                size = Size(s * 0.84f, s * 0.66f),
                cornerRadius = CornerRadius(s * 0.10f),
                style = stroke
            )
            drawPath(spread, color = tint, style = stroke)
            drawLine(tint, Offset(x + s * 0.18f, y + s * 0.38f), Offset(x + s * 0.40f, y + s * 0.38f), strokeW, StrokeCap.Round)
            drawLine(tint, Offset(x + s * 0.18f, y + s * 0.58f), Offset(x + s * 0.38f, y + s * 0.58f), strokeW, StrokeCap.Round)
            drawLine(tint, Offset(x + s * 0.60f, y + s * 0.38f), Offset(x + s * 0.82f, y + s * 0.38f), strokeW, StrokeCap.Round)
            drawLine(tint, Offset(x + s * 0.60f, y + s * 0.58f), Offset(x + s * 0.78f, y + s * 0.58f), strokeW, StrokeCap.Round)
        }

        DesignFormat.PDF -> {
            // Clean structured PDF lines + accent seal bar
            drawRoundRect(
                color = tint.copy(alpha = 0.28f),
                topLeft = Offset(x + s * 0.14f, y + s * 0.14f),
                size = Size(s * 0.42f, s * 0.20f),
                cornerRadius = CornerRadius(s * 0.06f)
            )
            drawLine(tint, Offset(x + s * 0.14f, y + s * 0.52f), Offset(x + s * 0.86f, y + s * 0.52f), strokeW, StrokeCap.Round)
            drawLine(tint, Offset(x + s * 0.14f, y + s * 0.72f), Offset(x + s * 0.86f, y + s * 0.72f), strokeW, StrokeCap.Round)
            drawLine(tint, Offset(x + s * 0.14f, y + s * 0.90f), Offset(x + s * 0.58f, y + s * 0.90f), strokeW, StrokeCap.Round)
        }

        DesignFormat.SVG -> {
            // Smooth Bézier S-curve with tangent handles & nodes
            val curve = Path().apply {
                moveTo(x + s * 0.16f, y + s * 0.80f)
                cubicTo(
                    x + s * 0.16f, y + s * 0.22f,
                    x + s * 0.84f, y + s * 0.78f,
                    x + s * 0.84f, y + s * 0.20f
                )
            }
            drawPath(curve, color = tint, style = stroke)
            // Control handle line
            drawLine(
                color = tint.copy(alpha = 0.55f),
                start = Offset(x + s * 0.16f, y + s * 0.24f),
                end = Offset(x + s * 0.84f, y + s * 0.20f),
                strokeWidth = strokeW * 0.75f,
                cap = StrokeCap.Round
            )
            val nodeR = s * 0.09f
            drawCircle(tint, radius = nodeR, center = Offset(x + s * 0.16f, y + s * 0.80f))
            drawCircle(tint, radius = nodeR, center = Offset(x + s * 0.84f, y + s * 0.20f))
            drawCircle(tint, radius = nodeR * 0.75f, center = Offset(x + s * 0.16f, y + s * 0.24f), style = stroke)
        }

        DesignFormat.TIFF, DesignFormat.JPEG -> {
            // Framed raster image mountain + sun
            drawRoundRect(
                color = tint,
                topLeft = Offset(x + s * 0.08f, y + s * 0.14f),
                size = Size(s * 0.84f, s * 0.72f),
                cornerRadius = CornerRadius(s * 0.12f),
                style = stroke
            )
            drawCircle(
                color = tint,
                radius = s * 0.085f,
                center = Offset(x + s * 0.30f, y + s * 0.36f)
            )
            val mountain = Path().apply {
                moveTo(x + s * 0.16f, y + s * 0.76f)
                lineTo(x + s * 0.44f, y + s * 0.52f)
                lineTo(x + s * 0.58f, y + s * 0.64f)
                lineTo(x + s * 0.74f, y + s * 0.44f)
                lineTo(x + s * 0.86f, y + s * 0.76f)
                close()
            }
            drawPath(mountain, color = tint.copy(alpha = 0.35f))
            drawPath(mountain, color = tint, style = stroke)
        }

        DesignFormat.ARCHICAD_3D -> {
            // Isometric 3D architectural wireframe/shaded cube
            val topFace = Path().apply {
                moveTo(x + s * 0.50f, y + s * 0.10f)
                lineTo(x + s * 0.88f, y + s * 0.30f)
                lineTo(x + s * 0.50f, y + s * 0.50f)
                lineTo(x + s * 0.12f, y + s * 0.30f)
                close()
            }
            drawPath(topFace, color = tint.copy(alpha = 0.25f))
            drawPath(topFace, color = tint, style = stroke)

            val outerHex = Path().apply {
                moveTo(x + s * 0.12f, y + s * 0.30f)
                lineTo(x + s * 0.12f, y + s * 0.72f)
                lineTo(x + s * 0.50f, y + s * 0.92f)
                lineTo(x + s * 0.88f, y + s * 0.72f)
                lineTo(x + s * 0.88f, y + s * 0.30f)
            }
            drawPath(outerHex, color = tint, style = stroke)
            drawLine(tint, Offset(x + s * 0.50f, y + s * 0.50f), Offset(x + s * 0.50f, y + s * 0.92f), strokeW, StrokeCap.Round)
        }
    }
}

/**
 * Vellum architectural brand mark rendered from the unified studio icon artwork.
 */
@Composable
fun DesignViewerLogoMark(
    size: Dp = 72.dp,
    modifier: Modifier = Modifier
) {
    val radius = size * 0.24f
    Image(
        painter = painterResource(id = R.drawable.vellum_brand_mark),
        contentDescription = "Vellum",
        contentScale = ContentScale.Crop,
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(radius))
    )
}

@Composable
fun rememberAnimatedPressScale(
    interactionSource: MutableInteractionSource,
    enabled: Boolean = true
): Float {
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (enabled && isPressed) 0.98f else 1f,
        animationSpec = tween(120),
        label = "pressScale"
    )
    return scale
}
