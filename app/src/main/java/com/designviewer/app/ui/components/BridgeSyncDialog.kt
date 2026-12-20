package com.designviewer.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material.icons.filled.WifiFind
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.designviewer.app.android.BridgeFileItem
import com.designviewer.app.android.BridgeStatus
import com.designviewer.app.android.DiscoveredBridge
import com.designviewer.app.android.VellumBridgeClient
import com.designviewer.app.ui.i18n.LocalStrings
import com.designviewer.app.ui.theme.DvShapes
import com.designviewer.app.ui.theme.DvType
import com.designviewer.app.ui.theme.LocalDvColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class BridgeDialogTab {
    SYNC,
    SETUP,
    MANUAL
}

@Composable
fun BridgeSyncDialog(
    initialTab: BridgeDialogTab = BridgeDialogTab.SYNC,
    initialHostUrl: String,
    initialPin: String,
    isBridgeEnabled: Boolean,
    onSaveCredentials: (String, String) -> Unit,
    onEnableBridge: () -> Unit,
    onOpenSyncedFile: (baseUrl: String, pin: String, fileName: String) -> Unit,
    onPullLiveArchicad3D: (baseUrl: String, pin: String, onDone: (Result<String>) -> Unit) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalDvColors.current
    val strings = LocalStrings.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    var activeTab by remember(initialTab) { mutableStateOf(initialTab) }
    var hostInput by remember(initialHostUrl) { mutableStateOf(initialHostUrl) }
    var pinInput by remember(initialPin) { mutableStateOf(initialPin) }
    var isLoading by remember { mutableStateOf(false) }
    var isScanning by remember { mutableStateOf(false) }
    var isPulling3D by remember { mutableStateOf(false) }
    var showManualInputs by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var actionMsg by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf<BridgeStatus?>(null) }
    var files by remember { mutableStateOf<List<BridgeFileItem>>(emptyList()) }
    var discovered by remember { mutableStateOf<List<DiscoveredBridge>>(emptyList()) }

    fun connectToBridge(targetUrl: String, targetPin: String) {
        val url = targetUrl.trim()
        val pin = targetPin.trim()
        if (url.isBlank()) {
            errorMsg = strings.bridgeDisconnectedStatus
            return
        }
        hostInput = url
        pinInput = pin
        onSaveCredentials(url, pin)
        isLoading = true
        errorMsg = null
        actionMsg = null
        scope.launch {
            val stRes = withContext(Dispatchers.IO) { VellumBridgeClient.fetchStatus(url, pin) }
            val filesRes = if (stRes.isSuccess) {
                withContext(Dispatchers.IO) { VellumBridgeClient.fetchFiles(url, pin) }
            } else null
            isLoading = false
            stRes.onSuccess { st ->
                status = st
                files = filesRes?.getOrNull().orEmpty()
                showManualInputs = false
            }.onFailure { t ->
                status = null
                errorMsg = t.message ?: "Connection failed"
            }
        }
    }

    fun scanWifi(autoConnectIfSingle: Boolean) {
        isScanning = true
        errorMsg = null
        scope.launch {
            val found = withContext(Dispatchers.IO) { VellumBridgeClient.discoverBridges() }
            isScanning = false
            discovered = found
            if (autoConnectIfSingle && status == null) {
                val single = found.singleOrNull()
                if (single != null && !single.pinRequired) {
                    connectToBridge(single.baseUrl, "")
                } else if (found.isEmpty() && hostInput.isBlank()) {
                    showManualInputs = true
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        if (activeTab == BridgeDialogTab.SYNC) {
            if (isBridgeEnabled && hostInput.isNotBlank()) {
                connectToBridge(hostInput, pinInput)
                scanWifi(autoConnectIfSingle = false)
            } else {
                scanWifi(autoConnectIfSingle = true)
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        DvAnimatedDialogSurface(
            modifier = Modifier
                .padding(24.dp)
                .widthIn(min = 360.dp, max = 680.dp)
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 650.dp)
                    .padding(22.dp)
            ) {
                // Header
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CloudSync,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = strings.bridgeTitle,
                            color = colors.text,
                            style = DvType.title
                        )
                    }
                    DvIconButton(
                        icon = Icons.Default.Close,
                        contentDescription = strings.close,
                        size = DvIconButtonSize.COMPACT,
                        onClick = onDismiss
                    )
                }

                // 3-tab navigation
                DvSegmented(
                    options = listOf(
                        BridgeDialogTab.SYNC to strings.bridgeTabSync,
                        BridgeDialogTab.SETUP to strings.bridgeTabSetup,
                        BridgeDialogTab.MANUAL to strings.bridgeTabManual
                    ),
                    selected = activeTab,
                    onSelect = { activeTab = it },
                    equalWidth = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // Body
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                ) {
                    when (activeTab) {
                        BridgeDialogTab.SYNC -> {
                            if (!isBridgeEnabled) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(DvShapes.card)
                                        .background(colors.accentTint)
                                        .padding(14.dp)
                                ) {
                                    Text(
                                        text = strings.bridgeEnableSub,
                                        color = colors.text,
                                        style = DvType.body,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    DvTextButton(
                                        text = strings.bridgeEnableLabel,
                                        primary = true,
                                        onClick = {
                                            onEnableBridge()
                                            scanWifi(autoConnectIfSingle = true)
                                        }
                                    )
                                }
                            }

                            // Auto-discovery bar + Scan Wi-Fi button
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = if (isScanning) strings.bridgeScanningWifi else strings.bridgeDiscoveredHeading,
                                    color = colors.text2,
                                    style = DvType.label
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    DvTextButton(
                                        text = strings.bridgeScanWifiBtn,
                                        leadingIcon = Icons.Default.WifiFind,
                                        onClick = { scanWifi(autoConnectIfSingle = false) }
                                    )
                                    DvTextButton(
                                        text = strings.bridgeManualToggle,
                                        leadingIcon = if (showManualInputs) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                        onClick = { showManualInputs = !showManualInputs }
                                    )
                                }
                            }

                            if (discovered.isNotEmpty()) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    discovered.forEach { d ->
                                        val isCurrent = status != null &&
                                            hostInput.trim().removeSuffix("/") == d.baseUrl
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(DvShapes.control)
                                                .background(if (isCurrent) colors.accentTint else colors.soft)
                                                .border(
                                                    BorderStroke(
                                                        1.dp,
                                                        if (isCurrent) colors.accent else colors.hairlineBorder
                                                    ),
                                                    DvShapes.control
                                                )
                                                .clickable {
                                                    if (d.pinRequired && pinInput.isBlank()) {
                                                        hostInput = d.baseUrl
                                                        showManualInputs = true
                                                    } else {
                                                        connectToBridge(d.baseUrl, if (d.pinRequired) pinInput else "")
                                                    }
                                                }
                                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Computer,
                                                    contentDescription = null,
                                                    tint = if (d.archicadConnected) Color(0xFF2FB67C) else colors.accent,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Column {
                                                    Text(
                                                        text = d.machineName,
                                                        color = colors.text,
                                                        style = DvType.bodySemiBold
                                                    )
                                                    val sub = buildString {
                                                        append(d.host)
                                                        if (d.archicadConnected) {
                                                            append(" · ")
                                                            append(d.archicadInfo.ifBlank { "Archicad" })
                                                        }
                                                    }
                                                    Text(text = sub, color = colors.text2, style = DvType.hint)
                                                }
                                            }
                                            Text(
                                                text = if (isCurrent) strings.bridgeConnectedStatus else strings.bridgeTapToConnect,
                                                color = if (isCurrent) colors.accent else colors.text2,
                                                style = DvType.label
                                            )
                                        }
                                    }
                                }
                            }

                            AnimatedVisibility(visible = showManualInputs) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    BridgeInputField(
                                        value = hostInput,
                                        onValueChange = { hostInput = it },
                                        placeholder = strings.bridgeHostHint,
                                        modifier = Modifier.weight(1.7f)
                                    )
                                    BridgeInputField(
                                        value = pinInput,
                                        onValueChange = { pinInput = it.take(8) },
                                        placeholder = strings.bridgePinHint,
                                        modifier = Modifier.weight(0.75f)
                                    )
                                    DvTextButton(
                                        text = strings.bridgeConnectBtn,
                                        leadingIcon = Icons.Default.Refresh,
                                        primary = true,
                                        onClick = { connectToBridge(hostInput, pinInput) }
                                    )
                                }
                            }

                            if (isLoading || isPulling3D) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.padding(vertical = 4.dp)
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = colors.accent
                                    )
                                    Text(
                                        text = if (isPulling3D) strings.bridgePulling3dStatus else "${strings.bridgeConnectBtn}…",
                                        color = colors.text2,
                                        style = DvType.hint
                                    )
                                }
                            }

                            errorMsg?.let { err ->
                                Text(text = err, color = colors.warnText, style = DvType.hint)
                            }
                            actionMsg?.let { msg ->
                                Text(text = msg, color = colors.accent, style = DvType.hint)
                            }

                            val st = status
                            if (st != null) {
                                // Live Archicad 3D Stream Card
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(DvShapes.card)
                                        .background(colors.soft)
                                        .padding(14.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(9.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        if (st.archicad.connected) Color(0xFF2FB67C) else Color(0xFFF5A524)
                                                    )
                                            )
                                            Text(
                                                text = if (st.archicad.connected) {
                                                    st.archicad.productInfo.ifBlank { "Archicad" }
                                                } else {
                                                    "${strings.bridgeConnectedStatus}: ${st.hostLabel}"
                                                },
                                                color = colors.text,
                                                style = DvType.label
                                            )
                                        }
                                        if (st.archicad.connected && st.archicad.tapirReady && !isPulling3D) {
                                            DvTextButton(
                                                text = strings.bridgePullLive3dBtn,
                                                leadingIcon = Icons.Default.Download,
                                                primary = true,
                                                onClick = {
                                                    isPulling3D = true
                                                    errorMsg = null
                                                    actionMsg = null
                                                    onPullLiveArchicad3D(hostInput.trim(), pinInput.trim()) { res ->
                                                        isPulling3D = false
                                                        res.onSuccess {
                                                            onDismiss()
                                                        }.onFailure { err ->
                                                            errorMsg = err.message ?: "Live 3D stream failed"
                                                        }
                                                    }
                                                }
                                            )
                                        }
                                    }

                                    if (st.archicad.connected && !st.archicad.tapirReady) {
                                        Text(
                                            text = strings.bridgeTapirMissingHint,
                                            color = colors.warnText,
                                            style = DvType.hint
                                        )
                                    }

                                    Text(
                                        text = strings.bridgeOfflineSavedHint,
                                        color = colors.text2,
                                        style = DvType.hint
                                    )

                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        DvTextButton(
                                            text = strings.bridgeOptimizeInddBtn,
                                            onClick = {
                                                scope.launch {
                                                    val res = withContext(Dispatchers.IO) {
                                                        VellumBridgeClient.triggerIndesignOptimize(hostInput, pinInput)
                                                    }
                                                    actionMsg = res.getOrElse { it.message }
                                                }
                                            }
                                        )
                                    }
                                }

                                // Offline Synced Files List
                                if (files.isEmpty()) {
                                    Text(
                                        text = strings.bridgeNoFilesYet,
                                        color = colors.text2,
                                        style = DvType.hint,
                                        modifier = Modifier.padding(vertical = 8.dp)
                                    )
                                } else {
                                    files.forEach { f ->
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(DvShapes.control)
                                                .background(colors.soft)
                                                .border(BorderStroke(1.dp, colors.hairlineBorder), DvShapes.control)
                                                .clickable {
                                                    onOpenSyncedFile(hostInput.trim(), pinInput.trim(), f.name)
                                                    onDismiss()
                                                }
                                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                DvFilenameText(
                                                    fileName = f.name,
                                                    color = colors.text,
                                                    style = DvType.bodyMedium
                                                )
                                                Text(
                                                    text = "${f.format} · ${maxOf(1L, f.sizeBytes / 1024L)} KB",
                                                    color = colors.text3,
                                                    style = DvType.hint
                                                )
                                            }
                                            DvTextButton(
                                                text = strings.bridgeOpenInVellum,
                                                leadingIcon = Icons.AutoMirrored.Filled.OpenInNew,
                                                onClick = {
                                                    onOpenSyncedFile(hostInput.trim(), pinInput.trim(), f.name)
                                                    onDismiss()
                                                }
                                            )
                                        }
                                    }
                                }
                            } else if (!isLoading && !isScanning && discovered.isEmpty() && errorMsg == null) {
                                Text(
                                    text = strings.bridgeDisconnectedStatus,
                                    color = colors.text2,
                                    style = DvType.hint
                                )
                            }
                        }

                        BridgeDialogTab.SETUP -> {
                            val steps = listOf(
                                Triple("1", strings.bridgeStep1Title, strings.bridgeStep1Body),
                                Triple("2", strings.bridgeStep2Title, strings.bridgeStep2Body),
                                Triple("3", strings.bridgeStep3Title, strings.bridgeStep3Body)
                            )
                            steps.forEachIndexed { index, (num, title, body) ->
                                Row(
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(DvShapes.card)
                                        .background(colors.soft)
                                        .padding(14.dp)
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(26.dp)
                                            .clip(CircleShape)
                                            .background(colors.accentTint)
                                    ) {
                                        Text(
                                            text = num,
                                            color = colors.accent,
                                            style = DvType.label
                                        )
                                    }
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(text = title, color = colors.text, style = DvType.bodySemiBold)
                                        Text(text = body, color = colors.text2, style = DvType.hint)
                                        if (index == 1) {
                                            Spacer(modifier = Modifier.height(2.dp))
                                            DvTextButton(
                                                text = strings.bridgeCopyTapirLink,
                                                leadingIcon = Icons.Default.ContentCopy,
                                                onClick = {
                                                    clipboard.setText(
                                                        AnnotatedString("https://github.com/ENZYME-APD/tapir-archicad-automation/releases")
                                                    )
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                            Text(
                                text = strings.bridgeOfflineExportTip,
                                color = colors.accent,
                                style = DvType.hint
                            )
                        }

                        BridgeDialogTab.MANUAL -> {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(DvShapes.card)
                                    .background(colors.soft)
                                    .padding(16.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Default.ViewInAr, contentDescription = null, tint = colors.accent, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = strings.archicadDaeTitle,
                                        color = colors.text,
                                        style = DvType.bodySemiBold
                                    )
                                }
                                Text(
                                    text = strings.archicadDaeSteps,
                                    color = colors.text2,
                                    style = DvType.body
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BridgeInputField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier
) {
    val colors = LocalDvColors.current
    Surface(
        color = colors.soft,
        shape = DvShapes.control,
        border = BorderStroke(1.dp, colors.hairlineBorder),
        modifier = modifier.height(42.dp)
    ) {
        Box(
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier.padding(horizontal = 12.dp)
        ) {
            if (value.isEmpty()) {
                Text(text = placeholder, color = colors.text3, style = DvType.hint, maxLines = 1)
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = DvType.body.copy(color = colors.text),
                cursorBrush = SolidColor(colors.accent),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
