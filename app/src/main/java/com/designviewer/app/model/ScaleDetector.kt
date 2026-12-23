package com.designviewer.app.model

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.util.zip.Inflater
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class PdfScaleHints(
    val scaleRatio: Int? = null,
    val barValue: Float? = null,
    val barUnit: MeasureUnit? = null,
    val matchedSnippet: String? = null
)

/**
 * Pure-Kotlin offline Scale & Scale-Bar Detector for architectural, urban-planning, and GIS plans.
 *
 * Combines:
 * 1. Explicit drawing scale ratio detection (`1:500`, `Schaal 1:1.000`, etc.) from layer names,
 *    document metadata, and bounded PDF text streams.
 * 2. Scale-bar numeric label detection (`0  50  100 m`, `0 250 500 m`, `0 1 2 km`) from PDF text.
 * 3. Visual scale-bar computer vision on rendered bitmaps (works across AI, PDF, PSD, INDD, SVG, TIFF):
 *    - Pass 1: Alternating dark/light segmented bars (including GIS subdivided first segment `[½][½][1][1]`).
 *    - Pass 2: Horizontal baseline with evenly spaced vertical tick marks (`|___|___|___|`).
 */
object ScaleDetector {

    val STANDARD_RATIOS = setOf(
        10, 20, 25, 50, 75, 100, 125, 150, 200, 250, 300, 400, 500, 750,
        1000, 1250, 1500, 2000, 2500, 5000, 7500,
        10000, 12500, 15000, 20000, 25000, 50000, 100000, 250000, 500000
    )

    private val KEYWORD_RATIO_REGEX = Regex(
        """(?i)(?:schaal|scale|maatstaf|échelle|echelle|maßstab|massstab)\s*[:=]?\s*1\s*[:/]\s*([0-9]{1,3}(?:[.\s,][0-9]{3})+|[0-9]{2,6})"""
    )
    private val BARE_RATIO_REGEX = Regex(
        """(?<![0-9:])1\s*[:]\s*([0-9]{1,3}(?:[.\s,][0-9]{3})+|[0-9]{2,6})(?![0-9:])"""
    )
    private val SCALE_BAR_SEQ_REGEX = Regex(
        """(?i)\b0\s+(?:[0-9]+(?:[.,][0-9]+)?\s+){0,4}([0-9]+(?:[.,][0-9]+)?)\s*(km|m|cm|mm)\b"""
    )

    fun extractScaleRatioFromTexts(texts: Iterable<String>): Int? {
        var bestStandard: Int? = null
        var bestKeyword: Int? = null

        for (raw in texts) {
            if (raw.isBlank()) continue

            // Priority 1: Explicit keyword ("Schaal 1:500", "Scale 1:1.000")
            for (m in KEYWORD_RATIO_REGEX.findAll(raw)) {
                val denom = parseScaleNumber(m.groupValues[1]) ?: continue
                if (denom in 5..1_000_000) {
                    if (denom in STANDARD_RATIOS) return denom
                    if (bestKeyword == null) bestKeyword = denom
                }
            }

            // Priority 2: Bare `1:N` matching a known cartographic/architectural ratio
            for (m in BARE_RATIO_REGEX.findAll(raw)) {
                val denom = parseScaleNumber(m.groupValues[1]) ?: continue
                if (denom in STANDARD_RATIOS) {
                    if (bestStandard == null) bestStandard = denom
                }
            }
        }
        return bestKeyword ?: bestStandard
    }

    fun extractScaleBarValueFromTexts(texts: Iterable<String>): Pair<Float, MeasureUnit>? {
        for (raw in texts) {
            if (raw.isBlank()) continue
            val m = SCALE_BAR_SEQ_REGEX.find(raw) ?: continue
            val value = m.groupValues[1].replace(',', '.').toFloatOrNull() ?: continue
            if (value <= 0f) continue
            val unitRaw = m.groupValues[2].lowercase()
            return when (unitRaw) {
                "km" -> (value * 1000f) to MeasureUnit.M
                "m" -> value to MeasureUnit.M
                "cm" -> value to MeasureUnit.CM
                "mm" -> value to MeasureUnit.MM
                else -> null
            }
        }
        return null
    }

    private fun parseScaleNumber(token: String): Int? {
        val cleaned = token.replace(".", "").replace(",", "").replace(" ", "").trim()
        return cleaned.toIntOrNull()
    }

    /**
     * Bounded, memory-safe PDF scan for scale ratio and scale bar text hints.
     * Never loads huge PDFs fully into RAM (caps scan to at most 4 MB of raw bytes and 60 text streams).
     */
    fun scanPdfForScaleHints(
        pdfFile: File?,
        pdfBytes: ByteArray,
        layerNames: List<String>,
        title: String?
    ): PdfScaleHints {
        val candidates = ArrayList<String>(layerNames.size + 64)
        title?.let { candidates.add(it) }
        candidates.addAll(layerNames)

        // Quick check on layer names & title first
        val quickRatio = extractScaleRatioFromTexts(candidates)

        val extractedStrings = ArrayList<String>(64)
        val rawChunk = readBoundedPdfBytes(pdfFile, pdfBytes, maxBytes = 3 * 1024 * 1024)
        if (rawChunk.isNotEmpty()) {
            // 1. Scan uncompressed text / XMP snippets directly
            val latinText = String(rawChunk, Charsets.ISO_8859_1)
            extractPdfTextOperators(latinText, extractedStrings)
            // Also check plain ASCII segments around "Schaal" / "Scale" / "1:"
            extractPlainScaleSnippets(latinText, extractedStrings)

            // 2. Inflate up to 48 bounded FlateDecode streams to inspect compressed page text
            extractCompressedPdfTextStreams(rawChunk, extractedStrings, maxStreams = 48)
        }

        val allTexts = candidates + extractedStrings
        val ratio = quickRatio ?: extractScaleRatioFromTexts(allTexts)
        val barVal = extractScaleBarValueFromTexts(allTexts)
        val snippet = extractedStrings.firstOrNull {
            KEYWORD_RATIO_REGEX.containsMatchIn(it) || SCALE_BAR_SEQ_REGEX.containsMatchIn(it)
        }

        return PdfScaleHints(
            scaleRatio = ratio,
            barValue = barVal?.first,
            barUnit = barVal?.second,
            matchedSnippet = snippet
        )
    }

    private fun readBoundedPdfBytes(pdfFile: File?, pdfBytes: ByteArray, maxBytes: Int): ByteArray {
        if (pdfBytes.isNotEmpty()) {
            return if (pdfBytes.size <= maxBytes) pdfBytes else pdfBytes.copyOf(maxBytes)
        }
        val f = pdfFile ?: return ByteArray(0)
        if (!f.exists() || !f.isFile) return ByteArray(0)
        return runCatching {
            RandomAccessFile(f, "r").use { raf ->
                val len = raf.length()
                if (len <= maxBytes) {
                    val buf = ByteArray(len.toInt())
                    raf.readFully(buf)
                    buf
                } else {
                    // Read head + tail (XMP, info dict, recent incremental objects & page streams)
                    val half = maxBytes / 2
                    val buf = ByteArray(half * 2)
                    raf.seek(0L)
                    raf.readFully(buf, 0, half)
                    raf.seek(len - half)
                    raf.readFully(buf, half, half)
                    buf
                }
            }
        }.getOrDefault(ByteArray(0))
    }

    private fun extractPlainScaleSnippets(latin: String, out: MutableList<String>) {
        var idx = 0
        var count = 0
        while (count < 40) {
            val found = latin.indexOf("1:", idx)
            if (found < 0) break
            val start = (found - 24).coerceAtLeast(0)
            val end = (found + 20).coerceAtMost(latin.length)
            val sub = latin.substring(start, end)
            if (sub.all { it.code in 9..126 }) {
                out.add(sub)
                count++
            }
            idx = found + 2
        }
    }

    private fun extractPdfTextOperators(content: String, out: MutableList<String>) {
        // Extract literal text inside (...) Tj or [...] TJ sequences
        val sb = StringBuilder()
        var i = 0
        val n = content.length
        while (i < n && out.size < 256) {
            if (content[i] == '(') {
                sb.setLength(0)
                i++
                var depth = 1
                while (i < n && depth > 0 && sb.length < 160) {
                    val c = content[i]
                    if (c == '\\' && i + 1 < n) {
                        val next = content[i + 1]
                        when (next) {
                            'n', 'r', 't' -> sb.append(' ')
                            '(', ')', '\\' -> sb.append(next)
                            else -> sb.append(next)
                        }
                        i += 2
                        continue
                    }
                    when (c) {
                        '(' -> depth++
                        ')' -> depth--
                        else -> if (c.code in 32..126) sb.append(c)
                    }
                    i++
                }
                if (sb.length >= 2) {
                    val text = sb.toString().trim()
                    if (text.any { it.isDigit() }) {
                        out.add(text)
                    }
                }
            } else {
                i++
            }
        }
        // Also join adjacent small numeric tokens (e.g. "(0) Tj (50) Tj (100) Tj (m) Tj")
        if (out.size >= 2) {
            val joined = out.takeLast(min(60, out.size)).joinToString(" ")
            out.add(joined)
        }
    }

    private fun extractCompressedPdfTextStreams(
        raw: ByteArray,
        out: MutableList<String>,
        maxStreams: Int
    ) {
        val streamMarker = "stream".toByteArray(Charsets.ISO_8859_1)
        val endStreamMarker = "endstream".toByteArray(Charsets.ISO_8859_1)
        var pos = 0
        var inflatedCount = 0

        while (pos < raw.size - 16 && inflatedCount < maxStreams) {
            val sIdx = indexOfBytes(raw, streamMarker, pos)
            if (sIdx < 0) break
            // Verify dictionary header nearby mentions FlateDecode and NOT Image
            val headerStart = (sIdx - 220).coerceAtLeast(0)
            val header = String(raw, headerStart, sIdx - headerStart, Charsets.ISO_8859_1)
            var dataStart = sIdx + streamMarker.size
            if (dataStart < raw.size && raw[dataStart] == '\r'.code.toByte()) dataStart++
            if (dataStart < raw.size && raw[dataStart] == '\n'.code.toByte()) dataStart++

            val eIdx = indexOfBytes(raw, endStreamMarker, dataStart)
            if (eIdx < 0) break
            val compLen = eIdx - dataStart
            pos = eIdx + endStreamMarker.size

            if (!header.contains("FlateDecode")) continue
            if (header.contains("/Image") || header.contains("/Subtype/Image") || header.contains("/Subtype /Image")) continue
            if (compLen !in 16..262_144) continue

            val inflated = inflateBounded(raw, dataStart, compLen, maxOutBytes = 128 * 1024) ?: continue
            inflatedCount++
            val text = String(inflated, Charsets.ISO_8859_1)
            if (text.contains("Tj") || text.contains("TJ") || text.contains("1:")) {
                extractPdfTextOperators(text, out)
            }
        }
    }

    private fun inflateBounded(src: ByteArray, offset: Int, length: Int, maxOutBytes: Int): ByteArray? {
        val inflater = Inflater()
        return try {
            inflater.setInput(src, offset, length)
            val out = ByteArrayOutputStream(min(length * 2, 16384))
            val buf = ByteArray(4096)
            var total = 0
            while (!inflater.finished() && total < maxOutBytes) {
                val n = inflater.inflate(buf)
                if (n <= 0) {
                    if (inflater.needsInput() || inflater.needsDictionary()) break
                } else {
                    out.write(buf, 0, n)
                    total += n
                }
            }
            if (total == 0) null else out.toByteArray()
        } catch (_: Exception) {
            null
        } finally {
            inflater.end()
        }
    }

    private fun indexOfBytes(haystack: ByteArray, needle: ByteArray, start: Int): Int {
        val limit = haystack.size - needle.size
        var i = start
        while (i <= limit) {
            var j = 0
            while (j < needle.size && haystack[i + j] == needle[j]) j++
            if (j == needle.size) return i
            i++
        }
        return -1
    }

    // =========================================================================
    // Visual Scale-Bar Detector (works on ANY rendered map/plan bitmap)
    // =========================================================================

    private data class Run(val startX: Int, val endX: Int, val isDark: Boolean) {
        val width: Int get() = endX - startX
    }

    private data class CandidateBar(
        val leftX: Int,
        val rightX: Int,
        val topY: Int,
        val bottomY: Int,
        val segments: Int,
        val score: Float,
        val kind: String
    )

    /**
     * Detects a drawn scale bar on an ARGB pixel buffer (ideally downscaled to width ~800..1400 px).
     * Runs Pass 1 (alternating black/white segmented bars) and falls back to Pass 2 (ticked baseline bars).
     */
    fun detectVisualScaleBar(
        argbPixels: IntArray,
        width: Int,
        height: Int
    ): DetectedScaleBar? {
        if (width < 120 || height < 80 || argbPixels.size < width * height) return null

        val luma = ByteArray(width * height)
        for (i in 0 until width * height) {
            val c = argbPixels[i]
            val r = (c ushr 16) and 0xFF
            val g = (c ushr 8) and 0xFF
            val b = c and 0xFF
            val y = (77 * r + 150 * g + 29 * b) ushr 8
            luma[i] = y.toByte()
        }

        val altCandidate = detectAlternatingBar(luma, width, height)
        val tickCandidate = detectTickedBar(luma, width, height)
        val steppedCandidate = detectSteppedTwoSegmentBar(luma, width, height)
        val winner = listOfNotNull(altCandidate, tickCandidate, steppedCandidate)
            .maxByOrNull { it.score }
            ?: return null

        return candidateToDetected(winner, width, height)
    }

    private fun candidateToDetected(c: CandidateBar, width: Int, height: Int): DetectedScaleBar {
        val midY = ((c.topY + c.bottomY) * 0.5f) / height.toFloat()
        return DetectedScaleBar(
            startNorm = (c.leftX.toFloat() / width.toFloat()).coerceIn(0f, 1f) to midY.coerceIn(0f, 1f),
            endNorm = (c.rightX.toFloat() / width.toFloat()).coerceIn(0f, 1f) to midY.coerceIn(0f, 1f),
            topNorm = (c.topY.toFloat() / height.toFloat()).coerceIn(0f, 1f),
            bottomNorm = (c.bottomY.toFloat() / height.toFloat()).coerceIn(0f, 1f),
            segmentCount = c.segments,
            confidence = c.confidenceClamped(),
            kind = c.kind
        )
    }

    private fun CandidateBar.confidenceClamped(): Float = score.coerceIn(0f, 1f)

    /**
     * Pass 1: Detects alternating dark/light rectangular segmented scale bars (e.g. `[■][□][■][□]` or `[½][½][1][1]`).
     */
    private fun detectAlternatingBar(luma: ByteArray, w: Int, h: Int): CandidateBar? {
        val minBarW = max(48, (w * 0.045f).toInt())
        val maxBarW = (w * 0.42f).toInt()
        val minSegW = max(5, (w * 0.006f).toInt())
        val maxSegW = (w * 0.12f).toInt()
        val minBarH = max(3, (h * 0.004f).toInt())
        val maxBarH = max(24, (h * 0.032f).toInt())

        val candidates = ArrayList<CandidateBar>()
        val rowStep = max(2, minBarH / 2)

        var y = 4
        while (y < h - 4) {
            val rowOff = y * w
            // Build binary dark/light runs using high-contrast thresholds (dark < 95, light > 165)
            val runs = ArrayList<Run>(32)
            var x = 0
            while (x < w) {
                val v = luma[rowOff + x].toInt() and 0xFF
                val state = when {
                    v < 96 -> -1 // dark
                    v > 164 -> 1 // light
                    else -> 0    // mid-gray / colored map fill
                }
                if (state == 0) {
                    x++
                    continue
                }
                val start = x
                x++
                while (x < w) {
                    val nv = luma[rowOff + x].toInt() and 0xFF
                    val ns = when {
                        nv < 106 -> -1
                        nv > 154 -> 1
                        else -> 0
                    }
                    if (ns != state) break
                    x++
                }
                val len = x - start
                // Exclude runs touching canvas edges (background margin)
                if (start > 0 && x < w && len in minSegW..maxSegW) {
                    runs.add(Run(start, x, state == -1))
                }
            }

            // Look for contiguous alternating runs of regular segment widths
            var i = 0
            while (i < runs.size - 1) {
                val seq = ArrayList<Run>(10)
                seq.add(runs[i])
                var j = i + 1
                while (j < runs.size && seq.size < 12) {
                    val prev = seq.last()
                    val cur = runs[j]
                    // Must alternate dark/light and touch within 3px (allowing a thin 1-2px dividing stroke)
                    if (cur.isDark == prev.isDark) break
                    if (cur.startX - prev.endX > 3) break
                    seq.add(cur)
                    j++
                }

                if (seq.size >= 3) {
                    // Check full sequence or best sub-window (3..10 segments)
                    val bestSlice = findBestRegularSegmentSlice(seq, minBarW, maxBarW)
                    if (bestSlice != null) {
                        val (leftX, rightX, segCount, regularity) = bestSlice
                        // Measure vertical consistency around row `y`
                        val band = measureVerticalBandConsistency(luma, w, h, y, leftX, rightX, maxBarH)
                        if (band != null) {
                            val (topY, bottomY, consistency) = band
                            val barH = bottomY - topY + 1
                            val barW = rightX - leftX
                            val aspect = barW.toFloat() / barH.toFloat()
                            if (barH in minBarH..maxBarH && aspect >= 4.0f && consistency >= 0.78f) {
                                // Check that interior contrast between dark & light segments is crisp
                                val regionBoost = cornerMarginBoost(leftX, rightX, topY, bottomY, w, h)
                                val segBonus = min(0.15f, (segCount - 2) * 0.035f)
                                val score = (0.45f * regularity + 0.30f * consistency + 0.15f * regionBoost + segBonus)
                                candidates.add(
                                    CandidateBar(
                                        leftX = leftX,
                                        rightX = rightX,
                                        topY = topY,
                                        bottomY = bottomY,
                                        segments = segCount,
                                        score = score,
                                        kind = "alternating"
                                    )
                                )
                            }
                        }
                    }
                    i = j
                } else {
                    i++
                }
            }
            y += rowStep
        }

        return candidates.maxByOrNull { it.score }
    }

    private data class SliceMatch(val leftX: Int, val rightX: Int, val count: Int, val regularity: Float)

    private fun findBestRegularSegmentSlice(
        seq: List<Run>,
        minBarW: Int,
        maxBarW: Int
    ): SliceMatch? {
        var best: SliceMatch? = null
        for (start in seq.indices) {
            for (end in (start + 2) until seq.size) {
                val sub = seq.subList(start, end + 1)
                val barW = sub.last().endX - sub.first().startX
                if (barW !in minBarW..maxBarW) continue

                val widths = sub.map { it.width.toFloat() }
                // Use max of interior segments (or overall max) so a 1-2px outer border doesn't skew baseUnit
                val baseUnit = widths.max()
                if (baseUnit <= 0f) continue

                // Every segment must be ~1x, ~0.5x, or ~0.25x of the major segment width (supports GIS subdivided 1st block!)
                var totalErr = 0f
                var valid = true
                for ((idx, sw) in widths.withIndex()) {
                    // Allow up to 2px stroke thickness tolerance on outer boundary segments
                    val isEdge = idx == 0 || idx == widths.lastIndex
                    val adjSw = if (isEdge && abs(sw - baseUnit) <= 2.5f) baseUnit else sw
                    val ratio = adjSw / baseUnit
                    val err = when {
                        abs(ratio - 1f) <= 0.22f -> abs(ratio - 1f)
                        idx <= 3 && abs(ratio - 0.5f) <= 0.14f -> abs(ratio - 0.5f) * 1.1f
                        idx <= 3 && abs(ratio - 0.25f) <= 0.09f -> abs(ratio - 0.25f) * 1.2f
                        else -> {
                            valid = false
                            1f
                        }
                    }
                    if (!valid) break
                    totalErr += err
                }
                if (!valid) continue

                val avgErr = totalErr / widths.size
                val regularity = (1f - avgErr * 3f).coerceIn(0f, 1f)
                val match = SliceMatch(sub.first().startX, sub.last().endX, sub.size, regularity)
                // Strongly prefer full-length valid bars over truncated sub-slices
                val matchScore = match.regularity + match.count * 0.14f
                val bestScore = best?.let { it.regularity + it.count * 0.14f } ?: Float.NEGATIVE_INFINITY
                if (matchScore > bestScore) {
                    best = match
                }
            }
        }
        return best
    }

    private data class BandBounds(val topY: Int, val bottomY: Int, val consistency: Float)

    private fun measureVerticalBandConsistency(
        luma: ByteArray,
        w: Int,
        h: Int,
        seedY: Int,
        leftX: Int,
        rightX: Int,
        maxBarH: Int
    ): BandBounds? {
        val barW = rightX - leftX
        if (barW < 20) return null
        val sampleStep = max(1, barW / 48)

        fun rowMatchesSeed(y: Int): Float {
            if (y !in 0 until h) return 0f
            val seedOff = seedY * w
            val curOff = y * w
            var match = 0
            var total = 0
            var x = leftX
            while (x < rightX) {
                val sv = luma[seedOff + x].toInt() and 0xFF
                val cv = luma[curOff + x].toInt() and 0xFF
                if (abs(sv - cv) <= 38) match++
                total++
                x += sampleStep
            }
            return if (total == 0) 0f else match.toFloat() / total.toFloat()
        }

        var topY = seedY
        var sumScore = 1f
        var rows = 1
        while (topY > 1 && (seedY - topY) < maxBarH) {
            val s = rowMatchesSeed(topY - 1)
            if (s < 0.78f) break
            topY--
            sumScore += s
            rows++
        }

        var bottomY = seedY
        while (bottomY < h - 2 && (bottomY - seedY) < maxBarH) {
            val s = rowMatchesSeed(bottomY + 1)
            if (s < 0.78f) break
            bottomY++
            sumScore += s
            rows++
        }

        val bandH = bottomY - topY + 1
        if (bandH > maxBarH) return null

        // Verify the row clearly ends vertically (different above topY-2 and below bottomY+2)
        val aboveSim = rowMatchesSeed((topY - 3).coerceAtLeast(0))
        val belowSim = rowMatchesSeed((bottomY + 3).coerceAtMost(h - 1))
        if (aboveSim > 0.88f && belowSim > 0.88f) return null

        return BandBounds(topY, bottomY, sumScore / rows.toFloat())
    }

    /**
     * Pass 2: Detects a crisp horizontal baseline with 3..11 evenly spaced vertical tick marks.
     */
    private fun detectTickedBar(luma: ByteArray, w: Int, h: Int): CandidateBar? {
        val minLineW = max(56, (w * 0.055f).toInt())
        val maxLineW = (w * 0.38f).toInt()
        val tickCheckH = max(5, (h * 0.008f).toInt())

        var best: CandidateBar? = null
        // Scan bottom 34% and top 22% of the canvas where ticked scale bars live
        val yRanges = listOf(
            ((h * 0.66f).toInt()..(h - tickCheckH - 4)),
            ((tickCheckH + 4)..(h * 0.22f).toInt())
        )

        for (range in yRanges) {
            for (y in range) {
                val off = y * w
                var x = 4
                while (x < w - 4) {
                    if ((luma[off + x].toInt() and 0xFF) >= 92) {
                        x++
                        continue
                    }
                    val startX = x
                    while (x < w - 4 && (luma[off + x].toInt() and 0xFF) < 100) x++
                    val len = x - startX
                    if (len !in minLineW..maxLineW) continue

                    // Ensure it is a thin line (not a solid dark rectangle)
                    val aboveDark = countDark(luma, w, (y - 3).coerceAtLeast(0), startX, x)
                    val belowDark = countDark(luma, w, (y + 3).coerceAtMost(h - 1), startX, x)
                    if (aboveDark > len * 0.38f || belowDark > len * 0.38f) continue

                    // Find vertical ticks rising above or dropping below the baseline
                    val ticksAbove = findTicksOnRow(luma, w, h, y, startX, x, tickCheckH, upward = true)
                    val ticksBelow = findTicksOnRow(luma, w, h, y, startX, x, tickCheckH, upward = false)
                    val ticks = if (ticksAbove.size >= ticksBelow.size) ticksAbove else ticksBelow
                    val upward = ticksAbove.size >= ticksBelow.size

                    if (ticks.size in 3..11) {
                        val reg = tickSpacingRegularity(ticks, startX, x - 1)
                        if (reg >= 0.78f) {
                            val boost = cornerMarginBoost(startX, x, y - tickCheckH, y + tickCheckH, w, h)
                            val score = 0.50f * reg + 0.25f * boost + min(0.15f, ticks.size * 0.025f)
                            val cand = CandidateBar(
                                leftX = ticks.first(),
                                rightX = ticks.last(),
                                topY = if (upward) (y - tickCheckH).coerceAtLeast(0) else y,
                                bottomY = if (upward) y else (y + tickCheckH).coerceAtMost(h - 1),
                                segments = ticks.size - 1,
                                score = score,
                                kind = "ticked"
                            )
                            if (best == null || cand.score > best.score) best = cand
                        }
                    }
                }
            }
        }
        return best
    }

    /**
     * Pass 3: Detects isolated 2-segment stepped architectural scale bars in top/bottom margins:
     * a solid dark bar adjacent to a matching-length thin horizontal baseline (e.g. `0 — 5 ■■ 10`
     * or reversed `0 ■■ 5 — 10`).
     */
    private fun detectSteppedTwoSegmentBar(luma: ByteArray, w: Int, h: Int): CandidateBar? {
        val minSegW = max(18, (w * 0.015f).toInt())
        val maxSegW = (w * 0.18f).toInt()
        val maxBarH = max(18, (h * 0.025f).toInt())
        val yRanges = listOf(
            ((h * 0.72f).toInt()..(h - 4)),
            (4..(h * 0.22f).toInt())
        )

        var best: CandidateBar? = null

        fun rowDarkRatio(y: Int, x0: Int, x1: Int, threshold: Int): Float {
            if (y !in 0 until h || x1 <= x0) return 0f
            val off = y * w
            var dark = 0
            for (x in x0 until x1) {
                if ((luma[off + x].toInt() and 0xFF) < threshold) dark++
            }
            return dark.toFloat() / (x1 - x0).toFloat()
        }

        fun rowAvgLuma(y: Int, x0: Int, x1: Int): Float {
            if (y !in 0 until h || x1 <= x0) return 255f
            val off = y * w
            var sum = 0L
            for (x in x0 until x1) {
                sum += luma[off + x].toInt() and 0xFF
            }
            return sum.toFloat() / (x1 - x0).toFloat()
        }

        fun measureThinLineWidth(
            startX: Int,
            dir: Int,
            bandTop: Int,
            bandBottom: Int,
            maxSearchW: Int
        ): Pair<Int, Int>? {
            // Find the best horizontal row near the block's top or bottom edge that carries the thin baseline
            val candidateRows = listOf(bandBottom, bandBottom + 1, bandBottom + 2, bandBottom - 1, bandTop, bandTop - 1, bandTop - 2, bandTop + 1)
                .filter { it in 2 until (h - 2) }
                .distinct()

            var bestLen = 0
            var bestRow = -1
            for (ry in candidateRows) {
                val off = ry * w
                var x = startX
                var len = 0
                var misses = 0
                while (len < maxSearchW && x in 2 until (w - 2)) {
                    val v = luma[off + x].toInt() and 0xFF
                    if (v < 185) {
                        len++
                        misses = 0
                    } else if (len > 0 && misses < 1) {
                        misses++
                        len++
                    } else {
                        break
                    }
                    x += dir
                }
                if (misses > 0) len -= misses
                if (len > bestLen) {
                    bestLen = len
                    bestRow = ry
                }
            }
            if (bestLen < minSegW || bestRow < 0) return null
            // Confirm the thin baseline is vertically isolated (not a thick solid fill or hatching)
            val adjX0 = if (dir > 0) startX else (startX - bestLen + 1).coerceAtLeast(0)
            val adjX1 = if (dir > 0) (startX + bestLen).coerceAtMost(w) else (startX + 1).coerceAtMost(w)
            val aboveDark = rowDarkRatio((bestRow - 3).coerceAtLeast(0), adjX0, adjX1, 160)
            val belowDark = rowDarkRatio((bestRow + 3).coerceAtMost(h - 1), adjX0, adjX1, 160)
            if (aboveDark > 0.20f || belowDark > 0.20f) return null
            return bestLen to bestRow
        }

        for (range in yRanges) {
            for (y in range) {
                val off = y * w
                var x = 4
                while (x < w - 4) {
                    if ((luma[off + x].toInt() and 0xFF) >= 105) {
                        x++
                        continue
                    }
                    val blockLeft = x
                    while (x < w - 4 && (luma[off + x].toInt() and 0xFF) < 105) x++
                    val blockRight = x
                    val segW = blockRight - blockLeft
                    if (segW !in minSegW..maxSegW) continue

                    // Expand vertically while the solid block remains dense
                    var topY = y
                    while (topY > 2 && (y - topY) < maxBarH && rowDarkRatio(topY - 1, blockLeft, blockRight, 130) >= 0.85f) {
                        topY--
                    }
                    var bottomY = y
                    while (bottomY < h - 3 && (bottomY - y) < maxBarH && rowDarkRatio(bottomY + 1, blockLeft, blockRight, 130) >= 0.85f) {
                        bottomY++
                    }
                    val barH = bottomY - topY + 1
                    if (barH !in 2..maxBarH) continue

                    // Require clean light margin immediately above and below the solid block
                    val aboveAvg = rowAvgLuma((topY - 2).coerceAtLeast(0), blockLeft, blockRight)
                    val belowAvg = rowAvgLuma((bottomY + 2).coerceAtMost(h - 1), blockLeft, blockRight)
                    if (aboveAvg < 215f || belowAvg < 215f) continue

                    val maxAdjW = (segW * 1.4f).toInt().coerceAtLeast(minSegW + 4)
                    val leftLine = measureThinLineWidth(blockLeft - 1, -1, topY, bottomY, maxAdjW)
                    val rightLine = measureThinLineWidth(blockRight, 1, topY, bottomY, maxAdjW)

                    val pair = when {
                        leftLine != null && (rightLine == null || abs(leftLine.first - segW) <= abs(rightLine.first - segW)) ->
                            Triple(blockLeft - leftLine.first, blockRight, leftLine)
                        rightLine != null ->
                            Triple(blockLeft, blockRight + rightLine.first, rightLine)
                        else -> null
                    } ?: continue

                    val (fullLeft, fullRight, lineInfo) = pair
                    val lineW = lineInfo.first
                    val lineRow = lineInfo.second
                    val ratio = lineW.toFloat() / segW.toFloat()
                    if (ratio !in 0.72f..1.35f) continue

                    // Reject geometry attached to walls/lines at either outer end
                    val outerTop = min(topY, lineRow)
                    val outerBottom = max(bottomY, lineRow)
                    val leftPadX0 = (fullLeft - 8).coerceAtLeast(0)
                    val leftPadX1 = (fullLeft - 3).coerceAtLeast(leftPadX0)
                    val rightPadX0 = (fullRight + 3).coerceAtMost(w)
                    val rightPadX1 = (fullRight + 8).coerceAtMost(w)
                    var outerClear = true
                    for (cy in outerTop..outerBottom) {
                        if (leftPadX1 > leftPadX0 && rowAvgLuma(cy, leftPadX0, leftPadX1) < 200f) outerClear = false
                        if (rightPadX1 > rightPadX0 && rowAvgLuma(cy, rightPadX0, rightPadX1) < 200f) outerClear = false
                    }
                    if (!outerClear) continue

                    val symmetry = (1f - abs(lineW - segW).toFloat() / max(lineW, segW).toFloat()).coerceIn(0f, 1f)
                    val boost = cornerMarginBoost(fullLeft, fullRight, outerTop, outerBottom, w, h)
                    val score = 0.55f * symmetry + 0.30f * boost + 0.12f
                    if (score < 0.58f) continue
                    val cand = CandidateBar(
                        leftX = fullLeft.coerceIn(0, w - 1),
                        rightX = fullRight.coerceIn(0, w - 1),
                        topY = outerTop.coerceIn(0, h - 1),
                        bottomY = outerBottom.coerceIn(0, h - 1),
                        segments = 2,
                        score = score,
                        kind = "stepped"
                    )
                    if (best == null || cand.score > best.score) best = cand
                }
            }
        }
        return best
    }

    private fun countDark(luma: ByteArray, w: Int, y: Int, x0: Int, x1: Int): Int {
        val off = y * w
        var c = 0
        for (x in x0 until x1) {
            if ((luma[off + x].toInt() and 0xFF) < 100) c++
        }
        return c
    }

    private fun findTicksOnRow(
        luma: ByteArray,
        w: Int,
        h: Int,
        baseY: Int,
        startX: Int,
        endX: Int,
        tickH: Int,
        upward: Boolean
    ): List<Int> {
        val rawTicks = ArrayList<Int>()
        for (x in startX until endX) {
            var darkCount = 0
            for (dy in 1..tickH) {
                val ty = if (upward) baseY - dy else baseY + dy
                if (ty !in 0 until h) break
                if ((luma[ty * w + x].toInt() and 0xFF) < 110) darkCount++
            }
            if (darkCount >= max(3, (tickH * 0.7f).toInt())) {
                rawTicks.add(x)
            }
        }
        // Merge adjacent pixel columns into tick centers
        val merged = ArrayList<Int>()
        var i = 0
        while (i < rawTicks.size) {
            val s = rawTicks[i]
            var e = s
            while (i + 1 < rawTicks.size && rawTicks[i + 1] - e <= 2) {
                i++
                e = rawTicks[i]
            }
            if (e - s <= 4) {
                merged.add((s + e) / 2)
            }
            i++
        }
        return merged
    }

    private fun tickSpacingRegularity(ticks: List<Int>, lineStart: Int, lineEnd: Int): Float {
        if (ticks.size < 3) return 0f
        // First and last ticks should be near the ends of the baseline
        if (abs(ticks.first() - lineStart) > 6 || abs(ticks.last() - lineEnd) > 6) return 0f
        val gaps = (0 until ticks.size - 1).map { (ticks[it + 1] - ticks[it]).toFloat() }
        val maxGap = gaps.maxOrNull() ?: return 0f
        if (maxGap < 8f) return 0f
        var totalErr = 0f
        for ((idx, g) in gaps.withIndex()) {
            val r = g / maxGap
            val err = when {
                abs(r - 1f) <= 0.16f -> abs(r - 1f)
                idx <= 2 && abs(r - 0.5f) <= 0.12f -> abs(r - 0.5f)
                else -> return 0f
            }
            totalErr += err
        }
        return (1f - (totalErr / gaps.size) * 4f).coerceIn(0f, 1f)
    }

    private fun cornerMarginBoost(leftX: Int, rightX: Int, topY: Int, bottomY: Int, w: Int, h: Int): Float {
        val cy = ((topY + bottomY) * 0.5f) / h.toFloat()
        val cx = ((leftX + rightX) * 0.5f) / w.toFloat()
        val inBottom = cy >= 0.72f
        val inTop = cy <= 0.22f
        val inCornerX = cx <= 0.35f || cx >= 0.65f
        return when {
            inBottom && inCornerX -> 1.0f
            inBottom -> 0.85f
            inTop && inCornerX -> 0.75f
            else -> 0.4f
        }
    }
}
