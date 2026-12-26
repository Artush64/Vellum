package com.designviewer.app.ui.home

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.designviewer.app.android.RecentFileEntry
import com.designviewer.app.model.AppLanguage
import com.designviewer.app.model.DesignFormat
import com.designviewer.app.ui.components.DvFilenameText
import com.designviewer.app.ui.components.DvIconButton
import com.designviewer.app.ui.components.DvIconButtonSize
import com.designviewer.app.ui.components.DvMenuContainer
import com.designviewer.app.ui.components.DvTextButton
import com.designviewer.app.ui.motion.bendingCardPress
import com.designviewer.app.ui.motion.revealAnchor
import com.designviewer.app.ui.components.FormatMiniIcon
import com.designviewer.app.ui.components.ProgramLogoBadge
import com.designviewer.app.ui.components.shortFormatCode
import com.designviewer.app.ui.i18n.LocalStrings
import com.designviewer.app.ui.theme.DvShapes
import com.designviewer.app.ui.theme.DvType
import com.designviewer.app.ui.theme.LocalDvColors
import com.designviewer.app.ui.theme.LocalDvMotion
import com.designviewer.app.ui.theme.formatBadgeColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

internal fun resolveHomeFormat(entry: RecentFileEntry): DesignFormat {
    val ext = entry.fileName.substringAfterLast('.', "").lowercase()
    return when (ext) {
        "psd" -> DesignFormat.PSD
        "ai" -> DesignFormat.AI
        "pdf" -> DesignFormat.PDF
        "indd" -> DesignFormat.INDD
        "idml" -> DesignFormat.IDML
        "svg" -> DesignFormat.SVG
        "tif", "tiff" -> DesignFormat.TIFF
        "jpg", "jpeg" -> DesignFormat.JPEG
        "obj", "stl", "glb", "dae", "pln", "pla", "3d" -> DesignFormat.ARCHICAD_3D
        else -> DesignFormat.entries.firstOrNull {
            it.displayName.equals(entry.formatName, ignoreCase = true)
        } ?: DesignFormat.AI
    }
}

internal fun formatHomeFileSize(bytes: Long, language: AppLanguage): String? {
    if (bytes <= 0L) return null
    val locale = if (language == AppLanguage.NL) Locale("nl", "NL") else Locale.US
    return when {
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> "${(bytes / 1024L).coerceAtLeast(1L)} KB"
        bytes < 1024L * 1024L * 1024L -> String.format(locale, "%.1f MB", bytes / (1024.0 * 1024.0))
        else -> String.format(locale, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
    }
}

internal fun formatHomeDate(
    timestampMs: Long,
    nowMs: Long,
    todayLabel: String,
    yesterdayLabel: String,
    language: AppLanguage
): String {
    if (timestampMs <= 0L) return ""
    val nowCal = Calendar.getInstance().apply { timeInMillis = nowMs }
    val targetCal = Calendar.getInstance().apply { timeInMillis = timestampMs }

    val sameYear = nowCal.get(Calendar.YEAR) == targetCal.get(Calendar.YEAR)
    val dayDiff = nowCal.get(Calendar.DAY_OF_YEAR) - targetCal.get(Calendar.DAY_OF_YEAR)
    if (sameYear && dayDiff == 0) return todayLabel
    if (sameYear && dayDiff == 1) return yesterdayLabel

    val locale = if (language == AppLanguage.NL) Locale("nl", "NL") else Locale.US
    val pattern = if (sameYear) "d MMM" else "d MMM yyyy"
    return SimpleDateFormat(pattern, locale).format(Date(timestampMs))
}

internal fun buildCardMetaText(
    entry: RecentFileEntry,
    @Suppress("UNUSED_PARAMETER") format: DesignFormat,
    todayLabel: String,
    yesterdayLabel: String,
    language: AppLanguage,
    nowMs: Long = System.currentTimeMillis()
): String {
    val sizeText = formatHomeFileSize(entry.fileSizeBytes, language)
    val dateText = formatHomeDate(entry.lastOpenedMs, nowMs, todayLabel, yesterdayLabel, language)
    return listOfNotNull(sizeText, dateText.ifBlank { null }).joinToString(" · ")
}

/**
 * 16:10 Gallery File Card (`16.dp` radius, subtle `1.dp` hairline border).
 * Displays a real cached thumbnail (or calm architectural grid placeholder), top-left color-coded format badge,
 * top-right subtle pin indicator, and a clean 2-line footer (filename + size/date) with a 48dp three-dot menu.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeGalleryCard(
    entry: RecentFileEntry,
    thumbnailRevision: Int,
    language: AppLanguage,
    loadThumbnail: (String) -> Bitmap?,
    onOpen: () -> Unit,
    onTogglePin: () -> Unit,
    onRemove: () -> Unit,
    onRevealOrigin: (Offset) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = LocalDvColors.current
    val motion = LocalDvMotion.current
    val strings = LocalStrings.current

    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val isPressed by interactionSource.collectIsPressedAsState()
    var menuOpen by remember { mutableStateOf(false) }
    val anchorCenter = remember { object { var value = Offset.Unspecified } }

    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.985f else 1f,
        animationSpec = motion.fastTween(),
        label = "galleryCardPressScale"
    )

    val format = remember(entry.fileName, entry.formatName) { resolveHomeFormat(entry) }
    val metaLine = remember(entry.fileSizeBytes, entry.lastOpenedMs, language, strings.todayLabel, strings.yesterdayLabel) {
        buildCardMetaText(entry, format, strings.todayLabel, strings.yesterdayLabel, language)
    }

    val thumbBitmap by produceState<Bitmap?>(initialValue = null, entry.uriString, thumbnailRevision) {
        value = withContext(Dispatchers.IO) { loadThumbnail(entry.uriString) }
    }
    val imageBitmap = remember(thumbBitmap) { thumbBitmap?.asImageBitmap() }
    val thumbAlpha by animateFloatAsState(
        targetValue = if (imageBitmap != null) 1f else 0f,
        animationSpec = motion.enterTween(),
        label = "thumbFadeIn"
    )

    val borderColor by animateColorAsState(
        targetValue = if (isHovered || menuOpen) colors.accent.copy(alpha = 0.45f) else colors.hairlineBorder,
        animationSpec = tween(motion.fastMs),
        label = "galleryCardBorder"
    )

    Column(
        modifier = modifier
            .revealAnchor { anchorCenter.value = it }
            .bendingCardPress(isPressed = isPressed)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .shadow(
                elevation = if (colors.isDark) 4.dp else 3.dp,
                shape = DvShapes.galleryCard,
                ambientColor = colors.shadowAmbient,
                spotColor = colors.shadowSpot
            )
            .clip(DvShapes.galleryCard)
            .background(colors.cardSurface)
            .border(BorderStroke(1.dp, borderColor), DvShapes.galleryCard)
            .hoverable(interactionSource)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    onRevealOrigin(anchorCenter.value)
                    onOpen()
                },
                onLongClick = { menuOpen = true }
            )
    ) {
        // ---- 16:10 Thumbnail Surface ----
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1.6f)
                .background(colors.thumbMatte)
                .padding(if (imageBitmap != null) 8.dp else 0.dp)
        ) {
            // Calm drafting micro-grid placeholder underneath, thumbnail crossfades cleanly on load
            ThumbnailGridPlaceholder(
                isDark = colors.isDark,
                isLoadingPulse = imageBitmap == null,
                modifier = Modifier.fillMaxSize()
            )
            if (imageBitmap == null) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ProgramLogoBadge(format = format, size = 48.dp, muted = true)
                    Text(
                        text = strings.noPreviewInFile,
                        color = colors.text3.copy(alpha = 0.72f),
                        style = DvType.cardMeta,
                        maxLines = 1
                    )
                }
            } else {
                Image(
                    bitmap = imageBitmap,
                    contentDescription = entry.fileName,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .alpha(thumbAlpha)
                )
            }

            // Top-left color-coded format badge
            FormatPillBadge(
                format = format,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(if (imageBitmap != null) 2.dp else 10.dp)
            )

            // Top-right subtle pin indicator with smooth scale + fade
            androidx.compose.animation.AnimatedVisibility(
                visible = entry.isPinned,
                enter = scaleIn(motion.snappySpring(), initialScale = 0.65f) + fadeIn(motion.fastTween()),
                exit = scaleOut(motion.fastTween(), targetScale = 0.65f) + fadeOut(motion.fastTween()),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(if (imageBitmap != null) 2.dp else 10.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(colors.glass)
                ) {
                    Icon(
                        imageVector = Icons.Default.PushPin,
                        contentDescription = strings.pinned,
                        tint = colors.accent,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }

        // ---- Clean 2-Line Footer + 48dp Three-Dot Menu ----
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                DvFilenameText(
                    fileName = entry.fileName,
                    color = colors.text,
                    style = DvType.cardTitle
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = metaLine,
                    color = colors.text3,
                    style = DvType.cardMeta,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Box {
                DvIconButton(
                    icon = Icons.Default.MoreVert,
                    contentDescription = strings.fileOptionsTooltip,
                    size = DvIconButtonSize.LARGE,
                    tooltipText = null,
                    onClick = { menuOpen = true }
                )
                if (menuOpen) {
                    CardContextMenuPopup(
                        isPinned = entry.isPinned,
                        onDismiss = { menuOpen = false },
                        onTogglePin = {
                            menuOpen = false
                            onTogglePin()
                        },
                        onRemove = {
                            menuOpen = false
                            onRemove()
                        }
                    )
                }
            }
        }
    }
}

/**
 * Compact List Row (`12.dp` radius, subtle `1.dp` border) for the Compact List view toggle.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeCompactListRow(
    entry: RecentFileEntry,
    thumbnailRevision: Int,
    language: AppLanguage,
    loadThumbnail: (String) -> Bitmap?,
    onOpen: () -> Unit,
    onTogglePin: () -> Unit,
    onRemove: () -> Unit,
    onRevealOrigin: (Offset) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = LocalDvColors.current
    val motion = LocalDvMotion.current
    val strings = LocalStrings.current

    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val isPressed by interactionSource.collectIsPressedAsState()
    var menuOpen by remember { mutableStateOf(false) }
    val anchorCenter = remember { object { var value = Offset.Unspecified } }

    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.99f else 1f,
        animationSpec = motion.fastTween(),
        label = "listRowPressScale"
    )

    val format = remember(entry.fileName, entry.formatName) { resolveHomeFormat(entry) }
    val metaLine = remember(entry.fileSizeBytes, entry.lastOpenedMs, language, strings.todayLabel, strings.yesterdayLabel) {
        buildCardMetaText(entry, format, strings.todayLabel, strings.yesterdayLabel, language)
    }

    val thumbBitmap by produceState<Bitmap?>(initialValue = null, entry.uriString, thumbnailRevision) {
        value = withContext(Dispatchers.IO) { loadThumbnail(entry.uriString) }
    }
    val imageBitmap = remember(thumbBitmap) { thumbBitmap?.asImageBitmap() }

    val borderColor by animateColorAsState(
        targetValue = if (isHovered || menuOpen) colors.accent.copy(alpha = 0.45f) else colors.hairlineBorder,
        animationSpec = tween(motion.fastMs),
        label = "listRowBorder"
    )

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .revealAnchor { anchorCenter.value = it }
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clip(DvShapes.control)
            .background(colors.cardSurface)
            .border(BorderStroke(1.dp, borderColor), DvShapes.control)
            .hoverable(interactionSource)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    onRevealOrigin(anchorCenter.value)
                    onOpen()
                },
                onLongClick = { menuOpen = true }
            )
            .padding(start = 10.dp, end = 6.dp, top = 8.dp, bottom = 8.dp)
    ) {
        // Mini 16:10 thumbnail
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(width = 72.dp, height = 45.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(colors.thumbMatte)
        ) {
            if (imageBitmap != null) {
                Image(
                    bitmap = imageBitmap,
                    contentDescription = entry.fileName,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(4.dp)
                )
            } else {
                ThumbnailGridPlaceholder(isDark = colors.isDark, modifier = Modifier.fillMaxSize())
                ProgramLogoBadge(format = format, size = 28.dp, muted = true)
            }
        }

        Spacer(modifier = Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DvFilenameText(
                    fileName = entry.fileName,
                    color = colors.text,
                    style = DvType.cardTitle,
                    modifier = Modifier.weight(1f, fill = false)
                )
                FormatPillBadge(format = format)
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = metaLine,
                color = colors.text3,
                style = DvType.cardMeta,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (entry.isPinned) {
            Icon(
                imageVector = Icons.Default.PushPin,
                contentDescription = strings.pinned,
                tint = colors.accent,
                modifier = Modifier
                    .padding(horizontal = 6.dp)
                    .size(16.dp)
            )
        }

        Box {
            DvIconButton(
                icon = Icons.Default.MoreVert,
                contentDescription = strings.fileOptionsTooltip,
                size = DvIconButtonSize.LARGE,
                tooltipText = null,
                onClick = { menuOpen = true }
            )
            if (menuOpen) {
                CardContextMenuPopup(
                    isPinned = entry.isPinned,
                    onDismiss = { menuOpen = false },
                    onTogglePin = {
                        menuOpen = false
                        onTogglePin()
                    },
                    onRemove = {
                        menuOpen = false
                        onRemove()
                    }
                )
            }
        }
    }
}

@Composable
private fun CardContextMenuPopup(
    isPinned: Boolean,
    onDismiss: () -> Unit,
    onTogglePin: () -> Unit,
    onRemove: () -> Unit
) {
    val strings = LocalStrings.current
    Popup(
        alignment = Alignment.TopEnd,
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true)
    ) {
        Box(modifier = Modifier.padding(top = 44.dp)) {
            DvMenuContainer {
                DvTextButton(
                    text = if (isPinned) strings.unpinAction else strings.pinAction,
                    leadingIcon = if (isPinned) Icons.Outlined.PushPin else Icons.Default.PushPin,
                    fillWidth = true,
                    height = 48.dp,
                    onClick = onTogglePin
                )
                DvTextButton(
                    text = strings.removeFromList,
                    leadingIcon = Icons.Default.DeleteOutline,
                    destructive = true,
                    fillWidth = true,
                    height = 48.dp,
                    onClick = onRemove
                )
            }
        }
    }
}

@Composable
private fun FormatPillBadge(
    format: DesignFormat,
    modifier: Modifier = Modifier
) {
    val badgeColor = formatBadgeColor(format)
    val label = shortFormatCode(format)
    val ink = Color(0xFF14161A)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier
            .clip(RoundedCornerShape(7.dp))
            .background(badgeColor.copy(alpha = 0.94f))
            .padding(horizontal = 7.dp, vertical = 3.dp)
    ) {
        FormatMiniIcon(
            format = format,
            tint = ink,
            size = 12.dp
        )
        Text(
            text = label,
            color = ink,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.3.sp,
            maxLines = 1
        )
    }
}

@Composable
private fun ThumbnailGridPlaceholder(
    isDark: Boolean,
    isLoadingPulse: Boolean = false,
    modifier: Modifier = Modifier
) {
    val reducedMotion = LocalDvMotion.current.reduced
    val pulseAlpha = if (isLoadingPulse && !reducedMotion) {
        val transition = rememberInfiniteTransition(label = "thumbSkeletonPulse")
        transition.animateFloat(
            initialValue = 0.45f,
            targetValue = 0.95f,
            animationSpec = infiniteRepeatable(
                animation = tween(1400, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "thumbSkeletonAlpha"
        ).value
    } else {
        1f
    }
    Canvas(modifier = modifier) {
        val base = if (isDark) Color(0x0DFFFFFF) else Color(0x0F14181F)
        val gridColor = base.copy(alpha = base.alpha * pulseAlpha)
        val step = 18.dp.toPx()
        var x = step
        while (x < size.width) {
            drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
            x += step
        }
        var y = step
        while (y < size.height) {
            drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
            y += step
        }
    }
}
