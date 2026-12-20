package com.designviewer.app.ui.review

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.designviewer.app.model.DocumentReviewBundle
import com.designviewer.app.ui.components.DvAnimatedDialogSurface
import com.designviewer.app.ui.components.DvIconButton
import com.designviewer.app.ui.components.DvIconButtonSize
import com.designviewer.app.ui.i18n.LocalStrings
import com.designviewer.app.ui.theme.DvShapes
import com.designviewer.app.ui.theme.DvType
import com.designviewer.app.ui.theme.LocalDvColors
import com.designviewer.app.ui.theme.MeasureAmber
import com.designviewer.app.ui.theme.SketchGreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun PageNavigatorDialog(
    totalPages: Int,
    currentPageIndex: Int,
    bundle: DocumentReviewBundle,
    loadPageThumbnail: suspend (Int) -> Bitmap?,
    onSelectPage: (Int) -> Unit,
    onToggleBookmark: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalDvColors.current
    val strings = LocalStrings.current
    val pages = (0 until totalPages).toList()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        DvAnimatedDialogSurface(
            modifier = Modifier
                .padding(24.dp)
                .widthIn(min = 420.dp, max = 820.dp)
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
                        text = "${strings.pageNavigatorTitle} ($totalPages)",
                        color = colors.text,
                        style = DvType.title
                    )
                    DvIconButton(
                        icon = Icons.Default.Close,
                        contentDescription = strings.close,
                        size = DvIconButtonSize.COMPACT,
                        onClick = onDismiss
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 154.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 480.dp)
                ) {
                    items(pages, key = { it }) { pageIdx ->
                        val isCurrent = pageIdx == currentPageIndex
                        val isBookmarked = bundle.bookmarks.any { it.pageIndex == pageIdx }
                        val measCount = bundle.measurements.count { it.pageIndex == pageIdx }
                        val pinCount = bundle.issuePins.count { it.pageIndex == pageIdx }
                        val thumb by produceState<Bitmap?>(initialValue = null, pageIdx) {
                            value = withContext(Dispatchers.IO) { loadPageThumbnail(pageIdx) }
                        }

                        Column(
                            modifier = Modifier
                                .clip(DvShapes.card)
                                .background(if (isCurrent) colors.accentTint else colors.soft)
                                .border(
                                    BorderStroke(if (isCurrent) 2.dp else 1.dp, if (isCurrent) colors.accent else colors.hairlineBorder),
                                    DvShapes.card
                                )
                                .clickable(role = Role.Button) {
                                    onSelectPage(pageIdx)
                                    onDismiss()
                                }
                                .padding(8.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1.4f)
                                    .clip(DvShapes.control)
                                    .background(colors.thumbMatte)
                            ) {
                                val bmp = thumb
                                if (bmp != null && !bmp.isRecycled) {
                                    val imageBitmap = remember(bmp) { bmp.asImageBitmap() }
                                    Image(
                                        bitmap = imageBitmap,
                                        contentDescription = "${strings.pageWord} ${pageIdx + 1}",
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.fillMaxSize().padding(4.dp)
                                    )
                                } else {
                                    Text(
                                        text = "${pageIdx + 1}",
                                        color = colors.text3,
                                        style = DvType.title
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(6.dp))

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Text(
                                        text = "${strings.pageWord} ${pageIdx + 1}",
                                        color = if (isCurrent) colors.accent else colors.text,
                                        style = DvType.label
                                    )
                                    if (measCount > 0) {
                                        Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(MeasureAmber))
                                    }
                                    if (pinCount > 0) {
                                        Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(SketchGreen))
                                    }
                                }
                                Icon(
                                    imageVector = if (isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                    contentDescription = strings.bookmarkPage,
                                    tint = if (isBookmarked) colors.accent else colors.text3,
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .clickable(role = Role.Button) { onToggleBookmark(pageIdx) }
                                        .padding(9.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
