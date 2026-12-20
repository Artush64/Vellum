package com.designviewer.app.android

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.designviewer.app.model.AiLayer
import com.designviewer.app.model.AnnotationStroke
import com.designviewer.app.model.LoadedDesignDocument
import java.io.File

/**
 * Coordinates safe staged PDF saving (vector `/OCG` incremental patch or flattened
 * high-res annotated PDF) so both in-place saves and "Save Copy As" share one
 * atomic staging pipeline.
 */
object DocumentSaveCoordinator {

    fun stageAndWriteDocumentPdf(
        appContext: Context,
        doc: LoadedDesignDocument,
        renderer: AiPdfRenderer?,
        visibleObjectNumbers: Set<Int>,
        orderedLayersTopToBottom: List<AiLayer>,
        activePageIndex: Int,
        annotations: List<AnnotationStroke>,
        showAnnotations: Boolean,
        activeVisualBitmap: Bitmap?,
        targetUri: Uri,
        tempPrefix: String = "vellum_save_"
    ): Boolean {
        val stagedFile = File.createTempFile(tempPrefix, ".pdf", appContext.cacheDir)
        return try {
            runCatching {
                val stagedOk = stageDocumentPdfToFile(
                    doc = doc,
                    renderer = renderer,
                    visibleObjectNumbers = visibleObjectNumbers,
                    orderedLayersTopToBottom = orderedLayersTopToBottom,
                    activePageIndex = activePageIndex,
                    annotations = annotations,
                    showAnnotations = showAnnotations,
                    activeVisualBitmap = activeVisualBitmap,
                    destFile = stagedFile
                )
                if (!stagedOk) {
                    false
                } else {
                    DocumentSaver
                        .copyFileToUriSafely(appContext, stagedFile, targetUri, requirePdfHeader = true)
                        .isSuccess
                }
            }.getOrDefault(false)
        } finally {
            stagedFile.delete()
        }
    }

    fun stageDocumentPdfToFile(
        doc: LoadedDesignDocument,
        renderer: AiPdfRenderer?,
        visibleObjectNumbers: Set<Int>,
        orderedLayersTopToBottom: List<AiLayer>,
        activePageIndex: Int,
        annotations: List<AnnotationStroke>,
        showAnnotations: Boolean,
        activeVisualBitmap: Bitmap?,
        destFile: File
    ): Boolean {
        val useVectorPatch = doc is LoadedDesignDocument.Ai &&
            (annotations.isEmpty() || !showAnnotations) &&
            doc.document.ocpPatchInfo != null

        val stagedVector = if (useVectorPatch) {
            val aiDoc = (doc as LoadedDesignDocument.Ai).document
            if (renderer != null) {
                renderer.withBasePdfFile { baseFile, baseLen ->
                    DocumentSaver.writePatchedPdfToFile(
                        aiDoc = aiDoc,
                        basePdfFile = baseFile,
                        basePdfLength = baseLen,
                        visibleObjectNumbers = visibleObjectNumbers,
                        orderedLayersTopToBottom = orderedLayersTopToBottom,
                        activePageIndex = activePageIndex,
                        destFile = destFile
                    )
                }
            } else {
                DocumentSaver.writePatchedPdfToFile(
                    aiDoc = aiDoc,
                    basePdfFile = null,
                    visibleObjectNumbers = visibleObjectNumbers,
                    orderedLayersTopToBottom = orderedLayersTopToBottom,
                    activePageIndex = activePageIndex,
                    destFile = destFile
                )
            }
        } else {
            false
        }

        if (stagedVector) return true
        val bmp = activeVisualBitmap ?: return false
        return DocumentSaver.writePdfBitmapWithAnnotationsToFile(
            bitmap = bmp,
            annotations = annotations,
            includeAnnotations = showAnnotations,
            destFile = destFile
        )
    }
}
