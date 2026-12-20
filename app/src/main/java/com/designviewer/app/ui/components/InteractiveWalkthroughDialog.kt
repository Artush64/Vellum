package com.designviewer.app.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.designviewer.app.ui.i18n.LocalStrings
import com.designviewer.app.ui.theme.DvShapes
import com.designviewer.app.ui.theme.DvType
import com.designviewer.app.ui.theme.LocalDvColors
import com.designviewer.app.ui.theme.MeasureAmber
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

private data class WalkthroughSceneSpec(
    val shortTag: String,
    val title: String,
    val caption: String,
    val stepIndex: Int
)

/**
 * Interactive video-style walkthrough dialog featuring animated 16:9 UI vector scenes
 * and a live moving pointer cursor + tap-ripple feedback showing all Vellum tools & settings.
 */
@Composable
fun InteractiveWalkthroughDialog(
    onDismiss: () -> Unit
) {
    val colors = LocalDvColors.current
    val strings = LocalStrings.current
    val textMeasurer = rememberTextMeasurer()

    val scenes = remember(strings) {
        listOf(
            WalkthroughSceneSpec("1 · Home", strings.wt1Title, strings.wt1Body, 0),
            WalkthroughSceneSpec("2 · Wi-Fi 3D", strings.wt2Title, strings.wt2Body, 1),
            WalkthroughSceneSpec("3 · 3D Cut", strings.wt3Title, strings.wt3Body, 2),
            WalkthroughSceneSpec("4 · S Pen", strings.wt4Title, strings.wt4Body, 3),
            WalkthroughSceneSpec("5 · Layers", strings.wt5Title, strings.wt5Body, 4),
            WalkthroughSceneSpec("6 · Settings", strings.wt6Title, strings.wt6Body, 5)
        )
    }

    var currentScene by remember { mutableIntStateOf(0) }
    var isPlaying by remember { mutableStateOf(true) }
    var progress by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(isPlaying, currentScene) {
        if (!isPlaying) return@LaunchedEffect
        val stepMs = 16L
        val durationMs = 6400f
        while (isPlaying) {
            delay(stepMs)
            val next = progress + (stepMs / durationMs)
            if (next >= 1f) {
                progress = 0f
                currentScene = (currentScene + 1) % scenes.size
            } else {
                progress = next
            }
        }
    }

    val active = scenes[currentScene]

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        DvAnimatedDialogSurface(
            modifier = Modifier
                .padding(24.dp)
                .widthIn(min = 380.dp, max = 760.dp)
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(22.dp)
            ) {
                // Header
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = strings.walkthroughTitle, color = colors.text, style = DvType.title)
                        Text(text = strings.walkthroughSubtitle, color = colors.text2, style = DvType.hint)
                    }
                    DvIconButton(
                        icon = Icons.Default.Close,
                        contentDescription = strings.close,
                        size = DvIconButtonSize.COMPACT,
                        onClick = onDismiss
                    )
                }

                // 6-Segment Story Progress Bar
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    scenes.forEachIndexed { idx, _ ->
                        val frac = when {
                            idx < currentScene -> 1f
                            idx == currentScene -> progress
                            else -> 0f
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(colors.hairlineBorder)
                                .clickable {
                                    currentScene = idx
                                    progress = 0f
                                }
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(frac.coerceIn(0f, 1f))
                                    .height(4.dp)
                                    .clip(CircleShape)
                                    .background(colors.accent)
                            )
                        }
                    }
                }

                // 16:9 Animated Vector Video Stage with Moving Pointer & Tap Ripples
                val isDarkStage = colors.isDark
                val accentCol = colors.accent
                val bgStage = if (isDarkStage) Color(0xFF0E1117) else Color(0xFFEEF1F7)
                val panelCol = if (isDarkStage) Color(0xFF1A1F29) else Color.White
                val cardCol = if (isDarkStage) Color(0xFF232936) else Color(0xFFF6F8FC)
                val inkCol = if (isDarkStage) Color(0xFFEAECEF) else Color(0xFF171A21)
                val mutedCol = if (isDarkStage) Color(0xFF8A94A6) else Color(0xFF5D677A)

                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(DvShapes.card)
                        .background(bgStage)
                        .border(BorderStroke(1.dp, colors.hairlineBorder), DvShapes.card)
                ) {
                    val t = progress
                    when (currentScene) {
                        0 -> drawScene1LibraryAndBatch(
                            t, panelCol, cardCol, accentCol, inkCol, mutedCol, textMeasurer
                        )
                        1 -> drawScene2WifiLive3D(
                            t, panelCol, cardCol, accentCol, inkCol, mutedCol, textMeasurer
                        )
                        2 -> drawScene3PresetsAndSectionCut(
                            t, panelCol, cardCol, accentCol, inkCol, mutedCol, textMeasurer
                        )
                        3 -> drawScene4SPenAndMeasure(
                            t, panelCol, cardCol, accentCol, inkCol, mutedCol, textMeasurer
                        )
                        4 -> drawScene5LayersAndVersions(
                            t, panelCol, cardCol, accentCol, inkCol, mutedCol, textMeasurer
                        )
                        else -> drawScene6ProfilesAndBackup(
                            t, panelCol, cardCol, accentCol, inkCol, mutedCol, textMeasurer
                        )
                    }
                }

                // Chapter Selector Pills
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    scenes.forEachIndexed { idx, spec ->
                        DvChip(
                            label = spec.shortTag,
                            selected = currentScene == idx,
                            onClick = {
                                currentScene = idx
                                progress = 0f
                            }
                        )
                    }
                }

                // Active Scene Narrative & Playback Controls
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(DvShapes.card)
                        .background(colors.soft)
                        .padding(14.dp)
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.weight(1f).padding(end = 12.dp)
                    ) {
                        Text(text = active.title, color = colors.text, style = DvType.bodySemiBold)
                        Text(text = active.caption, color = colors.text2, style = DvType.hint)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        DvIconButton(
                            icon = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = "Previous",
                            size = DvIconButtonSize.COMPACT,
                            onClick = {
                                currentScene = (currentScene - 1 + scenes.size) % scenes.size
                                progress = 0f
                            }
                        )
                        DvIconButton(
                            icon = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            selected = isPlaying,
                            size = DvIconButtonSize.COMPACT,
                            onClick = { isPlaying = !isPlaying }
                        )
                        DvIconButton(
                            icon = Icons.Default.Replay,
                            contentDescription = "Replay",
                            size = DvIconButtonSize.COMPACT,
                            onClick = {
                                progress = 0f
                                isPlaying = true
                            }
                        )
                        DvIconButton(
                            icon = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "Next",
                            size = DvIconButtonSize.COMPACT,
                            onClick = {
                                currentScene = (currentScene + 1) % scenes.size
                                progress = 0f
                            }
                        )
                    }
                }
            }
        }
    }
}

// ---- Timeline & Pointer Cursor Helpers ----

private fun easeInOut(u: Float): Float {
    val c = u.coerceIn(0f, 1f)
    return c * c * (3f - 2f * c)
}

private fun segT(t: Float, start: Float, end: Float): Float =
    easeInOut((t - start) / max(0.001f, end - start))

private fun lerpOffset(a: Offset, b: Offset, u: Float): Offset =
    Offset(a.x + (b.x - a.x) * u, a.y + (b.y - a.y) * u)

private fun DrawScope.drawPointerAndClick(
    pos: Offset,
    clickFlash: Float,
    accent: Color
) {
    if (clickFlash > 0f) {
        val ringR = 12.dp.toPx() + (1f - clickFlash) * 18.dp.toPx()
        drawCircle(
            color = accent.copy(alpha = clickFlash * 0.72f),
            radius = ringR,
            center = pos,
            style = Stroke(width = 2.5.dp.toPx())
        )
    }
    // Clean arrow pointer with drop shadow
    val sc = (size.minDimension / 320f).coerceIn(0.75f, 1.4f)
    val ptr = Path().apply {
        moveTo(pos.x, pos.y)
        lineTo(pos.x + 15f * sc, pos.y + 11f * sc)
        lineTo(pos.x + 8.5f * sc, pos.y + 12f * sc)
        lineTo(pos.x + 12f * sc, pos.y + 19.5f * sc)
        lineTo(pos.x + 8.5f * sc, pos.y + 21f * sc)
        lineTo(pos.x + 5f * sc, pos.y + 13.5f * sc)
        lineTo(pos.x, pos.y + 18f * sc)
        close()
    }
    drawPath(ptr, Color.Black.copy(alpha = 0.45f), style = Stroke(width = 4f * sc, join = StrokeJoin.Round))
    drawPath(ptr, Color.White)
    drawPath(ptr, Color(0xFF141820), style = Stroke(width = 1.4f * sc, join = StrokeJoin.Round))
}

private fun DrawScope.drawTagText(
    measurer: TextMeasurer,
    text: String,
    topLeft: Offset,
    color: Color,
    spSize: Float = 10f
) {
    val layout = measurer.measure(
        text = text,
        style = TextStyle(color = color, fontSize = spSize.sp, fontWeight = FontWeight.SemiBold)
    )
    drawText(layout, topLeft = topLeft)
}

// Scene 1: Offline Library -> Format Chip -> Batch Export PDF
private fun DrawScope.drawScene1LibraryAndBatch(
    t: Float,
    panel: Color,
    card: Color,
    accent: Color,
    ink: Color,
    muted: Color,
    tm: TextMeasurer
) {
    val w = size.width; val h = size.height
    // Left sidebar + main grid
    drawRoundRect(panel, Offset(w * 0.04f, h * 0.07f), Size(w * 0.19f, h * 0.86f), CornerRadius(12f))
    val chipStart = Offset(w * 0.27f, h * 0.14f)
    val batchBtn = Offset(w * 0.84f, h * 0.14f)
    val selectedChip = t > 0.28f
    drawRoundRect(
        if (selectedChip) accent else card,
        chipStart,
        Size(w * 0.11f, h * 0.10f),
        CornerRadius(20f)
    )
    drawTagText(tm, "INDD", Offset(chipStart.x + w * 0.03f, chipStart.y + h * 0.028f), if (selectedChip) Color.Black else ink)

    val batchActive = t > 0.65f
    drawRoundRect(
        if (batchActive) accent else panel,
        Offset(w * 0.72f, h * 0.14f),
        Size(w * 0.22f, h * 0.10f),
        CornerRadius(10f)
    )
    drawTagText(tm, "Batch Export", Offset(w * 0.75f, h * 0.168f), if (batchActive) Color.Black else accent)

    // 3 Document cards
    val cards = listOf(0.27f, 0.50f, 0.73f)
    cards.forEachIndexed { idx, cx ->
        drawRoundRect(card, Offset(w * cx, h * 0.30f), Size(w * 0.20f, h * 0.55f), CornerRadius(12f))
        drawRoundRect(
            if (idx == 0 || selectedChip) Color(0xFFE93D66).copy(alpha = 0.22f) else accent.copy(alpha = 0.18f),
            Offset(w * cx + w * 0.015f, h * 0.33f),
            Size(w * 0.17f, h * 0.34f),
            CornerRadius(8f)
        )
        drawTagText(tm, "Layout_0${idx + 1}.indd", Offset(w * cx + w * 0.02f, h * 0.72f), ink, 9f)
        if (batchActive) {
            drawCircle(accent, radius = 8.dp.toPx(), center = Offset(w * cx + w * 0.17f, h * 0.36f))
        }
    }

    val p0 = Offset(w * 0.12f, h * 0.55f)
    val pChip = Offset(chipStart.x + w * 0.055f, chipStart.y + h * 0.05f)
    val pBatch = Offset(batchBtn.x, batchBtn.y + h * 0.05f)
    val cursor = when {
        t < 0.32f -> lerpOffset(p0, pChip, segT(t, 0.05f, 0.26f))
        else -> lerpOffset(pChip, pBatch, segT(t, 0.38f, 0.62f))
    }
    val flash = when {
        t in 0.26f..0.42f -> 1f - (t - 0.26f) / 0.16f
        t in 0.62f..0.82f -> 1f - (t - 0.62f) / 0.20f
        else -> 0f
    }
    drawPointerAndClick(cursor, flash, accent)
}

// Scene 2: Wi-Fi Discovery -> Tap PC -> Pull Live 3D
private fun DrawScope.drawScene2WifiLive3D(
    t: Float,
    panel: Color,
    card: Color,
    accent: Color,
    ink: Color,
    muted: Color,
    tm: TextMeasurer
) {
    val w = size.width; val h = size.height
    // Laptop badge Left
    drawRoundRect(panel, Offset(w * 0.06f, h * 0.25f), Size(w * 0.24f, h * 0.45f), CornerRadius(14f))
    drawTagText(tm, "Archicad + Bridge", Offset(w * 0.09f, h * 0.32f), accent)
    drawTagText(tm, "Wi-Fi Auto-Discovery", Offset(w * 0.09f, h * 0.54f), muted, 9f)

    // Animated Wi-Fi signal waves
    val waveCenter = Offset(w * 0.35f, h * 0.47f)
    for (ring in 1..3) {
        val phase = ((t * 2.5f + ring * 0.33f) % 1f)
        drawArc(
            color = accent.copy(alpha = (1f - phase) * 0.7f),
            startAngle = -38f,
            sweepAngle = 76f,
            useCenter = false,
            topLeft = Offset(waveCenter.x - phase * 38f, waveCenter.y - phase * 38f),
            size = Size(phase * 76f, phase * 76f),
            style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
        )
    }

    // Tablet Dialog Right
    drawRoundRect(panel, Offset(w * 0.44f, h * 0.12f), Size(w * 0.50f, h * 0.76f), CornerRadius(16f))
    val pcSelected = t > 0.34f
    drawRoundRect(
        if (pcSelected) accent.copy(alpha = 0.24f) else card,
        Offset(w * 0.48f, h * 0.22f),
        Size(w * 0.42f, h * 0.18f),
        CornerRadius(10f)
    )
    drawTagText(tm, "Detected PC · Live 19723", Offset(w * 0.50f, h * 0.27f), ink)

    val pulled = t > 0.65f
    drawRoundRect(
        if (pulled) Color(0xFF2FB67C) else accent,
        Offset(w * 0.48f, h * 0.46f),
        Size(w * 0.42f, h * 0.16f),
        CornerRadius(12f)
    )
    drawTagText(tm, if (pulled) "3D Opened & Saved Offline" else "Pull Live 3D", Offset(w * 0.53f, h * 0.51f), Color.Black)

    val pPc = Offset(w * 0.69f, h * 0.31f)
    val pPull = Offset(w * 0.69f, h * 0.54f)
    val cursor = when {
        t < 0.38f -> lerpOffset(Offset(w * 0.50f, h * 0.75f), pPc, segT(t, 0.06f, 0.30f))
        else -> lerpOffset(pPc, pPull, segT(t, 0.38f, 0.62f))
    }
    val flash = when {
        t in 0.30f..0.44f -> 1f - (t - 0.30f) / 0.14f
        t in 0.62f..0.82f -> 1f - (t - 0.62f) / 0.20f
        else -> 0f
    }
    drawPointerAndClick(cursor, flash, accent)
}

// Scene 3: 3D View Presets + Interactive Section Cut
private fun DrawScope.drawScene3PresetsAndSectionCut(
    t: Float,
    panel: Color,
    card: Color,
    accent: Color,
    ink: Color,
    muted: Color,
    tm: TextMeasurer
) {
    val w = size.width; val h = size.height
    // Spinning/snapping isometric building wireframe + solid prism
    val snapYaw = if (t < 0.35f) 0.65f else if (t < 0.68f) 0.15f else 0.75f
    val cx = w * 0.50f; val cy = h * 0.42f
    val r = min(w, h) * 0.22f
    val cutFrac = if (t < 0.40f) 1f else (1f - 0.45f * segT(t, 0.42f, 0.85f))

    val boxH = r * 1.15f * cutFrac
    val dx = r * cos(snapYaw)
    val dy = r * 0.38f * sin(snapYaw)
    val basePts = listOf(
        Offset(cx, cy + r * 0.42f),
        Offset(cx + dx, cy + r * 0.42f - dy),
        Offset(cx, cy + r * 0.42f - dy * 2f),
        Offset(cx - dx, cy + r * 0.42f - dy)
    )
    val topPts = basePts.map { Offset(it.x, it.y - boxH) }

    val prism = Path().apply {
        moveTo(basePts[0].x, basePts[0].y); lineTo(basePts[1].x, basePts[1].y)
        lineTo(topPts[1].x, topPts[1].y); lineTo(topPts[0].x, topPts[0].y); close()
    }
    drawPath(prism, accent.copy(alpha = 0.28f))
    val leftWall = Path().apply {
        moveTo(basePts[0].x, basePts[0].y); lineTo(basePts[3].x, basePts[3].y)
        lineTo(topPts[3].x, topPts[3].y); lineTo(topPts[0].x, topPts[0].y); close()
    }
    drawPath(leftWall, ink.copy(alpha = 0.16f))
    val roofCap = Path().apply {
        moveTo(topPts[0].x, topPts[0].y); lineTo(topPts[1].x, topPts[1].y)
        lineTo(topPts[2].x, topPts[2].y); lineTo(topPts[3].x, topPts[3].y); close()
    }
    drawPath(roofCap, if (cutFrac < 0.98f) MeasureAmber.copy(alpha = 0.45f) else accent.copy(alpha = 0.45f))
    drawPath(roofCap, accent, style = Stroke(width = 2.dp.toPx()))

    // Floating Preset & Section Slider bar
    drawRoundRect(panel, Offset(w * 0.18f, h * 0.76f), Size(w * 0.64f, h * 0.14f), CornerRadius(24f))
    drawRoundRect(if (t in 0.25f..0.55f) accent else card, Offset(w * 0.21f, h * 0.785f), Size(w * 0.12f, h * 0.09f), CornerRadius(14f))
    drawTagText(tm, "Top", Offset(w * 0.245f, h * 0.805f), if (t in 0.25f..0.55f) Color.Black else ink, 9f)
    drawRoundRect(if (t > 0.55f) accent else card, Offset(w * 0.35f, h * 0.785f), Size(w * 0.12f, h * 0.09f), CornerRadius(14f))
    drawTagText(tm, "Iso", Offset(w * 0.39f, h * 0.805f), if (t > 0.55f) Color.Black else ink, 9f)

    // Slider track
    val sx0 = w * 0.52f; val sx1 = w * 0.78f; val sy = h * 0.83f
    drawLine(muted, Offset(sx0, sy), Offset(sx1, sy), strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
    val knobX = sx0 + (sx1 - sx0) * (1f - segT(t, 0.42f, 0.85f) * 0.65f)
    drawCircle(accent, radius = 6.dp.toPx(), center = Offset(knobX, sy))

    val cursor = when {
        t < 0.36f -> lerpOffset(Offset(w * 0.50f, h * 0.45f), Offset(w * 0.27f, h * 0.83f), segT(t, 0.05f, 0.26f))
        else -> Offset(knobX, sy)
    }
    val flash = if (t in 0.26f..0.40f) 1f - (t - 0.26f) / 0.14f else 0f
    drawPointerAndClick(cursor, flash, accent)
}

// Scene 4: S Pen Sketch + Calibrated 4.82 m Measure Line
private fun DrawScope.drawScene4SPenAndMeasure(
    t: Float,
    panel: Color,
    card: Color,
    accent: Color,
    ink: Color,
    muted: Color,
    tm: TextMeasurer
) {
    val w = size.width; val h = size.height
    drawRoundRect(card, Offset(w * 0.12f, h * 0.10f), Size(w * 0.76f, h * 0.78f), CornerRadius(14f))
    // Floorplan wall grid inside drawing
    drawRect(muted.copy(alpha = 0.28f), Offset(w * 0.22f, h * 0.22f), Size(w * 0.56f, h * 0.46f), style = Stroke(2.dp.toPx()))
    drawLine(muted.copy(alpha = 0.28f), Offset(w * 0.48f, h * 0.22f), Offset(w * 0.48f, h * 0.68f), 2.dp.toPx())

    // Animated S Pen callout stroke
    val drawProg = segT(t, 0.05f, 0.45f)
    if (drawProg > 0f) {
        val sx0 = w * 0.28f; val sy0 = h * 0.38f
        val sx1 = w * 0.42f; val sy1 = h * 0.30f
        drawLine(Color(0xFFEF4444), Offset(sx0, sy0), lerpOffset(Offset(sx0, sy0), Offset(sx1, sy1), drawProg), 4.dp.toPx(), StrokeCap.Round)
    }

    // Animated Amber Measure Line
    val measProg = segT(t, 0.52f, 0.86f)
    val ma = Offset(w * 0.22f, h * 0.74f)
    val mb = Offset(w * 0.78f, h * 0.74f)
    if (measProg > 0f) {
        val cur = lerpOffset(ma, mb, measProg)
        drawLine(MeasureAmber, ma, cur, 3.dp.toPx(), StrokeCap.Round)
        drawCircle(MeasureAmber, 5.dp.toPx(), ma)
        drawCircle(MeasureAmber, 5.dp.toPx(), cur)
        if (measProg > 0.6f) {
            drawRoundRect(panel, Offset(w * 0.42f, h * 0.62f), Size(w * 0.16f, h * 0.09f), CornerRadius(12f))
            drawTagText(tm, "4.82 m", Offset(w * 0.448f, h * 0.642f), MeasureAmber, 10f)
        }
    }

    val cursor = when {
        t < 0.48f -> lerpOffset(Offset(w * 0.28f, h * 0.38f), Offset(w * 0.42f, h * 0.30f), drawProg)
        else -> lerpOffset(ma, mb, measProg)
    }
    val flash = if (t in 0.48f..0.60f) 1f - (t - 0.48f) / 0.12f else 0f
    drawPointerAndClick(cursor, flash, MeasureAmber)
}

// Scene 5: Layers Drag Reorder + Version History Restore
private fun DrawScope.drawScene5LayersAndVersions(
    t: Float,
    panel: Color,
    card: Color,
    accent: Color,
    ink: Color,
    muted: Color,
    tm: TextMeasurer
) {
    val w = size.width; val h = size.height
    drawRoundRect(panel, Offset(w * 0.56f, h * 0.09f), Size(w * 0.38f, h * 0.82f), CornerRadius(16f))
    drawTagText(tm, "Layers & History", Offset(w * 0.60f, h * 0.13f), ink)

    val lift = segT(t, 0.20f, 0.60f)
    val r1Y = h * (0.25f + 0.14f * lift)
    val r2Y = h * (0.39f - 0.14f * lift)
    drawRoundRect(card, Offset(w * 0.59f, r1Y), Size(w * 0.32f, h * 0.11f), CornerRadius(8f))
    drawTagText(tm, "Water & Grid", Offset(w * 0.62f, r1Y + h * 0.03f), muted, 9f)
    drawRoundRect(accent.copy(alpha = 0.26f), Offset(w * 0.59f, r2Y), Size(w * 0.32f, h * 0.11f), CornerRadius(8f))
    drawTagText(tm, "Frame", Offset(w * 0.62f, r2Y + h * 0.03f), ink, 9f)

    // Snapshot card
    val snapSaved = t > 0.72f
    drawRoundRect(card, Offset(w * 0.59f, h * 0.60f), Size(w * 0.32f, h * 0.24f), CornerRadius(10f))
    drawTagText(tm, if (snapSaved) "Snapshot Restored" else "v2 · Before Client Edit", Offset(w * 0.62f, h * 0.65f), if (snapSaved) Color(0xFF2FB67C) else accent, 9f)

    val cursor = when {
        t < 0.62f -> Offset(w * 0.75f, r2Y + h * 0.05f)
        else -> lerpOffset(Offset(w * 0.75f, r2Y + h * 0.05f), Offset(w * 0.75f, h * 0.72f), segT(t, 0.62f, 0.78f))
    }
    val flash = if (t in 0.72f..0.88f) 1f - (t - 0.72f) / 0.16f else 0f
    drawPointerAndClick(cursor, flash, accent)
}

// Scene 6: Workspace Profiles, Theme & Auto-Backup
private fun DrawScope.drawScene6ProfilesAndBackup(
    t: Float,
    panel: Color,
    card: Color,
    accent: Color,
    ink: Color,
    muted: Color,
    tm: TextMeasurer
) {
    val w = size.width; val h = size.height
    drawRoundRect(panel, Offset(w * 0.16f, h * 0.10f), Size(w * 0.68f, h * 0.80f), CornerRadius(16f))
    drawTagText(tm, "Studio Profiles & Backup", Offset(w * 0.21f, h * 0.15f), ink)

    val profiles = listOf("Architect CAD", "Site Visit", "Present")
    val activeIdx = if (t < 0.35f) 0 else if (t < 0.68f) 1 else 2
    profiles.forEachIndexed { idx, label ->
        val x = w * (0.21f + idx * 0.20f)
        drawRoundRect(
            if (idx == activeIdx) accent else card,
            Offset(x, h * 0.28f),
            Size(w * 0.18f, h * 0.14f),
            CornerRadius(10f)
        )
        drawTagText(tm, label, Offset(x + w * 0.015f, h * 0.32f), if (idx == activeIdx) Color.Black else ink, 8.5f)
    }

    val backedUp = t > 0.72f
    drawRoundRect(card, Offset(w * 0.21f, h * 0.52f), Size(w * 0.58f, h * 0.26f), CornerRadius(12f))
    drawTagText(
        tm,
        if (backedUp) "Backup ZIP Saved to Cloud/Local" else "Auto-Backup: Active (5 snapshots)",
        Offset(w * 0.25f, h * 0.61f),
        if (backedUp) Color(0xFF2FB67C) else accent
    )

    val pSite = Offset(w * 0.50f, h * 0.35f)
    val pBackup = Offset(w * 0.50f, h * 0.65f)
    val cursor = when {
        t < 0.42f -> lerpOffset(Offset(w * 0.28f, h * 0.35f), pSite, segT(t, 0.10f, 0.34f))
        else -> lerpOffset(pSite, pBackup, segT(t, 0.48f, 0.72f))
    }
    val flash = when {
        t in 0.34f..0.46f -> 1f - (t - 0.34f) / 0.12f
        t in 0.72f..0.88f -> 1f - (t - 0.72f) / 0.16f
        else -> 0f
    }
    drawPointerAndClick(cursor, flash, accent)
}
