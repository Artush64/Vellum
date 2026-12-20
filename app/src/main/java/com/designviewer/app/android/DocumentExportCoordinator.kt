package com.designviewer.app.android

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.designviewer.app.model.AnnotationStroke
import com.designviewer.app.model.CanvasDomainOps
import com.designviewer.app.model.LoadedDesignDocument
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Coordinates single-view image/PDF export and share-intent preparation while
 * guaranteeing temporary export bitmaps are recycled without ever recycling
 * the active canvas bitmap.
 */
object DocumentExportCoordinator {

    suspend fun prepareExportBitmap(
        context: Context,
        doc: LoadedDesignDocument,
        activeVisualBitmap: Bitmap?,
        selectedSpreadIndex: Int?,
        annotations: List<AnnotationStroke>,
        format: ExportFormat,
        scale: ExportScale,
        includeAnnotations: Boolean
    ): Bitmap? {
        val baseBitmap = if (doc is LoadedDesignDocument.Idml) {
            val targetSpread = selectedSpreadIndex?.let { doc.document.spreads.getOrNull(it) }
            val frames = if (targetSpread != null) {
                doc.document.textFrames.filter { it.spreadId == targetSpread.id }
            } else {
                doc.document.textFrames
            }
            withContext(Dispatchers.Default) {
                BitmapConverter.renderIdmlSummaryBitmap(doc.fileName, doc.document, frames)
            }
        } else {
            activeVisualBitmap
        } ?: return null

        val strokes = if (includeAnnotations && doc !is LoadedDesignDocument.Idml) annotations else emptyList()
        val maxDim = PngExporter.maxExportDimension(context)
        return try {
            withContext(Dispatchers.Default) {
                PngExporter.prepareExportBitmap(baseBitmap, scale, strokes, format, maxDim)
            }
        } finally {
            if (doc is LoadedDesignDocument.Idml && baseBitmap !== activeVisualBitmap && !baseBitmap.isRecycled) {
                baseBitmap.recycle()
            }
        }
    }

    suspend fun exportImage(
        appContext: Context,
        doc: LoadedDesignDocument,
        activeVisualBitmap: Bitmap?,
        selectedSpreadIndex: Int?,
        totalPages: Int,
        currentPageIndex: Int,
        annotations: List<AnnotationStroke>,
        format: ExportFormat,
        scale: ExportScale,
        includeAnnotations: Boolean
    ): ExportResult? {
        val prepared = prepareExportBitmap(
            context = appContext,
            doc = doc,
            activeVisualBitmap = activeVisualBitmap,
            selectedSpreadIndex = selectedSpreadIndex,
            annotations = annotations,
            format = format,
            scale = scale,
            includeAnnotations = includeAnnotations
        ) ?: return null

        return try {
            withContext(Dispatchers.IO) {
                val baseName = CanvasDomainOps.buildExportBaseName(
                    fileName = doc.fileName,
                    isMultiPageAi = doc is LoadedDesignDocument.Ai,
                    totalPages = totalPages,
                    currentPageIndex = currentPageIndex
                )
                PngExporter.exportImage(appContext, prepared, baseName, format)
            }
        } finally {
            if (prepared !== activeVisualBitmap && !prepared.isRecycled) {
                prepared.recycle()
            }
        }
    }

    suspend fun exportPdf(
        appContext: Context,
        doc: LoadedDesignDocument,
        activeVisualBitmap: Bitmap?,
        selectedSpreadIndex: Int?,
        totalPages: Int,
        currentPageIndex: Int,
        annotations: List<AnnotationStroke>,
        includeAnnotations: Boolean
    ): ExportResult? {
        val prepared = prepareExportBitmap(
            context = appContext,
            doc = doc,
            activeVisualBitmap = activeVisualBitmap,
            selectedSpreadIndex = selectedSpreadIndex,
            annotations = annotations,
            format = ExportFormat.JPEG,
            scale = ExportScale.PRINT_2X,
            includeAnnotations = includeAnnotations
        ) ?: return null

        return try {
            withContext(Dispatchers.IO) {
                val baseName = CanvasDomainOps.buildExportBaseName(
                    fileName = doc.fileName,
                    isMultiPageAi = doc is LoadedDesignDocument.Ai,
                    totalPages = totalPages,
                    currentPageIndex = currentPageIndex
                )
                PngExporter.exportPdf(appContext, prepared, baseName)
            }
        } finally {
            if (prepared !== activeVisualBitmap && !prepared.isRecycled) {
                prepared.recycle()
            }
        }
    }

    suspend fun exportForShare(
        appContext: Context,
        doc: LoadedDesignDocument,
        activeVisualBitmap: Bitmap?,
        selectedSpreadIndex: Int?,
        totalPages: Int,
        currentPageIndex: Int,
        annotations: List<AnnotationStroke>,
        format: ExportFormat,
        scale: ExportScale,
        includeAnnotations: Boolean
    ): Uri? {
        val prepared = prepareExportBitmap(
            context = appContext,
            doc = doc,
            activeVisualBitmap = activeVisualBitmap,
            selectedSpreadIndex = selectedSpreadIndex,
            annotations = annotations,
            format = format,
            scale = scale,
            includeAnnotations = includeAnnotations
        ) ?: return null

        return try {
            withContext(Dispatchers.IO) {
                val baseName = CanvasDomainOps.buildExportBaseName(
                    fileName = doc.fileName,
                    isMultiPageAi = doc is LoadedDesignDocument.Ai,
                    totalPages = totalPages,
                    currentPageIndex = currentPageIndex
                )
                PngExporter.exportForShare(appContext, prepared, baseName, format)
            }
        } finally {
            if (prepared !== activeVisualBitmap && !prepared.isRecycled) {
                prepared.recycle()
            }
        }
    }
}
