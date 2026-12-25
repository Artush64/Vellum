package com.designviewer.app.model

import com.designviewer.app.parser.RawImage
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

enum class PsdColorMode(val code: Int, val label: String) {
    BITMAP(0, "Bitmap"),
    GRAYSCALE(1, "Grayscale"),
    INDEXED(2, "Indexed"),
    RGB(3, "RGB"),
    CMYK(4, "CMYK"),
    MULTICHANNEL(7, "Multichannel"),
    DUOTONE(8, "Duotone"),
    LAB(9, "Lab"),
    UNKNOWN(-1, "Unknown");

    companion object {
        fun fromCode(code: Int): PsdColorMode = entries.firstOrNull { it.code == code } ?: UNKNOWN
    }
}

data class PsdHeader(
    val width: Int,
    val height: Int,
    val channels: Int,
    val depth: Int,
    val colorMode: PsdColorMode
)

data class PsdChannelLocation(
    val channelId: Int,
    val offset: Long,
    val length: Int
)

data class PsdCompositeLocation(
    val offset: Long,
    val length: Long
)

data class PsdLayer(
    val id: Int,
    val name: String,
    val top: Int,
    val left: Int,
    val bottom: Int,
    val right: Int,
    val opacity: Int,
    val blendMode: String,
    val initiallyVisible: Boolean,
    val image: RawImage?,
    val groupPath: List<String> = emptyList(),
    val isGroupDivider: Boolean = false,
    val channelLocations: List<PsdChannelLocation> = emptyList()
) {
    val width: Int get() = (right - left).coerceAtLeast(0)
    val height: Int get() = (bottom - top).coerceAtLeast(0)
}

data class PsdDocument(
    val header: PsdHeader,
    val layers: List<PsdLayer>,
    val compositeImage: RawImage?,
    val sourceFilePath: String? = null,
    val compositeLocation: PsdCompositeLocation? = null,
    val indexedPalette: ByteArray? = null
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PsdDocument) return false
        return header == other.header &&
            layers == other.layers &&
            compositeImage == other.compositeImage &&
            sourceFilePath == other.sourceFilePath &&
            compositeLocation == other.compositeLocation &&
            indexedPalette.contentEquals(other.indexedPalette)
    }

    override fun hashCode(): Int {
        var result = header.hashCode()
        result = 31 * result + layers.hashCode()
        result = 31 * result + (compositeImage?.hashCode() ?: 0)
        result = 31 * result + (sourceFilePath?.hashCode() ?: 0)
        result = 31 * result + (compositeLocation?.hashCode() ?: 0)
        result = 31 * result + (indexedPalette?.contentHashCode() ?: 0)
        return result
    }
    /**
     * Composites visible layers bottom-to-top using Porter-Duff SRC_OVER alpha blending.
     */
    fun renderComposite(
        visibleLayerIds: Set<Int>,
        opacityOverrides: Map<Int, Int> = emptyMap(),
        orderedLayersBottomToTop: List<PsdLayer> = layers,
        dimmedLayerIds: Set<Int> = emptySet(),
        isCancelled: () -> Boolean = { false }
    ): RawImage {
        val w = header.width.coerceAtLeast(1)
        val h = header.height.coerceAtLeast(1)
        val totalPixels = w.toLong() * h.toLong()
        require(totalPixels <= 64_000_000L) { "PSD canvas exceeds safe memory limit (${w}x$h)" }
        val out = IntArray(totalPixels.toInt())

        if (orderedLayersBottomToTop.isEmpty()) {
            compositeImage?.let { comp ->
                if (comp.width == w && comp.height == h) {
                    comp.argbPixels.copyInto(out)
                }
            }
            return RawImage(w, h, out)
        }

        // Parallelize row-stripe compositing across CPU cores for large canvases (512x512+)
        val workerCount = if (w * h >= 262_144) {
            Runtime.getRuntime().availableProcessors().coerceIn(2, 4)
        } else {
            1
        }

        if (workerCount == 1) {
            renderStripe(0, h, w, out, visibleLayerIds, opacityOverrides, orderedLayersBottomToTop, dimmedLayerIds, isCancelled)
        } else {
            val pool = sharedCompositePool
            val latch = CountDownLatch(workerCount)
            val rowsPerWorker = (h + workerCount - 1) / workerCount
            for (worker in 0 until workerCount) {
                val yFrom = worker * rowsPerWorker
                val yTo = minOf(h, yFrom + rowsPerWorker)
                if (yFrom >= yTo) {
                    latch.countDown()
                    continue
                }
                pool.execute {
                    try {
                        renderStripe(yFrom, yTo, w, out, visibleLayerIds, opacityOverrides, orderedLayersBottomToTop, dimmedLayerIds, isCancelled)
                    } finally {
                        latch.countDown()
                    }
                }
            }
            latch.await()
        }
        return RawImage(w, h, out)
    }

    companion object {
        private val sharedCompositePool: ExecutorService by lazy {
            val threads = Runtime.getRuntime().availableProcessors().coerceIn(2, 4)
            Executors.newFixedThreadPool(threads) { runnable ->
                Thread(runnable, "psd-composite").apply { isDaemon = true }
            }
        }
    }

    private fun renderStripe(
        stripeStartY: Int,
        stripeEndY: Int,
        canvasW: Int,
        out: IntArray,
        visibleLayerIds: Set<Int>,
        opacityOverrides: Map<Int, Int>,
        orderedLayersBottomToTop: List<PsdLayer>,
        dimmedLayerIds: Set<Int>,
        isCancelled: () -> Boolean
    ) {
        // PSD layer list is ordered bottom-to-top in the file.
        for (layer in orderedLayersBottomToTop) {
            if (isCancelled()) return
            if (layer.isGroupDivider) continue
            if (layer.id !in visibleLayerIds) continue
            val layerImg = layer.image ?: continue
            val baseOpacity = (opacityOverrides[layer.id] ?: layer.opacity).coerceIn(0, 255)
            // Spec 5.3: Dimmed state renders at 32% of the layer's opacity
            val layerOpacity = if (layer.id in dimmedLayerIds) {
                (baseOpacity * 0.32f).toInt().coerceIn(0, 255)
            } else {
                baseOpacity
            }
            if (layerOpacity == 0) continue

            val startX = layer.left.coerceAtLeast(0)
            val endX = layer.right.coerceAtMost(canvasW)
            val startY = layer.top.coerceAtLeast(stripeStartY)
            val endY = layer.bottom.coerceAtMost(stripeEndY)
            if (startX >= endX || startY >= endY) continue

            val srcW = layerImg.width
            val srcPixels = layerImg.argbPixels

            for (y in startY until endY) {
                val srcY = y - layer.top
                if (srcY < 0 || srcY >= layerImg.height) continue
                val dstRowOffset = y * canvasW
                val srcRowOffset = srcY * srcW
                for (x in startX until endX) {
                    val srcX = x - layer.left
                    if (srcX < 0 || srcX >= srcW) continue
                    val srcPixel = srcPixels[srcRowOffset + srcX]
                    val srcA = ((srcPixel ushr 24) and 0xFF) * layerOpacity / 255
                    if (srcA == 0) continue

                    val srcR = (srcPixel ushr 16) and 0xFF
                    val srcG = (srcPixel ushr 8) and 0xFF
                    val srcB = srcPixel and 0xFF

                    val dstIdx = dstRowOffset + x
                    if (srcA == 255) {
                        out[dstIdx] = (0xFF shl 24) or (srcR shl 16) or (srcG shl 8) or srcB
                    } else {
                        val dstPixel = out[dstIdx]
                        val dstA = (dstPixel ushr 24) and 0xFF
                        val dstR = (dstPixel ushr 16) and 0xFF
                        val dstG = (dstPixel ushr 8) and 0xFF
                        val dstB = dstPixel and 0xFF

                        val sa = srcA / 255f
                        val da = dstA / 255f
                        val outA = sa + da * (1f - sa)
                        if (outA <= 0f) {
                            out[dstIdx] = 0
                        } else {
                            val invSa = 1f - sa
                            val outR = ((srcR * sa + dstR * da * invSa) / outA).toInt().coerceIn(0, 255)
                            val outG = ((srcG * sa + dstG * da * invSa) / outA).toInt().coerceIn(0, 255)
                            val outB = ((srcB * sa + dstB * da * invSa) / outA).toInt().coerceIn(0, 255)
                            val outAInt = (outA * 255f).toInt().coerceIn(0, 255)
                            out[dstIdx] = (outAInt shl 24) or (outR shl 16) or (outG shl 8) or outB
                        }
                    }
                }
            }
        }
    }
}

data class AiArtboard(
    val index: Int,
    val title: String,
    val widthPt: Float?,
    val heightPt: Float?
)

data class AiLayer(
    val objectNumber: Int,
    val name: String,
    val initiallyVisible: Boolean,
    val parentObjectNumber: Int? = null,
    val groupPath: List<String> = emptyList(),
    val depth: Int = 0
)

data class AiOcpPatchInfo(
    val catalogObjectNumber: Int,
    val catalogDictWithoutOcp: String,
    val ocgsArrayBody: String,
    val orderEntry: String?,
    val trailerSize: Int,
    val trailerInfoRef: String?,
    val prevStartXref: Long
)

data class AiDocument(
    val pdfBytes: ByteArray = ByteArray(0),
    val pdfFilePath: String? = null,
    val pdfByteLength: Long = pdfBytes.size.toLong(),
    val isPdfCompatible: Boolean,
    val pdfVersion: String?,
    val pageCount: Int,
    val artboards: List<AiArtboard>,
    val title: String?,
    val creator: String?,
    val producer: String?,
    val layers: List<AiLayer> = emptyList(),
    val ocpPatchInfo: AiOcpPatchInfo? = null
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is AiDocument) return false
        return pdfBytes.contentEquals(other.pdfBytes) &&
            pdfFilePath == other.pdfFilePath &&
            pdfByteLength == other.pdfByteLength &&
            isPdfCompatible == other.isPdfCompatible &&
            pdfVersion == other.pdfVersion &&
            pageCount == other.pageCount &&
            artboards == other.artboards &&
            title == other.title &&
            creator == other.creator &&
            producer == other.producer &&
            layers == other.layers &&
            ocpPatchInfo == other.ocpPatchInfo
    }

    override fun hashCode(): Int {
        var result = pdfBytes.contentHashCode()
        result = 31 * result + (pdfFilePath?.hashCode() ?: 0)
        result = 31 * result + pdfByteLength.hashCode()
        result = 31 * result + isPdfCompatible.hashCode()
        result = 31 * result + (pdfVersion?.hashCode() ?: 0)
        result = 31 * result + pageCount
        result = 31 * result + artboards.hashCode()
        result = 31 * result + (title?.hashCode() ?: 0)
        result = 31 * result + (creator?.hashCode() ?: 0)
        result = 31 * result + (producer?.hashCode() ?: 0)
        result = 31 * result + layers.hashCode()
        result = 31 * result + (ocpPatchInfo?.hashCode() ?: 0)
        return result
    }
}

data class InddPagePreview(
    val pageNumber: Int,
    val jpegBytes: ByteArray,
    val width: Int,
    val height: Int,
    val colorChannels: Int = 3
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is InddPagePreview) return false
        return pageNumber == other.pageNumber &&
            width == other.width &&
            height == other.height &&
            colorChannels == other.colorChannels &&
            jpegBytes.contentEquals(other.jpegBytes)
    }

    override fun hashCode(): Int {
        var result = pageNumber
        result = 31 * result + jpegBytes.contentHashCode()
        result = 31 * result + width
        result = 31 * result + height
        result = 31 * result + colorChannels
        return result
    }
}

data class InddSwatch(
    val name: String,
    val mode: String,
    val colorArgb: Int?,
    val summary: String
)

data class InddFontInfo(
    val name: String,
    val family: String? = null,
    val style: String? = null,
    val type: String? = null
)

data class InddMetadata(
    val title: String?,
    val creatorTool: String?,
    val createDate: String?,
    val modifyDate: String?,
    val format: String?,
    val pageCount: Int?,
    val pageWidth: String?,
    val pageHeight: String?,
    val pageUnit: String?,
    val fonts: List<String>,
    val swatches: List<String>,
    val rawXmpXml: String?,
    val swatchDetails: List<InddSwatch> = emptyList(),
    val fontDetails: List<InddFontInfo> = emptyList(),
    val linkedAssets: List<String> = emptyList()
)

data class InddDocument(
    val fileSizeBytes: Long,
    val isValidInddSignature: Boolean,
    val jpegPreviewBytes: ByteArray?,
    val previewWidth: Int?,
    val previewHeight: Int?,
    val previewSource: String?,
    val metadata: InddMetadata,
    val pagePreviews: List<InddPagePreview> = emptyList()
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is InddDocument) return false
        return fileSizeBytes == other.fileSizeBytes &&
            isValidInddSignature == other.isValidInddSignature &&
            ((jpegPreviewBytes == null && other.jpegPreviewBytes == null) ||
                (jpegPreviewBytes != null && other.jpegPreviewBytes != null && jpegPreviewBytes.contentEquals(other.jpegPreviewBytes))) &&
            previewWidth == other.previewWidth &&
            previewHeight == other.previewHeight &&
            previewSource == other.previewSource &&
            metadata == other.metadata
    }

    override fun hashCode(): Int {
        var result = fileSizeBytes.hashCode()
        result = 31 * result + isValidInddSignature.hashCode()
        result = 31 * result + (jpegPreviewBytes?.contentHashCode() ?: 0)
        result = 31 * result + (previewWidth ?: 0)
        result = 31 * result + (previewHeight ?: 0)
        result = 31 * result + (previewSource?.hashCode() ?: 0)
        result = 31 * result + metadata.hashCode()
        return result
    }
}

data class IdmlPage(
    val id: String,
    val name: String,
    val geometricBounds: String?
)

data class IdmlSpread(
    val id: String,
    val name: String,
    val pages: List<IdmlPage>,
    val textFrameStoryIds: List<String>
)

data class IdmlStory(
    val id: String,
    val paragraphs: List<String>,
    val fullText: String
)

data class IdmlTextFrame(
    val storyId: String,
    val spreadId: String?,
    val spreadLabel: String,
    val pageLabel: String,
    val text: String
)

data class IdmlMetadata(
    val title: String?,
    val creatorTool: String?,
    val pageWidth: Double?,
    val pageHeight: Double?,
    val pageCount: Int,
    val spreadCount: Int,
    val storyCount: Int
)

data class IdmlDocument(
    val metadata: IdmlMetadata,
    val spreads: List<IdmlSpread>,
    val stories: List<IdmlStory>,
    val textFrames: List<IdmlTextFrame>
)

data class SvgDocument(
    val width: Float,
    val height: Float,
    val viewBox: String?,
    val title: String?,
    val elementCount: Int,
    val rawSvgXml: String
)

data class TiffDocument(
    val width: Int,
    val height: Int,
    val bitsPerSample: Int,
    val samplesPerPixel: Int,
    val compression: Int,
    val image: RawImage?,
    val rawBytes: ByteArray
) {
    val compressionLabel: String
        get() = when (compression) {
            1 -> "Uncompressed"
            5 -> "LZW"
            7 -> "JPEG"
            8, 32946 -> "Deflate / ZIP"
            32773 -> "PackBits"
            else -> "Code $compression"
        }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is TiffDocument) return false
        return width == other.width &&
            height == other.height &&
            bitsPerSample == other.bitsPerSample &&
            samplesPerPixel == other.samplesPerPixel &&
            compression == other.compression &&
            image == other.image &&
            rawBytes.contentEquals(other.rawBytes)
    }

    override fun hashCode(): Int {
        var result = width
        result = 31 * result + height
        result = 31 * result + bitsPerSample
        result = 31 * result + samplesPerPixel
        result = 31 * result + compression
        result = 31 * result + (image?.hashCode() ?: 0)
        result = 31 * result + rawBytes.contentHashCode()
        return result
    }
}

data class JpegDocument(
    val filePath: String,
    val fileSizeBytes: Long,
    val rawWidth: Int,
    val rawHeight: Int,
    val uprightWidth: Int = rawWidth,
    val uprightHeight: Int = rawHeight,
    val exifOrientation: Int = 1
)

sealed interface LoadedDesignDocument {
    val fileName: String
    val format: DesignFormat

    data class Psd(
        override val fileName: String,
        val document: PsdDocument
    ) : LoadedDesignDocument {
        override val format: DesignFormat = DesignFormat.PSD
    }

    data class Ai(
        override val fileName: String,
        val document: AiDocument,
        override val format: DesignFormat = DesignFormat.AI
    ) : LoadedDesignDocument

    data class Indd(
        override val fileName: String,
        val document: InddDocument
    ) : LoadedDesignDocument {
        override val format: DesignFormat = DesignFormat.INDD
    }

    data class Idml(
        override val fileName: String,
        val document: IdmlDocument
    ) : LoadedDesignDocument {
        override val format: DesignFormat = DesignFormat.IDML
    }

    data class Svg(
        override val fileName: String,
        val document: SvgDocument
    ) : LoadedDesignDocument {
        override val format: DesignFormat = DesignFormat.SVG
    }

    data class Tiff(
        override val fileName: String,
        val document: TiffDocument
    ) : LoadedDesignDocument {
        override val format: DesignFormat = DesignFormat.TIFF
    }

    data class Jpeg(
        override val fileName: String,
        val document: JpegDocument
    ) : LoadedDesignDocument {
        override val format: DesignFormat = DesignFormat.JPEG
    }

    data class Model3D(
        override val fileName: String,
        val document: Model3DDocument
    ) : LoadedDesignDocument {
        override val format: DesignFormat = DesignFormat.ARCHICAD_3D
    }
}
