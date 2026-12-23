package com.designviewer.app.model

import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

data class InspectorMetric(
    val label: String,
    val value: String,
    val accent: Boolean = false
)

data class InspectorEntry(
    val key: String,
    val value: String
)

data class InspectorBreakdownRow(
    val label: String,
    val secondary: String,
    val fraction: Float,
    val colorArgb: Int?
)

data class InspectorSection(
    val id: String,
    val title: String,
    val summaryBadge: String,
    val defaultExpanded: Boolean = false,
    val entries: List<InspectorEntry> = emptyList(),
    val breakdown: List<InspectorBreakdownRow> = emptyList(),
    val chips: List<String> = emptyList()
)

data class FileInspectorReport(
    val fileName: String,
    val formatBadge: String,
    val subtitle: String,
    val kpis: List<InspectorMetric>,
    val sections: List<InspectorSection>,
    val plainTextExport: String
)

data class ProjectContextSnapshot(
    val document: LoadedDesignDocument,
    val fileSizeBytes: Long,
    val language: AppLanguage,
    val currentPageIndex: Int = 0,
    val totalPages: Int = 1,
    val visible3dPartIds: Set<Int> = emptySet(),
    val is3dSoloActive: Boolean = false,
    val saved3dViewpointsCount: Int = 0,
    val aiVisibleLayerIds: Set<Int> = emptySet(),
    val aiTotalLayers: Int = 0,
    val psdVisibleLayerIds: Set<Int> = emptySet(),
    val psdDimmedLayerIds: Set<Int> = emptySet(),
    val psdTotalLayers: Int = 0,
    val calibration: ScaleCalibration? = null,
    val currentPageWidthPt: Float? = null,
    val canvasAspectRatio: Float = 1f,
    val annotationsCount: Int = 0,
    val reviewBundle: DocumentReviewBundle = DocumentReviewBundle(""),
    val versionSnapshotsCount: Int = 0,
    val activeCrsCode: String = "WGS84",
    val hasGeoLayer: Boolean = false
)

/**
 * Pure-Kotlin architectural & design file intelligence builder.
 * Generates minimized-by-default yet richly detailed structured reports for every supported
 * file format and concise LLM prompt context strings.
 */
object ProjectIntelligenceBuilder {

    fun formatBytes(bytes: Long): String = when {
        bytes <= 0L -> "—"
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
        else -> String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
    }

    fun categoryLabel(cat: Arch3DCategory, lang: AppLanguage): String = when (lang) {
        AppLanguage.NL -> when (cat) {
            Arch3DCategory.WALLS -> "Wanden"
            Arch3DCategory.SLABS_FLOORS -> "Vloeren & Plafonds"
            Arch3DCategory.ROOFS -> "Daken"
            Arch3DCategory.WINDOWS_GLASS -> "Ramen & Glas"
            Arch3DCategory.DOORS -> "Deuren"
            Arch3DCategory.STAIRS_RAILINGS -> "Trappen & Leuningen"
            Arch3DCategory.STRUCTURE -> "Constructie"
            Arch3DCategory.SITE_TERRAIN -> "Terrein & Omgeving"
            Arch3DCategory.OBJECTS_DETAILS -> "Objecten & Materialen"
        }
        AppLanguage.EN -> when (cat) {
            Arch3DCategory.WALLS -> "Walls"
            Arch3DCategory.SLABS_FLOORS -> "Slabs & Floors"
            Arch3DCategory.ROOFS -> "Roofs"
            Arch3DCategory.WINDOWS_GLASS -> "Windows & Glass"
            Arch3DCategory.DOORS -> "Doors"
            Arch3DCategory.STAIRS_RAILINGS -> "Stairs & Railings"
            Arch3DCategory.STRUCTURE -> "Structure"
            Arch3DCategory.SITE_TERRAIN -> "Site & Landscape"
            Arch3DCategory.OBJECTS_DETAILS -> "Objects & Finishes"
        }
    }

    fun rgbaToArgbInt(rgba: FloatArray): Int {
        val r = (rgba.getOrElse(0) { 0.8f }.coerceIn(0f, 1f) * 255f).roundToInt()
        val g = (rgba.getOrElse(1) { 0.8f }.coerceIn(0f, 1f) * 255f).roundToInt()
        val b = (rgba.getOrElse(2) { 0.8f }.coerceIn(0f, 1f) * 255f).roundToInt()
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    fun buildInspectorReport(snapshot: ProjectContextSnapshot): FileInspectorReport {
        val nl = snapshot.language == AppLanguage.NL
        val doc = snapshot.document
        val effectiveBytes = when {
            snapshot.fileSizeBytes > 0L -> snapshot.fileSizeBytes
            doc is LoadedDesignDocument.Model3D -> doc.document.fileSizeBytes
            doc is LoadedDesignDocument.Indd -> doc.document.fileSizeBytes
            doc is LoadedDesignDocument.Ai -> doc.document.pdfByteLength
            doc is LoadedDesignDocument.Tiff -> doc.document.rawBytes.size.toLong()
            doc is LoadedDesignDocument.Jpeg -> doc.document.fileSizeBytes
            else -> 0L
        }

        val kpis = mutableListOf<InspectorMetric>()
        val sections = mutableListOf<InspectorSection>()
        val formatBadge = doc.format.displayName
        val subtitle: String

        when (doc) {
            is LoadedDesignDocument.Model3D -> {
                val m = doc.document
                val groups = Model3DGrouping.buildCategoryGroups(m)
                val visibleCount = if (m.parts.isEmpty()) 0 else snapshot.visible3dPartIds.size
                subtitle = "${m.sourceFormatLabel} · ${formatBytes(effectiveBytes)} · ${groups.size} ${if (nl) "categorieën" else "categories"}"

                kpis.add(InspectorMetric(if (nl) "Onderdelen" else "Elements", "$visibleCount/${m.parts.size}", accent = true))
                kpis.add(InspectorMetric(if (nl) "Driehoeken" else "Triangles", "%,d".format(Locale.US, m.totalTriangles)))
                kpis.add(InspectorMetric(if (nl) "Afmetingen" else "Bounds (m)", "%.1f × %.1f × %.1f".format(Locale.US, m.spanX, m.spanZ, m.spanY)))
                kpis.add(InspectorMetric(if (nl) "Grootte" else "File Size", formatBytes(effectiveBytes)))

                val overviewEntries = buildList {
                    add(InspectorEntry(if (nl) "Bestandsnaam" else "Filename", doc.fileName))
                    add(InspectorEntry(if (nl) "3D-formaat" else "3D Format", m.sourceFormatLabel))
                    if (!m.title.isNullOrBlank()) add(InspectorEntry(if (nl) "Modeltitel" else "Model Title", m.title))
                    add(InspectorEntry(if (nl) "Bestandsgrootte" else "File Size", formatBytes(effectiveBytes)))
                    add(InspectorEntry(if (nl) "Geometrie-onderdelen" else "Mesh Groups", "${m.parts.size} ($visibleCount ${if (nl) "zichtbaar" else "visible"})"))
                    if (snapshot.is3dSoloActive) {
                        add(InspectorEntry("Solo", if (nl) "Actief" else "Active"))
                    }
                    m.metadataNotes.forEach { (k, v) -> add(InspectorEntry(k, v)) }
                }
                sections.add(
                    InspectorSection(
                        id = "overview",
                        title = if (nl) "Overzicht & Herkomst" else "Overview & Origin",
                        summaryBadge = formatBytes(effectiveBytes),
                        defaultExpanded = true,
                        entries = overviewEntries
                    )
                )

                val footprint = m.spanX * m.spanZ
                val volume = m.spanX * m.spanY * m.spanZ
                val avgTris = if (m.parts.isNotEmpty()) m.totalTriangles / m.parts.size else 0
                val dimEntries = listOf(
                    InspectorEntry(if (nl) "Breedte × Diepte (X×Z)" else "Footprint Span (X×Z)", "%.2f × %.2f m".format(Locale.US, m.spanX, m.spanZ)),
                    InspectorEntry(if (nl) "Hoogte (Y-as)" else "Height (Y-axis)", "%.2f m".format(Locale.US, m.spanY)),
                    InspectorEntry(if (nl) "Grondvlak-omtrek" else "Bounding Footprint", "%.1f m²".format(Locale.US, footprint)),
                    InspectorEntry(if (nl) "Omhullend volume" else "Bounding Volume", "%.1f m³".format(Locale.US, volume)),
                    InspectorEntry(if (nl) "Begrenzingsstraal" else "Bounding Radius", "%.2f m".format(Locale.US, m.radius)),
                    InspectorEntry(if (nl) "Middelpunt (X,Y,Z)" else "Center (X,Y,Z)", "%.2f, %.2f, %.2f".format(Locale.US, m.center[0], m.center[1], m.center[2])),
                    InspectorEntry(if (nl) "Totaal hoekpunten" else "Total Vertices", "%,d".format(Locale.US, m.totalVertices)),
                    InspectorEntry(if (nl) "Totaal driehoeken" else "Total Triangles", "%,d".format(Locale.US, m.totalTriangles)),
                    InspectorEntry(if (nl) "Gem. driehoeken/groep" else "Avg Triangles/Group", "%,d".format(Locale.US, avgTris))
                )
                sections.add(
                    InspectorSection(
                        id = "dimensions",
                        title = if (nl) "Ruimtelijke Afmetingen & Geometrie" else "Spatial Dimensions & Geometry",
                        summaryBadge = "%.1f×%.1f×%.1fm".format(Locale.US, m.spanX, m.spanZ, m.spanY),
                        defaultExpanded = false,
                        entries = dimEntries
                    )
                )

                val totalTriDenom = max(1, m.totalTriangles).toFloat()
                val structureRows = groups.map { grp ->
                    val grpTris = grp.parts.sumOf { it.triangleCount }
                    val visInGrp = grp.partIds.count { it in snapshot.visible3dPartIds }
                    val pct = (grpTris / totalTriDenom * 100f).roundToInt()
                    InspectorBreakdownRow(
                        label = categoryLabel(grp.category, snapshot.language),
                        secondary = "$visInGrp/${grp.parts.size} · $pct%",
                        fraction = (grpTris / totalTriDenom).coerceIn(0f, 1f),
                        colorArgb = rgbaToArgbInt(grp.swatchRgba)
                    )
                }
                val topHeaviest = m.parts.sortedByDescending { it.triangleCount }.take(6).mapIndexed { i, p ->
                    InspectorEntry("#${i + 1} ${p.name}", "%,d Δ".format(Locale.US, p.triangleCount))
                }
                sections.add(
                    InspectorSection(
                        id = "structure",
                        title = if (nl) "BIM-Structuur & Zwaarste Delen" else "BIM Hierarchy & Heaviest Elements",
                        summaryBadge = "${groups.size} BIM",
                        defaultExpanded = true,
                        entries = topHeaviest,
                        breakdown = structureRows
                    )
                )

                val materialChips = m.parts
                    .groupBy { it.name }
                    .entries
                    .sortedByDescending { (_, list) -> list.sumOf { it.triangleCount } }
                    .take(24)
                    .map { (name, list) ->
                        val tris = list.sumOf { it.triangleCount }
                        "$name (${tris}Δ)"
                    }
                if (materialChips.isNotEmpty()) {
                    sections.add(
                        InspectorSection(
                            id = "materials",
                            title = if (nl) "Materialen & Afwerkingen" else "Materials & Finishes",
                            summaryBadge = "${m.parts.map { it.name }.distinct().size}",
                            defaultExpanded = false,
                            chips = materialChips
                        )
                    )
                }
            }

            is LoadedDesignDocument.Ai -> {
                val ai = doc.document
                val visLayers = if (snapshot.aiTotalLayers > 0) snapshot.aiVisibleLayerIds.size else ai.layers.count { it.initiallyVisible }
                val totalLayers = max(snapshot.aiTotalLayers, ai.layers.size)
                val board = ai.artboards.getOrNull(snapshot.currentPageIndex) ?: ai.artboards.firstOrNull()
                val scaleStr = snapshot.calibration?.scaleRatio?.let { "1:$it" } ?: (snapshot.calibration?.unitLabel ?: (if (nl) "Geen" else "None"))
                subtitle = "${doc.format.description} · ${ai.pageCount} ${if (nl) "pag." else "pgs"} · ${formatBytes(effectiveBytes)}"

                kpis.add(InspectorMetric(if (nl) "Pagina's" else "Pages", "${ai.pageCount}", accent = true))
                kpis.add(InspectorMetric(if (nl) "Lagen" else "Layers", if (totalLayers > 0) "$visLayers/$totalLayers" else "0"))
                kpis.add(InspectorMetric(if (nl) "Schaal" else "Scale", scaleStr))
                kpis.add(InspectorMetric(if (nl) "Grootte" else "File Size", formatBytes(effectiveBytes)))

                val overview = buildList {
                    add(InspectorEntry(if (nl) "Bestandsnaam" else "Filename", doc.fileName))
                    add(InspectorEntry("PDF Versie", ai.pdfVersion ?: "—"))
                    if (!ai.title.isNullOrBlank()) add(InspectorEntry(if (nl) "Titel" else "Title", ai.title))
                    if (!ai.creator.isNullOrBlank()) add(InspectorEntry("Creator", ai.creator))
                    if (!ai.producer.isNullOrBlank()) add(InspectorEntry("Producer", ai.producer))
                    add(InspectorEntry(if (nl) "PDF-compatibel" else "PDF Compatible", if (ai.isPdfCompatible) (if (nl) "Ja" else "Yes") else (if (nl) "Nee" else "No")))
                    add(InspectorEntry(if (nl) "Laag-patching" else "OCG Layer Patching", if (ai.ocpPatchInfo != null) (if (nl) "Ondersteund" else "Supported") else (if (nl) "Alleen lezen" else "Read-only")))
                }
                sections.add(
                    InspectorSection(
                        id = "overview",
                        title = if (nl) "Document & Herkomst" else "Document & Origin",
                        summaryBadge = ai.pdfVersion ?: doc.format.displayName,
                        defaultExpanded = true,
                        entries = overview
                    )
                )

                val dimEntries = buildList {
                    if (board?.widthPt != null && board.heightPt != null) {
                        val mmW = board.widthPt * 25.4f / 72f
                        val mmH = board.heightPt * 25.4f / 72f
                        add(InspectorEntry(if (nl) "Huidig tekengebied" else "Current Artboard", board.title))
                        add(InspectorEntry(if (nl) "Formaat (mm)" else "Sheet Size (mm)", "%.1f × %.1f mm".format(Locale.US, mmW, mmH)))
                        add(InspectorEntry(if (nl) "Formaat (pt)" else "Sheet Size (pt)", "%.0f × %.0f pt".format(Locale.US, board.widthPt, board.heightPt)))
                    }
                    add(InspectorEntry(if (nl) "Beeldverhouding" else "Aspect Ratio", "%.2f : 1".format(Locale.US, snapshot.canvasAspectRatio)))
                    add(InspectorEntry(if (nl) "Schaalkalibratie" else "Scale Calibration", scaleStr))
                    add(InspectorEntry("GIS CRS", snapshot.activeCrsCode))
                    add(InspectorEntry("GeoJSON / Shapefile", if (snapshot.hasGeoLayer) (if (nl) "Geladen" else "Loaded") else (if (nl) "Geen" else "None")))
                }
                sections.add(
                    InspectorSection(
                        id = "dimensions",
                        title = if (nl) "Bladformaat, Schaal & GIS" else "Sheet Size, Scale & GIS",
                        summaryBadge = scaleStr,
                        defaultExpanded = false,
                        entries = dimEntries
                    )
                )

                if (ai.layers.isNotEmpty()) {
                    val rootGroups = ai.layers.groupBy { it.groupPath.firstOrNull() ?: (if (nl) "Hoofdniveau" else "Top Level") }
                    val denom = max(1, ai.layers.size).toFloat()
                    val breakdown = rootGroups.entries.take(10).map { (grpName, list) ->
                        val vis = list.count { it.objectNumber in snapshot.aiVisibleLayerIds }
                        InspectorBreakdownRow(
                            label = grpName,
                            secondary = "$vis/${list.size}",
                            fraction = (list.size / denom).coerceIn(0f, 1f),
                            colorArgb = null
                        )
                    }
                    sections.add(
                        InspectorSection(
                            id = "structure",
                            title = if (nl) "Laagstructuur" else "Layer Structure",
                            summaryBadge = "${ai.layers.size} ${if (nl) "lagen" else "layers"}",
                            defaultExpanded = false,
                            breakdown = breakdown,
                            chips = ai.layers.take(24).map { it.name }
                        )
                    )
                }
            }

            is LoadedDesignDocument.Psd -> {
                val psd = doc.document
                val hdr = psd.header
                val vis = max(0, snapshot.psdVisibleLayerIds.size)
                val dim = max(0, snapshot.psdDimmedLayerIds.size)
                val total = max(snapshot.psdTotalLayers, psd.layers.count { !it.isGroupDivider })
                val mp = (hdr.width.toLong() * hdr.height.toLong()) / 1_000_000.0
                subtitle = "${hdr.width}×${hdr.height} px · ${hdr.colorMode.label} ${hdr.depth}-bit · ${formatBytes(effectiveBytes)}"

                kpis.add(InspectorMetric(if (nl) "Resolutie" else "Resolution", "${hdr.width}×${hdr.height}", accent = true))
                kpis.add(InspectorMetric(if (nl) "Lagen" else "Layers", "$vis/$total"))
                kpis.add(InspectorMetric(if (nl) "Kleurmodus" else "Color Mode", "${hdr.colorMode.label} ${hdr.depth}b"))
                kpis.add(InspectorMetric(if (nl) "Grootte" else "File Size", formatBytes(effectiveBytes)))

                sections.add(
                    InspectorSection(
                        id = "overview",
                        title = if (nl) "Canvas & Kleurprofiel" else "Canvas & Color Spec",
                        summaryBadge = String.format(Locale.US, "%.1f MP", mp),
                        defaultExpanded = true,
                        entries = listOf(
                            InspectorEntry(if (nl) "Bestandsnaam" else "Filename", doc.fileName),
                            InspectorEntry(if (nl) "Afmetingen (px)" else "Dimensions (px)", "${hdr.width} × ${hdr.height} px"),
                            InspectorEntry("Megapixels", String.format(Locale.US, "%.2f MP", mp)),
                            InspectorEntry(if (nl) "Kleurmodus" else "Color Mode", hdr.colorMode.label),
                            InspectorEntry(if (nl) "Bitdiepte" else "Bit Depth", "${hdr.depth}-bit"),
                            InspectorEntry(if (nl) "Kanalen" else "Channels", "${hdr.channels}"),
                            InspectorEntry(if (nl) "Samengevoegde preview" else "Composite Preview", if (psd.compositeImage != null) (if (nl) "Aanwezig" else "Included") else (if (nl) "Alleen lagen" else "Layers only"))
                        )
                    )
                )

                val nonDividerLayers = psd.layers.filterNot { it.isGroupDivider }
                val rootGroups = nonDividerLayers.groupBy { it.groupPath.firstOrNull() ?: (if (nl) "Hoofdlagen" else "Root Layers") }
                val denom = max(1, nonDividerLayers.size).toFloat()
                val breakdown = rootGroups.entries.take(10).map { (gName, list) ->
                    val visG = list.count { it.id in snapshot.psdVisibleLayerIds }
                    InspectorBreakdownRow(
                        label = gName,
                        secondary = "$visG/${list.size}",
                        fraction = (list.size / denom).coerceIn(0f, 1f),
                        colorArgb = null
                    )
                }
                sections.add(
                    InspectorSection(
                        id = "structure",
                        title = if (nl) "Lagen & Mappen ($dim gedimd)" else "Layers & Groups ($dim dimmed)",
                        summaryBadge = "$total",
                        defaultExpanded = false,
                        breakdown = breakdown,
                        chips = nonDividerLayers.take(24).map { "${it.name} (${it.blendMode})" }
                    )
                )
            }

            is LoadedDesignDocument.Indd -> {
                val indd = doc.document
                val meta = indd.metadata
                val declaredPages = meta.pageCount ?: indd.pagePreviews.size
                subtitle = "InDesign · ${indd.pagePreviews.size}/$declaredPages previews · ${formatBytes(effectiveBytes)}"

                kpis.add(InspectorMetric(if (nl) "Pagina's" else "Pages", "${indd.pagePreviews.size}/$declaredPages", accent = true))
                kpis.add(InspectorMetric(if (nl) "Lettertypen" else "Fonts", "${max(meta.fonts.size, meta.fontDetails.size)}"))
                kpis.add(InspectorMetric(if (nl) "Stalen" else "Swatches", "${max(meta.swatches.size, meta.swatchDetails.size)}"))
                kpis.add(InspectorMetric(if (nl) "Grootte" else "File Size", formatBytes(effectiveBytes)))

                sections.add(
                    InspectorSection(
                        id = "overview",
                        title = if (nl) "Document & XMP Metadata" else "Document & XMP Metadata",
                        summaryBadge = formatBytes(effectiveBytes),
                        defaultExpanded = true,
                        entries = buildList {
                            add(InspectorEntry(if (nl) "Bestandsnaam" else "Filename", doc.fileName))
                            if (!meta.title.isNullOrBlank()) add(InspectorEntry(if (nl) "Titel" else "Title", meta.title))
                            if (!meta.creatorTool.isNullOrBlank()) add(InspectorEntry(if (nl) "Aangemaakt in" else "Creator Tool", meta.creatorTool))
                            if (!meta.createDate.isNullOrBlank()) add(InspectorEntry(if (nl) "Aanmaakdatum" else "Created", meta.createDate))
                            if (!meta.modifyDate.isNullOrBlank()) add(InspectorEntry(if (nl) "Gewijzigd" else "Modified", meta.modifyDate))
                            if (meta.pageWidth != null && meta.pageHeight != null) {
                                add(InspectorEntry(if (nl) "Paginaformaat" else "Page Dimensions", "${meta.pageWidth} × ${meta.pageHeight} ${meta.pageUnit.orEmpty()}".trim()))
                            }
                            add(InspectorEntry(if (nl) "Ingebedde previews" else "Embedded Previews", "${indd.pagePreviews.size} / $declaredPages"))
                            if (indd.previewWidth != null && indd.previewHeight != null) {
                                add(InspectorEntry(if (nl) "Preview-resolutie" else "Preview Resolution", "${indd.previewWidth} × ${indd.previewHeight} px"))
                            }
                        }
                    )
                )

                val fontNames = meta.fontDetails.map { d ->
                    listOfNotNull(d.name, d.style?.takeIf { it.isNotBlank() }).joinToString(" · ")
                }.ifEmpty { meta.fonts }
                if (fontNames.isNotEmpty() || meta.swatchDetails.isNotEmpty() || meta.swatches.isNotEmpty()) {
                    val swatchRows = meta.swatchDetails.take(12).map { sw ->
                        InspectorBreakdownRow(
                            label = sw.name,
                            secondary = "${sw.mode} ${sw.summary}".trim(),
                            fraction = 1f,
                            colorArgb = sw.colorArgb
                        )
                    }
                    sections.add(
                        InspectorSection(
                            id = "materials",
                            title = if (nl) "Typografie, Kleurstalen & Koppelingen" else "Typography, Swatches & Links",
                            summaryBadge = "${fontNames.size}F · ${max(meta.swatches.size, meta.swatchDetails.size)}S",
                            defaultExpanded = false,
                            entries = meta.linkedAssets.take(10).mapIndexed { i, link ->
                                InspectorEntry("Link #${i + 1}", link)
                            },
                            breakdown = swatchRows,
                            chips = fontNames.take(20)
                        )
                    )
                }
            }

            is LoadedDesignDocument.Idml -> {
                val idml = doc.document
                val meta = idml.metadata
                val totalWords = idml.stories.sumOf { st ->
                    st.fullText.trim().split(Regex("\\s+")).count { it.isNotBlank() }
                }
                val totalChars = idml.stories.sumOf { it.fullText.length }
                subtitle = "IDML · ${meta.spreadCount} spreads · $totalWords ${if (nl) "woorden" else "words"}"

                kpis.add(InspectorMetric("Spreads", "${meta.spreadCount}", accent = true))
                kpis.add(InspectorMetric(if (nl) "Pagina's" else "Pages", "${meta.pageCount}"))
                kpis.add(InspectorMetric(if (nl) "Verhalen" else "Stories", "${meta.storyCount}"))
                kpis.add(InspectorMetric(if (nl) "Woorden" else "Words", "$totalWords"))

                sections.add(
                    InspectorSection(
                        id = "overview",
                        title = if (nl) "Pakket & Pagina-indeling" else "Package & Layout Spec",
                        summaryBadge = "${meta.pageCount}p",
                        defaultExpanded = true,
                        entries = buildList {
                            add(InspectorEntry(if (nl) "Bestandsnaam" else "Filename", doc.fileName))
                            if (!meta.title.isNullOrBlank()) add(InspectorEntry(if (nl) "Titel" else "Title", meta.title))
                            if (!meta.creatorTool.isNullOrBlank()) add(InspectorEntry(if (nl) "Auteur-tool" else "Creator Tool", meta.creatorTool))
                            if (meta.pageWidth != null && meta.pageHeight != null) {
                                add(InspectorEntry(if (nl) "Paginaformaat (pt)" else "Page Size (pt)", "%.1f × %.1f pt".format(Locale.US, meta.pageWidth, meta.pageHeight)))
                            }
                            add(InspectorEntry(if (nl) "Tekstframes" else "Text Frames", "${idml.textFrames.size}"))
                            add(InspectorEntry(if (nl) "Totaal tekens" else "Total Characters", "%,d".format(Locale.US, totalChars)))
                        }
                    )
                )

                if (idml.spreads.isNotEmpty()) {
                    val denom = max(1, idml.textFrames.size).toFloat()
                    val breakdown = idml.spreads.take(12).map { sp ->
                        InspectorBreakdownRow(
                            label = sp.name,
                            secondary = "${sp.pages.size}p · ${sp.textFrameStoryIds.size} frames",
                            fraction = (sp.textFrameStoryIds.size / denom).coerceIn(0f, 1f),
                            colorArgb = null
                        )
                    }
                    sections.add(
                        InspectorSection(
                            id = "structure",
                            title = if (nl) "Spreads & Tekstverdeling" else "Spreads & Text Distribution",
                            summaryBadge = "${idml.spreads.size}",
                            defaultExpanded = false,
                            breakdown = breakdown
                        )
                    )
                }
            }

            is LoadedDesignDocument.Svg -> {
                val svg = doc.document
                subtitle = "SVG Vector · ${svg.elementCount} ${if (nl) "elementen" else "elements"} · ${formatBytes(effectiveBytes)}"
                kpis.add(InspectorMetric("ViewBox", svg.viewBox ?: "${svg.width.toInt()}×${svg.height.toInt()}", accent = true))
                kpis.add(InspectorMetric(if (nl) "Elementen" else "Elements", "${svg.elementCount}"))
                kpis.add(InspectorMetric(if (nl) "Breedte" else "Width", "${svg.width.toInt()}"))
                kpis.add(InspectorMetric(if (nl) "Grootte" else "File Size", formatBytes(effectiveBytes)))
                sections.add(
                    InspectorSection(
                        id = "overview",
                        title = if (nl) "Vector Overzicht" else "Vector Overview",
                        summaryBadge = "SVG",
                        defaultExpanded = true,
                        entries = buildList {
                            add(InspectorEntry(if (nl) "Bestandsnaam" else "Filename", doc.fileName))
                            if (!svg.title.isNullOrBlank()) add(InspectorEntry(if (nl) "Titel" else "Title", svg.title))
                            add(InspectorEntry(if (nl) "Viewport" else "Viewport", "${svg.width} × ${svg.height}"))
                            svg.viewBox?.let { add(InspectorEntry("ViewBox", it)) }
                            add(InspectorEntry(if (nl) "Vectorpaden / knopen" else "Vector Nodes", "${svg.elementCount}"))
                        }
                    )
                )
            }

            is LoadedDesignDocument.Tiff -> {
                val tiff = doc.document
                subtitle = "${tiff.width}×${tiff.height} px · ${tiff.compressionLabel} · ${formatBytes(effectiveBytes)}"
                kpis.add(InspectorMetric(if (nl) "Resolutie" else "Resolution", "${tiff.width}×${tiff.height}", accent = true))
                kpis.add(InspectorMetric(if (nl) "Compressie" else "Compression", tiff.compressionLabel))
                kpis.add(InspectorMetric(if (nl) "Bits/Kanaal" else "Bits/Sample", "${tiff.bitsPerSample}×${tiff.samplesPerPixel}"))
                kpis.add(InspectorMetric(if (nl) "Grootte" else "File Size", formatBytes(effectiveBytes)))
                sections.add(
                    InspectorSection(
                        id = "overview",
                        title = if (nl) "Raster & TIFF-header" else "Raster & TIFF Header",
                        summaryBadge = tiff.compressionLabel,
                        defaultExpanded = true,
                        entries = listOf(
                            InspectorEntry(if (nl) "Bestandsnaam" else "Filename", doc.fileName),
                            InspectorEntry(if (nl) "Resolutie" else "Dimensions", "${tiff.width} × ${tiff.height} px"),
                            InspectorEntry(if (nl) "Compressie" else "Compression", tiff.compressionLabel),
                            InspectorEntry("Bits / Sample", "${tiff.bitsPerSample}"),
                            InspectorEntry("Samples / Pixel", "${tiff.samplesPerPixel}"),
                            InspectorEntry(if (nl) "Bestandsgrootte" else "File Size", formatBytes(effectiveBytes))
                        )
                    )
                )
            }

            is LoadedDesignDocument.Jpeg -> {
                val jpg = doc.document
                subtitle = "${jpg.uprightWidth}×${jpg.uprightHeight} px · JPEG · ${formatBytes(effectiveBytes)}"
                kpis.add(InspectorMetric(if (nl) "Resolutie" else "Resolution", "${jpg.uprightWidth}×${jpg.uprightHeight}", accent = true))
                kpis.add(InspectorMetric(if (nl) "Formaat" else "Format", "JPEG"))
                kpis.add(InspectorMetric("EXIF", "${jpg.exifOrientation}"))
                kpis.add(InspectorMetric(if (nl) "Grootte" else "File Size", formatBytes(effectiveBytes)))
                sections.add(
                    InspectorSection(
                        id = "overview",
                        title = if (nl) "Afbeelding & EXIF" else "Image & EXIF",
                        summaryBadge = "JPEG",
                        defaultExpanded = true,
                        entries = listOf(
                            InspectorEntry(if (nl) "Bestandsnaam" else "Filename", doc.fileName),
                            InspectorEntry(if (nl) "Resolutie" else "Dimensions", "${jpg.uprightWidth} × ${jpg.uprightHeight} px"),
                            InspectorEntry(if (nl) "EXIF-oriëntatie" else "EXIF Orientation", "${jpg.exifOrientation}"),
                            InspectorEntry(if (nl) "Bestandsgrootte" else "File Size", formatBytes(effectiveBytes))
                        )
                    )
                )
            }
        }

        // Review, Annotaties & Werkruimte section across ALL formats
        val b = snapshot.reviewBundle
        val hasReviewData = snapshot.annotationsCount > 0 ||
            b.measurements.isNotEmpty() ||
            b.takeoffMarkers.isNotEmpty() ||
            b.issuePins.isNotEmpty() ||
            b.viewpoints.isNotEmpty() ||
            snapshot.versionSnapshotsCount > 0

        val openPins = b.issuePins.count { it.status == ReviewIssueStatus.OPEN }
        val inProgPins = b.issuePins.count { it.status == ReviewIssueStatus.IN_PROGRESS }
        val resolvedPins = b.issuePins.count { it.status == ReviewIssueStatus.RESOLVED }

        sections.add(
            InspectorSection(
                id = "review",
                title = if (nl) "Review, Metingen & Versies" else "Review, Measurements & Versions",
                summaryBadge = if (hasReviewData) {
                    "${b.measurements.size + b.issuePins.size + snapshot.annotationsCount}"
                } else {
                    "0"
                },
                defaultExpanded = false,
                entries = listOf(
                    InspectorEntry(if (nl) "S Pen schetsen (pagina)" else "S Pen Strokes (page)", "${snapshot.annotationsCount}"),
                    InspectorEntry(if (nl) "Opgeslagen metingen" else "Saved Measurements", "${b.measurements.size}"),
                    InspectorEntry(if (nl) "Tel-markeringen" else "Takeoff Counters", "${b.takeoffMarkers.size}"),
                    InspectorEntry(if (nl) "Review-pins" else "Review Pins", "${b.issuePins.size} ($openPins open · $inProgPins wip · $resolvedPins ✓)"),
                    InspectorEntry(if (nl) "3D-standpunten" else "3D Viewpoints", "${snapshot.saved3dViewpointsCount}"),
                    InspectorEntry(if (nl) "Versie-snapshots" else "Version Snapshots", "${snapshot.versionSnapshotsCount}")
                )
            )
        )

        val exportMd = buildString {
            appendLine("# ${doc.fileName} ($formatBadge)")
            appendLine(subtitle)
            appendLine()
            kpis.forEach { appendLine("- **${it.label}:** ${it.value}") }
            sections.forEach { sec ->
                appendLine()
                appendLine("## ${sec.title} (${sec.summaryBadge})")
                sec.entries.forEach { appendLine("- ${it.key}: ${it.value}") }
                sec.breakdown.forEach { appendLine("- ${it.label}: ${it.secondary}") }
                if (sec.chips.isNotEmpty()) {
                    appendLine("- Items: ${sec.chips.joinToString(", ")}")
                }
            }
        }.trim()

        return FileInspectorReport(
            fileName = doc.fileName,
            formatBadge = formatBadge,
            subtitle = subtitle,
            kpis = kpis,
            sections = sections,
            plainTextExport = exportMd
        )
    }

    fun buildAiContextPrompt(snapshot: ProjectContextSnapshot): String {
        val report = buildInspectorReport(snapshot)
        val sb = StringBuilder()
        sb.append("Active file in Vellum Studio: ${report.fileName} [${report.formatBadge}]\n")
        sb.append("Summary: ${report.subtitle}\n")
        sb.append("Key metrics: ").append(report.kpis.joinToString(" | ") { "${it.label}=${it.value}" }).append('\n')
        for (sec in report.sections) {
            sb.append("\n[${sec.title}]\n")
            sec.entries.take(12).forEach { sb.append("- ${it.key}: ${it.value}\n") }
            sec.breakdown.take(12).forEach { sb.append("- ${it.label}: ${it.secondary}\n") }
            if (sec.chips.isNotEmpty()) {
                sb.append("- Items: ").append(sec.chips.take(18).joinToString(", ")).append('\n')
            }
            if (sb.length > 2600) break
        }
        return sb.toString().take(2800)
    }
}
