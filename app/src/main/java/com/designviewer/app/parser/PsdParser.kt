package com.designviewer.app.parser

import com.designviewer.app.model.PsdChannelLocation
import com.designviewer.app.model.PsdColorMode
import com.designviewer.app.model.PsdCompositeLocation
import com.designviewer.app.model.PsdDocument
import com.designviewer.app.model.PsdHeader
import com.designviewer.app.model.PsdLayer
import java.io.EOFException
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile
import java.nio.charset.StandardCharsets
import java.util.concurrent.Semaphore
import java.util.zip.DataFormatException
import java.util.zip.Inflater
import kotlin.math.abs

private const val LAYER_RECORD_RETAINED_BASE_BYTES = 256L
private const val CHANNEL_SPEC_RETAINED_BYTES = 48L
private const val CHANNEL_TABLE_SCRATCH_BYTES_PER_CHANNEL = 48L
private const val CHANNEL_LOCATION_RETAINED_BYTES = 48L
private const val LAYER_NAME_RETAINED_OVERHEAD_BYTES = 64L
private const val STREAM_CHUNK_BYTES = 64 * 1024
private const val PIXEL_CANCEL_MASK = 0xFFF
private const val ROW_PIXEL_CANCEL_MASK = 0x3FFF

/**
 * Cooperative cancellation context used inside the parser. Throws a typed [PsdParseException]
 * with [PsdDecodeError.CANCELLED]; the result-based decode entry points translate it to a
 * [PsdDecodeResult.Failure] without caching anything, and the parse entry points propagate it.
 */
private class DecodeCancellation(private val token: PsdDecodeCancellationToken) {
    fun check() {
        if (Thread.currentThread().isInterrupted) {
            throw PsdParseException(
                PsdDecodeError.CANCELLED,
                "PSD operation was cancelled because the thread was interrupted"
            )
        }
        if (token.isCancelled()) {
            throw PsdParseException(
                PsdDecodeError.CANCELLED,
                "PSD operation was cancelled by the caller"
            )
        }
    }
}

/**
 * Accumulates layer metadata estimates with checked Long arithmetic and enforces the metadata
 * limits in [PsdDecodeLimits] before records, channel tables or extra buffers are retained.
 */
internal class PsdLayerMetadataBudget(private val limits: PsdDecodeLimits) {
    var aggregateChannelDescriptors: Long = 0L
        private set
    var aggregateMetadataBytes: Long = 0L
        private set
    var retainedMetadataBytes: Long = 0L
        private set

    fun reserveLayerChannels(layerIndex: Int, channelCount: Int) {
        if (channelCount < 0 || channelCount > limits.maxChannelsPerLayer) {
            throw PsdParseException(
                PsdDecodeError.OVERSIZED_LAYER_METADATA,
                "Layer $layerIndex declares $channelCount channels, exceeding limit ${limits.maxChannelsPerLayer}"
            )
        }
        val next = checkedAdd(
            aggregateChannelDescriptors,
            channelCount.toLong(),
            "Aggregate layer channel descriptors"
        )
        if (next > limits.maxAggregateChannelDescriptors.toLong()) {
            throw PsdParseException(
                PsdDecodeError.OVERSIZED_LAYER_METADATA,
                "Aggregate layer channel descriptors $next exceed limit ${limits.maxAggregateChannelDescriptors}"
            )
        }
        aggregateChannelDescriptors = next
    }

    fun reserveAggregateMetadataBytes(layerIndex: Int, bytes: Long) {
        val next = checkedAdd(aggregateMetadataBytes, bytes, "Aggregate layer metadata estimate")
        if (next > limits.maxAggregateMetadataBytes) {
            throw PsdParseException(
                PsdDecodeError.OVERSIZED_LAYER_METADATA,
                "Layer $layerIndex aggregate metadata estimate $next exceeds limit ${limits.maxAggregateMetadataBytes}"
            )
        }
        aggregateMetadataBytes = next
    }

    fun reserveRetainedMetadataBytes(layerIndex: Int, bytes: Long) {
        val next = checkedAdd(retainedMetadataBytes, bytes, "Retained layer metadata estimate")
        if (next > limits.maxRetainedMetadataBytes) {
            throw PsdParseException(
                PsdDecodeError.OVERSIZED_LAYER_METADATA,
                "Layer $layerIndex retained metadata estimate $next exceeds limit ${limits.maxRetainedMetadataBytes}"
            )
        }
        retainedMetadataBytes = next
    }

    private fun checkedAdd(current: Long, delta: Long, context: String): Long {
        if (current < 0L || delta < 0L || current > Long.MAX_VALUE - delta) {
            throw PsdParseException(
                PsdDecodeError.OVERSIZED_LAYER_METADATA,
                "$context arithmetic overflow ($current + $delta)"
            )
        }
        return current + delta
    }
}

/**
 * Pure-Kotlin Adobe Photoshop (.psd) binary parser supporting header, color mode data,
 * layer records, raw & PackBits-compressed channels, and merged composite image data.
 *
 * The eager [parse] APIs are kept compatible for existing callers. File-backed callers use
 * [parseFile], [decodeLayerResult] and [decodeCompositeResult]; those APIs stream from disk,
 * validate section boundaries, enforce a bounded decode budget and return typed failures.
 */
object PsdParser {

    private val supportedColorModes = setOf(
        PsdColorMode.GRAYSCALE,
        PsdColorMode.INDEXED,
        PsdColorMode.RGB,
        PsdColorMode.CMYK
    )

    private val supportedDepths = setOf(8, 16)

    /**
     * One decode working set can be up to [PsdDecodeLimits.maxDecodedBytes] (128 MiB by default).
     * Serializing transient decode work prevents two large layers/composites from overlapping
     * their peak allocations on a constrained Android heap.
     */
    private val decodePermit = Semaphore(1, true)

    private data class ChannelSpec(val channelId: Int, val dataLength: Long)

    private data class ParsedLayerRecord(
        val top: Int,
        val left: Int,
        val bottom: Int,
        val right: Int,
        val channels: List<ChannelSpec>,
        val blendMode: String,
        val opacity: Int,
        val initiallyVisible: Boolean,
        val name: String,
        val sectionDividerType: Int = 0 // 0=normal, 1=open folder, 2=closed folder, 3=bounding divider
    )

    /**
     * A decoded channel plane kept in its native storage layout. 8-bit planes use stride 1;
     * 16-bit planes keep big-endian high bytes at stride 2 so downstream assembly reads the
     * high byte without allocating a second full-size downsampled plane.
     */
    private class DecodedChannel(
        val data: ByteArray,
        val offset: Int = 0,
        val stride: Int = 1
    ) {
        fun sample(index: Int): Int = data[offset + index * stride].toInt() and 0xFF
    }

    private class PsdDecodeFailure(
        val error: PsdDecodeError,
        message: String,
        cause: Throwable? = null
    ) : Exception(message, cause)

    private fun fail(error: PsdDecodeError, message: String): Nothing {
        throw PsdDecodeFailure(error, message)
    }

    private fun parseFail(error: PsdDecodeError, message: String, cause: Throwable? = null): Nothing {
        throw PsdParseException(error, message, cause)
    }

    fun parse(file: File): PsdDocument = parse(file.readBytes())

    fun parse(stream: InputStream): PsdDocument = parse(stream.readBytes())

    /**
     * Eager in-memory parser retained for API compatibility. New file-backed callers should use
     * [parseFile] so layer pixels and the composite are not decoded during parsing.
     */
    fun parse(bytes: ByteArray): PsdDocument =
        parse(bytes, PsdDecodeLimits(), PsdDecodeCancellationToken.NONE)

    /**
     * Eager in-memory parser with explicit resource limits.
     */
    fun parse(bytes: ByteArray, limits: PsdDecodeLimits): PsdDocument =
        parse(bytes, limits, PsdDecodeCancellationToken.NONE)

    /**
     * Eager in-memory parser with explicit resource limits and optional cooperative cancellation.
     */
    fun parse(
        bytes: ByteArray,
        limits: PsdDecodeLimits,
        cancellation: PsdDecodeCancellationToken
    ): PsdDocument {
        val cancel = DecodeCancellation(cancellation)
        return try {
            parseEager(bytes, limits, cancel)
        } catch (failure: PsdDecodeFailure) {
            throw PsdParseException(failure.error, failure.message ?: failure.error.name, failure)
        } catch (parseException: PsdParseException) {
            throw parseException
        }
    }

    private fun parseEager(
        bytes: ByteArray,
        limits: PsdDecodeLimits,
        cancel: DecodeCancellation
    ): PsdDocument {
        val reader = ByteReader(bytes)
        cancel.check()

        // Section 1: File Header (26 bytes)
        if (reader.remaining < 26) parseFail(PsdDecodeError.TRUNCATED_DATA, "File too small to be a valid PSD (${bytes.size} bytes)")
        val signature = reader.readAscii(4)
        if (signature != "8BPS") parseFail(PsdDecodeError.INVALID_HEADER, "Invalid PSD signature: '$signature' (expected '8BPS')")
        val version = reader.readUInt16()
        if (version != 1) parseFail(PsdDecodeError.UNSUPPORTED_VERSION, "Unsupported PSD version: $version (only PSD v1 is supported)")
        val reserved = reader.readBytes(6)
        if (reserved.any { it.toInt() != 0 }) {
            parseFail(PsdDecodeError.INVALID_HEADER, "PSD header reserved bytes must be zero")
        }
        val channels = reader.readUInt16()
        val height = reader.readInt32()
        val width = reader.readInt32()
        val depth = reader.readUInt16()
        val colorMode = PsdColorMode.fromCode(reader.readUInt16())
        val header = validateHeader(width, height, channels, depth, colorMode, limits)

        // Section 2: Color Mode Data
        if (reader.remaining < 4) parseFail(PsdDecodeError.TRUNCATED_DATA, "Truncated color mode data length")
        val colorModeDataLen = reader.readUInt32().toLong() and 0xFFFFFFFFL
        val remainingAfterLen = reader.remaining.toLong()
        if (colorModeDataLen > remainingAfterLen) {
            parseFail(PsdDecodeError.TRUNCATED_DATA, "Color mode data length $colorModeDataLen exceeds remaining file bytes $remainingAfterLen")
        }
        if (colorModeDataLen > limits.maxColorModeDataBytes.toLong()) {
            parseFail(PsdDecodeError.OVERSIZED_LAYER_METADATA, "Color mode data length $colorModeDataLen exceeds limit ${limits.maxColorModeDataBytes}")
        }
        val indexedPalette: ByteArray? = if (colorModeDataLen > 0L) {
            val raw = reader.readBytes(colorModeDataLen.toInt())
            if (colorMode == PsdColorMode.INDEXED) validatePalette(raw) else null
        } else {
            if (colorMode == PsdColorMode.INDEXED) parseFail(PsdDecodeError.INVALID_PALETTE, "Indexed PSD is missing its 768-byte color palette")
            null
        }

        // Section 3: Image Resources
        if (reader.remaining < 4) parseFail(PsdDecodeError.TRUNCATED_DATA, "Truncated image resources length")
        val imageResourcesLen = reader.readUInt32().toLong() and 0xFFFFFFFFL
        if (imageResourcesLen > reader.remaining.toLong()) {
            parseFail(PsdDecodeError.TRUNCATED_DATA, "Image resources length $imageResourcesLen exceeds remaining file bytes ${reader.remaining}")
        }
        if (imageResourcesLen > 0L) reader.skip(imageResourcesLen.toInt())

        // Section 4: Layer and Mask Information
        val layers = mutableListOf<PsdLayer>()
        if (reader.remaining >= 4) {
            val layerAndMaskLen = reader.readUInt32().toLong() and 0xFFFFFFFFL
            val sectionRemaining = reader.remaining.toLong()
            if (layerAndMaskLen > sectionRemaining) {
                parseFail(PsdDecodeError.TRUNCATED_DATA, "Layer and mask length $layerAndMaskLen exceeds remaining file bytes $sectionRemaining")
            }
            val layerAndMaskEndLong = reader.position + layerAndMaskLen
            if (layerAndMaskEndLong > Int.MAX_VALUE.toLong()) {
                parseFail(PsdDecodeError.OVERSIZED_LAYER_METADATA, "Layer and mask section exceeds supported in-memory range")
            }
            val layerAndMaskEnd = layerAndMaskEndLong.toInt()

            if (layerAndMaskLen > 4L) {
                if (reader.position.toLong() + 4L > layerAndMaskEnd.toLong()) {
                    parseFail(PsdDecodeError.INVALID_SECTION_LENGTH, "Layer info length is truncated inside layer and mask section")
                }
                val layerInfoLenLong = reader.readUInt32().toLong() and 0xFFFFFFFFL
                if (layerInfoLenLong > (layerAndMaskEnd - reader.position).toLong()) {
                    parseFail(PsdDecodeError.TRUNCATED_DATA, "Layer info length $layerInfoLenLong exceeds layer and mask section")
                }
                val layerInfoEndLong = reader.position + layerInfoLenLong
                if (layerInfoEndLong > Int.MAX_VALUE.toLong()) {
                    parseFail(PsdDecodeError.OVERSIZED_LAYER_METADATA, "Layer info section exceeds supported in-memory range")
                }
                val layerInfoEnd = layerInfoEndLong.toInt()

                if (layerInfoLenLong > 0L) {
                    if (layerInfoLenLong < 2L) {
                        parseFail(PsdDecodeError.INVALID_SECTION_LENGTH, "Layer info length $layerInfoLenLong is too small to contain layer count")
                    }
                    val rawLayerCount = reader.readInt16()
                    val layerCount = abs(rawLayerCount)
                    if (layerCount > limits.maxLayerRecords) {
                        parseFail(PsdDecodeError.OVERSIZED_LAYER_METADATA, "Layer count $layerCount exceeds limit ${limits.maxLayerRecords}")
                    }
                    val records = ArrayList<ParsedLayerRecord>(layerCount)
                    val metadataBudget = PsdLayerMetadataBudget(limits)
                    for (i in 0 until layerCount) {
                        cancel.check()
                        if (reader.position.toLong() + 18L > layerInfoEnd.toLong()) {
                            parseFail(PsdDecodeError.TRUNCATED_DATA, "Layer record $i is truncated")
                        }
                        records.add(readLayerRecord(reader, layerInfoEnd, i, limits, metadataBudget, cancel))
                    }

                    val (groupPathByRecordIdx, ancestorVisibleByRecordIdx) =
                        reconstructFolderHierarchy(records, cancel)

                    var nextLayerId = 0
                    for ((index, record) in records.withIndex()) {
                        cancel.check()
                        val layerWidth = geometrySpan(record.right, record.left)
                        val layerHeight = geometrySpan(record.bottom, record.top)
                        val isDivider = record.sectionDividerType in 1..3
                        val hasPixels = !isDivider && layerWidth > 0L && layerHeight > 0L
                        val decodedChannels = HashMap<Int, DecodedChannel>(record.channels.size)
                        for (spec in record.channels) {
                            cancel.check()
                            val chanStart = reader.position.toLong()
                            if (spec.dataLength > layerInfoEnd - chanStart) {
                                parseFail(PsdDecodeError.TRUNCATED_DATA, "Layer $index channel ${spec.channelId} length ${spec.dataLength} exceeds layer info section")
                            }
                            val chanEndLong = chanStart + spec.dataLength
                            if (chanEndLong > Int.MAX_VALUE.toLong()) {
                                parseFail(PsdDecodeError.OVERSIZED_LAYER_METADATA, "Layer $index channel length exceeds supported range")
                            }
                            if (hasPixels && spec.dataLength < 2L) {
                                parseFail(PsdDecodeError.INVALID_CHANNEL, "Layer $index channel ${spec.channelId} has invalid data length ${spec.dataLength}")
                            }
                            val chanEnd = chanEndLong.toInt()
                            if (hasPixels) {
                                val pixelCount = checkedPixelCount(layerWidth, layerHeight, limits, "Layer $index")
                                val compression = reader.readUInt16()
                                val rowBytesLong = checkedMul(layerWidth, bytesPerSampleFor(depth).toLong(), "Layer $index row size")
                                val encodedAvailable = (chanEndLong - reader.position.toLong()).coerceAtLeast(0L)
                                val baseEstimate = checkedWorkingBytes(
                                    pixelCount,
                                    record.channels.size,
                                    bytesPerSampleFor(depth)
                                )
                                val scratch = channelScratchBytes(
                                    compression = compression,
                                    rowBytes = rowBytesLong,
                                    encodedBytes = encodedAvailable,
                                    fileBacked = false
                                )
                                ensureByteBudget(
                                    checkedAdd(baseEstimate, scratch, "Layer $index decode budget"),
                                    limits,
                                    "Layer $index"
                                )
                                val decoded = decodeChannelPlane(
                                    reader = reader,
                                    compression = compression,
                                    width = layerWidth.toInt(),
                                    height = layerHeight.toInt(),
                                    depth = depth,
                                    dataEnd = chanEnd,
                                    pixelCount = pixelCount.toInt(),
                                    limits = limits,
                                    cancel = cancel
                                )
                                if (decoded != null) {
                                    decodedChannels[spec.channelId] = decoded
                                }
                            }
                            reader.seek(chanEnd)
                        }

                        // Skip Photoshop internal folder/group divider markers after advancing past their channels
                        if (isDivider) continue

                        val hasAlpha = record.channels.any { it.channelId == -1 }
                        var layerImage: RawImage? = null
                        if (hasPixels) {
                            val requiredIds = requiredColorChannelIds(colorMode)
                            for (channelId in requiredIds) {
                                if (decodedChannels[channelId] == null) {
                                    fail(PsdDecodeError.MISSING_CHANNEL, "Layer ${record.name} is missing or has invalid channel $channelId")
                                }
                            }
                            if (hasAlpha && decodedChannels[-1] == null) {
                                fail(PsdDecodeError.INVALID_CHANNEL, "Layer ${record.name} has invalid alpha channel")
                            }

                            layerImage = assembleDecodedLayerImage(
                                width = layerWidth.toInt(),
                                height = layerHeight.toInt(),
                                colorMode = colorMode,
                                channels = decodedChannels,
                                palette = indexedPalette,
                                cancel = cancel
                            )
                        }

                        layers.add(
                            PsdLayer(
                                id = nextLayerId++,
                                name = record.name,
                                top = record.top,
                                left = record.left,
                                bottom = record.bottom,
                                right = record.right,
                                opacity = record.opacity,
                                blendMode = record.blendMode,
                                initiallyVisible = record.initiallyVisible && ancestorVisibleByRecordIdx[index],
                                image = layerImage,
                                groupPath = groupPathByRecordIdx[index],
                                isGroupDivider = false
                            )
                        )
                    }
                }
                reader.seek(layerInfoEnd)
            }
            reader.seek(layerAndMaskEnd)
        }

        // Section 5: Merged Composite Image Data
        val compositeImage = when {
            reader.remaining >= 2 -> parseCompositeImage(reader, header, indexedPalette, limits, cancel)
            reader.remaining == 1 -> parseFail(PsdDecodeError.TRUNCATED_DATA, "Truncated PSD composite image data")
            else -> null
        }

        return PsdDocument(
            header = header,
            layers = layers,
            compositeImage = compositeImage,
            indexedPalette = indexedPalette
        )
    }

    /**
     * Parses PSD header, color palette, folder hierarchy, layer metadata, and channel/composite
     * file offsets directly from [file] without reading or decoding layer or composite pixel data.
     */
    fun parseFile(file: File, limits: PsdDecodeLimits = PsdDecodeLimits()): PsdDocument =
        parseFile(file, limits, PsdDecodeCancellationToken.NONE)

    /**
     * Parses PSD metadata from [file] with cooperative cancellation. Cancellation throws a
     * [PsdParseException] with [PsdDecodeError.CANCELLED]; file handles are closed via `use`.
     */
    fun parseFile(
        file: File,
        limits: PsdDecodeLimits,
        cancellation: PsdDecodeCancellationToken
    ): PsdDocument {
        if (!file.exists() || !file.isFile) {
            parseFail(PsdDecodeError.FILE_NOT_FOUND, "PSD file not found: ${file.absolutePath}")
        }
        if (!file.canRead()) {
            parseFail(PsdDecodeError.FILE_UNREADABLE, "PSD file is not readable: ${file.absolutePath}")
        }
        return try {
            parseFileInternal(file, limits, DecodeCancellation(cancellation))
        } catch (failure: PsdDecodeFailure) {
            throw PsdParseException(failure.error, failure.message ?: failure.error.name, failure)
        } catch (parseException: PsdParseException) {
            throw parseException
        } catch (notFound: FileNotFoundException) {
            throw PsdParseException(PsdDecodeError.FILE_NOT_FOUND, "PSD file not found: ${file.absolutePath}", notFound)
        } catch (security: SecurityException) {
            throw PsdParseException(PsdDecodeError.FILE_UNREADABLE, "PSD file is not readable: ${file.absolutePath}", security)
        } catch (io: IOException) {
            throw PsdParseException(PsdDecodeError.IO_ERROR, "Failed reading PSD file: ${io.message ?: io.javaClass.simpleName}", io)
        }
    }

    private fun parseFileInternal(
        file: File,
        limits: PsdDecodeLimits,
        cancel: DecodeCancellation
    ): PsdDocument {
        cancel.check()
        RandomAccessFile(file, "r").use { raf ->
            val reader = PsdFileReader(raf)

            // Section 1: File Header (26 bytes)
            if (reader.remaining < 26L) {
                fail(PsdDecodeError.TRUNCATED_DATA, "File too small to be a valid PSD (${reader.fileLength} bytes)")
            }
            val signature = reader.readAscii(4)
            if (signature != "8BPS") {
                fail(PsdDecodeError.INVALID_HEADER, "Invalid PSD signature: '$signature' (expected '8BPS')")
            }
            val version = reader.readUInt16()
            if (version != 1) {
                fail(PsdDecodeError.UNSUPPORTED_VERSION, "Unsupported PSD version: $version (only PSD v1 is supported)")
            }
            val reserved = reader.readBytes(6)
            if (reserved.any { it.toInt() != 0 }) {
                fail(PsdDecodeError.INVALID_HEADER, "PSD header reserved bytes must be zero")
            }
            val channels = reader.readUInt16()
            val height = reader.readInt32()
            val width = reader.readInt32()
            val depth = reader.readUInt16()
            val colorMode = PsdColorMode.fromCode(reader.readUInt16())
            val header = validateHeader(width, height, channels, depth, colorMode, limits)

            // Section 2: Color Mode Data
            val colorModeDataLen = reader.readUInt32()
            if (colorModeDataLen > reader.remaining) {
                fail(PsdDecodeError.TRUNCATED_DATA, "Color mode data length $colorModeDataLen exceeds remaining file bytes ${reader.remaining}")
            }
            if (colorModeDataLen > limits.maxColorModeDataBytes.toLong()) {
                fail(PsdDecodeError.OVERSIZED_LAYER_METADATA, "Color mode data length $colorModeDataLen exceeds limit ${limits.maxColorModeDataBytes}")
            }
            val indexedPalette: ByteArray? = if (colorModeDataLen > 0L) {
                val bytes = reader.readBytes(colorModeDataLen.toInt())
                if (colorMode == PsdColorMode.INDEXED) validatePalette(bytes) else null
            } else {
                if (colorMode == PsdColorMode.INDEXED) {
                    fail(PsdDecodeError.INVALID_PALETTE, "Indexed PSD is missing its 768-byte color palette")
                }
                null
            }

            // Section 3: Image Resources
            val imageResourcesLen = reader.readUInt32()
            if (imageResourcesLen > reader.remaining) {
                fail(PsdDecodeError.TRUNCATED_DATA, "Image resources length $imageResourcesLen exceeds remaining file bytes ${reader.remaining}")
            }
            if (imageResourcesLen > 0L) reader.skip(imageResourcesLen)

            // Section 4: Layer and Mask Information (metadata + channel offsets only)
            val layers = mutableListOf<PsdLayer>()
            if (reader.remaining >= 4L) {
                val layerAndMaskLen = reader.readUInt32()
                if (layerAndMaskLen > reader.remaining) {
                    fail(PsdDecodeError.TRUNCATED_DATA, "Layer and mask length $layerAndMaskLen exceeds remaining file bytes ${reader.remaining}")
                }
                val layerAndMaskEnd = checkedAddOffset(reader.position, layerAndMaskLen, "layer and mask section")

                if (layerAndMaskLen > 0L) {
                    if (layerAndMaskLen < 4L) {
                        fail(PsdDecodeError.INVALID_SECTION_LENGTH, "Layer and mask length $layerAndMaskLen is too small for layer info length")
                    }
                    val layerInfoLen = reader.readUInt32()
                    if (layerInfoLen > layerAndMaskEnd - reader.position) {
                        fail(PsdDecodeError.TRUNCATED_DATA, "Layer info length $layerInfoLen exceeds layer and mask section")
                    }
                    val layerInfoEnd = checkedAddOffset(reader.position, layerInfoLen, "layer info section")

                    if (layerInfoLen > 0L) {
                        if (layerInfoLen < 2L) {
                            fail(PsdDecodeError.INVALID_SECTION_LENGTH, "Layer info length $layerInfoLen is too small to contain layer count")
                        }
                        val rawLayerCount = reader.readInt16()
                        val layerCount = abs(rawLayerCount)
                        if (layerCount > limits.maxLayerRecords) {
                            fail(PsdDecodeError.OVERSIZED_LAYER_METADATA, "Layer count $layerCount exceeds limit ${limits.maxLayerRecords}")
                        }
                        val records = ArrayList<ParsedLayerRecord>(layerCount)
                        val metadataBudget = PsdLayerMetadataBudget(limits)

                        for (i in 0 until layerCount) {
                            cancel.check()
                            if (reader.position + 18L > layerInfoEnd) {
                                fail(PsdDecodeError.TRUNCATED_DATA, "Layer record $i is truncated")
                            }
                            records.add(
                                readLayerRecordFromFile(
                                    reader = reader,
                                    limit = layerInfoEnd,
                                    fallbackIndex = i,
                                    limits = limits,
                                    metadataBudget = metadataBudget,
                                    cancel = cancel
                                )
                            )
                        }

                        val (groupPathByRecordIdx, ancestorVisibleByRecordIdx) =
                            reconstructFolderHierarchy(records, cancel)

                        var nextLayerId = 0
                        for ((index, record) in records.withIndex()) {
                            cancel.check()
                            val hasPixels = record.sectionDividerType !in 1..3 &&
                                geometrySpan(record.right, record.left) > 0L &&
                                geometrySpan(record.bottom, record.top) > 0L
                            metadataBudget.reserveRetainedMetadataBytes(
                                index,
                                channelLocationsRetainedEstimate(record.channels.size)
                            )
                            val channelLocations = ArrayList<PsdChannelLocation>(record.channels.size)
                            for (spec in record.channels) {
                                cancel.check()
                                val chanStart = reader.position.toLong()
                                if (spec.dataLength > layerInfoEnd - chanStart) {
                                    fail(PsdDecodeError.TRUNCATED_DATA, "Layer $index channel ${spec.channelId} length ${spec.dataLength} exceeds layer info section")
                                }
                                // Empty layers and group divider markers may declare zero-length
                                // channels; decodable layers require at least the 2-byte compression field.
                                if (hasPixels && spec.dataLength < 2L) {
                                    fail(PsdDecodeError.INVALID_CHANNEL, "Layer $index channel ${spec.channelId} has invalid data length ${spec.dataLength}")
                                }
                                if (spec.dataLength > Int.MAX_VALUE.toLong()) {
                                    fail(PsdDecodeError.OVERSIZED_CHANNEL, "Layer $index channel ${spec.channelId} length exceeds supported range")
                                }
                                val chanEnd = checkedAddOffset(chanStart, spec.dataLength, "layer $index channel ${spec.channelId}")
                                channelLocations.add(
                                    PsdChannelLocation(
                                        channelId = spec.channelId,
                                        offset = chanStart,
                                        length = spec.dataLength.toInt()
                                    )
                                )
                                reader.seek(chanEnd)
                            }

                            // Skip Photoshop internal folder/group divider markers after advancing past their channels
                            if (record.sectionDividerType in 1..3) continue

                            layers.add(
                                PsdLayer(
                                    id = nextLayerId++,
                                    name = record.name,
                                    top = record.top,
                                    left = record.left,
                                    bottom = record.bottom,
                                    right = record.right,
                                    opacity = record.opacity,
                                    blendMode = record.blendMode,
                                    initiallyVisible = record.initiallyVisible && ancestorVisibleByRecordIdx[index],
                                    image = null,
                                    groupPath = groupPathByRecordIdx[index],
                                    isGroupDivider = false,
                                    channelLocations = channelLocations
                                )
                            )
                        }
                    }
                    reader.seek(layerInfoEnd)
                    reader.seek(layerAndMaskEnd)
                }
            }

            // Section 5: Composite image location. Validate the compression marker without decoding.
            val remainingAfterLayers = reader.remaining
            val compositeLocation = when {
                remainingAfterLayers >= 2L -> {
                    val offset = reader.position
                    val compression = reader.readUInt16()
                    if (compression !in 0..3) {
                        fail(PsdDecodeError.UNSUPPORTED_COMPRESSION, "Unsupported composite compression $compression at offset $offset")
                    }
                    reader.seek(offset)
                    PsdCompositeLocation(offset = offset, length = reader.remaining)
                }
                remainingAfterLayers == 1L -> {
                    fail(PsdDecodeError.TRUNCATED_DATA, "Truncated PSD composite image data")
                }
                else -> null
            }

            return PsdDocument(
                header = header,
                layers = layers,
                compositeImage = null,
                sourceFilePath = file.absolutePath,
                compositeLocation = compositeLocation,
                indexedPalette = indexedPalette
            )
        }
    }

    /**
     * Decodes a single [layer]'s pixel data on demand from [document]'s [PsdDocument.sourceFilePath].
     * Returns [PsdLayer.image] directly if already decoded in memory. Nullable compatibility wrapper;
     * use [decodeLayerResult] when the failure category matters.
     */
    fun decodeLayer(document: PsdDocument, layer: PsdLayer): RawImage? =
        decodeLayerResult(document, layer).valueOrNull

    /**
     * Decodes a single [layer] on demand from the source file. Typed result API intended for
     * Stage 1B production integration and strict error handling.
     */
    fun decodeLayerResult(
        document: PsdDocument,
        layer: PsdLayer,
        limits: PsdDecodeLimits = PsdDecodeLimits()
    ): PsdDecodeResult<RawImage> =
        decodeLayerResult(document, layer, limits, PsdDecodeCancellationToken.NONE)

    /**
     * Decodes a single [layer] from [document]'s source file with cooperative cancellation.
     */
    fun decodeLayerResult(
        document: PsdDocument,
        layer: PsdLayer,
        limits: PsdDecodeLimits,
        cancellation: PsdDecodeCancellationToken
    ): PsdDecodeResult<RawImage> {
        layer.image?.let { return PsdDecodeResult.Success(it) }
        val path = document.sourceFilePath
            ?: return PsdDecodeResult.Failure(PsdDecodeError.FILE_NOT_FOUND, "PSD document has no sourceFilePath")
        return decodeLayerResult(File(path), document, layer, limits, cancellation)
    }

    /**
     * Nullable compatibility wrapper around [decodeLayerResult].
     */
    fun decodeLayer(file: File, document: PsdDocument, layer: PsdLayer): RawImage? =
        decodeLayerResult(file, document, layer).valueOrNull

    /**
     * Decodes one layer using its recorded channel offsets. Opens a dedicated read-only handle
     * per call and serializes decode working sets through the parser's bounded permit.
     */
    fun decodeLayerResult(
        file: File,
        document: PsdDocument,
        layer: PsdLayer,
        limits: PsdDecodeLimits = PsdDecodeLimits()
    ): PsdDecodeResult<RawImage> =
        decodeLayerResult(file, document, layer, limits, PsdDecodeCancellationToken.NONE)

    /**
     * File-backed layer decode with explicit cooperative cancellation. Cancellation returns
     * [PsdDecodeError.CANCELLED], releases the decode permit and closes the file handle.
     */
    fun decodeLayerResult(
        file: File,
        document: PsdDocument,
        layer: PsdLayer,
        limits: PsdDecodeLimits,
        cancellation: PsdDecodeCancellationToken
    ): PsdDecodeResult<RawImage> {
        layer.image?.let { return PsdDecodeResult.Success(it) }
        return decodeWithPermit(cancellation) { cancel ->
            cancel.check()
            ensureReadableFile(file, "PSD file")
            val header = validateDocumentHeader(document, limits)
            val width = geometrySpan(layer.right, layer.left)
            val height = geometrySpan(layer.bottom, layer.top)
            if (width <= 0L || height <= 0L) {
                fail(PsdDecodeError.INVALID_LAYER_BOUNDS, "Layer '${layer.name}' has invalid dimensions ${layer.right - layer.left}x${layer.bottom - layer.top}")
            }
            val pixelCountLong = checkedPixelCount(width, height, limits, "Layer '${layer.name}'")
            val widthInt = checkedIntSpan(width, "layer width")
            val heightInt = checkedIntSpan(height, "layer height")
            val pixelCount = checkedIntRange(pixelCountLong, "layer pixel count")

            val colorMode = header.colorMode
            val palette = if (colorMode == PsdColorMode.INDEXED) {
                requirePalette(document.indexedPalette)
            } else {
                null
            }

            if (layer.channelLocations.isEmpty()) {
                fail(PsdDecodeError.MISSING_CHANNEL, "Layer '${layer.name}' has no channel locations")
            }
            val locationsById = HashMap<Int, PsdChannelLocation>(layer.channelLocations.size)
            for (location in layer.channelLocations) {
                if (locationsById.put(location.channelId, location) != null) {
                    fail(PsdDecodeError.INVALID_CHANNEL, "Layer '${layer.name}' contains duplicate channel ${location.channelId}")
                }
            }

            val requiredIds = requiredColorChannelIds(colorMode)
            for (channelId in requiredIds) {
                if (!locationsById.containsKey(channelId)) {
                    fail(PsdDecodeError.MISSING_CHANNEL, "Layer '${layer.name}' is missing required channel $channelId for $colorMode")
                }
            }
            val hasAlpha = locationsById.containsKey(-1)
            val neededChannelIds = if (hasAlpha) requiredIds + (-1) else requiredIds
            val bytesPerSample = bytesPerSampleFor(header.depth)
            val neededPlaneCount = neededChannelIds.size

            val rowBytesLong = checkedMul(width, bytesPerSample.toLong(), "Layer '${layer.name}' row size")
            val estimatedBytes = checkedWorkingBytes(pixelCountLong, neededPlaneCount, bytesPerSample)
            ensureByteBudget(estimatedBytes, limits, "Layer '${layer.name}'")
            if (neededPlaneCount > 0) {
                val planeBytes = checkedMul(pixelCountLong, bytesPerSample.toLong(), "Layer '${layer.name}' plane size")
                if (planeBytes > Int.MAX_VALUE.toLong() - 8L) {
                    fail(PsdDecodeError.ALLOCATION_BUDGET_EXCEEDED, "Layer '${layer.name}' channel plane exceeds JVM array size")
                }
            }

            RandomAccessFile(file, "r").use { raf ->
                val reader = PsdFileReader(raf)
                val fileLength = reader.fileLength
                val maxChannelSection = allowedChannelSectionBytes(
                    pixelCountLong = pixelCountLong,
                    height = height,
                    bytesPerSample = bytesPerSample,
                    limits = limits
                )
                val decodedChannels = HashMap<Int, DecodedChannel>(neededChannelIds.size)

                for (channelId in neededChannelIds) {
                    cancel.check()
                    val location = locationsById[channelId]
                        ?: fail(PsdDecodeError.MISSING_CHANNEL, "Layer '${layer.name}' is missing channel $channelId")
                    validateChannelLocation(location, fileLength, layer.name)
                    if (location.length.toLong() > maxChannelSection) {
                        fail(
                            PsdDecodeError.OVERSIZED_CHANNEL,
                            "Layer '${layer.name}' channel $channelId length ${location.length} exceeds allowed encoded size $maxChannelSection"
                        )
                    }
                    reader.seek(location.offset)
                    val compression = reader.readUInt16()
                    val dataEnd = checkedAddOffset(location.offset, location.length.toLong(), "layer channel ${location.channelId}")
                    if (dataEnd > fileLength) {
                        fail(PsdDecodeError.TRUNCATED_DATA, "Layer channel data extends beyond end of file")
                    }
                    val compressedAvailable = (dataEnd - reader.position).coerceAtLeast(0L)
                    val scratch = channelScratchBytes(
                        compression = compression,
                        rowBytes = rowBytesLong,
                        encodedBytes = compressedAvailable,
                        fileBacked = true
                    )
                    ensureByteBudget(
                        checkedAdd(estimatedBytes, scratch, "Layer '${layer.name}' decode budget"),
                        limits,
                        "Layer '${layer.name}'"
                    )
                    val decoded = decodeLayerChannelFromFile(
                        reader = reader,
                        dataEnd = dataEnd,
                        compression = compression,
                        width = widthInt,
                        height = heightInt,
                        depth = header.depth,
                        pixelCount = pixelCount,
                        bytesPerSample = bytesPerSample,
                        limits = limits,
                        cancel = cancel
                    )
                    decodedChannels[channelId] = decoded
                    reader.seek(dataEnd)
                }

                return@use assembleDecodedLayerImage(
                    width = widthInt,
                    height = heightInt,
                    colorMode = colorMode,
                    channels = decodedChannels,
                    palette = palette,
                    cancel = cancel
                )
            }
        }
    }

    /**
     * Decodes the flattened composite image recorded in [PsdDocument.compositeLocation].
     * Nullable compatibility wrapper.
     */
    fun decodeComposite(
        document: PsdDocument,
        limits: PsdDecodeLimits = PsdDecodeLimits()
    ): RawImage? = decodeCompositeResult(document, limits).valueOrNull

    fun decodeComposite(
        file: File,
        document: PsdDocument,
        limits: PsdDecodeLimits = PsdDecodeLimits()
    ): RawImage? = decodeCompositeResult(file, document, limits).valueOrNull

    /**
     * Typed-result file-backed composite decode.
     */
    fun decodeCompositeResult(
        document: PsdDocument,
        limits: PsdDecodeLimits = PsdDecodeLimits()
    ): PsdDecodeResult<RawImage> =
        decodeCompositeResult(document, limits, PsdDecodeCancellationToken.NONE)

    /**
     * Decodes the flattened composite from [document]'s source file with cooperative cancellation.
     */
    fun decodeCompositeResult(
        document: PsdDocument,
        limits: PsdDecodeLimits,
        cancellation: PsdDecodeCancellationToken
    ): PsdDecodeResult<RawImage> {
        document.compositeImage?.let { return PsdDecodeResult.Success(it) }
        val path = document.sourceFilePath
            ?: return PsdDecodeResult.Failure(PsdDecodeError.FILE_NOT_FOUND, "PSD document has no sourceFilePath")
        return decodeCompositeResult(File(path), document, limits, cancellation)
    }

    /**
     * Decodes the merged composite section directly from [file] without loading the whole PSD.
     * Supports the same compression and color modes as layer decoding and applies the same
     * decode budget before allocating any pixel arrays.
     */
    fun decodeCompositeResult(
        file: File,
        document: PsdDocument,
        limits: PsdDecodeLimits = PsdDecodeLimits()
    ): PsdDecodeResult<RawImage> =
        decodeCompositeResult(file, document, limits, PsdDecodeCancellationToken.NONE)

    /**
     * File-backed composite decode with explicit cooperative cancellation.
     */
    fun decodeCompositeResult(
        file: File,
        document: PsdDocument,
        limits: PsdDecodeLimits,
        cancellation: PsdDecodeCancellationToken
    ): PsdDecodeResult<RawImage> {
        document.compositeImage?.let { return PsdDecodeResult.Success(it) }
        return decodeCompositeFileResult(file, document, limits, cancellation)
    }

    private fun decodeCompositeFileResult(
        file: File,
        document: PsdDocument,
        limits: PsdDecodeLimits,
        cancellation: PsdDecodeCancellationToken
    ): PsdDecodeResult<RawImage> = decodeWithPermit(cancellation) { cancel ->
        cancel.check()
        ensureReadableFile(file, "PSD file")
        val header = validateDocumentHeader(document, limits)
        val location = document.compositeLocation
            ?: fail(PsdDecodeError.MISSING_COMPOSITE, "PSD document has no compositeLocation")
        val colorMode = header.colorMode
        if (location.length < 2L) {
            fail(PsdDecodeError.INVALID_SECTION_LENGTH, "Composite section length ${location.length} is too small")
        }
        val colorChannelIndexes = requiredCompositeChannelIndexes(colorMode)
        val alphaIndex = alphaCompositeChannelIndex(colorMode, header.channels)
        val neededPlaneCount = colorChannelIndexes.size + if (alphaIndex != null) 1 else 0
        val palette = if (colorMode == PsdColorMode.INDEXED) {
            requirePalette(document.indexedPalette)
        } else {
            null
        }

        val widthLong = header.width.toLong()
        val heightLong = header.height.toLong()
        val pixelCountLong = checkedPixelCount(widthLong, heightLong, limits, "Composite image")
        val width = checkedIntSpan(widthLong, "composite width")
        val height = checkedIntSpan(heightLong, "composite height")
        val pixelCount = checkedIntRange(pixelCountLong, "composite pixel count")
        val bytesPerSample = bytesPerSampleFor(header.depth)

        RandomAccessFile(file, "r").use { raf ->
            val reader = PsdFileReader(raf)
            val fileLength = reader.fileLength
            if (location.offset < 0L) {
                fail(PsdDecodeError.INVALID_CHANNEL, "Composite offset ${location.offset} is negative")
            }
            val endOffset = checkedAddOffset(location.offset, location.length, "composite section")
            if (endOffset > fileLength) {
                fail(PsdDecodeError.TRUNCATED_DATA, "Composite section extends beyond end of file (end=$endOffset, file=$fileLength)")
            }
            reader.seek(location.offset)
            val compression = reader.readUInt16()
            if (compression !in 0..3) {
                fail(PsdDecodeError.UNSUPPORTED_COMPRESSION, "Unsupported composite compression $compression")
            }
            val sectionDataAvailable = endOffset - reader.position

            val planeBytesLong = checkedMul(pixelCountLong, bytesPerSample.toLong(), "Composite plane size")
            if (planeBytesLong > Int.MAX_VALUE.toLong() - 8L) {
                fail(PsdDecodeError.ALLOCATION_BUDGET_EXCEEDED, "Composite channel plane exceeds JVM array size")
            }
            val planeBytes = planeBytesLong.toInt()

            if (compression == 2 || compression == 3) {
                val inflatedBytes = checkedMul(header.channels.toLong(), planeBytesLong, "Composite inflated size")
                val estimatedBytes = checkedAdd(
                    checkedAdd(
                        inflatedBytes,
                        checkedMul(pixelCountLong, 4L, "Composite output size"),
                        "Composite decode budget"
                    ),
                    STREAM_CHUNK_BYTES + 1L,
                    "Composite ZIP decode budget"
                )
                ensureByteBudget(estimatedBytes, limits, "Composite image")
                if (sectionDataAvailable <= 0L) {
                    fail(PsdDecodeError.TRUNCATED_DATA, "Composite ZIP section has no compressed data")
                }
                val maxCompressed = allowedCompositeCompressedBytes(sectionDataAvailable, inflatedBytes, limits)
                if (sectionDataAvailable > maxCompressed) {
                    fail(
                        PsdDecodeError.OVERSIZED_COMPOSITE,
                        "Composite ZIP section $sectionDataAvailable exceeds allowed encoded size $maxCompressed"
                    )
                }
                val expectedInflated = checkedIntRange(inflatedBytes, "composite inflated size")
                cancel.check()
                val inflated = inflateZipFromFile(
                    reader = reader,
                    dataEnd = endOffset,
                    expectedLength = expectedInflated,
                    maxCompressedBytes = maxCompressed,
                    cancel = cancel
                ) ?: fail(PsdDecodeError.DECOMPRESSION_FAILED, "Composite ZIP stream is corrupt, truncated or has an unexpected output size")
                if (compression == 3) {
                    for (channel in 0 until header.channels) {
                        cancel.check()
                        undoHorizontalPredictionAt(
                            data = inflated,
                            dataOffset = channel * planeBytes,
                            width = width,
                            height = height,
                            bytesPerSample = bytesPerSample,
                            cancel = cancel
                        )
                    }
                }
                val channels = HashMap<Int, DecodedChannel>(neededPlaneCount)
                for (channel in colorChannelIndexes) {
                    channels[channel] = DecodedChannel(inflated, channel * planeBytes, bytesPerSample)
                }
                if (alphaIndex != null) {
                    channels[-1] = DecodedChannel(inflated, alphaIndex * planeBytes, bytesPerSample)
                }
                return@use assembleDecodedLayerImage(width, height, colorMode, channels, palette, cancel)
            }

            val rawEstimate = checkedWorkingBytes(pixelCountLong, neededPlaneCount, bytesPerSample)
            ensureByteBudget(rawEstimate, limits, "Composite image")

            val channels = HashMap<Int, DecodedChannel>(neededPlaneCount)
            when (compression) {
                0 -> {
                    val rawSectionBytes = checkedMul(header.channels.toLong(), planeBytesLong, "Composite raw section size")
                    if (sectionDataAvailable < rawSectionBytes) {
                        fail(PsdDecodeError.TRUNCATED_DATA, "Composite raw image data is truncated ($sectionDataAvailable of $rawSectionBytes bytes)")
                    }
                    if (sectionDataAvailable > rawSectionBytes) {
                        fail(PsdDecodeError.INVALID_SECTION_LENGTH, "Composite raw section has ${sectionDataAvailable - rawSectionBytes} unexpected trailing bytes")
                    }
                    for (channel in 0 until header.channels) {
                        cancel.check()
                        val isColor = channel in colorChannelIndexes
                        val isAlpha = alphaIndex != null && channel == alphaIndex
                        if (isColor || isAlpha) {
                            val plane = reader.readBytesChunked(planeBytes, cancel)
                            val channelId = if (isAlpha) -1 else channel
                            channels[channelId] = DecodedChannel(plane, 0, bytesPerSample)
                        } else {
                            reader.skip(planeBytesLong)
                        }
                    }
                }
                1 -> {
                    val rowBytesLong = checkedMul(widthLong, bytesPerSample.toLong(), "Composite row size")
                    val rowBytes = checkedIntRange(rowBytesLong, "composite row size")
                    val maxRowBytes = maxPackBitsRowSize(rowBytes)
                    val scratch = checkedAdd(
                        rowBytesLong,
                        maxRowBytes.toLong(),
                        "Composite PackBits row buffers"
                    )
                    ensureByteBudget(
                        checkedAdd(rawEstimate, scratch, "Composite PackBits decode budget"),
                        limits,
                        "Composite image"
                    )
                    val totalRowsLong = checkedMul(header.channels.toLong(), heightLong, "Composite PackBits row count")
                    val tableBytesLong = checkedMul(totalRowsLong, 2L, "Composite PackBits row table")
                    if (tableBytesLong > sectionDataAvailable) {
                        fail(PsdDecodeError.TRUNCATED_DATA, "Composite PackBits row table is truncated")
                    }
                    val tableStart = reader.position
                    val dataStart = checkedAddOffset(tableStart, tableBytesLong, "composite PackBits data")
                    var dataPointer = dataStart
                    for (channel in 0 until header.channels) {
                        cancel.check()
                        val isColor = channel in colorChannelIndexes
                        val isAlpha = alphaIndex != null && channel == alphaIndex
                        val out = if (isColor || isAlpha) ByteArray(pixelCount) else null
                        val rowTableBase = tableStart + channel.toLong() * heightLong * 2L
                        for (y in 0 until height) {
                            cancel.check()
                            reader.seek(rowTableBase + y.toLong() * 2L)
                            val rowLength = reader.readUInt16()
                            if (rowLength <= 0 || rowLength > maxRowBytes) {
                                fail(PsdDecodeError.CORRUPT_COMPRESSION, "Composite PackBits row $y of channel $channel has invalid length $rowLength")
                            }
                            if (dataPointer < 0L || rowLength.toLong() > endOffset - dataPointer) {
                                fail(PsdDecodeError.TRUNCATED_DATA, "Composite PackBits row $y of channel $channel extends beyond composite section")
                            }
                            if (out != null) {
                                reader.seek(dataPointer)
                                val compressedRow = reader.readBytesChunked(rowLength, cancel)
                                val decodedRow = decodePackBitsExact(compressedRow, rowBytes, cancel)
                                    ?: fail(PsdDecodeError.DECOMPRESSION_FAILED, "Composite PackBits row $y of channel $channel is corrupt")
                                if (bytesPerSample == 1) {
                                    decodedRow.copyInto(out, destinationOffset = y * width)
                                } else {
                                    for (x in 0 until width) {
                                        if ((x and ROW_PIXEL_CANCEL_MASK) == 0) cancel.check()
                                        out[y * width + x] = decodedRow[x * 2]
                                    }
                                }
                            }
                            dataPointer += rowLength.toLong()
                        }
                        if (out != null) {
                            val channelId = if (isAlpha) -1 else channel
                            channels[channelId] = DecodedChannel(out, 0, 1)
                        }
                    }
                    if (dataPointer < endOffset) {
                        fail(PsdDecodeError.INVALID_SECTION_LENGTH, "Composite PackBits section has ${endOffset - dataPointer} unexpected trailing bytes")
                    }
                }
                else -> fail(PsdDecodeError.UNSUPPORTED_COMPRESSION, "Unsupported composite compression $compression")
            }

            assembleDecodedLayerImage(width, height, colorMode, channels, palette, cancel)
        }
    }

    private fun decodeWithPermit(
        cancellation: PsdDecodeCancellationToken,
        block: (DecodeCancellation) -> RawImage
    ): PsdDecodeResult<RawImage> {
        val cancel = DecodeCancellation(cancellation)
        try {
            cancel.check()
        } catch (cancelled: PsdParseException) {
            return PsdDecodeResult.Failure(cancelled.error, cancelled.message ?: cancelled.error.name)
        }
        try {
            decodePermit.acquire()
        } catch (interrupted: InterruptedException) {
            Thread.currentThread().interrupt()
            return PsdDecodeResult.Failure(PsdDecodeError.CONCURRENCY_INTERRUPTED, "PSD decode was interrupted while waiting for the decode permit")
        }
        return try {
            cancel.check()
            val value = block(cancel)
            cancel.check()
            PsdDecodeResult.Success(value)
        } catch (failure: PsdDecodeFailure) {
            PsdDecodeResult.Failure(failure.error, failure.message ?: failure.error.name)
        } catch (parse: PsdParseException) {
            PsdDecodeResult.Failure(parse.error, parse.message ?: parse.error.name)
        } catch (notFound: FileNotFoundException) {
            PsdDecodeResult.Failure(PsdDecodeError.FILE_NOT_FOUND, "PSD file not found: ${notFound.message ?: "unknown path"}")
        } catch (eof: EOFException) {
            PsdDecodeResult.Failure(PsdDecodeError.TRUNCATED_DATA, "Unexpected end of PSD file: ${eof.message ?: "truncated data"}")
        } catch (security: SecurityException) {
            PsdDecodeResult.Failure(PsdDecodeError.FILE_UNREADABLE, "PSD file is not readable: ${security.message ?: "permission denied"}")
        } catch (io: IOException) {
            PsdDecodeResult.Failure(PsdDecodeError.IO_ERROR, "Failed reading PSD file: ${io.message ?: io.javaClass.simpleName}")
        } finally {
            decodePermit.release()
        }
    }

    private fun ensureReadableFile(file: File, label: String) {
        if (!file.exists() || !file.isFile) {
            fail(PsdDecodeError.FILE_NOT_FOUND, "$label not found: ${file.absolutePath}")
        }
        if (!file.canRead()) {
            fail(PsdDecodeError.FILE_UNREADABLE, "$label is not readable: ${file.absolutePath}")
        }
    }

    private fun validateHeader(
        width: Int,
        height: Int,
        channels: Int,
        depth: Int,
        colorMode: PsdColorMode,
        limits: PsdDecodeLimits
    ): PsdHeader {
        if (width <= 0 || height <= 0) {
            fail(PsdDecodeError.INVALID_DIMENSIONS, "Invalid PSD dimensions: ${width}x$height")
        }
        if (channels !in 1..56) {
            fail(PsdDecodeError.INVALID_HEADER, "Invalid PSD header channel count $channels (expected 1..56)")
        }
        if (depth !in supportedDepths) {
            fail(PsdDecodeError.UNSUPPORTED_DEPTH, "Unsupported PSD bit depth $depth (supported: 8 and 16)")
        }
        if (colorMode !in supportedColorModes) {
            fail(PsdDecodeError.UNSUPPORTED_COLOR_MODE, "Unsupported PSD color mode ${colorMode.name} (supported: GRAYSCALE, INDEXED, RGB, CMYK)")
        }
        val minimumChannels = when (colorMode) {
            PsdColorMode.RGB -> 3
            PsdColorMode.CMYK -> 4
            PsdColorMode.GRAYSCALE, PsdColorMode.INDEXED -> 1
            else -> fail(PsdDecodeError.UNSUPPORTED_COLOR_MODE, "Unsupported PSD color mode ${colorMode.name}")
        }
        if (channels < minimumChannels) {
            fail(PsdDecodeError.INVALID_HEADER, "PSD color mode $colorMode requires at least $minimumChannels channels, found $channels")
        }
        val totalPixels = width.toLong() * height.toLong()
        if (totalPixels <= 0L || totalPixels > limits.maxCanvasPixels) {
            fail(PsdDecodeError.OVERSIZED_CANVAS, "PSD canvas ${width}x$height ($totalPixels pixels) exceeds limit ${limits.maxCanvasPixels}")
        }
        return PsdHeader(
            width = width,
            height = height,
            channels = channels,
            depth = depth,
            colorMode = colorMode
        )
    }

    private fun validateDocumentHeader(document: PsdDocument, limits: PsdDecodeLimits): PsdHeader {
        val header = document.header
        val validated = validateHeader(header.width, header.height, header.channels, header.depth, header.colorMode, limits)
        if (validated != header) {
            fail(PsdDecodeError.INVALID_HEADER, "PSD document header is inconsistent")
        }
        return validated
    }

    private fun validatePalette(palette: ByteArray): ByteArray {
        if (palette.size < 768) {
            fail(PsdDecodeError.INVALID_PALETTE, "Indexed PSD palette must contain at least 768 bytes, found ${palette.size}")
        }
        return palette
    }

    private fun requirePalette(palette: ByteArray?): ByteArray {
        if (palette == null) {
            fail(PsdDecodeError.INVALID_PALETTE, "Indexed PSD has no decoded palette")
        }
        return validatePalette(palette)
    }

    private fun bytesPerSampleFor(depth: Int): Int = when (depth) {
        8 -> 1
        16 -> 2
        else -> fail(PsdDecodeError.UNSUPPORTED_DEPTH, "Unsupported PSD bit depth $depth (supported: 8 and 16)")
    }

    private fun requiredColorChannelIds(colorMode: PsdColorMode): List<Int> = when (colorMode) {
        PsdColorMode.GRAYSCALE, PsdColorMode.INDEXED -> listOf(0)
        PsdColorMode.CMYK -> listOf(0, 1, 2, 3)
        PsdColorMode.RGB -> listOf(0, 1, 2)
        else -> fail(PsdDecodeError.UNSUPPORTED_COLOR_MODE, "Unsupported PSD color mode ${colorMode.name}")
    }

    private fun requiredCompositeChannelIndexes(colorMode: PsdColorMode): List<Int> =
        requiredColorChannelIds(colorMode)

    private fun alphaCompositeChannelIndex(colorMode: PsdColorMode, channelCount: Int): Int? = when (colorMode) {
        PsdColorMode.GRAYSCALE, PsdColorMode.INDEXED -> if (channelCount > 1) 1 else null
        PsdColorMode.CMYK -> if (channelCount > 4) 4 else null
        PsdColorMode.RGB -> if (channelCount > 3) 3 else null
        else -> fail(PsdDecodeError.UNSUPPORTED_COLOR_MODE, "Unsupported PSD color mode ${colorMode.name}")
    }

    private fun reconstructFolderHierarchy(
        records: List<ParsedLayerRecord>,
        cancel: DecodeCancellation
    ): Pair<Array<List<String>>, BooleanArray> {
        val groupPathByRecordIdx = Array<List<String>>(records.size) { emptyList() }
        val ancestorVisibleByRecordIdx = BooleanArray(records.size) { true }
        val folderStack = ArrayDeque<Pair<String, Boolean>>()
        for (idx in records.indices.reversed()) {
            cancel.check()
            val rec = records[idx]
            when (rec.sectionDividerType) {
                1, 2 -> folderStack.addLast(rec.name to rec.initiallyVisible)
                3 -> if (folderStack.isNotEmpty()) folderStack.removeLast()
                else -> {
                    groupPathByRecordIdx[idx] = folderStack.map { it.first }
                    ancestorVisibleByRecordIdx[idx] = folderStack.all { it.second }
                }
            }
        }
        return groupPathByRecordIdx to ancestorVisibleByRecordIdx
    }

    private fun readLayerRecordFromFile(
        reader: PsdFileReader,
        limit: Long,
        fallbackIndex: Int,
        limits: PsdDecodeLimits,
        metadataBudget: PsdLayerMetadataBudget,
        cancel: DecodeCancellation
    ): ParsedLayerRecord {
        cancel.check()
        val top = reader.readInt32()
        val left = reader.readInt32()
        val bottom = reader.readInt32()
        val right = reader.readInt32()
        val channelCount = reader.readUInt16()
        metadataBudget.reserveLayerChannels(fallbackIndex, channelCount)
        if (channelCount.toLong() * 6L > limit - reader.position) {
            fail(PsdDecodeError.TRUNCATED_DATA, "Layer $fallbackIndex channel table is truncated")
        }
        metadataBudget.reserveAggregateMetadataBytes(
            fallbackIndex,
            channelTableMetadataEstimate(channelCount)
        )

        val channels = ArrayList<ChannelSpec>(channelCount)
        val seenChannelIds = HashSet<Int>(channelCount)
        for (c in 0 until channelCount) {
            cancel.check()
            val channelId = reader.readInt16()
            val channelDataLen = reader.readUInt32()
            if (!seenChannelIds.add(channelId)) {
                fail(PsdDecodeError.INVALID_LAYER_RECORD, "Layer $fallbackIndex has duplicate channel id $channelId")
            }
            channels.add(ChannelSpec(channelId, channelDataLen))
        }

        if (reader.position + 12L > limit) {
            fail(PsdDecodeError.TRUNCATED_DATA, "Layer $fallbackIndex blend/opacity fields are truncated")
        }
        val blendSig = reader.readAscii(4)
        if (blendSig != "8BIM" && blendSig != "8B64") {
            fail(PsdDecodeError.INVALID_LAYER_RECORD, "Layer $fallbackIndex has invalid blend signature '$blendSig'")
        }
        val blendKey = reader.readAscii(4).trim()
        val opacity = reader.readUInt8()
        reader.skip(1L) // clipping
        val flags = reader.readUInt8()
        reader.skip(1L) // filler

        val extraLenLong = reader.readUInt32()
        if (extraLenLong > limit - reader.position) {
            fail(PsdDecodeError.TRUNCATED_DATA, "Layer $fallbackIndex extra data length $extraLenLong exceeds layer info section")
        }
        if (extraLenLong > limits.maxLayerExtraBytes.toLong()) {
            fail(PsdDecodeError.OVERSIZED_LAYER_METADATA, "Layer $fallbackIndex extra data length $extraLenLong exceeds limit ${limits.maxLayerExtraBytes}")
        }
        metadataBudget.reserveAggregateMetadataBytes(fallbackIndex, extraLenLong)
        val extraEnd = checkedAddOffset(reader.position, extraLenLong, "layer $fallbackIndex extra data")
        val (layerName, sectionDividerType) = if (extraLenLong > 0L) {
            val extraBytes = reader.readBytesChunked(extraLenLong.toInt(), cancel)
            cancel.check()
            parseLayerExtraData(extraBytes, fallbackIndex, cancel)
        } else {
            "Layer ${fallbackIndex + 1}" to 0
        }
        metadataBudget.reserveRetainedMetadataBytes(
            fallbackIndex,
            retainedRecordMetadataEstimate(channelCount, layerName)
        )
        reader.seek(extraEnd)

        val initiallyVisible = (flags and 0x02) == 0
        return ParsedLayerRecord(
            top = top,
            left = left,
            bottom = bottom,
            right = right,
            channels = channels,
            blendMode = blendKey.ifEmpty { "norm" },
            opacity = opacity,
            initiallyVisible = initiallyVisible,
            name = layerName,
            sectionDividerType = sectionDividerType
        )
    }

    private fun readLayerRecord(
        reader: ByteReader,
        limit: Int,
        fallbackIndex: Int,
        limits: PsdDecodeLimits,
        metadataBudget: PsdLayerMetadataBudget,
        cancel: DecodeCancellation
    ): ParsedLayerRecord {
        cancel.check()
        val top = reader.readInt32()
        val left = reader.readInt32()
        val bottom = reader.readInt32()
        val right = reader.readInt32()
        val channelCount = reader.readUInt16()
        metadataBudget.reserveLayerChannels(fallbackIndex, channelCount)
        if (channelCount.toLong() * 6L > (limit - reader.position).toLong()) {
            fail(PsdDecodeError.TRUNCATED_DATA, "Layer $fallbackIndex channel table is truncated")
        }
        metadataBudget.reserveAggregateMetadataBytes(
            fallbackIndex,
            channelTableMetadataEstimate(channelCount)
        )

        val channels = ArrayList<ChannelSpec>(channelCount)
        val seenChannelIds = HashSet<Int>(channelCount)
        for (c in 0 until channelCount) {
            cancel.check()
            val channelId = reader.readInt16()
            val channelDataLen = reader.readUInt32().toLong() and 0xFFFFFFFFL
            if (!seenChannelIds.add(channelId)) {
                fail(PsdDecodeError.INVALID_LAYER_RECORD, "Layer $fallbackIndex has duplicate channel id $channelId")
            }
            channels.add(ChannelSpec(channelId, channelDataLen))
        }

        if (reader.position.toLong() + 12L > limit.toLong()) {
            fail(PsdDecodeError.TRUNCATED_DATA, "Layer $fallbackIndex blend/opacity fields are truncated")
        }
        val blendSig = reader.readAscii(4)
        if (blendSig != "8BIM" && blendSig != "8B64") {
            fail(PsdDecodeError.INVALID_LAYER_RECORD, "Layer $fallbackIndex has invalid blend signature '$blendSig'")
        }
        val blendKey = reader.readAscii(4).trim()
        val opacity = reader.readUInt8()
        reader.skip(1) // clipping
        val flags = reader.readUInt8()
        reader.skip(1) // filler

        val extraLenLong = reader.readUInt32().toLong() and 0xFFFFFFFFL
        if (extraLenLong > (limit - reader.position).toLong()) {
            fail(PsdDecodeError.TRUNCATED_DATA, "Layer $fallbackIndex extra data length $extraLenLong exceeds layer info section")
        }
        if (extraLenLong > limits.maxLayerExtraBytes.toLong()) {
            fail(PsdDecodeError.OVERSIZED_LAYER_METADATA, "Layer $fallbackIndex extra data length $extraLenLong exceeds limit ${limits.maxLayerExtraBytes}")
        }
        metadataBudget.reserveAggregateMetadataBytes(fallbackIndex, extraLenLong)
        val extraEnd = checkedAddOffset(reader.position.toLong(), extraLenLong, "layer $fallbackIndex extra data")
        val (layerName, sectionDividerType) = if (extraLenLong > 0L) {
            val extraBytes = reader.readBytesChunked(extraLenLong.toInt(), cancel)
            cancel.check()
            parseLayerExtraData(extraBytes, fallbackIndex, cancel)
        } else {
            "Layer ${fallbackIndex + 1}" to 0
        }
        metadataBudget.reserveRetainedMetadataBytes(
            fallbackIndex,
            retainedRecordMetadataEstimate(channelCount, layerName)
        )
        if (extraEnd > Int.MAX_VALUE.toLong()) {
            fail(PsdDecodeError.OVERSIZED_LAYER_METADATA, "Layer $fallbackIndex extra data exceeds supported range")
        }
        reader.seek(extraEnd.toInt())

        val initiallyVisible = (flags and 0x02) == 0
        return ParsedLayerRecord(
            top = top,
            left = left,
            bottom = bottom,
            right = right,
            channels = channels,
            blendMode = blendKey.ifEmpty { "norm" },
            opacity = opacity,
            initiallyVisible = initiallyVisible,
            name = layerName,
            sectionDividerType = sectionDividerType
        )
    }

    private fun parseLayerExtraData(
        extraBytes: ByteArray,
        fallbackIndex: Int,
        cancel: DecodeCancellation
    ): Pair<String, Int> {
        cancel.check()
        if (extraBytes.size < 12) {
            fail(PsdDecodeError.INVALID_LAYER_RECORD, "Layer $fallbackIndex extra data is truncated (${extraBytes.size} bytes)")
        }
        val reader = ByteReader(extraBytes)
        val extraEnd = reader.size
        var layerName = "Layer ${fallbackIndex + 1}"
        var sectionDividerType = 0

        // Mask data
        if (reader.remaining < 4) {
            fail(PsdDecodeError.INVALID_LAYER_RECORD, "Layer $fallbackIndex mask length is missing")
        }
        val maskLen = reader.readUInt32().toLong() and 0xFFFFFFFFL
        if (maskLen > reader.remaining.toLong()) {
            fail(PsdDecodeError.INVALID_LAYER_RECORD, "Layer $fallbackIndex mask data length $maskLen exceeds extra data")
        }
        if (maskLen > 0L) reader.skip(maskLen.toInt())

        // Blending ranges
        if (reader.remaining < 4) {
            fail(PsdDecodeError.INVALID_LAYER_RECORD, "Layer $fallbackIndex blending ranges length is missing")
        }
        val rangesLen = reader.readUInt32().toLong() and 0xFFFFFFFFL
        if (rangesLen > reader.remaining.toLong()) {
            fail(PsdDecodeError.INVALID_LAYER_RECORD, "Layer $fallbackIndex blending ranges length $rangesLen exceeds extra data")
        }
        if (rangesLen > 0L) reader.skip(rangesLen.toInt())

        // Layer name (Pascal string padded to a multiple of 4 bytes)
        if (reader.remaining < 1) {
            fail(PsdDecodeError.INVALID_LAYER_RECORD, "Layer $fallbackIndex name length is missing")
        }
        val nameLen = reader.readUInt8()
        if (nameLen > reader.remaining) {
            fail(PsdDecodeError.INVALID_LAYER_RECORD, "Layer $fallbackIndex name length $nameLen exceeds extra data")
        }
        val nameBytes = ByteArray(nameLen) { reader.readUInt8().toByte() }
        val parsedName = String(nameBytes, StandardCharsets.ISO_8859_1).trimEnd('\u0000')
        if (parsedName.isNotEmpty()) layerName = parsedName
        val paddedNameLen = ((1 + nameLen + 3) / 4) * 4
        val padBytes = paddedNameLen - (1 + nameLen)
        if (padBytes > reader.remaining) {
            fail(PsdDecodeError.INVALID_LAYER_RECORD, "Layer $fallbackIndex name padding is truncated")
        }
        if (padBytes > 0) reader.skip(padBytes)

        // Additional Layer Information blocks (Unicode name and folder divider markers)
        while (reader.position + 12 <= extraEnd) {
            cancel.check()
            val sig = reader.readAscii(4)
            if (sig != "8BIM" && sig != "8B64") break
            val key = reader.readAscii(4)
            val blockLenLong = reader.readUInt32().toLong() and 0xFFFFFFFFL
            val paddedBlockLen = if (blockLenLong % 2L != 0L) blockLenLong + 1L else blockLenLong
            if (blockLenLong > (extraEnd - reader.position).toLong() || paddedBlockLen > (extraEnd - reader.position).toLong()) {
                fail(PsdDecodeError.INVALID_LAYER_RECORD, "Layer $fallbackIndex additional block '$key' length $blockLenLong exceeds extra data")
            }
            val blockEnd = reader.position + blockLenLong.toInt()
            val paddedBlockEnd = reader.position + paddedBlockLen.toInt()
            when (key) {
                "luni" -> {
                    if (blockLenLong < 4L) {
                        fail(PsdDecodeError.INVALID_LAYER_RECORD, "Layer $fallbackIndex 'luni' block is truncated")
                    }
                    val charCount = reader.readInt32()
                    if (charCount < 0 || charCount.toLong() * 2L > blockEnd.toLong() - reader.position) {
                        fail(PsdDecodeError.INVALID_LAYER_RECORD, "Layer $fallbackIndex 'luni' character count $charCount is invalid")
                    }
                    val bytes = reader.readBytes(charCount * 2)
                    val unicodeName = String(bytes, StandardCharsets.UTF_16BE).trimEnd('\u0000')
                    if (unicodeName.isNotEmpty()) layerName = unicodeName
                }
                "lsct", "lsdk" -> {
                    if (blockLenLong < 4L) {
                        fail(PsdDecodeError.INVALID_LAYER_RECORD, "Layer $fallbackIndex '$key' block is truncated")
                    }
                    sectionDividerType = reader.readInt32()
                }
            }
            reader.seek(paddedBlockEnd)
        }

        return layerName to sectionDividerType
    }

    private class PsdFileReader(private val raf: RandomAccessFile) {
        val fileLength: Long = raf.length()
        val position: Long get() = raf.filePointer
        val remaining: Long get() = (fileLength - position).coerceAtLeast(0L)

        fun seek(pos: Long) {
            if (pos < 0L || pos > fileLength) {
                fail(PsdDecodeError.INVALID_SECTION_LENGTH, "Seek out of bounds: $pos (length=$fileLength)")
            }
            raf.seek(pos)
        }

        fun skip(count: Long) {
            if (count < 0L || count > remaining) {
                fail(
                    PsdDecodeError.TRUNCATED_DATA,
                    "Skip out of bounds: pos=$position, count=$count, length=$fileLength"
                )
            }
            raf.seek(position + count)
        }

        fun readUInt8(): Int {
            if (remaining < 1L) fail(PsdDecodeError.TRUNCATED_DATA, "Unexpected EOF reading uint8 at $position")
            return raf.readUnsignedByte()
        }

        fun readUInt16(): Int {
            if (remaining < 2L) fail(PsdDecodeError.TRUNCATED_DATA, "Unexpected EOF reading uint16 at $position")
            return raf.readUnsignedShort()
        }

        fun readInt16(): Int {
            if (remaining < 2L) fail(PsdDecodeError.TRUNCATED_DATA, "Unexpected EOF reading int16 at $position")
            return raf.readShort().toInt()
        }

        fun readInt32(): Int {
            if (remaining < 4L) fail(PsdDecodeError.TRUNCATED_DATA, "Unexpected EOF reading int32 at $position")
            return raf.readInt()
        }

        fun readUInt32(): Long = readInt32().toLong() and 0xFFFFFFFFL

        fun readBytes(length: Int): ByteArray {
            if (length < 0 || remaining < length.toLong()) {
                fail(PsdDecodeError.TRUNCATED_DATA, "Unexpected EOF reading $length bytes at $position (remaining=$remaining)")
            }
            val buf = ByteArray(length)
            raf.readFully(buf)
            return buf
        }

        fun readInto(dst: ByteArray, length: Int) {
            readInto(dst, 0, length)
        }

        fun readInto(dst: ByteArray, dstOffset: Int, length: Int) {
            if (length < 0 || dstOffset < 0 || dstOffset > dst.size - length) {
                fail(PsdDecodeError.INVALID_SECTION_LENGTH, "Invalid readInto offset $dstOffset length $length for buffer ${dst.size}")
            }
            if (remaining < length.toLong()) {
                fail(PsdDecodeError.TRUNCATED_DATA, "Unexpected EOF reading $length bytes at $position (remaining=$remaining)")
            }
            if (length > 0) raf.readFully(dst, dstOffset, length)
        }

        fun readAscii(length: Int): String = String(readBytes(length), StandardCharsets.US_ASCII)
    }

    private fun ByteReader.readBytesChunked(length: Int, cancel: DecodeCancellation): ByteArray {
        if (length < 0 || remaining < length) {
            fail(
                PsdDecodeError.TRUNCATED_DATA,
                "Unexpected EOF reading $length bytes at $position (remaining=$remaining)"
            )
        }
        val out = ByteArray(length)
        var offset = 0
        while (offset < length) {
            cancel.check()
            val chunk = minOf(STREAM_CHUNK_BYTES, length - offset)
            readInto(out, offset, chunk)
            offset += chunk
        }
        return out
    }

    private fun PsdFileReader.readBytesChunked(length: Int, cancel: DecodeCancellation): ByteArray {
        if (length < 0 || remaining < length.toLong()) {
            fail(
                PsdDecodeError.TRUNCATED_DATA,
                "Unexpected EOF reading $length bytes at $position (remaining=$remaining)"
            )
        }
        val out = ByteArray(length)
        var offset = 0
        while (offset < length) {
            cancel.check()
            val chunk = minOf(STREAM_CHUNK_BYTES, length - offset)
            readInto(out, offset, chunk)
            offset += chunk
        }
        return out
    }

    private fun channelTableMetadataEstimate(channelCount: Int): Long {
        val perChannel = CHANNEL_SPEC_RETAINED_BYTES + CHANNEL_TABLE_SCRATCH_BYTES_PER_CHANNEL
        return LAYER_RECORD_RETAINED_BASE_BYTES + channelCount.toLong() * perChannel
    }

    private fun retainedRecordMetadataEstimate(channelCount: Int, layerName: String): Long {
        val channels = channelCount.toLong() * CHANNEL_SPEC_RETAINED_BYTES
        val name = layerName.length.toLong() * 2L + LAYER_NAME_RETAINED_OVERHEAD_BYTES
        return LAYER_RECORD_RETAINED_BASE_BYTES + channels + name
    }

    private fun channelLocationsRetainedEstimate(channelCount: Int): Long =
        channelCount.toLong() * CHANNEL_LOCATION_RETAINED_BYTES

    private fun parseCompositeImage(
        reader: ByteReader,
        header: PsdHeader,
        indexedPalette: ByteArray?,
        limits: PsdDecodeLimits,
        cancel: DecodeCancellation
    ): RawImage? {
        cancel.check()
        if (reader.remaining < 2) return null
        val compression = reader.readUInt16()
        if (compression !in 0..3) return null
        val width = header.width
        val height = header.height
        val channelCount = header.channels
        val bytesPerSample = bytesPerSampleFor(header.depth)
        val pixelCountLong = checkedPixelCount(width.toLong(), height.toLong(), limits, "Composite image")
        val planeBytesLong = checkedMul(pixelCountLong, bytesPerSample.toLong(), "Composite plane size")
        if (planeBytesLong > Int.MAX_VALUE.toLong() - 8L) return null
        val planeBytes = planeBytesLong.toInt()
        val pixelCount = checkedIntRange(pixelCountLong, "composite pixel count")

        // Guard the eager parser too; the file-backed path applies the same budget.
        val baseEstimate = try {
            checkedAdd(
                checkedMul(channelCount.toLong(), planeBytesLong, "Composite decode budget"),
                checkedMul(pixelCountLong, 4L, "Composite decode budget"),
                "Composite decode budget"
            )
        } catch (_: PsdDecodeFailure) {
            return null
        }
        if (baseEstimate > limits.maxDecodedBytes) return null

        val planes = arrayOfNulls<DecodedChannel>(channelCount)
        when (compression) {
            0 -> {
                val rawSectionBytes = channelCount.toLong() * planeBytesLong
                if (reader.remaining.toLong() != rawSectionBytes) return null
                for (c in 0 until channelCount) {
                    cancel.check()
                    val raw = reader.readBytesChunked(planeBytes, cancel)
                    planes[c] = DecodedChannel(raw, 0, bytesPerSample)
                }
            }
            1 -> {
                val totalRowsLong = channelCount.toLong() * height.toLong()
                if (totalRowsLong > Int.MAX_VALUE.toLong() || reader.remaining.toLong() < totalRowsLong * 2L) return null
                val rowBytesLong = width.toLong() * bytesPerSample.toLong()
                if (rowBytesLong > Int.MAX_VALUE.toLong()) return null
                val rowBytes = rowBytesLong.toInt()
                val maxRowBytes = maxPackBitsRowSize(rowBytes)
                val rowTableBytesLong = totalRowsLong * 4L
                val rowScratch = rowBytesLong + maxRowBytes.toLong()
                val eagerWithRowTable = try {
                    checkedAdd(
                        checkedAdd(baseEstimate, rowTableBytesLong, "Composite PackBits budget"),
                        rowScratch,
                        "Composite PackBits budget"
                    )
                } catch (_: PsdDecodeFailure) {
                    return null
                }
                if (eagerWithRowTable > limits.maxDecodedBytes) return null
                val totalRows = totalRowsLong.toInt()
                val rowLengths = IntArray(totalRows) { reader.readUInt16() }
                for (c in 0 until channelCount) {
                    cancel.check()
                    val channelOut = ByteArray(pixelCount)
                    for (y in 0 until height) {
                        cancel.check()
                        val compressedLen = rowLengths[c * height + y]
                        if (compressedLen <= 0 || compressedLen > maxRowBytes || compressedLen > reader.remaining) return null
                        val compressed = reader.readBytesChunked(compressedLen, cancel)
                        val decodedRow = decodePackBitsExact(compressed, rowBytes, cancel) ?: return null
                        if (bytesPerSample == 1) {
                            decodedRow.copyInto(channelOut, destinationOffset = y * width, startIndex = 0, endIndex = width)
                        } else {
                            for (x in 0 until width) {
                                if ((x and ROW_PIXEL_CANCEL_MASK) == 0) cancel.check()
                                channelOut[y * width + x] = decodedRow[x * 2]
                            }
                        }
                    }
                    planes[c] = DecodedChannel(channelOut, 0, 1)
                }
                if (reader.remaining != 0) return null
            }
            2, 3 -> {
                val expectedTotalLong = checkedMul(channelCount.toLong(), planeBytesLong, "Composite inflated size")
                if (expectedTotalLong > Int.MAX_VALUE.toLong() - 8L) return null
                val expectedTotal = expectedTotalLong.toInt()
                val compressedLong = reader.remaining.toLong()
                if (compressedLong > maxOf(1024L * 1024L, expectedTotalLong * 2L + 64L * 1024L) ||
                    compressedLong > limits.maxCompositeSectionBytes.toLong()
                ) {
                    return null
                }
                val zipEstimate = try {
                    checkedAdd(
                        baseEstimate,
                        checkedAdd(compressedLong, 1L, "Composite ZIP decode budget"),
                        "Composite ZIP decode budget"
                    )
                } catch (_: PsdDecodeFailure) {
                    return null
                }
                if (zipEstimate > limits.maxDecodedBytes) return null
                cancel.check()
                val compressed = reader.readBytesChunked(reader.remaining, cancel)
                val inflated = inflateZip(compressed, expectedTotal, cancel) ?: return null
                val planeBytesInt = planeBytesLong.toInt()
                for (c in 0 until channelCount) {
                    cancel.check()
                    if (compression == 3) {
                        undoHorizontalPredictionAt(
                            data = inflated,
                            dataOffset = c * planeBytesInt,
                            width = width,
                            height = height,
                            bytesPerSample = bytesPerSample,
                            cancel = cancel
                        )
                    }
                    planes[c] = DecodedChannel(inflated, c * planeBytesInt, bytesPerSample)
                }
            }
            else -> return null
        }

        val channelMap = HashMap<Int, DecodedChannel>(channelCount)
        return try {
            when (header.colorMode) {
                PsdColorMode.GRAYSCALE, PsdColorMode.INDEXED -> {
                    channelMap[0] = planes[0] ?: return null
                    if (channelCount > 1) planes[1]?.let { channelMap[-1] = it }
                }
                PsdColorMode.CMYK -> {
                    for (i in 0 until minOf(4, channelCount)) channelMap[i] = planes[i] ?: return null
                    if (channelCount > 4) planes[4]?.let { channelMap[-1] = it }
                }
                PsdColorMode.RGB -> {
                    for (i in 0 until minOf(3, channelCount)) channelMap[i] = planes[i] ?: return null
                    if (channelCount > 3) planes[3]?.let { channelMap[-1] = it }
                }
                else -> return null
            }
            assembleDecodedLayerImage(width, height, header.colorMode, channelMap, indexedPalette, cancel)
        } catch (_: PsdDecodeFailure) {
            null
        }
    }

    private fun decodeChannelPlane(
        reader: ByteReader,
        compression: Int,
        width: Int,
        height: Int,
        depth: Int,
        dataEnd: Int,
        pixelCount: Int,
        limits: PsdDecodeLimits,
        cancel: DecodeCancellation
    ): DecodedChannel? {
        cancel.check()
        val bytesPerSample = bytesPerSampleFor(depth)
        val rowBytesLong = width.toLong() * bytesPerSample.toLong()
        if (rowBytesLong > Int.MAX_VALUE.toLong()) return null
        val rowBytes = rowBytesLong.toInt()
        val expectedBytesLong = pixelCount.toLong() * bytesPerSample.toLong()
        if (expectedBytesLong > Int.MAX_VALUE.toLong() - 8L) return null

        return when (compression) {
            0 -> {
                val needed = expectedBytesLong.toInt()
                val avail = (dataEnd - reader.position).coerceAtLeast(0)
                if (avail != needed) return null
                val raw = reader.readBytesChunked(needed, cancel)
                DecodedChannel(raw, 0, bytesPerSample)
            }
            1 -> {
                val tableBytes = height.toLong() * 2L
                if (tableBytes > (dataEnd - reader.position).toLong()) return null
                val out = ByteArray(pixelCount)
                val tableStart = reader.position
                var dataPointer = tableStart + tableBytes.toInt()
                val maxRowBytes = maxPackBitsRowSize(rowBytes)
                for (y in 0 until height) {
                    cancel.check()
                    reader.seek(tableStart + y * 2)
                    val len = reader.readUInt16()
                    if (len <= 0 || len > maxRowBytes) return null
                    if (len > dataEnd - dataPointer) return null
                    reader.seek(dataPointer)
                    val compressed = reader.readBytesChunked(len, cancel)
                    dataPointer += len
                    val row = decodePackBitsExact(compressed, rowBytes, cancel) ?: return null
                    if (bytesPerSample == 1) {
                        row.copyInto(out, destinationOffset = y * width, startIndex = 0, endIndex = width)
                    } else {
                        for (x in 0 until width) {
                            if ((x and ROW_PIXEL_CANCEL_MASK) == 0) cancel.check()
                            out[y * width + x] = row[x * 2]
                        }
                    }
                }
                if (dataPointer != dataEnd) return null
                DecodedChannel(out, 0, 1)
            }
            2, 3 -> {
                val avail = (dataEnd - reader.position).coerceAtLeast(0)
                if (avail <= 0) return null
                val expectedBytes = expectedBytesLong.toInt()
                val maxCompressed = maxOf(1024L, expectedBytesLong * 2L + 64L * 1024L)
                if (avail.toLong() > maxCompressed || avail.toLong() > limits.maxChannelSectionBytes.toLong()) return null
                val compressed = reader.readBytesChunked(avail, cancel)
                val inflated = inflateZip(compressed, expectedBytes, cancel) ?: return null
                if (compression == 3) undoHorizontalPredictionAt(inflated, 0, width, height, bytesPerSample, cancel)
                DecodedChannel(inflated, 0, bytesPerSample)
            }
            else -> null
        }
    }

    private fun decodeLayerChannelFromFile(
        reader: PsdFileReader,
        dataEnd: Long,
        compression: Int,
        width: Int,
        height: Int,
        depth: Int,
        pixelCount: Int,
        bytesPerSample: Int,
        limits: PsdDecodeLimits,
        cancel: DecodeCancellation
    ): DecodedChannel {
        cancel.check()
        val rowBytesLong = checkedMul(width.toLong(), bytesPerSample.toLong(), "layer row size")
        if (rowBytesLong > Int.MAX_VALUE.toLong()) {
            fail(PsdDecodeError.ALLOCATION_BUDGET_EXCEEDED, "Layer row size exceeds JVM array size")
        }
        val rowBytes = rowBytesLong.toInt()
        val expectedBytesLong = checkedMul(pixelCount.toLong(), bytesPerSample.toLong(), "layer channel size")
        if (expectedBytesLong > Int.MAX_VALUE.toLong() - 8L) {
            fail(PsdDecodeError.ALLOCATION_BUDGET_EXCEEDED, "Layer channel plane exceeds JVM array size")
        }

        return when (compression) {
            0 -> {
                val needed = expectedBytesLong
                val available = dataEnd - reader.position
                if (available < needed) {
                    fail(PsdDecodeError.TRUNCATED_DATA, "Layer raw channel data is truncated ($available of $needed bytes)")
                }
                if (available > needed) {
                    fail(
                        PsdDecodeError.INVALID_CHANNEL,
                        "Layer raw channel has ${available - needed} unexpected trailing bytes"
                    )
                }
                val raw = reader.readBytesChunked(expectedBytesLong.toInt(), cancel)
                DecodedChannel(raw, 0, bytesPerSample)
            }
            1 -> {
                val tableBytes = checkedMul(height.toLong(), 2L, "layer PackBits row table")
                if (tableBytes > dataEnd - reader.position) {
                    fail(PsdDecodeError.TRUNCATED_DATA, "Layer PackBits row table is truncated")
                }
                val tableStart = reader.position
                var dataPointer = checkedAddOffset(tableStart, tableBytes, "layer PackBits data")
                val out = ByteArray(pixelCount)
                val maxRowBytes = maxPackBitsRowSize(rowBytes)
                for (y in 0 until height) {
                    cancel.check()
                    reader.seek(tableStart + y.toLong() * 2L)
                    val len = reader.readUInt16()
                    if (len <= 0 || len > maxRowBytes) {
                        fail(PsdDecodeError.CORRUPT_COMPRESSION, "Layer PackBits row $y has invalid length $len")
                    }
                    if (len.toLong() > dataEnd - dataPointer) {
                        fail(PsdDecodeError.TRUNCATED_DATA, "Layer PackBits row $y extends beyond channel data")
                    }
                    reader.seek(dataPointer)
                    val compressed = reader.readBytesChunked(len, cancel)
                    dataPointer += len.toLong()
                    val row = decodePackBitsExact(compressed, rowBytes, cancel)
                        ?: fail(PsdDecodeError.DECOMPRESSION_FAILED, "Layer PackBits row $y is corrupt or has an unexpected output size")
                    if (bytesPerSample == 1) {
                        row.copyInto(out, destinationOffset = y * width, startIndex = 0, endIndex = width)
                    } else {
                        for (x in 0 until width) {
                            if ((x and ROW_PIXEL_CANCEL_MASK) == 0) cancel.check()
                            out[y * width + x] = row[x * 2]
                        }
                    }
                }
                if (dataPointer != dataEnd) {
                    fail(
                        PsdDecodeError.CORRUPT_COMPRESSION,
                        "Layer PackBits channel has ${dataEnd - dataPointer} unexpected trailing bytes"
                    )
                }
                DecodedChannel(out, 0, 1)
            }
            2, 3 -> {
                val compressedAvailable = dataEnd - reader.position
                if (compressedAvailable <= 0L) {
                    fail(PsdDecodeError.TRUNCATED_DATA, "Layer ZIP channel has no compressed data")
                }
                val expectedBytes = expectedBytesLong.toInt()
                val maxCompressed = maxOf(1024L, expectedBytesLong * 2L + 64L * 1024L)
                if (compressedAvailable > maxCompressed || compressedAvailable > limits.maxChannelSectionBytes.toLong()) {
                    fail(
                        PsdDecodeError.OVERSIZED_CHANNEL,
                        "Layer ZIP channel section $compressedAvailable exceeds allowed size ${minOf(maxCompressed, limits.maxChannelSectionBytes.toLong())}"
                    )
                }
                val inflated = inflateZipFromFile(reader, dataEnd, expectedBytes, maxCompressed, cancel)
                    ?: fail(PsdDecodeError.DECOMPRESSION_FAILED, "Layer ZIP stream is corrupt, truncated or has an unexpected output size")
                if (compression == 3) undoHorizontalPredictionAt(inflated, 0, width, height, bytesPerSample, cancel)
                DecodedChannel(inflated, 0, bytesPerSample)
            }
            else -> fail(PsdDecodeError.UNSUPPORTED_COMPRESSION, "Unsupported layer channel compression $compression")
        }
    }

    internal fun inflateZip(compressed: ByteArray, expectedLength: Int): ByteArray? =
        inflateZip(compressed, expectedLength, PsdDecodeCancellationToken.NONE)

    internal fun inflateZip(
        compressed: ByteArray,
        expectedLength: Int,
        cancellation: PsdDecodeCancellationToken
    ): ByteArray? = inflateZip(compressed, expectedLength, DecodeCancellation(cancellation))

    private fun inflateZip(
        compressed: ByteArray,
        expectedLength: Int,
        cancel: DecodeCancellation
    ): ByteArray? {
        cancel.check()
        if (compressed.isEmpty() || expectedLength <= 0) return null
        val out = ByteArray(expectedLength)
        val inflater = Inflater()
        val probe = ByteArray(1)
        return try {
            inflater.setInput(compressed)
            var total = 0
            while (!inflater.finished()) {
                cancel.check()
                val produced = if (total < expectedLength) {
                    val chunk = minOf(STREAM_CHUNK_BYTES, expectedLength - total)
                    inflater.inflate(out, total, chunk)
                } else {
                    inflater.inflate(probe, 0, 1)
                }
                if (produced > 0) {
                    if (total >= expectedLength) return null
                    total += produced
                } else {
                    if (inflater.finished()) break
                    if (inflater.needsInput() || inflater.needsDictionary()) return null
                    return null
                }
            }
            if (!inflater.finished() || total != expectedLength || inflater.remaining != 0) null else out
        } catch (_: DataFormatException) {
            null
        } finally {
            inflater.end()
        }
    }

    private fun inflateZipFromFile(
        reader: PsdFileReader,
        dataEnd: Long,
        expectedLength: Int,
        maxCompressedBytes: Long,
        cancel: DecodeCancellation
    ): ByteArray? {
        cancel.check()
        val startPos = reader.position
        val compressedAvailable = dataEnd - startPos
        if (expectedLength <= 0 || compressedAvailable <= 0L || compressedAvailable > maxCompressedBytes) return null
        val out = ByteArray(expectedLength)
        val inflater = Inflater()
        val input = ByteArray(STREAM_CHUNK_BYTES)
        val probe = ByteArray(1)
        var remaining = compressedAvailable
        var total = 0
        return try {
            while (!inflater.finished()) {
                cancel.check()
                if (inflater.needsInput()) {
                    if (remaining <= 0L) return null
                    val toRead = minOf(input.size.toLong(), remaining).toInt()
                    reader.readInto(input, toRead)
                    remaining -= toRead.toLong()
                    inflater.setInput(input, 0, toRead)
                }
                if (inflater.needsDictionary()) return null
                val produced = if (total < expectedLength) {
                    val chunk = minOf(STREAM_CHUNK_BYTES, expectedLength - total)
                    inflater.inflate(out, total, chunk)
                } else {
                    inflater.inflate(probe, 0, 1)
                }
                if (produced > 0) {
                    if (total >= expectedLength) return null
                    total += produced
                } else {
                    if (inflater.finished()) break
                    if (inflater.needsInput() || inflater.needsDictionary()) continue
                    return null
                }
            }
            if (!inflater.finished() || total != expectedLength || inflater.remaining != 0 || remaining != 0L) {
                null
            } else {
                out
            }
        } catch (_: DataFormatException) {
            null
        } finally {
            inflater.end()
        }
    }

    internal fun undoHorizontalPrediction(
        data: ByteArray,
        width: Int,
        height: Int,
        bytesPerSample: Int
    ) {
        undoHorizontalPredictionAt(
            data,
            0,
            width,
            height,
            bytesPerSample,
            DecodeCancellation(PsdDecodeCancellationToken.NONE)
        )
    }

    internal fun undoHorizontalPrediction(
        data: ByteArray,
        width: Int,
        height: Int,
        bytesPerSample: Int,
        cancellation: PsdDecodeCancellationToken
    ) {
        undoHorizontalPredictionAt(
            data,
            0,
            width,
            height,
            bytesPerSample,
            DecodeCancellation(cancellation)
        )
    }

    private fun undoHorizontalPredictionAt(
        data: ByteArray,
        dataOffset: Int,
        width: Int,
        height: Int,
        bytesPerSample: Int,
        cancel: DecodeCancellation
    ) {
        cancel.check()
        if (dataOffset < 0 || dataOffset > data.size) return
        if (bytesPerSample == 1) {
            for (y in 0 until height) {
                cancel.check()
                val rowStart = dataOffset + y * width
                var acc = 0
                for (x in 0 until width) {
                    if ((x and ROW_PIXEL_CANCEL_MASK) == 0) cancel.check()
                    val idx = rowStart + x
                    if (idx >= data.size) return
                    acc = (acc + (data[idx].toInt() and 0xFF)) and 0xFF
                    data[idx] = acc.toByte()
                }
            }
        } else {
            // 16-bit big-endian horizontal prediction
            val rowBytes = width * 2
            for (y in 0 until height) {
                cancel.check()
                val rowStart = dataOffset + y * rowBytes
                var acc = 0
                for (x in 0 until width) {
                    if ((x and ROW_PIXEL_CANCEL_MASK) == 0) cancel.check()
                    val idx = rowStart + x * 2
                    if (idx + 1 >= data.size) return
                    val delta = ((data[idx].toInt() and 0xFF) shl 8) or (data[idx + 1].toInt() and 0xFF)
                    acc = (acc + delta) and 0xFFFF
                    data[idx] = (acc ushr 8).toByte()
                    data[idx + 1] = (acc and 0xFF).toByte()
                }
            }
        }
    }

    internal fun decodePackBits(src: ByteArray, expectedLength: Int): ByteArray =
        decodePackBits(src, expectedLength, PsdDecodeCancellationToken.NONE)

    internal fun decodePackBits(
        src: ByteArray,
        expectedLength: Int,
        cancellation: PsdDecodeCancellationToken
    ): ByteArray {
        val cancel = DecodeCancellation(cancellation)
        cancel.check()
        val out = ByteArray(expectedLength)
        var srcIdx = 0
        var dstIdx = 0

        while (srcIdx < src.size && dstIdx < expectedLength) {
            cancel.check()
            val header = src[srcIdx++].toInt() // signed -128..127
            when {
                header in 0..127 -> {
                    val count = header + 1
                    val toCopy = minOf(count, src.size - srcIdx, expectedLength - dstIdx)
                    for (k in 0 until toCopy) {
                        out[dstIdx++] = src[srcIdx++]
                    }
                }
                header in -127..-1 -> {
                    if (srcIdx >= src.size) break
                    val value = src[srcIdx++]
                    val count = 1 - header
                    val toFill = minOf(count, expectedLength - dstIdx)
                    for (k in 0 until toFill) {
                        out[dstIdx++] = value
                    }
                }
                else -> {
                    // -128 is a no-op in PackBits
                }
            }
        }
        return out
    }

    private fun decodePackBitsExact(
        src: ByteArray,
        expectedLength: Int,
        cancel: DecodeCancellation
    ): ByteArray? {
        cancel.check()
        if (expectedLength < 0) return null
        val out = ByteArray(expectedLength)
        var srcIdx = 0
        var dstIdx = 0
        while (srcIdx < src.size) {
            cancel.check()
            val header = src[srcIdx++].toInt()
            when {
                header in 0..127 -> {
                    val count = header + 1
                    if (count > src.size - srcIdx || count > expectedLength - dstIdx) return null
                    for (k in 0 until count) {
                        out[dstIdx++] = src[srcIdx++]
                    }
                }
                header in -127..-1 -> {
                    if (srcIdx >= src.size) return null
                    val value = src[srcIdx++]
                    val count = 1 - header
                    if (count > expectedLength - dstIdx) return null
                    for (k in 0 until count) {
                        out[dstIdx++] = value
                    }
                }
                else -> {
                    // -128 is a no-op
                }
            }
        }
        cancel.check()
        return if (dstIdx == expectedLength) out else null
    }

    internal fun decodePackBitsExact(
        src: ByteArray,
        expectedLength: Int,
        cancellation: PsdDecodeCancellationToken
    ): ByteArray? = decodePackBitsExact(src, expectedLength, DecodeCancellation(cancellation))

    private fun maxPackBitsRowSize(rowBytes: Int): Int {
        val max = rowBytes.toLong() + (rowBytes.toLong() + 127L) / 128L + 16L
        return if (max > Int.MAX_VALUE.toLong()) Int.MAX_VALUE else max.toInt()
    }

    private fun assembleDecodedLayerImage(
        width: Int,
        height: Int,
        colorMode: PsdColorMode,
        channels: Map<Int, DecodedChannel>,
        palette: ByteArray?,
        cancel: DecodeCancellation
    ): RawImage {
        cancel.check()
        val pixels = IntArray(width * height)
        val alphaPlane = channels[-1]

        when (colorMode) {
            PsdColorMode.GRAYSCALE -> {
                val grayPlane = channels[0] ?: fail(PsdDecodeError.MISSING_CHANNEL, "Grayscale layer is missing channel 0")
                for (i in pixels.indices) {
                    if ((i and PIXEL_CANCEL_MASK) == 0) cancel.check()
                    val g = grayPlane.sample(i)
                    val a = alphaPlane?.sample(i) ?: 255
                    pixels[i] = (a shl 24) or (g shl 16) or (g shl 8) or g
                }
            }
            PsdColorMode.INDEXED -> {
                val indexPlane = channels[0] ?: fail(PsdDecodeError.MISSING_CHANNEL, "Indexed layer is missing channel 0")
                val pal = palette ?: fail(PsdDecodeError.INVALID_PALETTE, "Indexed layer has no palette")
                if (pal.size < 768) fail(PsdDecodeError.INVALID_PALETTE, "Indexed palette is too small (${pal.size} bytes)")
                for (i in pixels.indices) {
                    if ((i and PIXEL_CANCEL_MASK) == 0) cancel.check()
                    val index = indexPlane.sample(i)
                    val r = pal[index].toInt() and 0xFF
                    val g = pal[256 + index].toInt() and 0xFF
                    val b = pal[512 + index].toInt() and 0xFF
                    val a = alphaPlane?.sample(i) ?: 255
                    pixels[i] = (a shl 24) or (r shl 16) or (g shl 8) or b
                }
            }
            PsdColorMode.CMYK -> {
                val cPlane = channels[0] ?: fail(PsdDecodeError.MISSING_CHANNEL, "CMYK layer is missing channel 0")
                val mPlane = channels[1] ?: fail(PsdDecodeError.MISSING_CHANNEL, "CMYK layer is missing channel 1")
                val yPlane = channels[2] ?: fail(PsdDecodeError.MISSING_CHANNEL, "CMYK layer is missing channel 2")
                val kPlane = channels[3] ?: fail(PsdDecodeError.MISSING_CHANNEL, "CMYK layer is missing channel 3")
                for (i in pixels.indices) {
                    if ((i and PIXEL_CANCEL_MASK) == 0) cancel.check()
                    val c = cPlane.sample(i) / 255f
                    val m = mPlane.sample(i) / 255f
                    val y = yPlane.sample(i) / 255f
                    val k = kPlane.sample(i) / 255f
                    // In Adobe PSD CMYK, 255 = 0% ink, 0 = 100% ink
                    val r = (c * k * 255f).toInt().coerceIn(0, 255)
                    val g = (m * k * 255f).toInt().coerceIn(0, 255)
                    val b = (y * k * 255f).toInt().coerceIn(0, 255)
                    val a = alphaPlane?.sample(i) ?: 255
                    pixels[i] = (a shl 24) or (r shl 16) or (g shl 8) or b
                }
            }
            PsdColorMode.RGB -> {
                val rPlane = channels[0] ?: fail(PsdDecodeError.MISSING_CHANNEL, "RGB layer is missing channel 0")
                val gPlane = channels[1] ?: fail(PsdDecodeError.MISSING_CHANNEL, "RGB layer is missing channel 1")
                val bPlane = channels[2] ?: fail(PsdDecodeError.MISSING_CHANNEL, "RGB layer is missing channel 2")
                for (i in pixels.indices) {
                    if ((i and PIXEL_CANCEL_MASK) == 0) cancel.check()
                    val r = rPlane.sample(i)
                    val g = gPlane.sample(i)
                    val b = bPlane.sample(i)
                    val a = alphaPlane?.sample(i) ?: 255
                    pixels[i] = (a shl 24) or (r shl 16) or (g shl 8) or b
                }
            }
            else -> fail(PsdDecodeError.UNSUPPORTED_COLOR_MODE, "Unsupported PSD color mode ${colorMode.name}")
        }
        return RawImage(width, height, pixels)
    }

    private fun geometrySpan(high: Int, low: Int): Long = high.toLong() - low.toLong()

    private fun checkedPixelCount(width: Long, height: Long, limits: PsdDecodeLimits, context: String): Long {
        if (width <= 0L || height <= 0L) fail(PsdDecodeError.INVALID_DIMENSIONS, "$context has invalid dimensions ${width}x$height")
        if (width > limits.maxCanvasPixels / height) {
            fail(PsdDecodeError.OVERSIZED_CANVAS, "$context dimensions ${width}x$height exceed pixel limit ${limits.maxCanvasPixels}")
        }
        return width * height
    }

    private fun checkedIntSpan(value: Long, label: String): Int {
        if (value <= 0L || value > Int.MAX_VALUE.toLong()) {
            fail(PsdDecodeError.INVALID_LAYER_BOUNDS, "$label $value exceeds supported range")
        }
        return value.toInt()
    }

    private fun checkedIntRange(value: Long, label: String): Int {
        if (value < 0L || value > Int.MAX_VALUE.toLong() - 8L) {
            fail(PsdDecodeError.ALLOCATION_BUDGET_EXCEEDED, "$label $value exceeds JVM array range")
        }
        return value.toInt()
    }

    private fun checkedMul(a: Long, b: Long, label: String): Long {
        if (a < 0L || b < 0L || (a != 0L && b > Long.MAX_VALUE / a)) {
            fail(PsdDecodeError.ALLOCATION_BUDGET_EXCEEDED, "$label arithmetic overflow (${a}x$b)")
        }
        return a * b
    }

    private fun checkedAdd(a: Long, b: Long, label: String): Long {
        if (a < 0L || b < 0L || a > Long.MAX_VALUE - b) {
            fail(PsdDecodeError.OFFSET_OVERFLOW, "$label arithmetic overflow ($a + $b)")
        }
        return a + b
    }

    private fun checkedAddOffset(base: Long, length: Long, label: String): Long {
        if (base < 0L || length < 0L) {
            fail(PsdDecodeError.INVALID_SECTION_LENGTH, "$label has negative offset/length")
        }
        if (base > Long.MAX_VALUE - length) {
            fail(PsdDecodeError.OFFSET_OVERFLOW, "$label offset $base plus length $length overflows Long")
        }
        return base + length
    }

    private fun checkedWorkingBytes(pixelCount: Long, planeCount: Int, bytesPerSample: Int): Long {
        val bytesPerPixel = planeCount.toLong() * bytesPerSample.toLong() + 4L
        return checkedMul(pixelCount, bytesPerPixel, "Decode working set")
    }

    private fun channelScratchBytes(
        compression: Int,
        rowBytes: Long,
        encodedBytes: Long,
        fileBacked: Boolean
    ): Long = when (compression) {
        1 -> {
            val rowBytesInt = if (rowBytes > Int.MAX_VALUE.toLong()) Int.MAX_VALUE else rowBytes.toInt()
            val maxRow = maxPackBitsRowSize(rowBytesInt).toLong()
            checkedAdd(rowBytes, maxRow, "PackBits row scratch")
        }
        2, 3 -> if (fileBacked) {
            STREAM_CHUNK_BYTES.toLong() + 1L
        } else {
            checkedAdd(encodedBytes, 1L, "ZIP compressed buffer")
        }
        else -> 0L
    }

    private fun ensureByteBudget(estimatedBytes: Long, limits: PsdDecodeLimits, context: String) {
        if (estimatedBytes < 0L || estimatedBytes > limits.maxDecodedBytes) {
            fail(
                PsdDecodeError.ALLOCATION_BUDGET_EXCEEDED,
                "$context requires estimated $estimatedBytes bytes, exceeding decode budget ${limits.maxDecodedBytes}"
            )
        }
    }

    private fun allowedChannelSectionBytes(
        pixelCountLong: Long,
        height: Long,
        bytesPerSample: Int,
        limits: PsdDecodeLimits
    ): Long {
        val rawBytes = checkedMul(pixelCountLong, bytesPerSample.toLong(), "Allowed channel size")
        val dynamic = maxOf(
            1024L,
            checkedAdd(
                checkedMul(rawBytes, 2L, "Allowed channel size"),
                checkedMul(height, 4L, "Allowed channel row table"),
                "Allowed channel size"
            ) + 1024L
        )
        return minOf(limits.maxChannelSectionBytes.toLong(), dynamic)
    }

    private fun allowedCompositeCompressedBytes(
        compressedAvailable: Long,
        inflatedBytes: Long,
        limits: PsdDecodeLimits
    ): Long {
        val dynamic = maxOf(
            1024L * 1024L,
            checkedAdd(
                checkedMul(inflatedBytes, 2L, "Composite compressed bound"),
                64L * 1024L,
                "Composite compressed bound"
            )
        )
        return minOf(compressedAvailable, minOf(limits.maxCompositeSectionBytes.toLong(), dynamic))
    }

    private fun validateChannelLocation(location: PsdChannelLocation, fileLength: Long, layerName: String) {
        if (location.length < 2) {
            fail(PsdDecodeError.INVALID_CHANNEL, "Layer '$layerName' channel ${location.channelId} has invalid length ${location.length}")
        }
        if (location.offset < 0L) {
            fail(PsdDecodeError.INVALID_CHANNEL, "Layer '$layerName' channel ${location.channelId} has negative offset ${location.offset}")
        }
        checkedAddOffset(location.offset, location.length.toLong(), "layer '$layerName' channel ${location.channelId}")
        if (location.offset > fileLength || location.length.toLong() > fileLength - location.offset) {
            fail(
                PsdDecodeError.TRUNCATED_DATA,
                "Layer '$layerName' channel ${location.channelId} range ${location.offset}+${location.length} exceeds file length $fileLength"
            )
        }
    }
}
