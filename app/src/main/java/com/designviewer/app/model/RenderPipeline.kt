package com.designviewer.app.model

import com.designviewer.app.android.AiPdfRenderer
import com.designviewer.app.android.JpegImageDecoder
import java.io.File

/**
 * Manages rendering resource lifecycle.
 * Handles closing of active AiPdfRenderer and JpegSession.
 * 
 * Extracted from DesignViewerViewModel to reduce god class complexity.
 * Note: Session creation is handled by DocumentLoader; this only manages lifecycle.
 */
class RenderPipeline {

    // State tracking
    private var _activeAiRenderer: AiPdfRenderer? = null
    private var _activeJpegSession: JpegImageDecoder.JpegSession? = null

    // Job tracking (ViewModel responsibility for lifecycle management)
    var aiRenderJob: Any? = null
    var tileRenderJob: Any? = null
    var psdRenderJob: Any? = null
    var inddDecodeJob: Any? = null

    val activeAiRenderer: AiPdfRenderer? get() = _activeAiRenderer
    val activeJpegSession: JpegImageDecoder.JpegSession? get() = _activeJpegSession

    /**
     * Sets the active AI/PDF renderer.
     * Does not create new renderers; use DocumentLoader for that.
     */
    fun setActiveAiRenderer(renderer: AiPdfRenderer?) {
        closeAiRenderer()
        _activeAiRenderer = renderer
    }

    /**
     * Sets the active JPEG session.
     * Does not create new sessions; use DocumentLoader for that.
     */
    fun setActiveJpegSession(session: JpegImageDecoder.JpegSession?) {
        closeJpegSession()
        _activeJpegSession = session
    }

    /**
     * Closes the active AI/PDF renderer.
     */
    fun closeAiRenderer() {
        val oldRenderer = _activeAiRenderer
        _activeAiRenderer = null
        if (oldRenderer != null) {
            runCatching { oldRenderer.close() }
        }
    }

    /**
     * Closes the active JPEG session.
     */
    fun closeJpegSession() {
        val oldSession = _activeJpegSession
        _activeJpegSession = null
        if (oldSession != null) {
            runCatching { oldSession.markClosing() }
            runCatching { oldSession.releaseResourcesAndDelete() }
        }
    }

    /**
     * Closes all rendering resources.
     */
    fun closeAll() {
        closeAiRenderer()
        closeJpegSession()
    }
}
