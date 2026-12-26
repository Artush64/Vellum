package com.designviewer.app.ui.motion

import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.center
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import com.designviewer.app.model.computeBendingRevealTransform
import com.designviewer.app.model.computeBlurredSlideValues
import com.designviewer.app.model.computeDotMatrixAlpha
import com.designviewer.app.model.pageSlideDirection
import com.designviewer.app.ui.theme.LocalDvColors
import com.designviewer.app.ui.theme.LocalDvMotion
import kotlin.math.hypot
import kotlin.math.max
import kotlinx.coroutines.delay

/** Geeft het midden van een element door (in root-coördinaten). */
fun Modifier.revealAnchor(onCenter: (Offset) -> Unit): Modifier =
    onGloballyPositioned {
        if (it.isAttached && it.size.width > 0 && it.size.height > 0) {
            onCenter(it.boundsInRoot().center)
        }
    }

/** Geeft de volledige bounds van een element door (in root-coördinaten, ongeclipt). */
fun Modifier.revealAnchorBounds(onBounds: (Rect) -> Unit): Modifier =
    onGloballyPositioned {
        if (it.isAttached && it.size.width > 0 && it.size.height > 0) {
            onBounds(Rect(it.positionInRoot(), it.size.toSize()))
        }
    }

/** Toont de inhoud binnen een cirkel die vanuit [origin] groeit. progress: 0f..1f */
fun Modifier.circularReveal(progress: () -> Float, origin: () -> Offset): Modifier =
    composed {
        val path = remember { Path() }
        drawWithContent {
            val p = progress()
            if (p >= 1f) {
                drawContent()
            } else if (p > 0f) {
                val c = origin().let { if (it.isSpecified) it else size.center }
                val radius = p * hypot(max(c.x, size.width - c.x), max(c.y, size.height - c.y))
                path.reset()
                path.addOval(Rect(c, radius))
                clipPath(path) { this@drawWithContent.drawContent() }
            }
        }
    }

/** Element vervaagt in en schuift licht omhoog; [index] bepaalt de volgorde (overgeslagen boven 8 om scroll-gaten te voorkomen). */
fun Modifier.staggerIn(index: Int): Modifier = composed {
    val reducedMotion = LocalDvMotion.current.reduced
    if (reducedMotion || index > 8) return@composed this
    val anim = remember { Animatable(0f) }
    val cappedIndex = index.coerceIn(0, 8)
    LaunchedEffect(Unit) {
        anim.animateTo(
            1f,
            tween(320, delayMillis = cappedIndex * 45, easing = FastOutSlowInEasing)
        )
    }
    graphicsLayer {
        alpha = anim.value
        translationY = (1f - anim.value) * 12.dp.toPx()
    }
}

/**
 * Opstartanimatie: het logo vliegt van het midden (met subtiele radiale gloed) naar zijn plek
 * in de zijbalk, daarna opent de app in een cirkel vanuit dat punt. Gebruik dit op root-niveau.
 */
@Composable
fun VellumIntro(
    background: Color,
    accentGlow: Color = Color.Transparent,
    logo: @Composable () -> Unit,
    content: @Composable (logoModifier: Modifier) -> Unit
) {
    val reducedMotion = LocalDvMotion.current.reduced
    var done by rememberSaveable { mutableStateOf(reducedMotion) }
    var targetBounds by remember { mutableStateOf<Rect?>(null) }
    var rootBounds by remember { mutableStateOf<Rect?>(null) }
    var flyingSize by remember { mutableStateOf(IntSize.Zero) }
    val fly = remember { Animatable(if (reducedMotion) 1f else 0f) }
    val reveal = remember { Animatable(if (done) 1f else 0f) }

    LaunchedEffect(reducedMotion) {
        if (reducedMotion) {
            done = true
            fly.snapTo(1f)
            reveal.snapTo(1f)
            return@LaunchedEffect
        }
        if (done) return@LaunchedEffect
        var waited = 0
        while ((targetBounds == null || rootBounds == null || flyingSize.width <= 0) && waited < 400) {
            delay(16)
            waited += 16
        }
        fly.animateTo(1f, tween(450, delayMillis = 250, easing = FastOutSlowInEasing))
        reveal.animateTo(1f, tween(650, easing = FastOutSlowInEasing))
        done = true
    }

    val revealOriginLocal = run {
        val tb = targetBounds
        val rb = rootBounds
        when {
            tb != null && rb != null -> Offset(tb.center.x - rb.left, tb.center.y - rb.top)
            tb != null -> tb.center
            else -> Offset(64f, 64f)
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(background)
            .onGloballyPositioned {
                if (it.isAttached && it.size.width > 0 && it.size.height > 0) {
                    rootBounds = Rect(it.positionInRoot(), it.size.toSize())
                }
            }
    ) {
        if (!done && accentGlow.alpha > 0f) {
            val glowAlpha = (1f - fly.value).coerceIn(0f, 1f)
            if (glowAlpha > 0.01f) {
                Canvas(Modifier.fillMaxSize()) {
                    val radius = size.minDimension * 0.45f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(accentGlow.copy(alpha = accentGlow.alpha * glowAlpha), Color.Transparent),
                            center = center,
                            radius = radius
                        ),
                        radius = radius,
                        center = center
                    )
                }
            }
        }
        Box(Modifier.fillMaxSize().circularReveal({ reveal.value }, { revealOriginLocal })) {
            content(Modifier.revealAnchorBounds { targetBounds = it })
        }
        if (!done) {
            // Blokkeert aanrakingen zolang de intro loopt.
            Box(
                Modifier.fillMaxSize().pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) awaitPointerEvent().changes.forEach { it.consume() }
                    }
                }
            )
            Box(
                Modifier
                    .align(Alignment.Center)
                    .onSizeChanged { flyingSize = it }
                    .graphicsLayer {
                        val tb = targetBounds
                        val rb = rootBounds
                        val endScale = if (tb != null && flyingSize.width > 0) {
                            tb.width / flyingSize.width.toFloat()
                        } else {
                            1f
                        }
                        val startScale = endScale * 2.2f
                        val s = startScale + (endScale - startScale) * fly.value
                        if (rb != null && fly.value > 0f) {
                            val targetCenter = tb?.center ?: Offset(
                                rb.left + 32.dp.toPx(),
                                rb.top + 48.dp.toPx()
                            )
                            translationX = (targetCenter.x - rb.center.x) * fly.value
                            translationY = (targetCenter.y - rb.center.y) * fly.value
                        }
                        scaleX = s
                        scaleY = s
                        alpha = (1f - reveal.value * 5f).coerceIn(0f, 1f)
                    }
            ) { logo() }
        }
    }
}

/** Wissel tussen secties van de zijbalk (Alle bestanden, Vastgezet, Recent, ...). */
@Composable
fun <T> SectionTransition(section: T, modifier: Modifier = Modifier, content: @Composable (T) -> Unit) {
    val reducedMotion = LocalDvMotion.current.reduced
    if (reducedMotion) {
        Box(modifier) { content(section) }
        return
    }
    AnimatedContent(
        targetState = section,
        transitionSpec = {
            (fadeIn(tween(240, delayMillis = 80, easing = FastOutSlowInEasing)) +
                slideInVertically(tween(240, delayMillis = 80, easing = FastOutSlowInEasing)) { it / 32 } +
                scaleIn(
                    initialScale = 0.985f,
                    animationSpec = tween(240, delayMillis = 80, easing = FastOutSlowInEasing)
                )) togetherWith fadeOut(tween(110))
        },
        modifier = modifier,
        label = "section"
    ) { content(it) }
}

/** Restrained perspective press tilt for gallery cards (Bending Photo Zoom). */
fun Modifier.bendingCardPress(isPressed: Boolean, maxDegrees: Float = 2.5f): Modifier = composed {
    val reducedMotion = LocalDvMotion.current.reduced
    if (reducedMotion || maxDegrees <= 0f) return@composed this
    val pressProgress by animateFloatAsState(
        targetValue = if (isPressed) 1f else 0f,
        animationSpec = tween(120, easing = FastOutSlowInEasing),
        label = "bendingCardPress"
    )
    graphicsLayer {
        rotationX = -maxDegrees * pressProgress
        cameraDistance = 14f * density
    }
}

/**
 * Subtle slide, fade, and blur transition on page changes (Blurred Page Slide).
 * Zero overhead when settled so 120 Hz canvas pan/zoom/sketching stays unaffected.
 * Gracefully degrades to slide + fade on API 26–30 where RenderEffect blur is unavailable.
 */
fun Modifier.blurredPageSlide(
    pageKey: Int,
    maxOffsetDp: Dp = 28.dp,
    maxBlurDp: Dp = 6.dp
): Modifier = composed {
    val reducedMotion = LocalDvMotion.current.reduced
    var lastPage by remember { mutableIntStateOf(pageKey) }
    var direction by remember { mutableIntStateOf(0) }
    val anim = remember { Animatable(1f) }

    LaunchedEffect(pageKey, reducedMotion) {
        if (pageKey != lastPage) {
            direction = pageSlideDirection(lastPage, pageKey)
            lastPage = pageKey
            if (reducedMotion) {
                anim.snapTo(1f)
            } else {
                anim.snapTo(0f)
                anim.animateTo(1f, tween(220, easing = FastOutSlowInEasing))
            }
        } else if (reducedMotion) {
            anim.snapTo(1f)
        }
    }

    if (reducedMotion || direction == 0 || anim.value >= 1f) {
        return@composed this
    }

    val slideValues = computeBlurredSlideValues(
        progress = anim.value,
        direction = direction,
        maxOffsetPx = 1f,
        maxBlurDp = maxBlurDp.value,
        reducedMotion = reducedMotion
    )

    val blurModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && slideValues.blurDp > 0.1f) {
        Modifier.blur(slideValues.blurDp.dp, edgeTreatment = BlurredEdgeTreatment.Unbounded)
    } else {
        Modifier
    }

    this
        .then(blurModifier)
        .graphicsLayer {
            translationX = slideValues.translationX * maxOffsetDp.toPx()
            alpha = slideValues.alpha
        }
}

/** Opent [target] (bv. de viewer) in een cirkel vanuit [origin] en sluit omgekeerd. */
@Composable
fun <T : Any> RevealOverlay(
    target: T?,
    origin: Offset,
    enableRevealAnimation: (T) -> Boolean = { true },
    enableBendingZoom: (T) -> Boolean = { true },
    onSettledOpaqueChanged: (Boolean) -> Unit = {},
    content: @Composable (T) -> Unit
) {
    val reducedMotion = LocalDvMotion.current.reduced
    var shown by remember { mutableStateOf(target) }
    val progress = remember { Animatable(if (target != null) 1f else 0f) }

    LaunchedEffect(target, reducedMotion) {
        val activeForAnim = target ?: shown
        val animateReveal = !reducedMotion && (activeForAnim?.let(enableRevealAnimation) ?: false)
        if (!animateReveal) {
            shown = target
            progress.snapTo(if (target != null) 1f else 0f)
            return@LaunchedEffect
        }
        if (target != null) {
            shown = target
            progress.animateTo(1f, tween(450, easing = FastOutSlowInEasing))
        } else {
            progress.animateTo(0f, tween(300, easing = FastOutSlowInEasing))
            shown = null
        }
    }

    val isSettledOpaque by remember {
        derivedStateOf { target != null && shown != null && progress.value >= 1f }
    }
    LaunchedEffect(isSettledOpaque) {
        onSettledOpaqueChanged(isSettledOpaque)
    }

    val isAnimating by remember { derivedStateOf { progress.value < 1f } }

    shown?.let { current ->
        val useReveal = enableRevealAnimation(current) && !reducedMotion
        val useBending = enableBendingZoom(current) && !reducedMotion
        val revealMod = if (useReveal) {
            Modifier.circularReveal({ progress.value }, { origin })
        } else {
            Modifier
        }
        val bendingMod = if (useBending && isAnimating) {
            Modifier.graphicsLayer {
                val bending = computeBendingRevealTransform(progress.value, reducedMotion)
                scaleX = bending.scale
                scaleY = bending.scale
                rotationX = bending.rotationX
                alpha = bending.alpha
                cameraDistance = 14f * density
            }
        } else {
            Modifier
        }
        Box(
            Modifier
                .fillMaxSize()
                .then(revealMod)
                .then(bendingMod)
        ) { content(current) }
    }
}

/**
 * Calm architectural Dot Matrix Loader: 3x3 grid (24dp) for loading overlays,
 * or 3x1 inline dots (18x6dp) for button-to-progress feedback.
 * Draws static 0.65f dots when reduced motion is enabled.
 */
@Composable
fun VellumDotMatrixLoader(
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    color: Color = LocalDvColors.current.accent
) {
    val reducedMotion = LocalDvMotion.current.reduced
    val phase = if (reducedMotion) {
        0f
    } else {
        val transition = rememberInfiniteTransition(label = "dotMatrixLoader")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(1200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "dotMatrixPhase"
        ).value
    }

    val cols = 3
    val rows = if (compact) 1 else 3
    val totalDots = cols * rows
    val sizeModifier = if (compact) Modifier.size(width = 18.dp, height = 6.dp) else Modifier.size(24.dp)

    Canvas(modifier = modifier.then(sizeModifier)) {
        val cellW = size.width / cols
        val cellH = size.height / rows
        val radius = (minOf(cellW, cellH) * 0.30f).coerceAtLeast(1.5f)
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val idx = r * cols + c
                val alpha = computeDotMatrixAlpha(idx, totalDots, phase, reducedMotion)
                drawCircle(
                    color = color.copy(alpha = alpha),
                    radius = radius,
                    center = Offset(cellW * (c + 0.5f), cellH * (r + 0.5f))
                )
            }
        }
    }
}
