package com.designviewer.app.parser

import com.designviewer.app.model.IdmlDocument
import com.designviewer.app.model.IdmlMetadata
import com.designviewer.app.model.IdmlPage
import com.designviewer.app.model.IdmlSpread
import com.designviewer.app.model.IdmlStory
import com.designviewer.app.model.IdmlTextFrame
import org.w3c.dom.Document
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Pure-Kotlin InDesign Markup Language (.idml) parser.
 * Unzips the package in memory and extracts metadata, spreads, pages, stories, and text frames.
 */
object IdmlParser {

    fun parse(file: File): IdmlDocument = parse(file.readBytes())

    fun parse(stream: InputStream): IdmlDocument = parse(stream.readBytes())

    fun parse(bytes: ByteArray): IdmlDocument {
        val entries = unzipInMemory(bytes)
        require(entries.isNotEmpty()) { "Archive is empty or not a valid IDML ZIP package" }

        val designMapDoc = entries["designmap.xml"]?.let(::parseXmlSafe)
        var title: String? = designMapDoc?.documentElement?.getAttribute("Name")?.ifBlank { null }
        var creatorTool: String? = null
        var pageWidth: Double? = null
        var pageHeight: Double? = null
        var prefPageCount: Int? = null

        // Ordered spread and story paths from designmap.xml
        val orderedSpreadPaths = mutableListOf<String>()
        val orderedStoryPaths = mutableListOf<String>()

        designMapDoc?.documentElement?.let { root ->
            val children = root.childNodes
            for (i in 0 until children.length) {
                val el = children.item(i) as? Element ?: continue
                val local = el.localName ?: el.tagName.substringAfter(':')
                val src = el.getAttribute("src").replace('\\', '/')
                if (src.isBlank()) continue
                when (local) {
                    "Spread" -> orderedSpreadPaths.add(src)
                    "Story" -> orderedStoryPaths.add(src)
                }
            }
        }

        // Parse META-INF/metadata.xml for XMP title & creatorTool
        entries["META-INF/metadata.xml"]?.let(::parseXmlSafe)?.let { metaDoc ->
            val titleNodes = metaDoc.getElementsByTagNameNS("*", "title")
            if (titleNodes.length > 0) {
                val li = (titleNodes.item(0) as? Element)?.getElementsByTagNameNS("*", "li")
                val xmpTitle = if (li != null && li.length > 0) {
                    li.item(0)?.textContent?.trim()
                } else {
                    titleNodes.item(0)?.textContent?.trim()
                }
                if (!xmpTitle.isNullOrEmpty()) title = xmpTitle
            }
            val creatorNodes = metaDoc.getElementsByTagNameNS("*", "CreatorTool")
            if (creatorNodes.length > 0) {
                creatorTool = creatorNodes.item(0)?.textContent?.trim()?.ifEmpty { null }
            }
        }

        // Parse Resources/Preferences.xml for page geometry
        entries["Resources/Preferences.xml"]?.let(::parseXmlSafe)?.let { prefDoc ->
            val docPrefNodes = prefDoc.getElementsByTagName("DocumentPreference")
            if (docPrefNodes.length > 0) {
                val el = docPrefNodes.item(0) as? Element
                pageWidth = el?.getAttribute("PageWidth")?.toDoubleOrNull()
                pageHeight = el?.getAttribute("PageHeight")?.toDoubleOrNull()
                prefPageCount = el?.getAttribute("PagesPerDocument")?.toIntOrNull()
            }
        }

        val spreadPaths = if (orderedSpreadPaths.isNotEmpty()) {
            orderedSpreadPaths.filter { entries.containsKey(it) }
        } else {
            entries.keys.filter { it.startsWith("Spreads/") && it.endsWith(".xml") }.sorted()
        }

        val storyPaths = if (orderedStoryPaths.isNotEmpty()) {
            orderedStoryPaths.filter { entries.containsKey(it) }
        } else {
            entries.keys.filter { it.startsWith("Stories/") && it.endsWith(".xml") }.sorted()
        }

        val spreads = spreadPaths.mapIndexedNotNull { idx, path ->
            entries[path]?.let(::parseXmlSafe)?.let { doc -> parseSpread(doc, idx + 1) }
        }

        val stories = storyPaths.mapNotNull { path ->
            entries[path]?.let(::parseXmlSafe)?.let(::parseStory)
        }
        val storyMap = stories.associateBy { it.id }

        val textFrames = mutableListOf<IdmlTextFrame>()
        val referencedStoryIds = HashSet<String>()

        for ((spreadIdx, spread) in spreads.withIndex()) {
            val spreadLabel = "Spread ${spreadIdx + 1}"
            val pageLabel = if (spread.pages.isEmpty()) {
                "—"
            } else {
                val names = spread.pages.joinToString(", ") { it.name }
                if (spread.pages.size == 1) "Page $names" else "Pages $names"
            }

            for (storyId in spread.textFrameStoryIds) {
                referencedStoryIds.add(storyId)
                val story = storyMap[storyId] ?: continue
                if (story.fullText.isBlank()) continue
                textFrames.add(
                    IdmlTextFrame(
                        storyId = storyId,
                        spreadId = spread.id,
                        spreadLabel = spreadLabel,
                        pageLabel = pageLabel,
                        text = story.fullText
                    )
                )
            }
        }

        // Include any non-empty stories not referenced by a spread TextFrame
        for (story in stories) {
            if (story.id !in referencedStoryIds && story.fullText.isNotBlank()) {
                textFrames.add(
                    IdmlTextFrame(
                        storyId = story.id,
                        spreadId = null,
                        spreadLabel = "Unassigned",
                        pageLabel = "—",
                        text = story.fullText
                    )
                )
            }
        }

        val totalPages = spreads.sumOf { it.pages.size }.let { count ->
            if (count > 0) count else (prefPageCount ?: 0)
        }

        val metadata = IdmlMetadata(
            title = title,
            creatorTool = creatorTool,
            pageWidth = pageWidth,
            pageHeight = pageHeight,
            pageCount = totalPages,
            spreadCount = spreads.size,
            storyCount = stories.size
        )

        return IdmlDocument(
            metadata = metadata,
            spreads = spreads,
            stories = stories,
            textFrames = textFrames
        )
    }

    private const val MAX_ZIP_ENTRIES = 1024
    private const val MAX_ZIP_ENTRY_BYTES = 16 * 1024 * 1024
    private const val MAX_ZIP_TOTAL_BYTES = 64L * 1024 * 1024

    private fun unzipInMemory(bytes: ByteArray): Map<String, ByteArray> {
        val map = LinkedHashMap<String, ByteArray>()
        var totalBytes = 0L
        var entryCount = 0
        val buf = ByteArray(16_384)
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                entryCount++
                require(entryCount <= MAX_ZIP_ENTRIES) { "IDML archive exceeds safe decompression limits" }
                if (!entry.isDirectory) {
                    val normalizedName = entry.name.replace('\\', '/').trimStart('/')
                    require(!normalizedName.contains("..")) { "Unsafe IDML zip entry path: $normalizedName" }
                    val out = java.io.ByteArrayOutputStream()
                    while (true) {
                        val n = zis.read(buf)
                        if (n < 0) break
                        if (n == 0) continue
                        totalBytes += n
                        require(out.size() + n <= MAX_ZIP_ENTRY_BYTES && totalBytes <= MAX_ZIP_TOTAL_BYTES) {
                            "IDML archive exceeds safe decompression limits"
                        }
                        out.write(buf, 0, n)
                    }
                    map[normalizedName] = out.toByteArray()
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        return map
    }

    private fun parseXmlSafe(bytes: ByteArray): Document? {
        return try {
            SafeXml.parse(bytes, namespaceAware = true)
        } catch (_: Exception) {
            null
        }
    }

    private fun parseSpread(doc: Document, displayIndex: Int): IdmlSpread? {
        val spreadNodes = doc.getElementsByTagName("Spread")
        if (spreadNodes.length == 0) return null
        val spreadEl = spreadNodes.item(0) as? Element ?: return null
        val spreadId = spreadEl.getAttribute("Self").ifBlank { "spread_$displayIndex" }

        val pages = mutableListOf<IdmlPage>()
        val pageNodes = spreadEl.getElementsByTagName("Page")
        for (i in 0 until pageNodes.length) {
            val pageEl = pageNodes.item(i) as? Element ?: continue
            val pageId = pageEl.getAttribute("Self").ifBlank { "page_${i + 1}" }
            val pageName = pageEl.getAttribute("Name").ifBlank { "${i + 1}" }
            val bounds = pageEl.getAttribute("GeometricBounds").ifBlank { null }
            pages.add(IdmlPage(id = pageId, name = pageName, geometricBounds = bounds))
        }

        val storyIds = mutableListOf<String>()
        val frameNodes = spreadEl.getElementsByTagName("TextFrame")
        for (i in 0 until frameNodes.length) {
            val tfEl = frameNodes.item(i) as? Element ?: continue
            val parentStory = tfEl.getAttribute("ParentStory")
            if (parentStory.isNotBlank()) {
                storyIds.add(parentStory)
            }
        }

        return IdmlSpread(
            id = spreadId,
            name = "Spread $displayIndex",
            pages = pages,
            textFrameStoryIds = storyIds
        )
    }

    private fun parseStory(doc: Document): IdmlStory? {
        val storyNodes = doc.getElementsByTagName("Story")
        if (storyNodes.length == 0) return null
        val storyEl = storyNodes.item(0) as? Element ?: return null
        val storyId = storyEl.getAttribute("Self").ifBlank { return null }

        val paragraphs = mutableListOf<String>()
        val paraNodes = storyEl.getElementsByTagName("ParagraphStyleRange")
        if (paraNodes.length > 0) {
            for (i in 0 until paraNodes.length) {
                val paraEl = paraNodes.item(i) as? Element ?: continue
                val sb = StringBuilder()
                collectStoryText(paraEl, sb)
                val line = sb.toString().trim()
                if (line.isNotEmpty()) {
                    paragraphs.add(line)
                }
            }
        } else {
            val sb = StringBuilder()
            collectStoryText(storyEl, sb)
            val fallback = sb.toString().trim()
            if (fallback.isNotEmpty()) {
                paragraphs.add(fallback)
            }
        }

        return IdmlStory(
            id = storyId,
            paragraphs = paragraphs,
            fullText = paragraphs.joinToString("\n")
        )
    }

    private fun collectStoryText(node: Node, sb: StringBuilder) {
        if (node.nodeType == Node.ELEMENT_NODE) {
            val el = node as Element
            val name = el.localName ?: el.tagName
            when (name) {
                "Content" -> {
                    sb.append(el.textContent ?: "")
                    return
                }
                "Br" -> {
                    sb.append('\n')
                    return
                }
            }
        }
        val children = node.childNodes
        for (i in 0 until children.length) {
            collectStoryText(children.item(i), sb)
        }
    }
}
