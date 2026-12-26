package com.designviewer.app.ui.home

import androidx.activity.compose.BackHandler
import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GridView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.designviewer.app.android.ProjectWorkspace
import com.designviewer.app.android.RecentFileEntry
import com.designviewer.app.android.WorkspaceDocumentRef
import com.designviewer.app.model.AppLanguage
import com.designviewer.app.model.AppThemeMode
import com.designviewer.app.model.DesignFormat
import com.designviewer.app.ui.components.DesignViewerLogoMark
import com.designviewer.app.ui.components.DvIconButton
import com.designviewer.app.ui.motion.SectionTransition
import com.designviewer.app.ui.motion.revealAnchor
import com.designviewer.app.ui.motion.staggerIn
import com.designviewer.app.ui.components.DvIconButtonSize
import com.designviewer.app.ui.components.DvMenuContainer
import com.designviewer.app.ui.components.DvTextButton
import com.designviewer.app.ui.components.FormatMiniIcon
import com.designviewer.app.ui.components.shortFormatCode
import com.designviewer.app.ui.i18n.LocalStrings
import com.designviewer.app.ui.theme.DvShapes
import com.designviewer.app.ui.theme.DvType
import com.designviewer.app.ui.theme.LocalDvColors
import com.designviewer.app.ui.theme.LocalDvMotion
import com.designviewer.app.ui.theme.formatBadgeColor
import com.designviewer.app.ui.testing.DvTestTags
import kotlinx.coroutines.launch

enum class HomeSortOption {
    LAST_OPENED,
    NAME,
    FILE_TYPE
}

enum class HomeViewMode {
    GRID,
    LIST
}

private const val RECENT_HOME_FILE_LIMIT = 6

private fun mostRecentHomeFiles(files: List<RecentFileEntry>): List<RecentFileEntry> =
    files.sortedWith(
        compareByDescending<RecentFileEntry> { it.lastOpenedMs }.thenBy { it.uriString }
    ).take(RECENT_HOME_FILE_LIMIT)

internal fun filterAndSortHomeFiles(
    files: List<RecentFileEntry>,
    navSection: HomeNavSection,
    selectedFormat: DesignFormat?,
    searchQuery: String,
    sortOption: HomeSortOption
): List<RecentFileEntry> {
    val q = searchQuery.trim()
    val recentUris = if (navSection == HomeNavSection.RECENT) {
        mostRecentHomeFiles(files).mapTo(HashSet()) { it.uriString }
    } else {
        emptySet()
    }
    val filtered = files.filter { entry ->
        val navOk = when (navSection) {
            HomeNavSection.ALL -> true
            HomeNavSection.PINNED -> entry.isPinned
            HomeNavSection.RECENT -> entry.uriString in recentUris
            HomeNavSection.PROJECTS -> false
        }
        val fmtOk = selectedFormat == null || resolveHomeFormat(entry) == selectedFormat
        val queryOk = q.isEmpty() ||
            entry.fileName.contains(q, ignoreCase = true) ||
            entry.formatName.contains(q, ignoreCase = true)
        navOk && fmtOk && queryOk
    }
    return when (sortOption) {
        HomeSortOption.LAST_OPENED -> filtered.sortedByDescending { it.lastOpenedMs }
        HomeSortOption.NAME -> filtered.sortedBy { it.fileName.lowercase() }
        HomeSortOption.FILE_TYPE -> filtered.sortedWith(
            compareBy<RecentFileEntry> { resolveHomeFormat(it).displayName }
                .thenBy { it.fileName.lowercase() }
        )
    }
}

/**
 * Calm tablet-first Studio Gallery Home Screen (inspired by Concepts, Shapr3D, Morpholio Trace & Adobe Fresco).
 * Landscape: collapsible left sidebar (`224.dp` <-> `72.dp`) + top search & open bar + pill format filters +
 * sort/view controls + horizontal Pinned section + 3/4-column 16:10 thumbnail gallery (or Compact List).
 * Portrait: ModalNavigationDrawer + 2-column gallery.
 */
@Composable
fun HomeScreen(
    recentFiles: List<RecentFileEntry>,
    thumbnailRevision: Int,
    currentLanguage: AppLanguage,
    themeMode: AppThemeMode,
    loadThumbnail: (String) -> Bitmap?,
    onOpenFile: () -> Unit,
    onOpenRecent: (RecentFileEntry) -> Unit,
    onTogglePinRecent: (String) -> Unit,
    onRemoveRecent: (String) -> Unit,
    onClearRecents: () -> Unit,
    onToggleTheme: () -> Unit,
    onSelectLanguage: (AppLanguage) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenGuide: () -> Unit,
    onOpenInteractiveTour: () -> Unit = {},
    onOpenBatchExport: () -> Unit = {},
    showBridgeSync: Boolean = false,
    onOpenBridgeSync: () -> Unit = {},
    workspaces: List<ProjectWorkspace> = emptyList(),
    onCreateWorkspace: (String) -> Unit = {},
    onDeleteWorkspace: (String) -> Unit = {},
    onAttachRecentToWorkspace: (String, RecentFileEntry) -> Unit = { _, _ -> },
    onOpenWorkspaceDoc: (WorkspaceDocumentRef) -> Unit = {},
    onExportWorkspaceZip: (ProjectWorkspace) -> Unit = {},
    onImportWorkspaceZip: () -> Unit = {},
    onRelinkDocument: (String, WorkspaceDocumentRef) -> Unit = { _, _ -> },
    onRevealOrigin: (Offset) -> Unit = {},
    logoModifier: Modifier = Modifier,
    modifier: Modifier = Modifier
) {
    val colors = LocalDvColors.current
    val scope = rememberCoroutineScope()

    var selectedNav by rememberSaveable { mutableStateOf(HomeNavSection.ALL) }
    var isSidebarCollapsed by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedFormat by rememberSaveable { mutableStateOf<DesignFormat?>(null) }
    var sortOption by rememberSaveable { mutableStateOf(HomeSortOption.LAST_OPENED) }
    var viewMode by rememberSaveable { mutableStateOf(HomeViewMode.GRID) }

    BackHandler(enabled = selectedNav != HomeNavSection.ALL) {
        selectedNav = HomeNavSection.ALL
    }

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)

    val totalCount = recentFiles.size
    val pinnedCount = remember(recentFiles) { recentFiles.count { it.isPinned } }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(colors.homeBg)
            .testTag(DvTestTags.HOME_SCREEN)
    ) {
        val isExpandedTablet = maxWidth >= 840.dp
        val isMediumSplitScreen = maxWidth >= 600.dp && !isExpandedTablet
        val showRailOrSidebar = isExpandedTablet || isMediumSplitScreen

        val mainContent: @Composable () -> Unit = {
            HomeMainContent(
                recentFiles = recentFiles,
                thumbnailRevision = thumbnailRevision,
                currentLanguage = currentLanguage,
                selectedNav = selectedNav,
                searchQuery = searchQuery,
                selectedFormat = selectedFormat,
                sortOption = sortOption,
                viewMode = viewMode,
                isLandscapeTablet = isExpandedTablet,
                showDrawerButton = !showRailOrSidebar,
                loadThumbnail = loadThumbnail,
                workspaces = workspaces,
                onCreateWorkspace = onCreateWorkspace,
                onDeleteWorkspace = onDeleteWorkspace,
                onAttachRecentToWorkspace = onAttachRecentToWorkspace,
                onOpenWorkspaceDoc = onOpenWorkspaceDoc,
                onExportWorkspaceZip = onExportWorkspaceZip,
                onImportWorkspaceZip = onImportWorkspaceZip,
                onRelinkDocument = onRelinkDocument,
                onOpenDrawer = { scope.launch { drawerState.open() } },
                onSearchQueryChange = { searchQuery = it },
                onSelectFormat = { selectedFormat = it },
                onSelectSort = { sortOption = it },
                onSelectViewMode = { viewMode = it },
                onOpenFile = onOpenFile,
                onOpenRecent = onOpenRecent,
                onTogglePinRecent = onTogglePinRecent,
                onRemoveRecent = onRemoveRecent,
                onClearRecents = onClearRecents,
                onOpenGuide = onOpenGuide,
                onOpenBatchExport = onOpenBatchExport,
                onRevealOrigin = onRevealOrigin,
                logoModifier = logoModifier,
                onResetFilters = {
                    searchQuery = ""
                    selectedFormat = null
                    if (selectedNav == HomeNavSection.PINNED && pinnedCount == 0) {
                        selectedNav = HomeNavSection.ALL
                    }
                }
            )
        }

        if (showRailOrSidebar) {
            Row(modifier = Modifier.fillMaxSize()) {
                HomeSidebar(
                    selectedSection = selectedNav,
                    totalCount = totalCount,
                    pinnedCount = pinnedCount,
                    projectsCount = workspaces.size,
                    showBridgeSync = showBridgeSync,
                    themeMode = themeMode,
                    isCollapsed = if (isMediumSplitScreen) true else isSidebarCollapsed,
                    showCollapseButton = isExpandedTablet,
                    onSelectSection = { selectedNav = it },
                    onToggleCollapse = { isSidebarCollapsed = !isSidebarCollapsed },
                    onToggleTheme = onToggleTheme,
                    onOpenGuide = onOpenGuide,
                    onOpenInteractiveTour = onOpenInteractiveTour,
                    onOpenBatchExport = onOpenBatchExport,
                    onOpenBridgeSync = onOpenBridgeSync,
                    onOpenSettings = onOpenSettings,
                    logoModifier = logoModifier
                )
                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    mainContent()
                }
            }
        } else {
            ModalNavigationDrawer(
                drawerState = drawerState,
                drawerContent = {
                    ModalDrawerSheet(
                        drawerContainerColor = colors.sidebarSurface,
                        modifier = Modifier.width(248.dp)
                    ) {
                        HomeSidebar(
                            selectedSection = selectedNav,
                            totalCount = totalCount,
                            pinnedCount = pinnedCount,
                            projectsCount = workspaces.size,
                            showBridgeSync = showBridgeSync,
                            themeMode = themeMode,
                            isCollapsed = false,
                            showCollapseButton = false,
                            onSelectSection = {
                                selectedNav = it
                                scope.launch { drawerState.close() }
                            },
                            onToggleCollapse = {},
                            onToggleTheme = onToggleTheme,
                            onOpenGuide = {
                                scope.launch { drawerState.close() }
                                onOpenGuide()
                            },
                            onOpenInteractiveTour = {
                                scope.launch { drawerState.close() }
                                onOpenInteractiveTour()
                            },
                            onOpenBatchExport = {
                                scope.launch { drawerState.close() }
                                onOpenBatchExport()
                            },
                            onOpenBridgeSync = {
                                scope.launch { drawerState.close() }
                                onOpenBridgeSync()
                            },
                            onOpenSettings = {
                                scope.launch { drawerState.close() }
                                onOpenSettings()
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            ) {
                mainContent()
            }
        }
    }
}

@Composable
private fun HomeMainContent(
    recentFiles: List<RecentFileEntry>,
    thumbnailRevision: Int,
    currentLanguage: AppLanguage,
    selectedNav: HomeNavSection,
    searchQuery: String,
    selectedFormat: DesignFormat?,
    sortOption: HomeSortOption,
    viewMode: HomeViewMode,
    isLandscapeTablet: Boolean,
    showDrawerButton: Boolean,
    loadThumbnail: (String) -> Bitmap?,
    workspaces: List<ProjectWorkspace>,
    onCreateWorkspace: (String) -> Unit,
    onDeleteWorkspace: (String) -> Unit,
    onAttachRecentToWorkspace: (String, RecentFileEntry) -> Unit,
    onOpenWorkspaceDoc: (WorkspaceDocumentRef) -> Unit,
    onExportWorkspaceZip: (ProjectWorkspace) -> Unit,
    onImportWorkspaceZip: () -> Unit,
    onRelinkDocument: (String, WorkspaceDocumentRef) -> Unit,
    onOpenDrawer: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSelectFormat: (DesignFormat?) -> Unit,
    onSelectSort: (HomeSortOption) -> Unit,
    onSelectViewMode: (HomeViewMode) -> Unit,
    onOpenFile: () -> Unit,
    onOpenRecent: (RecentFileEntry) -> Unit,
    onTogglePinRecent: (String) -> Unit,
    onRemoveRecent: (String) -> Unit,
    onClearRecents: () -> Unit = {},
    onOpenGuide: () -> Unit,
    onOpenBatchExport: () -> Unit = {},
    onRevealOrigin: (Offset) -> Unit = {},
    logoModifier: Modifier = Modifier,
    onResetFilters: () -> Unit
) {
    val colors = LocalDvColors.current
    val strings = LocalStrings.current
    val openFileAnchorCenter = remember { object { var value = Offset.Unspecified } }

    val displayedFiles = remember(recentFiles, selectedNav, selectedFormat, searchQuery, sortOption) {
        filterAndSortHomeFiles(recentFiles, selectedNav, selectedFormat, searchQuery, sortOption)
    }

    // Count files per format in the active nav section so filter pills only show formats with >= 1 file
    val sectionBaseFiles = remember(recentFiles, selectedNav) {
        when (selectedNav) {
            HomeNavSection.PINNED -> recentFiles.filter { it.isPinned }
            HomeNavSection.RECENT -> mostRecentHomeFiles(recentFiles)
            else -> recentFiles
        }
    }
    val formatCounts = remember(sectionBaseFiles) {
        sectionBaseFiles.groupingBy { resolveHomeFormat(it) }.eachCount()
    }
    val orderedFormats = remember {
        listOf(
            DesignFormat.AI,
            DesignFormat.PDF,
            DesignFormat.PSD,
            DesignFormat.INDD,
            DesignFormat.IDML,
            DesignFormat.SVG,
            DesignFormat.TIFF,
            DesignFormat.JPEG,
            DesignFormat.ARCHICAD_3D
        )
    }
    val populatedFormats = remember(formatCounts, selectedFormat) {
        orderedFormats.filter { fmt -> (formatCounts[fmt] ?: 0) > 0 || fmt == selectedFormat }
    }

    // Horizontal Pinned carousel only in "All files" when pinned files exist (never duplicated in Pinned tab)
    val pinnedCarouselFiles = remember(displayedFiles, selectedNav) {
        if (selectedNav == HomeNavSection.ALL) displayedFiles.filter { it.isPinned } else emptyList()
    }
    val mainSectionFiles = remember(displayedFiles, selectedNav) {
        when (selectedNav) {
            HomeNavSection.ALL -> {
                val unpinned = displayedFiles.filterNot { it.isPinned }
                unpinned.ifEmpty { emptyList() }
            }
            HomeNavSection.PINNED -> displayedFiles
            HomeNavSection.RECENT -> displayedFiles
            HomeNavSection.PROJECTS -> emptyList()
        }
    }

    val mainSectionTitle = when (selectedNav) {
        HomeNavSection.ALL -> strings.recentFilesSection
        HomeNavSection.PINNED -> strings.pinnedFilesSection
        HomeNavSection.RECENT -> strings.recentFilesSection
        HomeNavSection.PROJECTS -> strings.projectsNav
    }

    val horizontalPad = if (isLandscapeTablet) 32.dp else 18.dp

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = horizontalPad)
    ) {
        Spacer(modifier = Modifier.height(18.dp))

        // ---- 1. Calm Top Bar: Search on Left, Primary "Bestand openen" on Right ----
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            if (showDrawerButton) {
                DvIconButton(
                    icon = androidx.compose.material.icons.Icons.Default.Menu,
                    contentDescription = strings.expandSidebar,
                    size = DvIconButtonSize.LARGE,
                    onClick = onOpenDrawer,
                    modifier = logoModifier
                )
            }

            HomeSearchBar(
                query = searchQuery,
                placeholder = strings.searchRecent,
                onQueryChange = onSearchQueryChange,
                modifier = Modifier
                    .weight(1f)
                    .widthIn(max = 560.dp)
                    .staggerIn(0)
            )

            Spacer(modifier = Modifier.weight(0.05f, fill = false))

            if (recentFiles.isNotEmpty()) {
                DvTextButton(
                    text = strings.batchExportBtn,
                    leadingIcon = Icons.Default.Download,
                    height = 48.dp,
                    onClick = onOpenBatchExport,
                    modifier = Modifier.staggerIn(1)
                )
            }

            DvTextButton(
                text = strings.openFilePrimary,
                leadingIcon = Icons.Default.FolderOpen,
                primary = true,
                height = 48.dp,
                onClick = {
                    onRevealOrigin(openFileAnchorCenter.value)
                    onOpenFile()
                },
                modifier = Modifier
                    .revealAnchor { openFileAnchorCenter.value = it }
                    .testTag(DvTestTags.HOME_OPEN_FILE_BTN)
                    .staggerIn(2)
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        // ---- 2. Filter Bar: Pill Format Chips Left, Sort & Grid/List Toggle Right ----
        if (selectedNav != HomeNavSection.PROJECTS) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (populatedFormats.size > 1 || selectedFormat != null) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState())
                    ) {
                        FormatFilterPill(
                            label = strings.allFormatsFilter,
                            format = null,
                            count = sectionBaseFiles.size,
                            selected = selectedFormat == null,
                            onClick = { onSelectFormat(null) }
                        )
                        populatedFormats.forEach { fmt ->
                            val cnt = formatCounts[fmt] ?: 0
                            FormatFilterPill(
                                label = shortFormatCode(fmt),
                                format = fmt,
                                count = cnt,
                                selected = selectedFormat == fmt,
                                onClick = { onSelectFormat(if (selectedFormat == fmt) null else fmt) }
                            )
                        }
                    }
                } else {
                    Spacer(modifier = Modifier.weight(1f))
                }

                // Sort Menu Button + Grid/List Toggle
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SortDropdownButton(
                        sortOption = sortOption,
                        onSelectSort = onSelectSort
                    )
                    ViewModeToggle(
                        viewMode = viewMode,
                        onSelectViewMode = onSelectViewMode
                    )
                }
            }
            Spacer(modifier = Modifier.height(18.dp))
        }

        // ---- 3. Main Gallery / Compact List / Empty State ----
        val motion = LocalDvMotion.current
        SectionTransition(section = selectedNav, modifier = Modifier.weight(1f)) { activeNav ->
            val displayedFiles = remember(recentFiles, activeNav, selectedFormat, searchQuery, sortOption) {
                filterAndSortHomeFiles(recentFiles, activeNav, selectedFormat, searchQuery, sortOption)
            }
            val pinnedCarouselFiles = remember(displayedFiles, activeNav) {
                if (activeNav == HomeNavSection.ALL) displayedFiles.filter { it.isPinned } else emptyList()
            }
            val mainSectionFiles = remember(displayedFiles, activeNav) {
                when (activeNav) {
                    HomeNavSection.ALL -> displayedFiles.filterNot { it.isPinned }
                    HomeNavSection.PINNED, HomeNavSection.RECENT -> displayedFiles
                    HomeNavSection.PROJECTS -> emptyList()
                }
            }
            val mainSectionTitle = when (activeNav) {
                HomeNavSection.ALL -> strings.recentFilesSection
                HomeNavSection.PINNED -> strings.pinnedFilesSection
                HomeNavSection.RECENT -> strings.recentFilesSection
                HomeNavSection.PROJECTS -> strings.projectsNav
            }
            if (activeNav == HomeNavSection.PROJECTS) {
                HomeProjectsView(
                    workspaces = workspaces,
                    recentFiles = recentFiles,
                    onCreateWorkspace = onCreateWorkspace,
                    onDeleteWorkspace = onDeleteWorkspace,
                    onAttachRecentToWorkspace = onAttachRecentToWorkspace,
                    onOpenWorkspaceDoc = onOpenWorkspaceDoc,
                    onExportWorkspaceZip = onExportWorkspaceZip,
                    onImportWorkspaceZip = onImportWorkspaceZip,
                    onRelinkDocument = onRelinkDocument,
                    onRevealOrigin = onRevealOrigin,
                    modifier = Modifier.fillMaxSize()
                )
            } else if (recentFiles.isEmpty()) {
                HomeEmptyState(
                    title = strings.emptyHomeTitle,
                    subtitle = strings.supportedFormatsPlain,
                    primaryLabel = strings.openAFile,
                    showGuideButton = true,
                    onPrimaryAction = onOpenFile,
                    onOpenGuide = onOpenGuide,
                    onRevealOrigin = onRevealOrigin,
                    modifier = Modifier.fillMaxSize()
                )
            } else if (displayedFiles.isEmpty()) {
                val isEmptyPinnedTab = activeNav == HomeNavSection.PINNED && searchQuery.isBlank() && selectedFormat == null
                HomeEmptyState(
                    title = if (isEmptyPinnedTab) strings.noPinnedFilesYet else strings.noMatchingFiles,
                    subtitle = if (isEmptyPinnedTab) strings.supportedFormatsPlain else null,
                    primaryLabel = if (isEmptyPinnedTab) strings.openAFile else strings.clearFilterBtn,
                    showGuideButton = false,
                    onPrimaryAction = if (isEmptyPinnedTab) onOpenFile else onResetFilters,
                    onOpenGuide = onOpenGuide,
                    onRevealOrigin = if (isEmptyPinnedTab) onRevealOrigin else ({}),
                    primaryButtonTag = if (isEmptyPinnedTab) null else DvTestTags.HOME_RESET_FILTERS_BTN,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                AnimatedContent(
                    targetState = viewMode,
                    transitionSpec = {
                        (fadeIn(motion.enterTween()) + slideInVertically(motion.enterTween()) { 16 }) togetherWith
                            fadeOut(motion.exitTween())
                    },
                    label = "homeViewMode",
                    modifier = Modifier.fillMaxSize()
                ) { activeView ->
                if (activeView == HomeViewMode.GRID) {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 264.dp),
                        horizontalArrangement = Arrangement.spacedBy(20.dp),
                        verticalArrangement = Arrangement.spacedBy(20.dp),
                        contentPadding = PaddingValues(bottom = 32.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag(DvTestTags.HOME_GRID)
                    ) {
                        if (pinnedCarouselFiles.isNotEmpty()) {
                            item(span = { GridItemSpan(maxLineSpan) }, key = "sec_pinned_hdr") {
                                Text(
                                    text = strings.pinnedFilesSection,
                                    color = colors.text,
                                    style = DvType.sectionHeading,
                                    modifier = Modifier
                                        .animateItem(
                                            fadeInSpec = motion.enterTween(),
                                            placementSpec = motion.crispSpring(),
                                            fadeOutSpec = motion.exitTween()
                                        )
                                        .padding(bottom = 2.dp)
                                )
                            }
                            item(span = { GridItemSpan(maxLineSpan) }, key = "sec_pinned_row") {
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                                    contentPadding = PaddingValues(bottom = 6.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .animateItem(
                                            fadeInSpec = motion.enterTween(),
                                            placementSpec = motion.crispSpring(),
                                            fadeOutSpec = motion.exitTween()
                                        )
                                ) {
                                    items(pinnedCarouselFiles, key = { "pin_row_${it.uriString}" }) { entry ->
                                        HomeGalleryCard(
                                            entry = entry,
                                            thumbnailRevision = thumbnailRevision,
                                            language = currentLanguage,
                                            loadThumbnail = loadThumbnail,
                                            onOpen = { onOpenRecent(entry) },
                                            onTogglePin = { onTogglePinRecent(entry.uriString) },
                                            onRemove = { onRemoveRecent(entry.uriString) },
                                            onRevealOrigin = onRevealOrigin,
                                            modifier = Modifier
                                                .width(276.dp)
                                                .animateItem(
                                                    fadeInSpec = motion.enterTween(),
                                                    placementSpec = motion.crispSpring(),
                                                    fadeOutSpec = motion.exitTween()
                                                )
                                        )
                                    }
                                }
                            }
                        }

                        if (mainSectionFiles.isNotEmpty()) {
                            item(span = { GridItemSpan(maxLineSpan) }, key = "sec_main_hdr") {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .animateItem(
                                            fadeInSpec = motion.enterTween(),
                                            placementSpec = motion.crispSpring(),
                                            fadeOutSpec = motion.exitTween()
                                        )
                                        .padding(top = if (pinnedCarouselFiles.isNotEmpty()) 6.dp else 0.dp)
                                ) {
                                    Text(
                                        text = mainSectionTitle,
                                        color = colors.text,
                                        style = DvType.sectionHeading,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (activeNav == HomeNavSection.RECENT && recentFiles.any { !it.isPinned }) {
                                        DvTextButton(
                                            text = strings.clearUnpinnedRecents,
                                            onClick = onClearRecents,
                                            modifier = Modifier.testTag(DvTestTags.HOME_CLEAR_RECENTS_BTN)
                                        )
                                    }
                                }
                            }
                            itemsIndexed(mainSectionFiles, key = { _, it -> "grid_${it.uriString}" }) { index, entry ->
                                HomeGalleryCard(
                                    entry = entry,
                                    thumbnailRevision = thumbnailRevision,
                                    language = currentLanguage,
                                    loadThumbnail = loadThumbnail,
                                    onOpen = { onOpenRecent(entry) },
                                    onTogglePin = { onTogglePinRecent(entry.uriString) },
                                    onRemove = { onRemoveRecent(entry.uriString) },
                                    onRevealOrigin = onRevealOrigin,
                                    modifier = Modifier
                                        .staggerIn(index)
                                        .animateItem(
                                            fadeInSpec = motion.enterTween(),
                                            placementSpec = motion.crispSpring(),
                                            fadeOutSpec = motion.exitTween()
                                        )
                                )
                            }
                            if (activeNav == HomeNavSection.ALL && mainSectionFiles.size in 1..3 && searchQuery.isBlank() && selectedFormat == null) {
                                item(key = "grid_open_dashed_tile") {
                                    DashedOpenFileCard(
                                        label = strings.openAFile,
                                        onClick = onOpenFile,
                                        onRevealOrigin = onRevealOrigin
                                    )
                                }
                            }
                        }
                    }
                } else {
                    // Compact List View
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 32.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag(DvTestTags.HOME_LIST)
                    ) {
                        if (pinnedCarouselFiles.isNotEmpty()) {
                            item(key = "list_pinned_hdr") {
                                Text(
                                    text = strings.pinnedFilesSection,
                                    color = colors.text,
                                    style = DvType.sectionHeading,
                                    modifier = Modifier
                                        .animateItem(
                                            fadeInSpec = motion.enterTween(),
                                            placementSpec = motion.crispSpring(),
                                            fadeOutSpec = motion.exitTween()
                                        )
                                        .padding(bottom = 4.dp)
                                )
                            }
                            item(key = "list_pinned_row") {
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                    contentPadding = PaddingValues(bottom = 8.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .animateItem(
                                            fadeInSpec = motion.enterTween(),
                                            placementSpec = motion.crispSpring(),
                                            fadeOutSpec = motion.exitTween()
                                        )
                                ) {
                                    items(pinnedCarouselFiles, key = { "pin_lrow_${it.uriString}" }) { entry ->
                                        HomeGalleryCard(
                                            entry = entry,
                                            thumbnailRevision = thumbnailRevision,
                                            language = currentLanguage,
                                            loadThumbnail = loadThumbnail,
                                            onOpen = { onOpenRecent(entry) },
                                            onTogglePin = { onTogglePinRecent(entry.uriString) },
                                            onRemove = { onRemoveRecent(entry.uriString) },
                                            onRevealOrigin = onRevealOrigin,
                                            modifier = Modifier
                                                .width(260.dp)
                                                .animateItem(
                                                    fadeInSpec = motion.enterTween(),
                                                    placementSpec = motion.crispSpring(),
                                                    fadeOutSpec = motion.exitTween()
                                                )
                                        )
                                    }
                                }
                            }
                        }

                        if (mainSectionFiles.isNotEmpty()) {
                            item(key = "list_main_hdr") {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .animateItem(
                                            fadeInSpec = motion.enterTween(),
                                            placementSpec = motion.crispSpring(),
                                            fadeOutSpec = motion.exitTween()
                                        )
                                        .padding(top = if (pinnedCarouselFiles.isNotEmpty()) 4.dp else 0.dp, bottom = 2.dp)
                                ) {
                                    Text(
                                        text = mainSectionTitle,
                                        color = colors.text,
                                        style = DvType.sectionHeading,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (selectedNav == HomeNavSection.RECENT && recentFiles.any { !it.isPinned }) {
                                        DvTextButton(
                                            text = strings.clearUnpinnedRecents,
                                            onClick = onClearRecents,
                                            modifier = Modifier.testTag(DvTestTags.HOME_CLEAR_RECENTS_BTN)
                                        )
                                    }
                                }
                            }
                            items(mainSectionFiles, key = { "list_${it.uriString}" }) { entry ->
                                HomeCompactListRow(
                                    entry = entry,
                                    thumbnailRevision = thumbnailRevision,
                                    language = currentLanguage,
                                    loadThumbnail = loadThumbnail,
                                    onOpen = { onOpenRecent(entry) },
                                    onTogglePin = { onTogglePinRecent(entry.uriString) },
                                    onRemove = { onRemoveRecent(entry.uriString) },
                                    onRevealOrigin = onRevealOrigin,
                                    modifier = Modifier.animateItem(
                                        fadeInSpec = motion.enterTween(),
                                        placementSpec = motion.crispSpring(),
                                        fadeOutSpec = motion.exitTween()
                                    )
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

@Composable
private fun HomeSearchBar(
    query: String,
    placeholder: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalDvColors.current
    val motion = LocalDvMotion.current
    val strings = LocalStrings.current
    var isFocused by remember { mutableStateOf(false) }
    val borderColor by animateColorAsState(
        targetValue = if (isFocused) colors.accent.copy(alpha = 0.55f) else colors.hairlineBorder,
        animationSpec = motion.fastTween(),
        label = "homeSearchBorder"
    )
    val startPad by animateDpAsState(
        targetValue = if (isFocused) 16.dp else 14.dp,
        animationSpec = motion.fastTween(),
        label = "homeSearchPad"
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .height(48.dp)
            .clip(DvShapes.control)
            .background(colors.cardSurface)
            .border(BorderStroke(1.dp, borderColor), DvShapes.control)
            .padding(start = startPad, end = 4.dp)
    ) {
        Icon(
            imageVector = Icons.Default.Search,
            contentDescription = null,
            tint = if (isFocused) colors.accent else colors.text3,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Box(
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier.weight(1f)
        ) {
            if (query.isEmpty()) {
                Text(
                    text = placeholder,
                    color = colors.text3,
                    style = DvType.body,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = DvType.body.copy(color = colors.text),
                cursorBrush = SolidColor(colors.accent),
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { isFocused = it.isFocused }
                    .testTag(DvTestTags.HOME_SEARCH_INPUT)
            )
        }
        if (query.isNotEmpty()) {
            DvIconButton(
                icon = Icons.Default.Close,
                contentDescription = strings.clearSearch,
                size = DvIconButtonSize.STANDARD,
                tooltipText = null,
                onClick = { onQueryChange("") },
                modifier = Modifier.testTag(DvTestTags.HOME_SEARCH_CLEAR)
            )
        }
    }
}

@Composable
private fun FormatFilterPill(
    label: String,
    format: DesignFormat?,
    count: Int,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colors = LocalDvColors.current
    val motion = LocalDvMotion.current
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()

    val isEmptyFormat = format != null && count == 0 && !selected
    val fmtAccent = format?.let { formatBadgeColor(it) } ?: colors.accent
    val bg by animateColorAsState(
        targetValue = when {
            selected -> fmtAccent.copy(alpha = if (colors.isDark) 0.18f else 0.13f)
            isHovered -> colors.hover
            else -> colors.cardSurface
        },
        animationSpec = tween(motion.fastMs),
        label = "pillFilterBg"
    )
    val fg by animateColorAsState(
        targetValue = when {
            selected -> if (colors.isDark) fmtAccent else colors.text
            isHovered -> colors.text
            else -> colors.text2
        },
        animationSpec = tween(motion.fastMs),
        label = "pillFilterFg"
    )
    val borderCol = if (selected) fmtAccent.copy(alpha = 0.55f) else colors.hairlineBorder

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .testTag(
                if (format == null) DvTestTags.HOME_FILTER_ALL
                else DvTestTags.homeFilterFormat(format.name)
            )
            .height(40.dp)
            .alpha(if (isEmptyFormat) 0.38f else 1f)
            .clip(CircleShape)
            .background(bg)
            .border(BorderStroke(1.dp, borderCol), CircleShape)
            .hoverable(interactionSource)
            .clickable(
                role = Role.Tab,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .semantics { this.selected = selected }
            .padding(horizontal = 14.dp)
    ) {
        if (format != null) {
            FormatMiniIcon(
                format = format,
                tint = if (isEmptyFormat) colors.text3 else fmtAccent,
                size = 14.dp
            )
        }
        Text(
            text = label,
            color = fg,
            style = DvType.label,
            maxLines = 1
        )
        if (count > 0 && format != null) {
            Text(
                text = count.toString(),
                color = if (selected) fg.copy(alpha = 0.85f) else colors.text3,
                style = DvType.cardMeta,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun SortDropdownButton(
    sortOption: HomeSortOption,
    onSelectSort: (HomeSortOption) -> Unit
) {
    val colors = LocalDvColors.current
    val strings = LocalStrings.current
    var expanded by remember { mutableStateOf(false) }

    val activeLabel = when (sortOption) {
        HomeSortOption.LAST_OPENED -> strings.sortLastOpened
        HomeSortOption.NAME -> strings.sortName
        HomeSortOption.FILE_TYPE -> strings.sortFileType
    }

    Box {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .testTag(DvTestTags.HOME_SORT_BTN)
                .height(48.dp)
                .clip(DvShapes.control)
                .background(if (expanded) colors.accentTint else colors.cardSurface)
                .border(BorderStroke(1.dp, colors.hairlineBorder), DvShapes.control)
                .clickable(role = Role.Button) { expanded = !expanded }
                .padding(horizontal = 12.dp)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.Sort,
                contentDescription = strings.sortLabel,
                tint = if (expanded) colors.accent else colors.text2,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = activeLabel,
                color = if (expanded) colors.accent else colors.text2,
                style = DvType.label,
                maxLines = 1
            )
        }

        if (expanded) {
            Popup(
                alignment = Alignment.TopEnd,
                onDismissRequest = { expanded = false },
                properties = PopupProperties(focusable = true)
            ) {
                Box(modifier = Modifier.padding(top = 54.dp)) {
                    DvMenuContainer {
                        val options = listOf(
                            HomeSortOption.LAST_OPENED to strings.sortLastOpened,
                            HomeSortOption.NAME to strings.sortName,
                            HomeSortOption.FILE_TYPE to strings.sortFileType
                        )
                        options.forEach { (opt, text) ->
                            DvTextButton(
                                text = text,
                                trailingIcon = if (opt == sortOption) Icons.Default.Check else null,
                                selected = opt == sortOption,
                                fillWidth = true,
                                height = 48.dp,
                                onClick = {
                                    expanded = false
                                    onSelectSort(opt)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ViewModeToggle(
    viewMode: HomeViewMode,
    onSelectViewMode: (HomeViewMode) -> Unit
) {
    val colors = LocalDvColors.current
    val motion = LocalDvMotion.current
    val strings = LocalStrings.current

    val indicatorOffset by animateDpAsState(
        targetValue = if (viewMode == HomeViewMode.GRID) 0.dp else 44.dp,
        animationSpec = motion.snappySpring(),
        label = "viewModePill"
    )

    Box(
        modifier = Modifier
            .height(48.dp)
            .clip(DvShapes.control)
            .background(colors.cardSurface)
            .border(BorderStroke(1.dp, colors.hairlineBorder), DvShapes.control)
            .padding(3.dp)
    ) {
        // Sliding active indicator
        Box(
            modifier = Modifier
                .offset(x = indicatorOffset)
                .size(width = 44.dp, height = 42.dp)
                .clip(DvShapes.control)
                .background(colors.accentTint)
        )

        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .testTag(DvTestTags.HOME_VIEW_GRID)
                    .size(width = 44.dp, height = 42.dp)
                    .clip(DvShapes.control)
                    .clickable(role = Role.Tab) { onSelectViewMode(HomeViewMode.GRID) }
                    .semantics { selected = viewMode == HomeViewMode.GRID }
            ) {
                Icon(
                    imageVector = Icons.Default.GridView,
                    contentDescription = strings.viewGrid,
                    tint = if (viewMode == HomeViewMode.GRID) colors.accent else colors.text2,
                    modifier = Modifier.size(19.dp)
                )
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .testTag(DvTestTags.HOME_VIEW_LIST)
                    .size(width = 44.dp, height = 42.dp)
                    .clip(DvShapes.control)
                    .clickable(role = Role.Tab) { onSelectViewMode(HomeViewMode.LIST) }
                    .semantics { selected = viewMode == HomeViewMode.LIST }
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ViewList,
                    contentDescription = strings.viewCompactList,
                    tint = if (viewMode == HomeViewMode.LIST) colors.accent else colors.text2,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun DashedOpenFileCard(
    label: String,
    onClick: () -> Unit,
    onRevealOrigin: (Offset) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = LocalDvColors.current
    val anchorCenter = remember { object { var value = Offset.Unspecified } }
    Column(
        modifier = modifier
            .revealAnchor { anchorCenter.value = it }
            .clip(DvShapes.galleryCard)
            .clickable(role = Role.Button) {
                onRevealOrigin(anchorCenter.value)
                onClick()
            }
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1.6f)
                .clip(DvShapes.galleryCard)
                .background(colors.cardSurface.copy(alpha = if (colors.isDark) 0.45f else 0.65f))
        ) {
            val borderCol = colors.text3.copy(alpha = if (colors.isDark) 0.38f else 0.35f)
            Canvas(modifier = Modifier.fillMaxSize()) {
                val r = 16.dp.toPx()
                drawRoundRect(
                    color = borderCol,
                    cornerRadius = CornerRadius(r, r),
                    style = Stroke(
                        width = 1.5.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f)
                    )
                )
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = label,
                    tint = colors.accent,
                    modifier = Modifier.size(30.dp)
                )
                Text(
                    text = label,
                    color = colors.text2,
                    style = DvType.label,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun HomeEmptyState(
    title: String,
    subtitle: String?,
    primaryLabel: String,
    showGuideButton: Boolean,
    onPrimaryAction: () -> Unit,
    onOpenGuide: () -> Unit,
    onRevealOrigin: (Offset) -> Unit = {},
    primaryButtonTag: String? = null,
    workspaces: List<ProjectWorkspace> = emptyList(),
    onCreateWorkspace: (String) -> Unit = {},
    onDeleteWorkspace: (String) -> Unit = {},
    onAttachRecentToWorkspace: (String, RecentFileEntry) -> Unit = { _, _ -> },
    onOpenWorkspaceDoc: (WorkspaceDocumentRef) -> Unit = {},
    onExportWorkspaceZip: (ProjectWorkspace) -> Unit = {},
    onImportWorkspaceZip: () -> Unit = {},
    onRelinkDocument: (String, WorkspaceDocumentRef) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val colors = LocalDvColors.current
    val strings = LocalStrings.current
    val primaryAnchorCenter = remember { object { var value = Offset.Unspecified } }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxWidth()
            .padding(24.dp)
            .testTag(DvTestTags.HOME_EMPTY_STATE)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .widthIn(max = 480.dp)
                .clip(DvShapes.galleryCard)
                .background(colors.cardSurface)
                .border(BorderStroke(1.dp, colors.hairlineBorder), DvShapes.galleryCard)
                .padding(horizontal = 36.dp, vertical = 34.dp)
        ) {
            DesignViewerLogoMark(size = 52.dp)
            Spacer(modifier = Modifier.height(18.dp))
            Text(
                text = title,
                color = colors.text,
                style = DvType.title,
                textAlign = TextAlign.Center
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = subtitle,
                    color = colors.text2,
                    style = DvType.body,
                    textAlign = TextAlign.Center
                )
            }
            Spacer(modifier = Modifier.height(24.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                DvTextButton(
                    text = primaryLabel,
                    leadingIcon = Icons.Default.FolderOpen,
                    primary = true,
                    height = 48.dp,
                    onClick = {
                        onRevealOrigin(primaryAnchorCenter.value)
                        onPrimaryAction()
                    },
                    modifier = Modifier
                        .revealAnchor { primaryAnchorCenter.value = it }
                        .let { if (primaryButtonTag != null) it.testTag(primaryButtonTag) else it }
                )
                if (showGuideButton) {
                    DvTextButton(
                        text = strings.quickGuideBtn,
                        leadingIcon = Icons.AutoMirrored.Filled.HelpOutline,
                        selected = true,
                        height = 48.dp,
                        onClick = onOpenGuide
                    )
                }
            }
        }
    }
}
