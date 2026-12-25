package com.designviewer.app.android

import java.io.File

/**
 * Manages Vellum Bridge operations: download files, pull Archicad 3D.
 * 
 * Extracted from DesignViewerViewModel to reduce god class complexity.
 * Note: High-level operations requiring Context/ViewModel are delegated by ViewModel.
 */
object BridgeManager {

    // ---- File Operations ----

    fun downloadToLocalFile(
        baseUrl: String,
        pin: String,
        fileName: String,
        destDir: File
    ): File {
        return com.designviewer.app.android.VellumBridgeClient.downloadToLocalFile(
            baseUrl,
            pin,
            fileName,
            destDir
        ).getOrThrow()
    }

    // ---- Archicad Operations ----

    fun pullLiveArchicad3D(
        baseUrl: String,
        pin: String
    ): BridgePull3DResult {
        return com.designviewer.app.android.VellumBridgeClient.pullLiveArchicad3D(baseUrl, pin).getOrThrow()
    }

    // ---- Helper Functions (ViewModel delegates to this) ----

    fun normalizeBaseUrl(raw: String): String {
        return com.designviewer.app.android.VellumBridgeClient.normalizeBaseUrl(raw)
    }

    fun discoverBridges(): List<DiscoveredBridge> {
        return com.designviewer.app.android.VellumBridgeClient.discoverBridges()
    }
}
