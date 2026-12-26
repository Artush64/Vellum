package com.designviewer.app.ui.components

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import com.designviewer.app.android.BatchExportMode
import com.designviewer.app.android.BatchExportResult
import com.designviewer.app.android.BatchExporter
import com.designviewer.app.android.RecentFileEntry
import com.designviewer.app.ui.i18n.LocalStrings
import com.designviewer.app.ui.theme.DvShapes
import com.designviewer.app.ui.theme.DvType
import com.designviewer.app.ui.theme.LocalDvColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun BatchExportDialog(
    recentFiles: List<RecentFileEntry>,
    onDismiss: () -> Unit
) {
    val colors = LocalDvColors.current
    val strings = LocalStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val exportable = remember(recentFiles) {
        recentFiles.filter { f ->
            val fmt = f.formatName.uppercase()
            fmt != "ARCHICAD_3D" && fmt != "3D"
        }
    }

    var filterFmt by remember { mutableStateOf("ALL") }
    var mode by remember { mutableStateOf(BatchExportMode.COMBINED_PDF) }
    val checkedMap = remember(exportable) {
        mutableStateMapOf<String, Boolean>().apply {
            exportable.forEach { put(it.uriString, true) }
        }
    }

    var isRunning by remember { mutableStateOf(false) }
    var progressDone by remember { mutableIntStateOf(0) }
    var progressTotal by remember { mutableIntStateOf(0) }
    var progressName by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<BatchExportResult?>(null) }

    val filtered = remember(exportable, filterFmt) {
        if (filterFmt == "ALL") exportable
        else exportable.filter { it.formatName.equals(filterFmt, ignoreCase = true) }
    }

    Dialog(
        onDismissRequest = { if (!isRunning) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        DvAnimatedDialogSurface(
            modifier = Modifier
                .padding(24.dp)
                .widthIn(min = 360.dp, max = 660.dp)
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 640.dp)
                    .padding(22.dp)
            ) {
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
                            imageVector = Icons.Default.Download,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(22.dp)
                        )
                        Column {
                            Text(text = strings.batchExportTitle, color = colors.text, style = DvType.title)
                            Text(text = strings.batchExportSub, color = colors.text2, style = DvType.hint)
                        }
                    }
                    DvIconButton(
                        icon = Icons.Default.Close,
                        contentDescription = strings.close,
                        size = DvIconButtonSize.COMPACT,
                        enabled = !isRunning,
                        onClick = onDismiss
                    )
                }

                DvSegmented(
                    options = listOf(
                        BatchExportMode.COMBINED_PDF to strings.batchModeCombinedPdf,
                        BatchExportMode.INDIVIDUAL_PDFS to strings.batchModeIndividualPdfs,
                        BatchExportMode.INDIVIDUAL_PNGS to strings.batchModePngs
                    ),
                    selected = mode,
                    onSelect = { if (!isRunning) mode = it },
                    equalWidth = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("ALL" to strings.allFormatsFilter, "INDD" to "INDD", "AI" to "AI", "PDF" to "PDF", "PSD" to "PSD").forEach { (k, label) ->
                            DvChip(
                                label = label,
                                selected = filterFmt == k,
                                onClick = { filterFmt = k }
                            )
                        }
                    }
                    DvTextButton(
                        text = if (filtered.all { checkedMap[it.uriString] == true }) strings.clearSelectionBtn else strings.selectAllBtn,
                        height = 34.dp,
                        onClick = {
                            val nextVal = !filtered.all { checkedMap[it.uriString] == true }
                            filtered.forEach { checkedMap[it.uriString] = nextVal }
                        }
                    )
                }

                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                ) {
                    if (filtered.isEmpty()) {
                        Text(
                            text = strings.batchEmptyHint,
                            color = colors.text2,
                            style = DvType.body,
                            modifier = Modifier.padding(vertical = 20.dp)
                        )
                    } else {
                        filtered.forEach { entry ->
                            val isChecked = checkedMap[entry.uriString] == true
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(DvShapes.control)
                                    .background(if (isChecked) colors.accentTint else colors.soft)
                                    .border(BorderStroke(1.dp, colors.hairlineBorder), DvShapes.control)
                                    .clickable { checkedMap[entry.uriString] = !isChecked }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Checkbox(
                                    checked = isChecked,
                                    onCheckedChange = { checkedMap[entry.uriString] = it },
                                    colors = CheckboxDefaults.colors(checkedColor = colors.accent)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    DvFilenameText(fileName = entry.fileName, color = colors.text, style = DvType.bodyMedium)
                                    Text(text = entry.formatName, color = colors.text3, style = DvType.hint)
                                }
                            }
                        }
                    }
                }

                if (isRunning) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = colors.accent)
                        Text(
                            text = "$progressDone / $progressTotal · $progressName",
                            color = colors.text2,
                            style = DvType.hint
                        )
                    }
                }

                result?.let { res ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(DvShapes.card)
                            .background(colors.accentTint)
                            .padding(12.dp)
                    ) {
                        Text(
                            text = String.format(strings.batchDoneSummary, res.exportedFiles, res.exportedPages),
                            color = colors.text,
                            style = DvType.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        val shareFile = res.shareableFile
                        if (shareFile != null && shareFile.exists()) {
                            DvTextButton(
                                text = strings.shareBtn,
                                leadingIcon = Icons.Default.IosShare,
                                primary = true,
                                onClick = { shareExportedFile(context, shareFile) }
                            )
                        }
                    }
                }

                val selectedEntries = filtered.filter { checkedMap[it.uriString] == true }
                Row(
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    DvTextButton(
                        text = "${strings.batchStartBtn} (${selectedEntries.size})",
                        leadingIcon = Icons.Default.Download,
                        primary = true,
                        enabled = !isRunning && selectedEntries.isNotEmpty(),
                        onClick = {
                            isRunning = true
                            result = null
                            progressDone = 0
                            progressTotal = selectedEntries.size
                            val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
                            scope.launch {
                                val r = withContext(Dispatchers.IO) {
                                    val result = BatchExporter.exportDocuments(context, selectedEntries, mode) { done, tot, nm ->
                                        mainHandler.post {
                                            progressDone = done
                                            progressTotal = tot
                                            progressName = nm
                                        }
                                    }
                                    // Cleanup temporary files after export completes
                                    BatchExporter.cleanupTempFiles(context)
                                    result
                                }
                                isRunning = false
                                result = r
                            }
                        }
                    )
                }
            }
        }
    }
}

private fun shareExportedFile(context: Context, file: java.io.File) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "application/pdf"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, file.name))
}
