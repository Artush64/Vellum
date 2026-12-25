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
    CONCURRENCY_INTERRUPTED,
    CANCELLED
}

/**
 * Cooperative cancellation hook for long-running PSD parsing and decoding.
 *
 * The parser checks the token at chunk, row and periodic boundaries in ZIP inflation, PackBits
 * decompression, prediction reversal, raw channel reads, pixel assembly and composite loops. A
 * cancelled operation aborts with [PsdDecodeError.CANCELLED] (or a [PsdParseException] carrying
 * that category from parse entry points); it never returns empty or partial pixel data.
 * Thread interruption is honoured as well, without clearing the thread's interrupt flag.
 */
fun interface PsdDecodeCancellationToken {
    fun isCancelled(): Boolean

    companion object {
        /** Token that never cancels; used by the compatibility overloads without cancellation. */
        val NONE: PsdDecodeCancellationToken = PsdDecodeCancellationToken { false }
    }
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
 * - [maxDecodedBytes] = 128 MiB bounds the *transient working set of one decode call*:
 *   decoded channel planes, final ARGB output array, and the documented per-channel scratch
 *   buffers (PackBits row buffers, ZIP input buffers, eager compressed buffers). Small object
 *   overhead and JDK Inflater internal state are not modeled. It does not include retained
 *   metadata or previously decoded images and is not a total app-memory guarantee.
 * - Decode calls are serialized through a global permit, so at most one decode working set is
 *   live at a time. Concurrent callers still behave correctly, they just wait for the permit.
 * - [maxLayerRecords] matches the PSD signed 16-bit layer count ceiling.
 * - [maxChannelsPerLayer] caps the channel table declared by one layer record (default 64,
 *   above the PSD header's 56-channel ceiling to leave room for mask/alpha channels) and is
 *   checked before channel lists or sets are allocated.
 * - [maxAggregateChannelDescriptors] caps the total channel descriptors across *all* layer
 *   records, including zero-area and folder divider records. Default 65,536 descriptors is far
 *   above typical design files while preventing a file from multiplying the per-layer cap by
 *   the layer count.
 * - [maxAggregateMetadataBytes] caps the cumulative metadata allocation estimate across all
 *   layer records, including transient per-record parse buffers (channel table scratch, extra
 *   data bytes) and retained structures. This bounds allocation churn from many records.
 * - [maxRetainedMetadataBytes] caps the estimated layer metadata retained by the parsed
 *   document (records, channel specs/locations, names, collection overhead). It is checked
 *   before a record or its channel-location copy is retained.
 * - [maxChannelSectionBytes] caps a single channel's encoded section, with an additional
 *   dynamic bound based on the expected raw channel size.
 * - [maxLayerExtraBytes] bounds metadata buffers read for a single layer record.
 */
data class PsdDecodeLimits(
    val maxCanvasPixels: Long = 64_000_000L,
    val maxDecodedBytes: Long = 128L * 1024L * 1024L,
    val maxChannelSectionBytes: Int = 64 * 1024 * 1024,
    val maxCompositeSectionBytes: Int = 128 * 1024 * 1024,
    val maxLayerExtraBytes: Int = 4 * 1024 * 1024,
    val maxColorModeDataBytes: Int = 64 * 1024,
    val maxLayerRecords: Int = 32_768,
    val maxChannelsPerLayer: Int = 64,
    val maxAggregateChannelDescriptors: Int = 65_536,
    val maxAggregateMetadataBytes: Long = 32L * 1024L * 1024L,
    val maxRetainedMetadataBytes: Long = 16L * 1024L * 1024L
)
