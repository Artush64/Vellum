package com.designviewer.app.model

import java.util.Locale
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

sealed interface AssistantAction {
    val label: String

    data class Solo3DCategory(val category: Arch3DCategory, override val label: String) : AssistantAction
    data class Hide3DCategory(val category: Arch3DCategory, override val label: String) : AssistantAction
    data class ShowAll3DParts(override val label: String) : AssistantAction
    data class OpenFileInspector(override val label: String) : AssistantAction
    data class OpenLayersPanel(override val label: String) : AssistantAction
    data class Switch2DTool(val toolMode: CanvasToolMode, override val label: String) : AssistantAction
}

data class AssistantMessage(
    val id: String = UUID.randomUUID().toString(),
    val isUser: Boolean,
    val text: String,
    val sourceBadge: String? = null,
    val actions: List<AssistantAction> = emptyList(),
    val timestampMs: Long = System.currentTimeMillis()
)

data class AssistantQuickPrompt(
    val label: String,
    val query: String
)

/**
 * 100% offline, deterministic architectural & design project assistant.
 * Inspects the active document structure, BIM geometry, materials, scales, layers, fonts,
 * and review annotations, and returns clear answers plus 1-tap executable actions.
 */
object ProjectAssistantEngine {

    private fun fmtInt(n: Int): String = String.format(Locale.US, "%,d", n)
    private fun fmtF(v: Float, decimals: Int = 1): String = String.format(Locale.US, "%.${decimals}f", v)

    fun welcomeMessage(snapshot: ProjectContextSnapshot): AssistantMessage {
        val nl = snapshot.language == AppLanguage.NL
        val report = ProjectIntelligenceBuilder.buildInspectorReport(snapshot)
        val badge = if (nl) "Offline AI" else "Offline AI"

        val greeting = when (val doc = snapshot.document) {
            is LoadedDesignDocument.Model3D -> {
                val m = doc.document
                val groups = Model3DGrouping.buildCategoryGroups(m)
                val triText = fmtInt(m.totalTriangles)
                if (nl) {
                    "Ik heb **${doc.fileName}** geanalyseerd (${m.sourceFormatLabel}, ${m.parts.size} geconsolideerde elementen in ${groups.size} BIM-categorieën, $triText driehoeken).\n\nVraag mij gerust naar de structuur, afmetingen, materialen, zwaarste onderdelen of laat mij specifieke lagen isoleren."
                } else {
                    "I analyzed **${doc.fileName}** (${m.sourceFormatLabel}, ${m.parts.size} consolidated elements across ${groups.size} BIM categories, $triText triangles).\n\nAsk me about its structure, dimensions, materials, heaviest meshes, or ask me to isolate any building layer."
                }
            }
            is LoadedDesignDocument.Ai -> {
                val ai = doc.document
                if (nl) {
                    "Ik heb **${doc.fileName}** geladen (${doc.format.displayName}, ${ai.pageCount} pagina's, ${max(snapshot.aiTotalLayers, ai.layers.size)} lagen).\n\nVraag naar schaal, lagen, metingen of review-pins — ik kan ze direct uitleggen of een tool openen."
                } else {
                    "Loaded **${doc.fileName}** (${doc.format.displayName}, ${ai.pageCount} pages, ${max(snapshot.aiTotalLayers, ai.layers.size)} layers).\n\nAsk about sheet dimensions, scale calibration, layers, or review pins."
                }
            }
            is LoadedDesignDocument.Psd -> {
                val hdr = doc.document.header
                if (nl) {
                    "Ik heb **${doc.fileName}** bekeken (${hdr.width}×${hdr.height} px, ${hdr.colorMode.label}, ${doc.document.layers.count { !it.isGroupDivider }} lagen). Stel gerust vragen over laagopbouw, kleurmodus of afmetingen."
                } else {
                    "Analyzed **${doc.fileName}** (${hdr.width}×${hdr.height} px, ${hdr.colorMode.label}, ${doc.document.layers.count { !it.isGroupDivider }} layers). Ask me about the layer hierarchy, color profile, or resolution."
                }
            }
            is LoadedDesignDocument.Indd, is LoadedDesignDocument.Idml -> {
                if (nl) {
                    "**${doc.fileName}** (${report.formatBadge}) is klaar. Vraag mij naar lettertypen, kleurstalen, pagina's of samenvatting van de inhoud."
                } else {
                    "**${doc.fileName}** (${report.formatBadge}) is ready. Ask about typography, color swatches, page structure, or text summary."
                }
            }
            else -> {
                if (nl) {
                    "**${doc.fileName}** (${report.formatBadge}) is geopend. ${report.subtitle}. Stel gerust vragen over dit bestand."
                } else {
                    "**${doc.fileName}** (${report.formatBadge}) is open. ${report.subtitle}. Ask anything about this file."
                }
            }
        }

        val quickActions = buildList {
            add(AssistantAction.OpenFileInspector(if (nl) "Volledige bestandsinfo" else "Full File Info"))
            when (snapshot.document) {
                is LoadedDesignDocument.Model3D -> {
                    if (snapshot.document.document.parts.isNotEmpty()) {
                        add(AssistantAction.OpenLayersPanel(if (nl) "Open 3D-lagen" else "Open 3D Layers"))
                    }
                }
                is LoadedDesignDocument.Ai, is LoadedDesignDocument.Psd -> {
                    add(AssistantAction.OpenLayersPanel(if (nl) "Open lagenpaneel" else "Open Layers"))
                }
                else -> Unit
            }
        }

        return AssistantMessage(
            isUser = false,
            text = greeting,
            sourceBadge = badge,
            actions = quickActions
        )
    }

    fun quickPrompts(snapshot: ProjectContextSnapshot): List<AssistantQuickPrompt> {
        val nl = snapshot.language == AppLanguage.NL
        return when (snapshot.document) {
            is LoadedDesignDocument.Model3D -> listOf(
                AssistantQuickPrompt(if (nl) "Projectoverzicht" else "Summarize model", if (nl) "Geef een overzicht van dit 3D-project" else "Give me an overview of this 3D model"),
                AssistantQuickPrompt(if (nl) "BIM-structuur" else "BIM structure", if (nl) "Leg de BIM-categorieën en lagen uit" else "Explain the BIM structure and categories"),
                AssistantQuickPrompt(if (nl) "Afmetingen" else "Dimensions", if (nl) "Wat zijn de afmetingen en grondvlak?" else "What are the dimensions and footprint?"),
                AssistantQuickPrompt(if (nl) "Materialen" else "Materials", if (nl) "Welke materialen en afwerkingen zitten erin?" else "List the materials and finishes"),
                AssistantQuickPrompt(if (nl) "Zwaarste delen" else "Heaviest parts", if (nl) "Welke onderdelen hebben de meeste driehoeken?" else "Which elements are heaviest in geometry?")
            )
            is LoadedDesignDocument.Ai, is LoadedDesignDocument.Psd -> listOf(
                AssistantQuickPrompt(if (nl) "Samenvatting" else "Summary", if (nl) "Vat dit ontwerpbestand samen" else "Summarize this drawing"),
                AssistantQuickPrompt(if (nl) "Lagen" else "Layers", if (nl) "Leg de laagstructuur uit" else "Explain the layer structure"),
                AssistantQuickPrompt(if (nl) "Schaal & Formaat" else "Scale & Size", if (nl) "Wat is het formaat en de schaal?" else "What are the sheet dimensions and scale?"),
                AssistantQuickPrompt(if (nl) "Metingen & Pins" else "Review status", if (nl) "Hoeveel metingen en review-pins zijn er?" else "Summarize measurements and review pins")
            )
            is LoadedDesignDocument.Indd, is LoadedDesignDocument.Idml -> listOf(
                AssistantQuickPrompt(if (nl) "Layout overzicht" else "Layout summary", if (nl) "Geef een overzicht van dit InDesign-project" else "Summarize this layout document"),
                AssistantQuickPrompt(if (nl) "Lettertypen & Kleuren" else "Fonts & Swatches", if (nl) "Welke lettertypen en stalen zitten in het bestand?" else "List the fonts and swatches used"),
                AssistantQuickPrompt(if (nl) "Pagina's & Previews" else "Pages & Previews", if (nl) "Leg de pagina's en previews uit" else "Explain pages and preview coverage")
            )
            else -> listOf(
                AssistantQuickPrompt(if (nl) "Overzicht" else "Overview", if (nl) "Geef een overzicht van dit bestand" else "Give me an overview of this file"),
                AssistantQuickPrompt(if (nl) "Afmetingen" else "Dimensions", if (nl) "Wat zijn de afmetingen?" else "What are the dimensions?")
            )
        }
    }

    fun answerOffline(query: String, snapshot: ProjectContextSnapshot): AssistantMessage {
        val nl = snapshot.language == AppLanguage.NL
        val q = query.trim().lowercase(Locale.US)
        val badge = "Offline AI"

        val doc = snapshot.document
        return when (doc) {
            is LoadedDesignDocument.Model3D -> answer3D(q, doc, snapshot, nl, badge)
            is LoadedDesignDocument.Ai -> answerAiPdf(q, doc, snapshot, nl, badge)
            is LoadedDesignDocument.Psd -> answerPsd(q, doc, snapshot, nl, badge)
            is LoadedDesignDocument.Indd -> answerIndd(q, doc, snapshot, nl, badge)
            is LoadedDesignDocument.Idml -> answerIdml(q, doc, snapshot, nl, badge)
            else -> answerGeneric(doc, snapshot, nl, badge)
        }
    }

    private fun answer3D(
        q: String,
        doc: LoadedDesignDocument.Model3D,
        snapshot: ProjectContextSnapshot,
        nl: Boolean,
        badge: String
    ): AssistantMessage {
        val m = doc.document
        val groups = Model3DGrouping.buildCategoryGroups(m)

        // Check specific BIM category mentions first
        val catKeywords: List<Pair<Arch3DCategory, List<String>>> = listOf(
            Arch3DCategory.WALLS to listOf("wall", "wand", "muur", "facade", "gevel"),
            Arch3DCategory.SLABS_FLOORS to listOf("slab", "floor", "vloer", "plafond", "ceiling"),
            Arch3DCategory.ROOFS to listOf("roof", "dak", "daken"),
            Arch3DCategory.WINDOWS_GLASS to listOf("window", "glass", "raam", "ramen", "glas", "glazing"),
            Arch3DCategory.DOORS to listOf("door", "deur", "deuren"),
            Arch3DCategory.STAIRS_RAILINGS to listOf("stair", "trap", "railing", "leuning"),
            Arch3DCategory.STRUCTURE to listOf("struct", "column", "kolom", "beam", "balk", "construct"),
            Arch3DCategory.SITE_TERRAIN to listOf("site", "terrain", "terrein", "omgeving", "ground", "maaiveld", "grass"),
            Arch3DCategory.OBJECTS_DETAILS to listOf("object", "furniture", "meubel", "detail", "afwerking")
        )
        val matchedCat = catKeywords.firstOrNull { (_, kws) -> kws.any { it in q } }?.first
        if (matchedCat != null) {
            val catName = ProjectIntelligenceBuilder.categoryLabel(matchedCat, snapshot.language)
            val grp = groups.firstOrNull { it.category == matchedCat }
            return if (grp != null) {
                val tris = grp.parts.sumOf { it.triangleCount }
                val visCount = grp.partIds.count { it in snapshot.visible3dPartIds }
                val pct = (tris.toFloat() / max(1, m.totalTriangles) * 100f).roundToInt()
                val topParts = grp.parts.sortedByDescending { it.triangleCount }.take(5).joinToString("\n") {
                    "• ${it.name} (${fmtInt(it.triangleCount)} Δ)"
                }
                val trisText = fmtInt(tris)
                val text = if (nl) {
                    "**$catName** bevat **${grp.parts.size}** elementgroep(en) ($visCount zichtbaar) met in totaal **$trisText driehoeken** ($pct% van het model):\n\n$topParts"
                } else {
                    "**$catName** contains **${grp.parts.size}** element group(s) ($visCount visible) totaling **$trisText triangles** ($pct% of model):\n\n$topParts"
                }
                AssistantMessage(
                    isUser = false,
                    text = text,
                    sourceBadge = badge,
                    actions = listOf(
                        AssistantAction.Solo3DCategory(matchedCat, if (nl) "Alleen $catName" else "Solo $catName"),
                        AssistantAction.Hide3DCategory(matchedCat, if (nl) "Verberg $catName" else "Hide $catName"),
                        AssistantAction.ShowAll3DParts(if (nl) "Alles tonen" else "Show All")
                    )
                )
            } else {
                AssistantMessage(
                    isUser = false,
                    text = if (nl) "Er zijn geen geclassificeerde elementen gevonden in **$catName** voor dit model." else "No elements were classified under **$catName** in this model.",
                    sourceBadge = badge,
                    actions = listOf(AssistantAction.OpenLayersPanel(if (nl) "Open 3D-lagen" else "Open 3D Layers"))
                )
            }
        }

        // Dimensions / Footprint / Volume
        if (listOf("dimension", "size", "big", "height", "width", "volume", "footprint", "area", "afmeting", "groot", "hoogte", "breedte", "oppervlak", "grondvlak").any { it in q }) {
            val footprint = m.spanX * m.spanZ
            val volume = m.spanX * m.spanY * m.spanZ
            val text = if (nl) {
                buildString {
                    appendLine("**Ruimtelijke afmetingen van ${doc.fileName}:**")
                    appendLine(String.format(Locale.US, "• Grondvlak (X × Z): **%.2f × %.2f m** (omhullend vlak ~ **%.1f m²**)", m.spanX, m.spanZ, footprint))
                    appendLine(String.format(Locale.US, "• Totale hoogte (Y): **%.2f m**", m.spanY))
                    appendLine(String.format(Locale.US, "• Omhullend volume: **%.1f m³**", volume))
                    append(String.format(Locale.US, "• Begrenzingsstraal: **%.2f m**", m.radius))
                }
            } else {
                buildString {
                    appendLine("**Spatial bounds of ${doc.fileName}:**")
                    appendLine(String.format(Locale.US, "• Footprint (X × Z): **%.2f × %.2f m** (bounding footprint ~ **%.1f m²**)", m.spanX, m.spanZ, footprint))
                    appendLine(String.format(Locale.US, "• Total Height (Y): **%.2f m**", m.spanY))
                    appendLine(String.format(Locale.US, "• Bounding Volume: **%.1f m³**", volume))
                    appendLine(String.format(Locale.US, "• Bounding Radius: **%.2f m**", m.radius))
                    appendLine()
                    append("Tip: Use *3D Measure* on the bottom bar to snap directly between corners for exact wall distances and ΔZ elevations.")
                }
            }
            return AssistantMessage(
                isUser = false,
                text = text,
                sourceBadge = badge,
                actions = listOf(AssistantAction.OpenFileInspector(if (nl) "Bekijk alle details" else "View Full Specs"))
            )
        }

        // Heaviest parts / Geometry performance
        if (listOf("heavy", "zwaar", "triangle", "driehoek", "vertex", "vertices", "optim", "detail", "polygon", "complex").any { it in q }) {
            val top = m.parts.sortedByDescending { it.triangleCount }.take(5)
            val lines = top.mapIndexed { idx, p ->
                val pct = (p.triangleCount.toFloat() / max(1, m.totalTriangles) * 100f).roundToInt()
                "${idx + 1}. **${p.name}** — ${fmtInt(p.triangleCount)} driehoeken ($pct%)"
            }.joinToString("\n")
            val text = if (nl) {
                "Dit model bevat **${fmtInt(m.totalTriangles)} driehoeken** en **${fmtInt(m.totalVertices)} hoekpunten** verdeeld over ${m.parts.size} elementen.\n\n**Zwaarste elementen:**\n$lines"
            } else {
                "This model contains **${fmtInt(m.totalTriangles)} triangles** and **${fmtInt(m.totalVertices)} vertices** across ${m.parts.size} groups.\n\n**Heaviest elements:**\n$lines"
            }
            return AssistantMessage(
                isUser = false,
                text = text,
                sourceBadge = badge,
                actions = listOf(
                    AssistantAction.OpenLayersPanel(if (nl) "Open 3D-lagen" else "Open 3D Layers"),
                    AssistantAction.ShowAll3DParts(if (nl) "Alles tonen" else "Show All")
                )
            )
        }

        // Materials & Finishes
        if (listOf("material", "finish", "color", "kleur", "texture", "afwerking", "beton", "concrete", "brick", "wood", "timber", "hout").any { it in q }) {
            val groupedMat = m.parts.groupBy { it.name }.entries
                .sortedByDescending { it.value.sumOf { p -> p.triangleCount } }
                .take(10)
            val lines = groupedMat.joinToString("\n") { (name, parts) ->
                val tris = parts.sumOf { it.triangleCount }
                "• **$name** (${parts.size}× · ${fmtInt(tris)} Δ)"
            }
            val text = if (nl) {
                "Gevonden materialen en herstelde texturen in **${doc.fileName}** (${m.parts.map { it.name }.distinct().size} unieke typen):\n\n$lines"
            } else {
                "Resolved materials & texture names in **${doc.fileName}** (${m.parts.map { it.name }.distinct().size} unique):\n\n$lines"
            }
            return AssistantMessage(
                isUser = false,
                text = text,
                sourceBadge = badge,
                actions = listOf(AssistantAction.OpenFileInspector(if (nl) "Alle materialen" else "All Materials"))
            )
        }

        // BIM Structure / Layers / Folders
        if (listOf("bim", "structure", "structuur", "category", "categorie", "layer", "laag", "lagen", "folder", "map", "element").any { it in q }) {
            val lines = groups.joinToString("\n") { g ->
                val label = ProjectIntelligenceBuilder.categoryLabel(g.category, snapshot.language)
                val vis = g.partIds.count { it in snapshot.visible3dPartIds }
                val tris = g.parts.sumOf { it.triangleCount }
                "• **$label**: $vis/${g.parts.size} zichtbaar · ${fmtInt(tris)} Δ"
            }
            val text = if (nl) {
                "Vellum heeft de geometrie gegroepeerd in **${groups.size} BIM-categorieën**:\n\n$lines"
            } else {
                "Vellum organized the model into **${groups.size} BIM categories**:\n\n$lines"
            }
            val actions = buildList {
                groups.firstOrNull()?.let { first ->
                    val lbl = ProjectIntelligenceBuilder.categoryLabel(first.category, snapshot.language)
                    add(AssistantAction.Solo3DCategory(first.category, if (nl) "Solo $lbl" else "Solo $lbl"))
                }
                add(AssistantAction.OpenLayersPanel(if (nl) "Open 3D-lagen" else "Open 3D Layers"))
                if (snapshot.is3dSoloActive) {
                    add(AssistantAction.ShowAll3DParts(if (nl) "Solo wissen" else "Show All"))
                }
            }
            return AssistantMessage(isUser = false, text = text, sourceBadge = badge, actions = actions)
        }

        // Direct substring search across actual part names if user asked about a specific material/part
        val words = q.split(Regex("[^a-z0-9]+")).filter { it.length >= 3 }
        val directMatches = if (words.isNotEmpty()) {
            m.parts.filter { p -> words.any { w -> p.name.lowercase(Locale.US).contains(w) } }.take(6)
        } else emptyList()

        if (directMatches.isNotEmpty() && !listOf("overview", "summary", "explain", "overzicht", "samenvat", "vertel", "uitleg").any { it in q }) {
            val listText = directMatches.joinToString("\n") {
                val st = if (it.id in snapshot.visible3dPartIds) (if (nl) "Zichtbaar" else "Visible") else (if (nl) "Verborgen" else "Hidden")
                "• **${it.name}** — ${fmtInt(it.triangleCount)} Δ ($st)"
            }
            return AssistantMessage(
                isUser = false,
                text = if (nl) "Gevonden overeenkomsten in het model:\n\n$listText" else "Matching elements in the model:\n\n$listText",
                sourceBadge = badge,
                actions = listOf(AssistantAction.OpenLayersPanel(if (nl) "Open 3D-lagen" else "Open 3D Layers"))
            )
        }

        // Default: Comprehensive Project Overview
        val hiddenCount = (m.parts.size - snapshot.visible3dPartIds.size).coerceAtLeast(0)
        val topCats = groups.take(4).joinToString(", ") { ProjectIntelligenceBuilder.categoryLabel(it.category, snapshot.language) }
        val text = if (nl) {
            "**Overzicht · ${doc.fileName}** (${m.sourceFormatLabel})\n" +
                "• **Opbouw:** ${m.parts.size} geconsolideerde elementen in ${groups.size} categorieën ($topCats)\n" +
                "• **Omvang:** ${fmtF(m.spanX, 1)} × ${fmtF(m.spanZ, 1)} m grondvlak, hoogte ${fmtF(m.spanY, 1)} m · ${fmtInt(m.totalTriangles)} driehoeken\n" +
                "• **Status:** ${snapshot.visible3dPartIds.size} zichtbaar, $hiddenCount verborgen · ${snapshot.saved3dViewpointsCount} opgeslagen standpunt(en)\n\n" +
                "Gebruik de *Snedevlak*-knop om door wanden te snijden, tik op een onderdeel om te inspecteren, of gebruik de snelknoppen hieronder."
        } else {
            "**Project Summary · ${doc.fileName}** (${m.sourceFormatLabel})\n" +
                "• **Structure:** ${m.parts.size} consolidated elements across ${groups.size} BIM categories ($topCats)\n" +
                "• **Dimensions:** ${fmtF(m.spanX, 1)} × ${fmtF(m.spanZ, 1)} m footprint, ${fmtF(m.spanY, 1)} m tall · ${fmtInt(m.totalTriangles)} triangles\n" +
                "• **Visibility:** ${snapshot.visible3dPartIds.size} visible, $hiddenCount hidden · ${snapshot.saved3dViewpointsCount} saved viewpoint(s)\n\n" +
                "You can slice walls with *Section*, tap any mesh to inspect/isolate, or trigger quick actions below."
        }
        return AssistantMessage(
            isUser = false,
            text = text,
            sourceBadge = badge,
            actions = listOfNotNull(
                AssistantAction.OpenFileInspector(if (nl) "Bestandsdetails" else "File Specs"),
                groups.firstOrNull { it.category == Arch3DCategory.ROOFS }?.let {
                    AssistantAction.Hide3DCategory(Arch3DCategory.ROOFS, if (nl) "Verberg Daken" else "Hide Roofs")
                },
                if (hiddenCount > 0) AssistantAction.ShowAll3DParts(if (nl) "Alles tonen" else "Show All") else null
            )
        )
    }

    private fun answerAiPdf(
        q: String,
        doc: LoadedDesignDocument.Ai,
        snapshot: ProjectContextSnapshot,
        nl: Boolean,
        badge: String
    ): AssistantMessage {
        val ai = doc.document
        val board = ai.artboards.getOrNull(snapshot.currentPageIndex) ?: ai.artboards.firstOrNull()
        val scaleStr = snapshot.calibration?.scaleRatio?.let { "1:$it" } ?: (snapshot.calibration?.unitLabel ?: (if (nl) "Niet gekalibreerd" else "Uncalibrated"))

        if (listOf("layer", "laag", "lagen", "struct").any { it in q }) {
            val total = max(snapshot.aiTotalLayers, ai.layers.size)
            val vis = snapshot.aiVisibleLayerIds.size
            val preview = ai.layers.take(8).joinToString("\n") { l ->
                val on = l.objectNumber in snapshot.aiVisibleLayerIds
                val mark = if (on) "✓" else "○"
                "• $mark ${l.name}"
            }
            val text = if (total == 0) {
                if (nl) "Dit PDF/AI-bestand bevat geen losse vectorlagen (OCG's)." else "This PDF/AI file does not expose separate vector layers (OCGs)."
            } else {
                if (nl) "**$vis van $total vectorlagen zichtbaar:**\n\n$preview" else "**$vis of $total vector layers visible:**\n\n$preview"
            }
            return AssistantMessage(
                isUser = false,
                text = text,
                sourceBadge = badge,
                actions = if (total > 0) listOf(AssistantAction.OpenLayersPanel(if (nl) "Open lagenpaneel" else "Open Layers")) else emptyList()
            )
        }

        if (listOf("scale", "schaal", "size", "dimension", "afmeting", "formaat", "measure", "meting", "mm", "pt").any { it in q }) {
            val sizeText = if (board?.widthPt != null && board.heightPt != null) {
                "%.1f × %.1f mm (%.0f × %.0f pt)".format(Locale.US, board.widthPt * 25.4f / 72f, board.heightPt * 25.4f / 72f, board.widthPt, board.heightPt)
            } else "—"
            val text = if (nl) {
                "**Bladformaat & Schaal:**\n• Tekengebied ${snapshot.currentPageIndex + 1}/${ai.pageCount}: **$sizeText**\n• Actieve schaal: **$scaleStr**\n• Opgeslagen metingen: **${snapshot.reviewBundle.measurements.size}**"
            } else {
                "**Sheet Size & Scale:**\n• Artboard ${snapshot.currentPageIndex + 1}/${ai.pageCount}: **$sizeText**\n• Active calibration: **$scaleStr**\n• Saved measurements: **${snapshot.reviewBundle.measurements.size}**"
            }
            return AssistantMessage(
                isUser = false,
                text = text,
                sourceBadge = badge,
                actions = listOf(AssistantAction.Switch2DTool(CanvasToolMode.MEASURE, if (nl) "Meettool openen" else "Open Measure Tool"))
            )
        }

        val text = if (nl) {
            "**Overzicht · ${doc.fileName}** (${doc.format.displayName} ${ai.pdfVersion.orEmpty()})\n" +
                "• **Pagina's:** ${ai.pageCount} (huidige: ${snapshot.currentPageIndex + 1})\n" +
                "• **Lagen:** ${snapshot.aiVisibleLayerIds.size}/${max(snapshot.aiTotalLayers, ai.layers.size)} zichtbaar\n" +
                "• **Schaal:** $scaleStr · **Metingen:** ${snapshot.reviewBundle.measurements.size} · **Pins:** ${snapshot.reviewBundle.issuePins.size}"
        } else {
            "**Summary · ${doc.fileName}** (${doc.format.displayName} ${ai.pdfVersion.orEmpty()})\n" +
                "• **Pages:** ${ai.pageCount} (current: ${snapshot.currentPageIndex + 1})\n" +
                "• **Layers:** ${snapshot.aiVisibleLayerIds.size}/${max(snapshot.aiTotalLayers, ai.layers.size)} visible\n" +
                "• **Scale:** $scaleStr · **Measurements:** ${snapshot.reviewBundle.measurements.size} · **Pins:** ${snapshot.reviewBundle.issuePins.size}"
        }
        return AssistantMessage(
            isUser = false,
            text = text,
            sourceBadge = badge,
            actions = listOf(
                AssistantAction.OpenFileInspector(if (nl) "Volledige bestandsinfo" else "Full File Info"),
                AssistantAction.OpenLayersPanel(if (nl) "Lagenpaneel" else "Layers Panel")
            )
        )
    }

    private fun answerPsd(
        q: String,
        doc: LoadedDesignDocument.Psd,
        snapshot: ProjectContextSnapshot,
        nl: Boolean,
        badge: String
    ): AssistantMessage {
        val psd = doc.document
        val hdr = psd.header
        val layers = psd.layers.filterNot { it.isGroupDivider }
        val text = if (listOf("layer", "laag", "lagen").any { it in q }) {
            val sample = layers.take(8).joinToString("\n") { l ->
                val state = when {
                    l.id in snapshot.psdDimmedLayerIds -> "32%"
                    l.id in snapshot.psdVisibleLayerIds -> "✓"
                    else -> "○"
                }
                "• $state ${l.name} (${l.blendMode})"
            }
            if (nl) "**${snapshot.psdVisibleLayerIds.size}/${layers.size} lagen actief:**\n\n$sample" else "**${snapshot.psdVisibleLayerIds.size}/${layers.size} layers active:**\n\n$sample"
        } else {
            if (nl) {
                "**Photoshop-bestand · ${doc.fileName}**\n• **Resolutie:** ${hdr.width} × ${hdr.height} px (${hdr.colorMode.label} ${hdr.depth}-bit)\n• **Lagen:** ${snapshot.psdVisibleLayerIds.size}/${layers.size} zichtbaar · **Schetsen:** ${snapshot.annotationsCount}"
            } else {
                "**Photoshop Document · ${doc.fileName}**\n• **Resolution:** ${hdr.width} × ${hdr.height} px (${hdr.colorMode.label} ${hdr.depth}-bit)\n• **Layers:** ${snapshot.psdVisibleLayerIds.size}/${layers.size} visible · **Strokes:** ${snapshot.annotationsCount}"
            }
        }
        return AssistantMessage(
            isUser = false,
            text = text,
            sourceBadge = badge,
            actions = listOf(
                AssistantAction.OpenFileInspector(if (nl) "Canvasdetails" else "Full Specs"),
                AssistantAction.OpenLayersPanel(if (nl) "Open lagenpaneel" else "Open Layers")
            )
        )
    }

    private fun answerIndd(
        q: String,
        doc: LoadedDesignDocument.Indd,
        snapshot: ProjectContextSnapshot,
        nl: Boolean,
        badge: String
    ): AssistantMessage {
        val indd = doc.document
        val meta = indd.metadata
        val declared = meta.pageCount ?: indd.pagePreviews.size
        val text = when {
            listOf("font", "letter", "swatch", "kleur", "stalen", "color").any { it in q } -> {
                val fList = meta.fonts.take(8).joinToString(", ").ifBlank { if (nl) "Geen lettertypen vermeld" else "None embedded" }
                val sList = meta.swatches.take(8).joinToString(", ").ifBlank { if (nl) "Geen stalen vermeld" else "None embedded" }
                if (nl) "**Lettertypen (${meta.fonts.size}):** $fList\n\n**Kleurstalen (${meta.swatches.size}):** $sList"
                else "**Fonts (${meta.fonts.size}):** $fList\n\n**Swatches (${meta.swatches.size}):** $sList"
            }
            listOf("page", "pagina", "preview").any { it in q } -> {
                if (nl) "Dit bestand heeft **$declared pagina's** waarvan **${indd.pagePreviews.size} previews** zijn ingesloten. Voor alle pagina's stel in InDesign *Bestandsbeheer → Altijd voorvertoning opslaan → Alle pagina's* in."
                else "This layout declares **$declared pages** with **${indd.pagePreviews.size} embedded previews**. Set InDesign *File Handling → Always Save Preview Images → All Pages* (or use Vellum Bridge) to embed every page."
            }
            else -> {
                if (nl) "**InDesign-layout · ${doc.fileName}**\n• **Tool:** ${meta.creatorTool ?: "Adobe InDesign"}\n• **Pagina's:** ${indd.pagePreviews.size}/$declared previews · **Fonts:** ${meta.fonts.size} · **Stalen:** ${meta.swatches.size}"
                else "**InDesign Layout · ${doc.fileName}**\n• **Creator:** ${meta.creatorTool ?: "Adobe InDesign"}\n• **Pages:** ${indd.pagePreviews.size}/$declared previews · **Fonts:** ${meta.fonts.size} · **Swatches:** ${meta.swatches.size}"
            }
        }
        return AssistantMessage(
            isUser = false,
            text = text,
            sourceBadge = badge,
            actions = listOf(AssistantAction.OpenFileInspector(if (nl) "Volledige XMP-details" else "Full XMP Specs"))
        )
    }

    private fun answerIdml(
        q: String,
        doc: LoadedDesignDocument.Idml,
        snapshot: ProjectContextSnapshot,
        nl: Boolean,
        badge: String
    ): AssistantMessage {
        val idml = doc.document
        val words = idml.stories.sumOf { st -> st.fullText.trim().split(Regex("\\s+")).count { it.isNotBlank() } }
        val snippet = idml.stories.firstOrNull { it.fullText.isNotBlank() }?.fullText?.trim()?.take(180).orEmpty()
        val text = if (listOf("text", "tekst", "story", "verhaal", "word", "woord").any { it in q }) {
            if (nl) "**IDML Tekstinhoud:** ${idml.stories.size} verhalen · ~$words woorden.\n\nVoorbeeld:\n\"$snippet…\""
            else "**IDML Text Content:** ${idml.stories.size} stories · ~$words words.\n\nOpening excerpt:\n\"$snippet…\""
        } else {
            if (nl) "**IDML-pakket · ${doc.fileName}**\n• **Spreads:** ${idml.metadata.spreadCount} · **Pagina's:** ${idml.metadata.pageCount}\n• **Verhalen:** ${idml.stories.size} · **Woorden:** ~$words"
            else "**IDML Package · ${doc.fileName}**\n• **Spreads:** ${idml.metadata.spreadCount} · **Pages:** ${idml.metadata.pageCount}\n• **Stories:** ${idml.stories.size} · **Words:** ~$words"
        }
        return AssistantMessage(
            isUser = false,
            text = text,
            sourceBadge = badge,
            actions = listOf(AssistantAction.OpenFileInspector(if (nl) "Alle statistieken" else "All Statistics"))
        )
    }

    private fun answerGeneric(
        doc: LoadedDesignDocument,
        snapshot: ProjectContextSnapshot,
        nl: Boolean,
        badge: String
    ): AssistantMessage {
        val report = ProjectIntelligenceBuilder.buildInspectorReport(snapshot)
        val summary = report.kpis.joinToString(" · ") { "${it.label}: ${it.value}" }
        val text = if (nl) {
            "**${doc.fileName}** (${report.formatBadge})\n$summary\n\nOpen *Volledige bestandsinfo* hieronder om alle details te bekijken of te kopiëren."
        } else {
            "**${doc.fileName}** (${report.formatBadge})\n$summary\n\nTap *Full File Info* below to inspect or copy every detail."
        }
        return AssistantMessage(
            isUser = false,
            text = text,
            sourceBadge = badge,
            actions = listOf(AssistantAction.OpenFileInspector(if (nl) "Volledige bestandsinfo" else "Full File Info"))
        )
    }
}
