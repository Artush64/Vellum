package com.designviewer.app.ui.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Workspaces
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderCopy
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.designviewer.app.model.AppThemeMode
import com.designviewer.app.ui.components.DesignViewerLogoMark
import com.designviewer.app.ui.components.DvIconButton
import com.designviewer.app.ui.components.DvIconButtonSize
import com.designviewer.app.ui.components.DvSegmented
import com.designviewer.app.ui.i18n.LocalStrings
import com.designviewer.app.ui.theme.DvShapes
import com.designviewer.app.ui.theme.DvType
import com.designviewer.app.ui.theme.LocalDvColors
import com.designviewer.app.ui.theme.LocalDvMotion
import com.designviewer.app.ui.testing.DvTestTags

enum class HomeNavSection {
    ALL,
    PINNED,
    RECENT,
    PROJECTS
}

/**
 * Collapsible Concepts / Shapr3D-inspired left sidebar (`248.dp` expanded <-> `72.dp` icon rail).
 * Contains logo & collapse toggle at top, All/Pinned/Recent/Projects nav, Quick Guide below hairline,
 * and Settings pinned at bottom.
 */
@Composable
fun HomeSidebar(
    selectedSection: HomeNavSection,
    totalCount: Int,
    pinnedCount: Int,
    projectsCount: Int = 0,
    showBridgeSync: Boolean = false,
    themeMode: AppThemeMode = AppThemeMode.DARK,
    isCollapsed: Boolean,
    showCollapseButton: Boolean,
    onSelectSection: (HomeNavSection) -> Unit,
    onToggleCollapse: () -> Unit,
    onToggleTheme: () -> Unit = {},
    onOpenGuide: () -> Unit,
    onOpenInteractiveTour: () -> Unit = {},
    onOpenBatchExport: () -> Unit = {},
    onOpenBridgeSync: () -> Unit = {},
    onOpenSettings: () -> Unit,
    logoModifier: Modifier = Modifier,
    modifier: Modifier = Modifier
) {
    val colors = LocalDvColors.current
    val motion = LocalDvMotion.current
    val strings = LocalStrings.current

    val sidebarWidth by animateDpAsState(
        targetValue = if (isCollapsed) 72.dp else 248.dp,
        animationSpec = motion.crispSpring(),
        label = "homeSidebarWidth"
    )

    Row(
        modifier = modifier
            .testTag(DvTestTags.HOME_SIDEBAR)
            .width(sidebarWidth)
            .fillMaxHeight()
            .background(colors.sidebarSurface)
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = if (isCollapsed) 10.dp else 14.dp, vertical = 16.dp)
        ) {
            // ---- Top: Brand Logo + Name + Collapse/Expand button ----
            if (isCollapsed) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    DesignViewerLogoMark(size = 34.dp, modifier = logoModifier)
                    if (showCollapseButton) {
                        DvIconButton(
                            icon = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = strings.expandSidebar,
                            size = DvIconButtonSize.LARGE,
                            onClick = onToggleCollapse,
                            modifier = Modifier.testTag(DvTestTags.HOME_SIDEBAR_COLLAPSE)
                        )
                    }
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 2.dp, bottom = 4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(9.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        DesignViewerLogoMark(size = 30.dp, modifier = logoModifier)
                        Text(
                            text = strings.appName,
                            color = colors.text,
                            style = DvType.title.copy(fontSize = 16.sp),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    if (showCollapseButton) {
                        DvIconButton(
                            icon = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = strings.collapseSidebar,
                            size = DvIconButtonSize.COMPACT,
                            onClick = onToggleCollapse,
                            modifier = Modifier.testTag(DvTestTags.HOME_SIDEBAR_COLLAPSE)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // ---- Primary Navigation Items ----
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SidebarNavItem(
                    icon = Icons.Default.FolderCopy,
                    label = strings.allFilesNav,
                    badgeCount = totalCount.takeIf { it > 0 },
                    selected = selectedSection == HomeNavSection.ALL,
                    collapsed = isCollapsed,
                    onClick = { onSelectSection(HomeNavSection.ALL) },
                    modifier = Modifier.testTag(DvTestTags.HOME_NAV_ALL)
                )
                SidebarNavItem(
                    icon = Icons.Default.PushPin,
                    label = strings.pinned,
                    badgeCount = pinnedCount.takeIf { it > 0 },
                    selected = selectedSection == HomeNavSection.PINNED,
                    collapsed = isCollapsed,
                    onClick = { onSelectSection(HomeNavSection.PINNED) },
                    modifier = Modifier.testTag(DvTestTags.HOME_NAV_PINNED)
                )
                SidebarNavItem(
                    icon = Icons.Default.History,
                    label = strings.recentSection,
                    badgeCount = null,
                    selected = selectedSection == HomeNavSection.RECENT,
                    collapsed = isCollapsed,
                    onClick = { onSelectSection(HomeNavSection.RECENT) },
                    modifier = Modifier.testTag(DvTestTags.HOME_NAV_RECENT)
                )
                SidebarNavItem(
                    icon = Icons.Default.Workspaces,
                    label = strings.projectsNav,
                    badgeCount = projectsCount.takeIf { it > 0 },
                    selected = selectedSection == HomeNavSection.PROJECTS,
                    collapsed = isCollapsed,
                    onClick = { onSelectSection(HomeNavSection.PROJECTS) },
                    modifier = Modifier.testTag(DvTestTags.HOME_NAV_PROJECTS)
                )
            }

            // ---- Subtle 1.dp Hairline Separator ----
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 14.dp, horizontal = 4.dp)
                    .height(1.dp)
                    .background(colors.hairlineBorder)
            )

            // ---- Secondary: Quick Guide, Video Walkthrough, Batch Export & Optional Laptop Bridge ----
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SidebarNavItem(
                    icon = Icons.AutoMirrored.Filled.HelpOutline,
                    label = strings.quickGuideBtn,
                    badgeCount = null,
                    selected = false,
                    collapsed = isCollapsed,
                    onClick = onOpenGuide
                )
                SidebarNavItem(
                    icon = Icons.Default.PlayArrow,
                    label = strings.interactiveTourNav,
                    badgeCount = null,
                    selected = false,
                    collapsed = isCollapsed,
                    onClick = onOpenInteractiveTour
                )
                SidebarNavItem(
                    icon = Icons.Default.Download,
                    label = strings.batchExportBtn,
                    badgeCount = null,
                    selected = false,
                    collapsed = isCollapsed,
                    onClick = onOpenBatchExport
                )
                if (showBridgeSync) {
                    SidebarNavItem(
                        icon = Icons.Default.CloudSync,
                        label = strings.bridgeSidebarNav,
                        badgeCount = null,
                        selected = false,
                        collapsed = isCollapsed,
                        onClick = onOpenBridgeSync
                    )
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            // ---- Bottom-Pinned: Theme Switch + Settings ----
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp, horizontal = 4.dp)
                    .height(1.dp)
                    .background(colors.hairlineBorder)
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (isCollapsed) {
                    SidebarNavItem(
                        icon = if (themeMode == AppThemeMode.DARK) Icons.Default.LightMode else Icons.Default.DarkMode,
                        label = if (themeMode == AppThemeMode.DARK) strings.themeToLight else strings.themeToDark,
                        badgeCount = null,
                        selected = false,
                        collapsed = true,
                        onClick = onToggleTheme
                    )
                } else {
                    DvSegmented(
                        options = listOf(
                            AppThemeMode.DARK to strings.darkShort,
                            AppThemeMode.LIGHT to strings.lightShort
                        ),
                        selected = themeMode,
                        onSelect = { target ->
                            if (target != themeMode) onToggleTheme()
                        },
                        equalWidth = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                SidebarNavItem(
                    icon = Icons.Default.Settings,
                    label = strings.settingsTitle,
                    badgeCount = null,
                    selected = false,
                    collapsed = isCollapsed,
                    onClick = onOpenSettings,
                    modifier = Modifier.testTag(DvTestTags.HOME_OPEN_SETTINGS)
                )
            }
        }

        // Subtle 1.dp hairline separating sidebar from main gallery canvas
        Box(
            modifier = Modifier
                .width(1.dp)
                .fillMaxHeight()
                .background(colors.hairlineBorder)
        )
    }
}

@Composable
private fun SidebarNavItem(
    icon: ImageVector,
    label: String,
    badgeCount: Int?,
    selected: Boolean,
    collapsed: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalDvColors.current
    val motion = LocalDvMotion.current
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()

    val bg by animateColorAsState(
        targetValue = when {
            selected -> colors.accentTint
            isHovered -> colors.hover
            else -> Color.Transparent
        },
        animationSpec = tween(motion.fastMs),
        label = "sidebarItemBg"
    )
    val fg by animateColorAsState(
        targetValue = when {
            selected -> colors.accent
            isHovered -> colors.text
            else -> colors.text2
        },
        animationSpec = tween(motion.fastMs),
        label = "sidebarItemFg"
    )

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (collapsed) Arrangement.Center else Arrangement.Start,
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(DvShapes.control)
            .background(bg)
            .hoverable(interactionSource)
            .clickable(
                role = Role.Tab,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .semantics { this.selected = selected }
            .padding(horizontal = if (collapsed) 0.dp else 12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = fg,
            modifier = Modifier.size(21.dp)
        )
        if (!collapsed) {
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = label,
                color = if (selected) colors.text else fg,
                style = if (selected) DvType.bodySemiBold else DvType.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (badgeCount != null) {
                Text(
                    text = badgeCount.toString(),
                    color = if (selected) colors.accent else colors.text3,
                    style = DvType.cardMeta
                )
            }
        }
    }
}
