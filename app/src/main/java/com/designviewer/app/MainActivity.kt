package com.designviewer.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import com.designviewer.app.model.AppThemeMode
import com.designviewer.app.ui.DesignViewerApp
import com.designviewer.app.ui.DesignViewerViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val viewModel: DesignViewerViewModel by viewModels()
    private var pendingPhotoPinId: String? = null
    private var pendingExportWorkspace: com.designviewer.app.android.ProjectWorkspace? = null
    private var pendingExportWorkspaceId: String? = null
    private var pendingRelinkWorkspaceId: String? = null
    private var pendingRelinkDocId: String? = null

    private val openDocumentLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            openUserUri(uri)
        }
    }

    private val openRevisionBLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) viewModel.openRevisionB(this, uri)
    }

    private val attachPinPhotoLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        val pinId = pendingPhotoPinId
        pendingPhotoPinId = null
        if (uri != null && pinId != null) viewModel.attachPhotoToPin(this, pinId, uri)
    }

    private val importGeoLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) viewModel.importGeoFile(this, uri)
    }

    private val exportZipLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri: Uri? ->
        val ws = pendingExportWorkspace ?: pendingExportWorkspaceId?.let { id ->
            viewModel.uiState.value.workspaces.firstOrNull { it.id == id }
        }
        pendingExportWorkspace = null
        pendingExportWorkspaceId = null
        if (uri != null && ws != null) viewModel.exportWorkspaceZip(this, ws, uri)
    }

    private val importZipLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) viewModel.importWorkspaceZip(this, uri)
    }

    private val savePdfCopyLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri: Uri? ->
        if (uri != null) viewModel.saveDocumentCopyToUri(this, uri)
    }

    private val exportBackupLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri: Uri? ->
        if (uri != null) viewModel.exportFullBackup(this, uri)
    }

    private val restoreBackupLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) viewModel.restoreFullBackup(this, uri)
    }

    private val relinkDocLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        val wsId = pendingRelinkWorkspaceId
        val oldDocId = pendingRelinkDocId
        pendingRelinkWorkspaceId = null
        pendingRelinkDocId = null
        if (uri != null && wsId != null && oldDocId != null) {
            viewModel.relinkWorkspaceDocument(this, wsId, oldDocId, uri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        viewModel.initStorage(this)

        if (savedInstanceState == null) {
            cleanupStaleCacheFiles()
            handleIncomingIntent(intent)
        } else {
            pendingPhotoPinId = savedInstanceState.getString(KEY_PENDING_PHOTO_PIN)
            pendingExportWorkspaceId = savedInstanceState.getString(KEY_PENDING_EXPORT_WS)
            pendingRelinkWorkspaceId = savedInstanceState.getString(KEY_PENDING_RELINK_WS)
            pendingRelinkDocId = savedInstanceState.getString(KEY_PENDING_RELINK_DOC)
        }

        setContent {
            val state by viewModel.uiState.collectAsState()

            LaunchedEffect(state.settings.themeMode, state.document, state.isPresentationMode) {
                val controller = WindowCompat.getInsetsController(window, window.decorView)
                val isLight = state.settings.themeMode == AppThemeMode.LIGHT
                controller.isAppearanceLightStatusBars = isLight
                controller.isAppearanceLightNavigationBars = isLight
                controller.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE

                // Hide status & navigation/taskbar on open canvas (Immersive Mode) with swipe-to-reveal
                if (state.document != null || state.isPresentationMode) {
                    controller.hide(WindowInsetsCompat.Type.systemBars())
                } else {
                    controller.show(WindowInsetsCompat.Type.systemBars())
                }
            }

            DesignViewerApp(
                viewModel = viewModel,
                onRequestOpenFile = {
                    openDocumentLauncher.launch(arrayOf("*/*"))
                },
                onOpenRecentUri = { uri ->
                    openUserUri(uri)
                },
                onRequestOpenRevisionB = {
                    openRevisionBLauncher.launch(arrayOf("*/*"))
                },
                onRequestAttachPinPhoto = { pinId ->
                    pendingPhotoPinId = pinId
                    attachPinPhotoLauncher.launch(arrayOf("image/*"))
                },
                onRequestImportGeo = {
                    importGeoLauncher.launch(arrayOf("*/*"))
                },
                onRequestExportWorkspaceZip = { ws ->
                    pendingExportWorkspace = ws
                    pendingExportWorkspaceId = ws.id
                    exportZipLauncher.launch("${ws.name.replace(' ', '_')}.zip")
                },
                onRequestImportWorkspaceZip = {
                    importZipLauncher.launch(arrayOf("application/zip", "*/*"))
                },
                onRequestRelinkDoc = { wsId, docRef ->
                    pendingRelinkWorkspaceId = wsId
                    pendingRelinkDocId = docRef.docId
                    relinkDocLauncher.launch(arrayOf("*/*"))
                },
                onRequestSavePdfCopy = { suggestedName ->
                    savePdfCopyLauncher.launch(suggestedName)
                },
                onRequestExportBackup = { suggestedName ->
                    exportBackupLauncher.launch(suggestedName)
                },
                onRequestRestoreBackup = {
                    restoreBackupLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream", "*/*"))
                }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        viewModel.onTrimMemory(level)
    }

    private fun openUserUri(uri: Uri) {
        runCatching {
            contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        }.onFailure {
            runCatching {
                contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
        }
        viewModel.openUri(
            context = this,
            uri = uri,
            defaultSidePanelOpen = false
        )
    }

    private fun handleIncomingIntent(intent: Intent?) {
        val action = intent?.action ?: return
        if (action == Intent.ACTION_VIEW) {
            val uri = intent.data ?: return
            openUserUri(uri)
        }
    }

    private fun cleanupStaleCacheFiles() {
        val dir = cacheDir
        lifecycleScope.launch(Dispatchers.IO) {
            dir.listFiles()?.forEach { file ->
                val name = file.name
                if (file.isFile && (
                        name.startsWith("ai_doc_") ||
                            name.startsWith("ai_preview_") ||
                            name.startsWith("ai_trimmed_") ||
                            name.startsWith("jpeg_doc_") ||
                            name.startsWith("vellum_save_") ||
                            name.startsWith("vellum_copy_") ||
                            name.startsWith("gis_import")
                        )
                ) {
                    file.delete()
                }
            }
            listOf("render_cache", "thumbnails").forEach { sub ->
                java.io.File(dir, sub).listFiles()?.forEach { f ->
                    if (f.isFile && f.name.endsWith(".tmp")) {
                        f.delete()
                    }
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_PENDING_PHOTO_PIN, pendingPhotoPinId)
        outState.putString(KEY_PENDING_EXPORT_WS, pendingExportWorkspace?.id ?: pendingExportWorkspaceId)
        outState.putString(KEY_PENDING_RELINK_WS, pendingRelinkWorkspaceId)
        outState.putString(KEY_PENDING_RELINK_DOC, pendingRelinkDocId)
    }

    private fun isTabletWidth(): Boolean {
        return resources.configuration.screenWidthDp >= 840
    }

    companion object {
        private const val KEY_PENDING_PHOTO_PIN = "pending_photo_pin_id"
        private const val KEY_PENDING_EXPORT_WS = "pending_export_ws_id"
        private const val KEY_PENDING_RELINK_WS = "pending_relink_ws_id"
        private const val KEY_PENDING_RELINK_DOC = "pending_relink_doc_id"
    }
}
