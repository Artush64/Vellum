package com.designviewer.app.parser

/**
 * Stable error categories for PSD parsing and decoding.
 */
enum class PsdDecodeError {
    INVALID_HEADER,
    UNSUPPORTED_VERSION,
    UNSUPPORTED_COLOR_MODE,
    UNSUPPORTED_DEPTH,
    INVALID_DIMENSIONS,
    OVERSIZED_CANVAS,
    INVALID_SECTION_LENGTH,
    OFFSET_OVERFLOW,
    TRUNCATED_DATA,
    INVALID_LAYER_RECORD,
    INVALID_LAYER_BOUNDS,
    INVALID_PALETTE,
    OVERSIZED_LAYER_METADATA,
    OVERSIZED_CHANNEL,
    OVERSIZED_COMPOSITE,
    MISSING_CHANNEL,
    INVALID_CHANNEL,
    UNSUPPORTED_COMPRESSION,
    CORRUPT_COMPRESSION,
    DECOMPRESSION_FAILED,
    ALLOCATION_BUDGET_EXCEEDED,
    MISSING_COMPOSITE,
    FILE_NOT_FOUND,
    FILE_UNREADABLE,
    IO_ERROR,
    CONCURRENCY_INTERRUPTED
}

sealed class PsdDecodeResult<out T> {
    data class Success<T>(val value: T) : PsdDecodeResult<T>()
    data class Failure(val error: PsdDecodeError, val message: String) : PsdDecodeResult<Nothing>()
}

val <T> PsdDecodeResult<T>.valueOrNull: T?
    get() = (this as? PsdDecodeResult.Success)?.value

/**
 * Typed exception thrown by strict parse entry points when a PSD is malformed or unsupported.
 * Nullable compatibility entry points return null instead.
 */
class PsdParseException(
    val error: PsdDecodeError,
    message: String,
    cause: Throwable? = null
) : IllegalArgumentException(message, cause)

/**
 * Resource policy for file-backed PSD parsing and decoding.
 *
 * Defaults are deliberately conservative for a constrained Android tablet heap:
 * - [maxCanvasPixels] = 64M keeps pixel counts inside the existing compositor limit and far
 *   below integer overflow; the 4075x2924 target uses about 11.9M pixels.
 * - [maxDecodedBytes] = 128 MiB bounds the transient working set of one decode call: decoded
 *   channel planes plus the final ARGB output array, and for ZIP composites the inflated
 *   all-channel buffer. A full-canvas 8-bit RGB(A) target layer is roughly 95 MB, while a
 *   16-bit RGBA full-canvas layer (~143 MB) and very large canvases are rejected explicitly.
 * - Decode calls are serialized through a global permit, so at most one decode working set is
 *   live at a time. Concurrent callers still behave correctly, they just wait for the permit.
 * - [maxChannelSectionBytes] caps a single channel's encoded section, with an additional
 *   dynamic bound based on the expected raw channel size.
 * - [maxLayerExtraBytes] bounds metadata buffers read for a single layer record.
 * - [maxLayerRecords] matches the PSD signed 16-bit layer count ceiling.
 */
data class PsdDecodeLimits(
    val maxCanvasPixels: Long = 64_000_000L,
    val maxDecodedBytes: Long = 128L * 1024L * 1024L,
    val maxChannelSectionBytes: Int = 64 * 1024 * 1024,
    val maxCompositeSectionBytes: Int = 128 * 1024 * 1024,
    val maxLayerExtraBytes: Int = 4 * 1024 * 1024,
    val maxColorModeDataBytes: Int = 64 * 1024,
    val maxLayerRecords: Int = 32_768
)
