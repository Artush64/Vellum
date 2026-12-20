package com.designviewer.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.designviewer.app.model.AiAssistantProvider
import com.designviewer.app.model.AssistantAction
import com.designviewer.app.model.AssistantMessage
import com.designviewer.app.model.AssistantQuickPrompt
import com.designviewer.app.ui.i18n.LocalStrings
import com.designviewer.app.ui.theme.DvElevation
import com.designviewer.app.ui.theme.DvShapes
import com.designviewer.app.ui.theme.DvSpacing
import com.designviewer.app.ui.theme.DvType
import com.designviewer.app.ui.theme.LocalDvColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProjectAssistantSheet(
    fileName: String,
    formatBadge: String,
    provider: AiAssistantProvider,
    messages: List<AssistantMessage>,
    quickPrompts: List<AssistantQuickPrompt>,
    isThinking: Boolean,
    toolRailOnRight: Boolean,
    onSendQuery: (String) -> Unit,
    onExecuteAction: (AssistantAction) -> Unit,
    onOpenFileInfo: () -> Unit,
    onOpenAiSettings: () -> Unit,
    onClearChat: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalDvColors.current
    val strings = LocalStrings.current
    val config = LocalConfiguration.current
    val isCompact = config.screenWidthDp < 720
    var inputText by remember(fileName) { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size, isThinking) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    val providerBadgeText = when (provider) {
        AiAssistantProvider.OFFLINE_LOCAL -> strings.aiProviderOffline
        AiAssistantProvider.GEMINI -> strings.aiProviderGemini
        AiAssistantProvider.OPENAI_COMPATIBLE -> strings.aiProviderOpenAi
    }

    val panelModifier = if (isCompact) {
        Modifier
            .fillMaxWidth()
            .heightIn(min = 300.dp, max = (config.screenHeightDp * 0.62f).dp)
    } else {
        Modifier
            .width(404.dp)
            .heightIn(min = 380.dp, max = 640.dp)
    }

    Box(
        modifier = modifier
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(
                top = if (isCompact) 12.dp else 82.dp,
                start = if (isCompact) 12.dp else if (toolRailOnRight) DvSpacing.edgeMargin else 0.dp,
                end = if (isCompact) 12.dp else if (toolRailOnRight) 0.dp else DvSpacing.edgeMargin,
                bottom = DvSpacing.edgeMargin
            )
    ) {
        DvFloatingSurface(
            shape = DvShapes.panel,
            elevation = DvElevation.floatMenu,
            tint = colors.glass,
            modifier = panelModifier
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                // Header
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(34.dp)
                            .clip(DvShapes.control)
                            .background(colors.accentTint)
                            .border(1.dp, colors.accent.copy(alpha = 0.45f), DvShapes.control)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.aiAssistantTitle,
                            color = colors.text,
                            style = DvType.title,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "$providerBadgeText · $formatBadge",
                            color = colors.accent,
                            style = DvType.hintMedium,
                            maxLines = 1
                        )
                    }
                    DvIconButton(
                        icon = Icons.Default.Settings,
                        contentDescription = strings.settingsTitle,
                        size = DvIconButtonSize.COMPACT,
                        onClick = onOpenAiSettings
                    )
                    DvIconButton(
                        icon = Icons.Default.DeleteSweep,
                        contentDescription = strings.aiClearChatBtn,
                        size = DvIconButtonSize.COMPACT,
                        onClick = onClearChat
                    )
                    DvIconButton(
                        icon = Icons.Default.Close,
                        contentDescription = strings.close,
                        size = DvIconButtonSize.COMPACT,
                        onClick = onDismiss
                    )
                }

                // Active Context Strip + File Info Shortcut
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(DvShapes.control)
                        .background(colors.cardSurface)
                        .border(1.dp, colors.hairlineBorder, DvShapes.control)
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    DvFilenameText(
                        fileName = fileName,
                        color = colors.text,
                        style = DvType.hintMedium,
                        modifier = Modifier.weight(1f)
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .clip(DvShapes.control)
                            .background(colors.solid)
                            .border(1.dp, colors.hairlineBorder, DvShapes.control)
                            .clickable(role = Role.Button, onClick = onOpenFileInfo)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Info,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = strings.fileInfoBtn,
                            color = colors.text,
                            style = DvType.hintMedium
                        )
                    }
                }

                // Conversation Stream
                LazyColumn(
                    state = listState,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(vertical = 2.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = true)
                ) {
                    items(messages, key = { it.id }) { msg ->
                        AssistantMessageBubble(
                            msg = msg,
                            onExecuteAction = onExecuteAction
                        )
                    }
                    if (isThinking) {
                        item(key = "thinking_row") {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .clip(DvShapes.card)
                                    .background(colors.cardSurface)
                                    .border(1.dp, colors.hairlineBorder, DvShapes.card)
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                CircularProgressIndicator(
                                    color = colors.accent,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = strings.aiThinkingLabel,
                                    color = colors.text2,
                                    style = DvType.hintMedium
                                )
                            }
                        }
                    }
                }

                // Contextual Quick Prompts
                if (quickPrompts.isNotEmpty()) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        quickPrompts.forEach { qp ->
                            Box(
                                modifier = Modifier
                                    .clip(DvShapes.pill)
                                    .background(colors.solid)
                                    .border(1.dp, colors.hairlineBorder, DvShapes.pill)
                                    .clickable(enabled = !isThinking, role = Role.Button) {
                                        onSendQuery(qp.query)
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = qp.label,
                                    color = colors.text,
                                    style = DvType.hintMedium,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                // Composer Input
                fun submit() {
                    val trimmed = inputText.trim()
                    if (trimmed.isNotEmpty() && !isThinking) {
                        inputText = ""
                        onSendQuery(trimmed)
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 46.dp)
                        .clip(DvShapes.button)
                        .background(colors.solid)
                        .border(1.dp, colors.hairlineBorder, DvShapes.button)
                        .padding(start = 12.dp, end = 6.dp, top = 4.dp, bottom = 4.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.CenterStart,
                        modifier = Modifier.weight(1f)
                    ) {
                        if (inputText.isEmpty()) {
                            Text(
                                text = strings.aiInputPlaceholder,
                                color = colors.text3,
                                style = DvType.body,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = inputText,
                            onValueChange = { inputText = it },
                            maxLines = 3,
                            textStyle = DvType.body.copy(color = colors.text),
                            cursorBrush = SolidColor(colors.accent),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(onSend = { submit() }),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    val canSend = inputText.isNotBlank() && !isThinking
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(if (canSend) colors.accent else colors.soft)
                            .clickable(enabled = canSend, role = Role.Button) { submit() }
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = strings.aiAssistantBtn,
                            tint = if (canSend) colors.onAccent else colors.text3,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AssistantMessageBubble(
    msg: AssistantMessage,
    onExecuteAction: (AssistantAction) -> Unit
) {
    val colors = LocalDvColors.current
    Column(
        horizontalAlignment = if (msg.isUser) Alignment.End else Alignment.Start,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .widthIn(max = 336.dp)
                .clip(DvShapes.card)
                .background(if (msg.isUser) colors.accent else colors.cardSurface)
                .then(
                    if (msg.isUser) Modifier
                    else Modifier.border(1.dp, colors.hairlineBorder, DvShapes.card)
                )
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            if (!msg.isUser && !msg.sourceBadge.isNullOrBlank()) {
                Text(
                    text = msg.sourceBadge,
                    color = colors.accent,
                    style = DvType.hintMedium
                )
            }
            Text(
                text = formatAssistantMarkdown(msg.text),
                color = if (msg.isUser) colors.onAccent else colors.text,
                style = DvType.body
            )
            if (msg.actions.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    msg.actions.forEach { act ->
                        Box(
                            modifier = Modifier
                                .clip(DvShapes.control)
                                .background(colors.accentTint)
                                .border(1.dp, colors.accent.copy(alpha = 0.48f), DvShapes.control)
                                .clickable(role = Role.Button) { onExecuteAction(act) }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = act.label,
                                color = colors.accent,
                                style = DvType.hintMedium
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun formatAssistantMarkdown(raw: String): AnnotatedString = buildAnnotatedString {
    var cursor = 0
    while (cursor < raw.length) {
        val openIdx = raw.indexOf("**", cursor)
        if (openIdx < 0) {
            append(raw.substring(cursor))
            break
        }
        val closeIdx = raw.indexOf("**", openIdx + 2)
        if (closeIdx < 0) {
            append(raw.substring(cursor))
            break
        }
        if (openIdx > cursor) {
            append(raw.substring(cursor, openIdx))
        }
        pushStyle(SpanStyle(fontWeight = FontWeight.SemiBold))
        append(raw.substring(openIdx + 2, closeIdx))
        pop()
        cursor = closeIdx + 2
    }
}
