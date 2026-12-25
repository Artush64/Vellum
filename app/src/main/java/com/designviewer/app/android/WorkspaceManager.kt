package com.designviewer.app.android

import android.content.Context
import android.net.Uri
import java.io.File

/**
 * Manages workspace operations: create, save, delete, relink documents, list workspaces.
 * 
 * Extracted from DesignViewerViewModel to reduce god class complexity.
 */
object WorkspaceManager {

    // ---- Workspace CRUD Operations ----

    fun listWorkspaces(store: ProjectWorkspaceStore): List<ProjectWorkspace> {
        return store.listWorkspaces()
    }

    fun saveWorkspace(store: ProjectWorkspaceStore, ws: ProjectWorkspace) {
        store.saveWorkspace(ws)
    }

    fun deleteWorkspace(store: ProjectWorkspaceStore, id: String) {
        store.deleteWorkspace(id)
    }

    // ---- Workspace Document Management ----

    fun createWorkspace(store: ProjectWorkspaceStore, name: String): ProjectWorkspace {
        val ws = ProjectWorkspace(
            id = System.currentTimeMillis().toString(),
            name = name.trim(),
            documents = emptyList(),
            updatedAtMs = System.currentTimeMillis()
        )
        store.saveWorkspace(ws)
        return ws
    }

    fun attachRecentToWorkspace(
        store: ProjectWorkspaceStore,
        context: Context,
        workspaceId: String,
        entry: RecentFileEntry
    ): List<ProjectWorkspace>? {
        val appContext = context.applicationContext
        
        val docId = runCatching {
            DocumentIdentity.computeFingerprint(appContext, Uri.parse(entry.uriString))
        }.getOrDefault(entry.fileName.hashCode().toString(16))
        
        val ref = WorkspaceDocumentRef(docId, entry.fileName, entry.uriString, entry.formatName)
        
        val target = store.listWorkspaces().firstOrNull { it.id == workspaceId } ?: return null
        val nextRefs = (target.documents.filterNot { it.docId == docId } + ref)
        store.saveWorkspace(target.copy(documents = nextRefs, updatedAtMs = System.currentTimeMillis()))
        
        return store.listWorkspaces()
    }

    fun relinkWorkspaceDocument(
        store: ProjectWorkspaceStore,
        context: Context,
        workspaceId: String,
        oldDocId: String,
        newUri: Uri
    ): List<ProjectWorkspace>? {
        val appContext = context.applicationContext
        
        val newName = DocumentLoader.resolveDisplayName(appContext, newUri)
        val target = store.listWorkspaces().firstOrNull { it.id == workspaceId } ?: return null
        val nextRefs = target.documents.map { d ->
            if (d.docId == oldDocId) d.copy(uriString = newUri.toString(), fileName = newName) else d
        }
        store.saveWorkspace(target.copy(documents = nextRefs, updatedAtMs = System.currentTimeMillis()))
        
        return store.listWorkspaces()
    }

    // ---- Workspace Export/Import ----

    fun exportWorkspaceZip(
        context: Context,
        ws: ProjectWorkspace,
        destUri: Uri,
        projStore: ProjectDataStore,
        annStore: AnnotationStore
    ): Result<String> {
        return runCatching {
            val res = ReviewPackageExporter.exportToUri(
                context.applicationContext,
                destUri,
                ws,
                projStore,
                annStore
            )
            if (res.success) res.displayPath else error(res.errorMessage ?: "Export failed")
        }
    }

    fun importWorkspaceZip(
        context: Context,
        srcUri: Uri,
        wsStore: ProjectWorkspaceStore,
        projStore: ProjectDataStore,
        annStore: AnnotationStore,
        existingIds: Set<String> = emptySet()
    ): Result<ReviewPackImportResult> {
        return runCatching {
            val res = ReviewPackageExporter.importFromUri(
                context.applicationContext,
                srcUri,
                wsStore,
                projStore,
                annStore,
                existingIds
            )
            res to wsStore.listWorkspaces()
        }.map { (importResult, workspaceList) ->
            importResult
        }
    }
}
