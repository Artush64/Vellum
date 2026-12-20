package com.designviewer.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Pinch
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.designviewer.app.ui.i18n.LocalStrings
import com.designviewer.app.ui.theme.DvElevation
import com.designviewer.app.ui.theme.DvShapes
import com.designviewer.app.ui.theme.DvType
import com.designviewer.app.ui.theme.LocalDvColors

@Composable
fun QuickGuideDialog(
    onOpenBridgeSetup: () -> Unit = {},
    onOpenInteractiveTour: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val colors = LocalDvColors.current
    val strings = LocalStrings.current

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        DvAnimatedDialogSurface(
            modifier = Modifier
                .padding(24.dp)
                .widthIn(min = 320.dp, max = 520.dp)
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
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.guideTitle,
                            color = colors.text,
                            style = DvType.title
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = strings.guideSubtitle,
                            color = colors.text2,
                            style = DvType.hint
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    DvIconButton(
                        icon = Icons.Default.Close,
                        contentDescription = strings.close,
                        size = DvIconButtonSize.COMPACT,
                        onClick = onDismiss
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                ) {
                    GuideCard(
                        icon = Icons.Default.Pinch,
                        title = strings.guideNavTitle,
                        body = strings.guideNavBody
                    )
                    GuideCard(
                        icon = Icons.Default.Layers,
                        title = strings.guideLayersTitle,
                        body = strings.guideLayersBody
                    )
                    GuideCard(
                        icon = Icons.Default.Brush,
                        title = strings.guideToolsTitle,
                        body = strings.guideToolsBody
                    )
                    GuideCard(
                        icon = Icons.Default.Download,
                        title = strings.guideExportTitle,
                        body = strings.guideExportBody
                    )
                    GuideCard(
                        icon = Icons.Default.ViewInAr,
                        title = strings.archicadDaeTitle,
                        body = strings.archicadDaeSteps
                    )
                    GuideCard(
                        icon = Icons.Default.Keyboard,
                        title = strings.keyboardShortcutsTitle,
                        body = strings.keyboardShortcutsBody
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))

                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DvTextButton(
                            text = strings.bridgeOpenSetupBtn,
                            onClick = {
                                onDismiss()
                                onOpenBridgeSetup()
                            }
                        )
                        DvTextButton(
                            text = strings.watchInteractiveTourBtn,
                            onClick = {
                                onDismiss()
                                onOpenInteractiveTour()
                            }
                        )
                    }
                    DvTextButton(
                        text = strings.ok,
                        primary = true,
                        onClick = onDismiss
                    )
                }
            }
        }
    }
}

@Composable
private fun GuideCard(
    icon: ImageVector,
    title: String,
    body: String
) {
    val colors = LocalDvColors.current
    Row(
        verticalAlignment = Alignment.Top,
        modifier = Modifier
            .fillMaxWidth()
            .clip(DvShapes.card)
            .background(colors.soft)
            .padding(14.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(36.dp)
                .clip(DvShapes.control)
                .background(colors.accentTint)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = colors.text,
                style = DvType.bodySemiBold
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = body,
                color = colors.text2,
                style = DvType.hint
            )
        }
    }
}
