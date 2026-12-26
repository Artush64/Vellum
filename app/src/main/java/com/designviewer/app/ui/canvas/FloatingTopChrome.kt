package com.designviewer.app.ui.canvas

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SaveAs
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.designviewer.app.model.AppThemeMode
import com.designviewer.app.model.DesignFormat
import com.designviewer.app.model.LoadedDesignDocument
import com.designviewer.app.ui.components.DvFilenameText
import com.designviewer.app.ui.components.DvFloatingSurface
import com.designviewer.app.ui.components.DvIconButton
import com.designviewer.app.ui.components.DvIconButtonSize
import com.designviewer.app.ui.components.DvMenuContainer
import com.designviewer.app.ui.components.DvTextButton
import com.designviewer.app.ui.i18n.LocalStrings
import com.designviewer.app.ui.theme.DvShapes
import com.designviewer.app.ui.theme.DvSpacing
import com.designviewer.app.ui.theme.DvType
import com.designviewer.app.ui.theme.LocalDvColors
import com.designviewer.app.ui.testing.DvTestTags

/**
 * Ensures at most one floating popover menu is open at a time.
 */
enum class ActiveFloatingMenu {
    NONE,
    SHARE,
    MORE,
    ZOOM
}

/**
 * Top-left floating glass pill (`pill` 28dp, height 56dp):
 * Single clean Back-to-Files arrow giving generous room to the filename (`max 310dp`),
 * plus compact `< 1/N >` controls when `totalPages > 1`.
 */
@Composable
fun FilePill(
    document: LoadedDesignDocument,
    currentPageIndex: Int,
    totalPages: Int,
    layerCount: Int,
    showPageNav: Boolean,
    onGoHome: () -> Unit,
    onPreviousPage: () -> Unit,
    onNextPage: () -> Unit,
    onOpenPageNavigator: (() -> Unit)? = null,
    onOpenFileInfo: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = LocalDvColors.current
    val strings = LocalStrings.current
    val isCompactWidth = LocalConfiguration.current.screenWidthDp < 720

    val formatLabel = when (document.format) {
        DesignFormat.AI -> "Illustrator"
        DesignFormat.PSD -> "Photoshop"
        DesignFormat.PDF -> "PDF"
        DesignFormat.INDD -> "InDesign"
        DesignFormat.IDML -> "IDML"
        DesignFormat.SVG -> "SVG"
        DesignFormat.TIFF -> "TIFF"
        DesignFormat.JPEG -> "JPEG"
        DesignFormat.ARCHICAD_3D -> "Archicad 3D"
    }

    val pagePart = when {
        document is LoadedDesignDocument.Idml -> "$totalPages ${strings.spreadWord.lowercase()}"
        totalPages == 1 -> "1 ${strings.pageWord.lowercase()}"
        else -> "$totalPages ${strings.pageWord.lowercase()}"
    }

    val subtitle = buildString {
        append(formatLabel)
        if (document is LoadedDesignDocument.Ai || document is LoadedDesignDocument.Idml) {
            append(" · ")
            append(pagePart)
        }
        if (layerCount > 0) {
            append(" · ")
            append("$layerCount ${strings.layers.lowercase()}")
        }
    }

    DvFloatingSurface(
        shape = DvShapes.pill,
        modifier = modifier
            .height(DvSpacing.pillHeight)
            .testTag(DvTestTags.FILE_PILL)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DvSpacing.clusterGap),
            modifier = Modifier.padding(horizontal = 8.dp)
        ) {
            DvIconButton(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = strings.backToFiles,
                onClick = onGoHome,
                modifier = Modifier.testTag(DvTestTags.FILE_PILL_BACK)
            )

            Spacer(modifier = Modifier.width(4.dp))

            Column(
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .widthIn(max = if (isCompactWidth) 170.dp else 440.dp)
                    .then(
                        if (onOpenFileInfo != null) {
                            Modifier
                                .clip(DvShapes.control)
                                .clickable(role = Role.Button, onClick = onOpenFileInfo)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        } else {
                            Modifier.padding(end = if (showPageNav) 4.dp else 10.dp)
                        }
                    )
            ) {
                DvFilenameText(
                    fileName = document.fileName,
                    color = colors.text,
                    style = DvType.fileName
                )
                Text(
                    text = subtitle,
                    color = colors.text3,
                    style = DvType.hint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (onOpenFileInfo != null) {
                Box(
                    modifier = Modifier
                        .clip(DvShapes.button)
                        .border(1.dp, colors.hairlineBorder, DvShapes.button)
                ) {
                    DvIconButton(
                        icon = Icons.Outlined.Info,
                        contentDescription = strings.fileInfoBtn,
                        size = DvIconButtonSize.COMPACT,
                        tintOverride = colors.accent,
                        backgroundOverride = colors.solid,
                        onClick = onOpenFileInfo,
                        modifier = Modifier.testTag(DvTestTags.FILE_PILL_INFO_BTN)
                    )
                }
            }

            if (showPageNav && totalPages > 1) {
                Spacer(modifier = Modifier.width(2.dp))
                DvIconButton(
                    icon = Icons.Default.ChevronLeft,
                    contentDescription = "${strings.pageWord} −",
                    size = DvIconButtonSize.COMPACT,
                    enabled = currentPageIndex > 0,
                    onClick = onPreviousPage
                )
                val badgeMod = if (onOpenPageNavigator != null) {
                    Modifier
                        .clip(DvShapes.control)
                        .background(colors.soft)
                        .clickable(role = Role.Button, onClick = onOpenPageNavigator)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                } else {
                    Modifier.padding(horizontal = 4.dp)
                }
                Text(
                    text = "${currentPageIndex + 1}/$totalPages",
                    color = colors.text2,
                    style = DvType.valueSmall,
                    modifier = badgeMod
                )
                DvIconButton(
                    icon = Icons.Default.ChevronRight,
                    contentDescription = "${strings.pageWord} +",
                    size = DvIconButtonSize.COMPACT,
                    enabled = currentPageIndex + 1 < totalPages,
                    onClick = onNextPage
                )
            }
        }
    }
}

/**
 * Top-right floating glass pill (`pill` 28dp, height 56dp):
 * Layers toggle, Share/Export menu, direct Presentation Mode button, and More menu
 * (Open another file, Theme toggle, Quick Guide, Settings).
 */
@Composable
fun ActionPill(
    isSidePanelOpen: Boolean,
    canExport: Boolean,
    themeMode: AppThemeMode,
    activeMenu: ActiveFloatingMenu,
    onSetActiveMenu: (ActiveFloatingMenu) -> Unit,
    onToggleSidePanel: () -> Unit,
    isAssistantOpen: Boolean = false,
    onToggleAssistant: (() -> Unit)? = null,
    onOpenFile: () -> Unit,
    onSaveToFile: () -> Unit = {},
    onSaveCopyAs: () -> Unit = {},
    onExportPng: () -> Unit,
    onExportJpg: () -> Unit,
    onExportPdf: () -> Unit,
    onOpenExportOptions: () -> Unit,
    onShareQuick: () -> Unit,
    onToggleTheme: () -> Unit,
    onEnterPresentation: () -> Unit,
    onOpenGuide: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenGisContext: (() -> Unit)? = null,
    onOpenVersionHistory: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val strings = LocalStrings.current
    val colors = LocalDvColors.current
    val isCompactWidth = LocalConfiguration.current.screenWidthDp < 720

    DvFloatingSurface(
        shape = DvShapes.pill,
        modifier = modifier.height(DvSpacing.pillHeight)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DvSpacing.clusterGap),
            modifier = Modifier.padding(horizontal = 8.dp)
        ) {
            if (isCompactWidth) {
                DvIconButton(
                    icon = Icons.Default.Layers,
                    contentDescription = strings.layers,
                    selected = isSidePanelOpen,
                    onClick = {
                        onSetActiveMenu(ActiveFloatingMenu.NONE)
                        onToggleSidePanel()
                    },
                    modifier = Modifier.testTag(DvTestTags.ACTION_PILL_LAYERS)
                )
            } else {
                DvTextButton(
                    text = strings.layers,
                    leadingIcon = Icons.Default.Layers,
                    selected = isSidePanelOpen,
                    onClick = {
                        onSetActiveMenu(ActiveFloatingMenu.NONE)
                        onToggleSidePanel()
                    },
                    modifier = Modifier.testTag(DvTestTags.ACTION_PILL_LAYERS)
                )
            }

            if (onToggleAssistant != null) {
                DvIconButton(
                    icon = Icons.Default.AutoAwesome,
                    contentDescription = strings.aiAssistantBtn,
                    selected = isAssistantOpen,
                    tintOverride = if (isAssistantOpen) colors.accent else colors.accent,
                    onClick = {
                        onSetActiveMenu(ActiveFloatingMenu.NONE)
                        onToggleAssistant()
                    }
                )
            }

            // Share / Export Menu
            Box {
                DvIconButton(
                    icon = Icons.Default.IosShare,
                    contentDescription = strings.exportBtn,
                    selected = activeMenu == ActiveFloatingMenu.SHARE,
                    enabled = canExport,
                    onClick = {
                        onSetActiveMenu(
                            if (activeMenu == ActiveFloatingMenu.SHARE) ActiveFloatingMenu.NONE
                            else ActiveFloatingMenu.SHARE
                        )
                    },
                    modifier = Modifier.testTag(DvTestTags.ACTION_PILL_SHARE)
                )
                if (activeMenu == ActiveFloatingMenu.SHARE) {
                    Popup(
                        alignment = Alignment.TopEnd,
                        onDismissRequest = { onSetActiveMenu(ActiveFloatingMenu.NONE) },
                        properties = PopupProperties(focusable = true)
                    ) {
                        Box(modifier = Modifier.padding(top = 56.dp)) {
                            DvMenuContainer(transformOrigin = TransformOrigin(0.82f, 0f)) {
                                DvTextButton(
                                    text = strings.saveToFile,
                                    leadingIcon = Icons.Default.Save,
                                    fillWidth = true,
                                    onClick = {
                                        onSetActiveMenu(ActiveFloatingMenu.NONE)
                                        onSaveToFile()
                                    }
                                )
                                DvTextButton(
                                    text = strings.saveCopyAs,
                                    leadingIcon = Icons.Default.SaveAs,
                                    fillWidth = true,
                                    onClick = {
                                        onSetActiveMenu(ActiveFloatingMenu.NONE)
                                        onSaveCopyAs()
                                    }
                                )
                                Box(
                                    modifier = Modifier
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                        .height(1.dp)
                                        .widthIn(min = 160.dp)
                                        .background(LocalDvColors.current.hairlineBorder)
                                )
                                DvTextButton(
                                    text = strings.exportAsPng,
                                    leadingIcon = Icons.Default.Image,
                                    fillWidth = true,
                                    onClick = {
                                        onSetActiveMenu(ActiveFloatingMenu.NONE)
                                        onExportPng()
                                    }
                                )
                                DvTextButton(
                                    text = strings.exportAsJpg,
                                    leadingIcon = Icons.Default.Image,
                                    fillWidth = true,
                                    onClick = {
                                        onSetActiveMenu(ActiveFloatingMenu.NONE)
                                        onExportJpg()
                                    }
                                )
                                DvTextButton(
                                    text = strings.exportAsPdf,
                                    leadingIcon = Icons.Default.PictureAsPdf,
                                    fillWidth = true,
                                    onClick = {
                                        onSetActiveMenu(ActiveFloatingMenu.NONE)
                                        onExportPdf()
                                    }
                                )
                                DvTextButton(
                                    text = strings.exportOptions,
                                    leadingIcon = Icons.Default.Tune,
                                    fillWidth = true,
                                    onClick = {
                                        onSetActiveMenu(ActiveFloatingMenu.NONE)
                                        onOpenExportOptions()
                                    }
                                )
                                DvTextButton(
                                    text = strings.shareWith,
                                    leadingIcon = Icons.Default.Share,
                                    fillWidth = true,
                                    onClick = {
                                        onSetActiveMenu(ActiveFloatingMenu.NONE)
                                        onShareQuick()
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Direct Presentation Mode button (replaces theme sun on canvas)
            DvIconButton(
                icon = Icons.Default.Fullscreen,
                contentDescription = strings.presentationMode,
                onClick = {
                    onSetActiveMenu(ActiveFloatingMenu.NONE)
                    onEnterPresentation()
                },
                modifier = Modifier.testTag(DvTestTags.ACTION_PILL_PRESENTATION)
            )

            // More Menu (Open file, Theme toggle, Quick Guide, Settings)
            Box {
                DvIconButton(
                    icon = Icons.Default.MoreHoriz,
                    contentDescription = strings.moreMenuTooltip,
                    selected = activeMenu == ActiveFloatingMenu.MORE,
                    onClick = {
                        onSetActiveMenu(
                            if (activeMenu == ActiveFloatingMenu.MORE) ActiveFloatingMenu.NONE
                            else ActiveFloatingMenu.MORE
                        )
                    },
                    modifier = Modifier.testTag(DvTestTags.ACTION_PILL_MORE)
                )
                if (activeMenu == ActiveFloatingMenu.MORE) {
                    Popup(
                        alignment = Alignment.TopEnd,
                        onDismissRequest = { onSetActiveMenu(ActiveFloatingMenu.NONE) },
                        properties = PopupProperties(focusable = true)
                    ) {
                        Box(modifier = Modifier.padding(top = 56.dp)) {
                            DvMenuContainer(transformOrigin = TransformOrigin(0.92f, 0f)) {
                                DvTextButton(
                                    text = strings.openFilePrimary,
                                    leadingIcon = Icons.Default.FolderOpen,
                                    fillWidth = true,
                                    onClick = {
                                        onSetActiveMenu(ActiveFloatingMenu.NONE)
                                        onOpenFile()
                                    }
                                )
                                DvTextButton(
                                    text = if (themeMode == AppThemeMode.DARK) strings.themeToLight else strings.themeToDark,
                                    leadingIcon = if (themeMode == AppThemeMode.DARK) Icons.Default.LightMode else Icons.Default.DarkMode,
                                    fillWidth = true,
                                    onClick = {
                                        onSetActiveMenu(ActiveFloatingMenu.NONE)
                                        onToggleTheme()
                                    }
                                )
                                DvTextButton(
                                    text = strings.helpBtn,
                                    leadingIcon = Icons.AutoMirrored.Filled.HelpOutline,
                                    fillWidth = true,
                                    onClick = {
                                        onSetActiveMenu(ActiveFloatingMenu.NONE)
                                        onOpenGuide()
                                    }
                                )
                                if (onOpenVersionHistory != null) {
                                    DvTextButton(
                                        text = strings.versionHistoryBtn,
                                        leadingIcon = Icons.Default.History,
                                        fillWidth = true,
                                        onClick = {
                                            onSetActiveMenu(ActiveFloatingMenu.NONE)
                                            onOpenVersionHistory()
                                        }
                                    )
                                }
                                if (onOpenGisContext != null) {
                                    DvTextButton(
                                        text = strings.gisOverlayTitle,
                                        leadingIcon = Icons.Default.Public,
                                        fillWidth = true,
                                        onClick = {
                                            onSetActiveMenu(ActiveFloatingMenu.NONE)
                                            onOpenGisContext()
                                        }
                                    )
                                }
                                DvTextButton(
                                    text = strings.settingsTitle,
                                    leadingIcon = Icons.Default.Settings,
                                    fillWidth = true,
                                    onClick = {
                                        onSetActiveMenu(ActiveFloatingMenu.NONE)
                                        onOpenSettings()
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
