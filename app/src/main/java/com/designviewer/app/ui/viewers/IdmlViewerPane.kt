package com.designviewer.app.ui.viewers

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.designviewer.app.model.IdmlDocument
import com.designviewer.app.ui.components.DvFloatingSurface
import com.designviewer.app.ui.components.DvSearchField
import com.designviewer.app.ui.components.DvTextButton
import com.designviewer.app.ui.i18n.LocalStrings
import com.designviewer.app.ui.theme.DvElevation
import com.designviewer.app.ui.theme.DvShapes
import com.designviewer.app.ui.theme.DvSpacing
import com.designviewer.app.ui.theme.DvType
import com.designviewer.app.ui.theme.LocalDvColors
import com.designviewer.app.ui.theme.LocalDvMotion
import kotlin.math.roundToInt

@Composable
fun IdmlViewerPane(
    document: IdmlDocument,
    selectedSpreadIndex: Int?,
    isSidePanelOpen: Boolean,
    onSelectSpread: (Int?) -> Unit,
    onCopiedNotice: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalDvColors.current
    val motion = LocalDvMotion.current
    val strings = LocalStrings.current
    val clipboard = LocalClipboardManager.current
    var searchQuery by remember(document) { mutableStateOf("") }

    val displayedFrames = remember(document.textFrames, selectedSpreadIndex, document.spreads, searchQuery) {
        val spreadFiltered = if (selectedSpreadIndex == null) {
            document.textFrames
        } else {
            val spread = document.spreads.getOrNull(selectedSpreadIndex)
            if (spread != null) {
                document.textFrames.filter { it.spreadId == spread.id }
            } else {
                document.textFrames
            }
        }
        val q = searchQuery.trim()
        if (q.isEmpty()) spreadFiltered
        else spreadFiltered.filter {
            it.text.contains(q, ignoreCase = true) || it.storyId.contains(q, ignoreCase = true)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.canvasBackground)
    ) {
        // Main Text Stories List
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(top = 86.dp, start = 28.dp, end = 28.dp, bottom = 20.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = strings.textInDocument,
                        color = colors.text,
                        style = DvType.title
                    )
                    Text(
                        text = "${displayedFrames.size} text ${if (displayedFrames.size == 1) "frame" else "frames"}",
                        color = colors.text3,
                        style = DvType.hint
                    )
                }

                if (displayedFrames.isNotEmpty()) {
                    DvTextButton(
                        text = strings.copyAllText,
                        leadingIcon = Icons.Default.ContentCopy,
                        primary = true,
                        onClick = {
                            val combined = displayedFrames.joinToString("\n\n") { it.text }
                            clipboard.setText(AnnotatedString(combined))
                            onCopiedNotice(strings.copiedLabel)
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            DvSearchField(
                query = searchQuery,
                placeholder = strings.searchText,
                onQueryChange = { searchQuery = it }
            )
            Spacer(modifier = Modifier.height(16.dp))

            if (displayedFrames.isEmpty()) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxSize()
                ) {
                    Text(
                        text = strings.noMatchingFiles,
                        color = colors.text3,
                        style = DvType.body
                    )
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(displayedFrames, key = { "${it.spreadId}_${it.storyId}" }) { frame ->
                        DvFloatingSurface(
                            shape = DvShapes.card,
                            elevation = DvElevation.floatPrimary,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(18.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        IdmlMetaChip(frame.spreadLabel)
                                        IdmlMetaChip(frame.pageLabel)
                                        Text(
                                            text = "${strings.storyPrefix} ${frame.storyId}",
                                            color = colors.text3,
                                            style = DvType.hint
                                        )
                                    }

                                    DvTextButton(
                                        text = strings.copy,
                                        leadingIcon = Icons.Default.ContentCopy,
                                        selected = true,
                                        height = 38.dp,
                                        onClick = {
                                            clipboard.setText(AnnotatedString(frame.text))
                                            onCopiedNotice(strings.copiedLabel)
                                        }
                                    )
                                }

                                Spacer(modifier = Modifier.height(12.dp))

                                SelectionContainer {
                                    Text(
                                        text = frame.text,
                                        color = colors.text,
                                        style = DvType.body.copy(fontSize = 15.sp, lineHeight = 23.sp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Borderless Floating Right Spreads Card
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
            DvFloatingSurface(
                shape = DvShapes.panel,
                elevation = DvElevation.floatPrimary,
                modifier = Modifier
                    .width(DvSpacing.panelWidth)
                    .heightIn(max = DvSpacing.panelMaxHeight)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        text = document.metadata.title ?: "IDML Package",
                        color = colors.text,
                        style = DvType.title,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    val pageSpec = if (document.metadata.pageWidth != null && document.metadata.pageHeight != null) {
                        "${document.metadata.pageWidth.roundToInt()} × ${document.metadata.pageHeight.roundToInt()} pt"
                    } else {
                        null
                    }
                    Text(
                        text = listOfNotNull(
                            "${document.metadata.spreadCount} spreads",
                            "${document.metadata.pageCount} pages",
                            pageSpec
                        ).joinToString(" · "),
                        color = colors.text3,
                        style = DvType.hint
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.weight(1f, fill = false)
                    ) {
                        item {
                            SpreadCardRow(
                                title = strings.allSpreads,
                                subtitle = "${document.textFrames.size} text frames",
                                selected = selectedSpreadIndex == null,
                                onClick = { onSelectSpread(null) }
                            )
                        }
                        itemsIndexed(document.spreads) { idx, spread ->
                            val pageNames = if (spread.pages.isEmpty()) {
                                "${strings.spreadWord} ${idx + 1}"
                            } else {
                                "${strings.pageWord} ${spread.pages.joinToString("–") { it.name }}"
                            }
                            SpreadCardRow(
                                title = pageNames,
                                subtitle = "${spread.textFrameStoryIds.size} stories",
                                selected = selectedSpreadIndex == idx,
                                onClick = { onSelectSpread(idx) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SpreadCardRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colors = LocalDvColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(DvShapes.button)
            .background(if (selected) colors.accentTint else colors.soft)
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Text(
            text = title,
            color = if (selected) colors.accent else colors.text,
            style = DvType.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = subtitle,
            color = colors.text3,
            style = DvType.hint
        )
    }
}

@Composable
private fun IdmlMetaChip(label: String) {
    val colors = LocalDvColors.current
    Box(
        modifier = Modifier
            .clip(DvShapes.control)
            .background(colors.soft)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(
            text = label,
            color = colors.text2,
            style = DvType.hintMedium
        )
    }
}
