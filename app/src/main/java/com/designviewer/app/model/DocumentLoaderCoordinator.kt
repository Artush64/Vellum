package com.designviewer.app.model

import android.content.Context
import android.net.Uri
import com.designviewer.app.android.AppPreferences
import com.designviewer.app.android.DocumentIdentity
import com.designviewer.app.android.DocumentLoader
import com.designviewer.app.android.ProjectDataStore

/**
 * Coordinates document loading operations: format detection, DocumentLoader,
 * fingerprinting, and review bundle loading.
 * 
 * Extracted from DesignViewerViewModel to reduce god class complexity.
 */
class DocumentLoaderCoordinator(
    private val projectDataStore: ProjectDataStore?,
    private val appPreferences: AppPreferences,
) {

    /**
     * Loads a document from a URI, detecting format and loading review bundle.
     * 
     * @param context Android context (for DocumentLoader)
     * @param uri The content URI to load
     * @param docId The document fingerprint (if already known, otherwise computed)
     * @return A pair of (LoadedDesignDocument, DocumentReviewBundle)
     */
    suspend fun loadDocumentFromUri(
        context: Context,
        uri: Uri,
        docId: String? = null,
    ): Result<Pair<LoadedDesignDocument, DocumentReviewBundle>> {
        return runCatching {
            val appContext = context.applicationContext
            
            // Compute document fingerprint if not provided
            val computedDocId = docId ?: DocumentIdentity.computeFingerprint(appContext, uri)
            
            // Load document from URI
            val loaded = DocumentLoader.loadFromUri(appContext, uri)
            
            // Load review bundle (measurements, pins, viewpoints, bookmarks)
            val loadedBundle = projectDataStore?.load(computedDocId)
                ?.copy(displayName = if (loaded.fileName.isNotBlank()) loaded.fileName else "")
                ?: DocumentReviewBundle(docId = computedDocId, displayName = loaded.fileName)
            
            // Save updated bundle
            if (projectDataStore != null) {
                projectDataStore.save(loadedBundle)
            }
            
            // Update recent files
            appPreferences.recordRecentFile(
                uriString = uri.toString(),
                fileName = loaded.fileName,
                formatName = loaded.format.name,
                fileSizeBytes = 0L
            )
            
            loaded to loadedBundle
        }
    }

    /**
     * Opens a document by its fingerprint without re-parsing the file.
     * Used for opening from recent files or pins.
     */
    suspend fun openDocumentByFingerprint(
        context: Context,
        uri: Uri,
        docId: String,
        fileName: String,
    ): Result<LoadedDesignDocument> {
        return runCatching {
            val appContext = context.applicationContext
            DocumentLoader.loadFromUri(appContext, uri).also { loaded ->
                // Update recent files
                appPreferences.recordRecentFile(
                    uriString = uri.toString(),
                    fileName = loaded.fileName,
                    formatName = loaded.format.name,
                    fileSizeBytes = 0L
                )
            }
        }
    }

    /**
     * Saves a document review bundle (measurements, pins, viewpoints, bookmarks).
     */
    fun saveReviewBundle(bundle: DocumentReviewBundle): Result<Unit> {
        return runCatching {
            projectDataStore?.save(bundle)
        }
    }

    /**
     * Gets the recent files list.
     */
    fun getRecentFiles(): List<com.designviewer.app.android.RecentFileEntry> {
        return appPreferences.getRecentFiles()
    }

    /**
     * Clears unpinned recent files.
     */
    fun clearUnpinnedRecentFiles(): List<com.designviewer.app.android.RecentFileEntry> {
        return appPreferences.clearUnpinnedRecentFiles()
    }

    /**
     * Toggles pin on a recent file.
     */
    fun togglePinRecent(uriString: String): List<com.designviewer.app.android.RecentFileEntry> {
        return appPreferences.togglePinRecent(uriString)
    }

    /**
     * Removes a recent file by URI string.
     */
    fun removeRecent(uriString: String): List<com.designviewer.app.android.RecentFileEntry> {
        return appPreferences.removeRecent(uriString)
    }
}
