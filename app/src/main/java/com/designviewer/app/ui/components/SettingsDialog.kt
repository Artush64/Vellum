package com.designviewer.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.designviewer.app.model.AppLanguage
import com.designviewer.app.model.AppSettings
import com.designviewer.app.model.AppThemeMode
import com.designviewer.app.model.CanvasBackdrop
import com.designviewer.app.model.WorkspaceProfile
import com.designviewer.app.ui.i18n.LocalStrings
import com.designviewer.app.ui.testing.DvTestTags
import com.designviewer.app.ui.theme.DvShapes
import com.designviewer.app.ui.theme.DvType
import com.designviewer.app.ui.theme.LocalDvColors
import java.text.DateFormat
import java.util.Date

@Composable
fun SettingsDialog(
    settings: AppSettings,
    diskCacheSizeBytes: Long,
    onUpdateSettings: (AppSettings) -> Unit,
    onApplyProfile: (WorkspaceProfile) -> Unit = {},
    onSaveCustomProfile: () -> Unit = {},
    onExportBackup: () -> Unit = {},
    onRestoreBackup: () -> Unit = {},
    onOpenInteractiveTour: () -> Unit = {},
    onClearCache: () -> Unit,
    onOpenBridgeSetup: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val strings = LocalStrings.current
    val colors = LocalDvColors.current

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BoxWithConstraints(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 20.dp)
        ) {
            val isTwoColumn = maxWidth >= 640.dp
            DvAnimatedDialogSurface(
                modifier = Modifier
                    .widthIn(min = 340.dp, max = if (isTwoColumn) 720.dp else 500.dp)
                    .testTag(DvTestTags.SETTINGS_DIALOG)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = strings.settingsTitle,
                            color = colors.text,
                            style = DvType.title
                        )
                        DvIconButton(
                            icon = Icons.Default.Close,
                            contentDescription = strings.close,
                            size = DvIconButtonSize.COMPACT,
                            onClick = onDismiss,
                            modifier = Modifier.testTag(DvTestTags.SETTINGS_CLOSE_BTN)
                        )
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    val appearanceColumn: @Composable () -> Unit = {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            SettingGroup(label = strings.workspaceProfileLabel) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    DvSegmented(
                                        options = listOf(
                                            WorkspaceProfile.ARCHITECT_CAD to strings.profileCad,
                                            WorkspaceProfile.FIELD_SITE to strings.profileSite,
                                            WorkspaceProfile.PRESENTATION to strings.profilePresent,
                                            WorkspaceProfile.CUSTOM to strings.profileCustom
                                        ),
                                        selected = settings.activeProfile,
                                        onSelect = onApplyProfile,
                                        equalWidth = true,
                                        optionTag = { DvTestTags.settingsProfile(it.name) },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Row(
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        DvTextButton(
                                            text = strings.saveCustomProfileBtn,
                                            height = 36.dp,
                                            onClick = onSaveCustomProfile
                                        )
                                        DvTextButton(
                                            text = strings.watchInteractiveTourBtn,
                                            height = 36.dp,
                                            onClick = {
                                                onDismiss()
                                                onOpenInteractiveTour()
                                            }
                                        )
                                    }
                                }
                            }

                            SettingGroup(label = strings.languageLabel) {
                                DvSegmented(
                                    options = AppLanguage.entries.map { it to it.label },
                                    selected = settings.language,
                                    onSelect = { onUpdateSettings(settings.copy(language = it)) },
                                    equalWidth = true,
                                    optionTag = { DvTestTags.settingsLang(it.name) },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }

                            SettingGroup(label = strings.themeLabel) {
                                DvSegmented(
                                    options = listOf(
                                        AppThemeMode.DARK to strings.themeDark,
                                        AppThemeMode.LIGHT to strings.themeLight
                                    ),
                                    selected = settings.themeMode,
                                    onSelect = { onUpdateSettings(settings.copy(themeMode = it)) },
                                    equalWidth = true,
                                    optionTag = { DvTestTags.settingsTheme(it.name) },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }

                            SettingGroup(label = strings.backdropLabel) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    SettingToggleRow(
                                        title = strings.followsThemeLabel,
                                        subtitle = null,
                                        checked = settings.backdropFollowsTheme,
                                        onCheckedChange = { follow ->
                                            onUpdateSettings(settings.copy(backdropFollowsTheme = follow))
                                        }
                                    )
                                    val effectiveBackdrop = if (settings.backdropFollowsTheme) {
                                        if (settings.themeMode == AppThemeMode.DARK) CanvasBackdrop.DARK else CanvasBackdrop.LIGHT
                                    } else {
                                        settings.backdrop
                                    }
                                    DvSegmented(
                                        options = listOf(
                                            CanvasBackdrop.DARK to strings.backdropDark,
                                            CanvasBackdrop.MID_GRAY to strings.backdropGray,
                                            CanvasBackdrop.LIGHT to strings.backdropLight,
                                            CanvasBackdrop.WHITE to strings.backdropWhite
                                        ),
                                        selected = effectiveBackdrop,
                                        onSelect = {
                                            onUpdateSettings(settings.copy(backdrop = it, backdropFollowsTheme = false))
                                        },
                                        equalWidth = true,
                                        enabled = !settings.backdropFollowsTheme,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }

                    val behaviorColumn: @Composable () -> Unit = {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(DvShapes.card)
                                    .background(colors.soft)
                                    .padding(horizontal = 14.dp, vertical = 8.dp)
                            ) {
                                SettingToggleRow(
                                    title = strings.gridLabel,
                                    subtitle = null,
                                    checked = settings.showGrid,
                                    onCheckedChange = { onUpdateSettings(settings.copy(showGrid = it)) }
                                )
                                SettingToggleRow(
                                    title = strings.rulersLabel,
                                    subtitle = null,
                                    checked = settings.showRulers,
                                    onCheckedChange = { onUpdateSettings(settings.copy(showRulers = it)) }
                                )
                                SettingToggleRow(
                                    title = strings.palmRejectionLabel,
                                    subtitle = strings.palmRejectionSub,
                                    checked = settings.palmRejection,
                                    onCheckedChange = { onUpdateSettings(settings.copy(palmRejection = it)) }
                                )
                                SettingToggleRow(
                                    title = strings.autoCollapsePanelLabel,
                                    subtitle = strings.autoCollapsePanelSub,
                                    checked = settings.autoCollapsePanelOnTool,
                                    onCheckedChange = { onUpdateSettings(settings.copy(autoCollapsePanelOnTool = it)) }
                                )
                                SettingToggleRow(
                                    title = strings.toolRailRightLabel,
                                    subtitle = strings.toolRailRightSub,
                                    checked = settings.toolRailOnRight,
                                    onCheckedChange = { onUpdateSettings(settings.copy(toolRailOnRight = it)) }
                                )
                                SettingToggleRow(
                                    title = strings.bridgeEnableLabel,
                                    subtitle = strings.bridgeEnableSub,
                                    checked = settings.enableDesktopBridge,
                                    onCheckedChange = { onUpdateSettings(settings.copy(enableDesktopBridge = it)) }
                                )
                                Row(
                                    horizontalArrangement = Arrangement.End,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 4.dp)
                                ) {
                                    DvTextButton(
                                        text = strings.bridgeOpenSetupBtn,
                                        primary = settings.enableDesktopBridge,
                                        onClick = {
                                            onDismiss()
                                            onOpenBridgeSetup()
                                        }
                                    )
                                }
                            }

                            // Upcoming feature preview: AI Project Assistant (deferred cleanly)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(DvShapes.card)
                                    .background(colors.soft)
                                    .border(1.dp, colors.hairlineBorder, DvShapes.card)
                                    .padding(horizontal = 14.dp, vertical = 10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    tint = colors.accent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = strings.aiSettingsTitle,
                                        color = colors.text,
                                        style = DvType.bodyMedium
                                    )
                                    Text(
                                        text = strings.aiAssistantSubtitle,
                                        color = colors.text2,
                                        style = DvType.hint
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(DvShapes.pill)
                                        .background(colors.accentTint)
                                        .border(1.dp, colors.accent.copy(alpha = 0.45f), DvShapes.pill)
                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = strings.comingSoonBadge,
                                        color = colors.accent,
                                        style = DvType.hintMedium
                                    )
                                }
                            }

                            // Render cache info + neutral clear button (C3)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(DvShapes.card)
                                    .background(colors.soft)
                                    .padding(horizontal = 14.dp, vertical = 10.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = strings.renderCacheLabel,
                                        color = colors.text,
                                        style = DvType.bodyMedium
                                    )
                                    Text(
                                        text = formatCacheBytes(diskCacheSizeBytes),
                                        color = colors.text2,
                                        style = DvType.valueSmall
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                DvTextButton(
                                    text = strings.clearCacheBtn,
                                    enabled = diskCacheSizeBytes > 0L,
                                    onClick = onClearCache,
                                    modifier = Modifier
                                        .clip(DvShapes.button)
                                        .background(colors.hover)
                                )
                            }

                            // Automated Cloud-Folder & Local Backup (offline-safe .zip)
                            SettingGroup(label = strings.backupSectionTitle) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(DvShapes.card)
                                        .background(colors.soft)
                                        .padding(horizontal = 14.dp, vertical = 10.dp)
                                ) {
                                    SettingToggleRow(
                                        title = strings.autoBackupLabel,
                                        subtitle = strings.autoBackupSub,
                                        checked = settings.autoBackupEnabled,
                                        onCheckedChange = { enabled ->
                                            onUpdateSettings(settings.copy(autoBackupEnabled = enabled))
                                        }
                                    )
                                    val stampText = if (settings.lastBackupMs > 0L) {
                                        "${strings.lastBackupLabel}: ${DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(settings.lastBackupMs))}"
                                    } else {
                                        strings.backupNeverLabel
                                    }
                                    Text(
                                        text = stampText,
                                        color = colors.text3,
                                        style = DvType.hint
                                    )
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        DvTextButton(
                                            text = strings.backupNowBtn,
                                            primary = true,
                                            height = 38.dp,
                                            onClick = onExportBackup,
                                            modifier = Modifier.weight(1f)
                                        )
                                        DvTextButton(
                                            text = strings.restoreBackupBtn,
                                            height = 38.dp,
                                            onClick = onRestoreBackup,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState())
                    ) {
                        if (isTwoColumn) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(20.dp),
                                verticalAlignment = Alignment.Top,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Box(modifier = Modifier.weight(1f)) { appearanceColumn() }
                                Box(modifier = Modifier.weight(1f)) { behaviorColumn() }
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                appearanceColumn()
                                behaviorColumn()
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingGroup(
    label: String,
    content: @Composable () -> Unit
) {
    val colors = LocalDvColors.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = label,
            color = colors.text2,
            style = DvType.hintMedium
        )
        content()
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String?,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val colors = LocalDvColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                color = colors.text,
                style = DvType.bodyMedium
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    color = colors.text2,
                    style = DvType.hint
                )
            }
        }
        DvSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

private fun formatCacheBytes(bytes: Long): String {
    return when {
        bytes <= 0L -> "0 KB"
        bytes < 1024L * 1024L -> "${(bytes / 1024L).coerceAtLeast(1L)} KB"
        else -> String.format("%.1f MB", bytes / (1024.0 * 1024.0))
    }
}
