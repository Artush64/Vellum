import SwiftUI

enum VellumLanguage: String, CaseIterable, Codable {
    case en
    case nl
}

enum StudioThemeMode: String, CaseIterable, Codable {
    case dark
    case light
}

struct DvPalette {
    let background: Color
    let sidebar: Color
    let card: Color
    let soft: Color
    let hairline: Color
    let accent: Color
    let accentTint: Color
    let text: Color
    let textSecondary: Color
    let textMuted: Color
    let warning: Color

    static let dark = DvPalette(
        background: Color(red: 0.071, green: 0.075, blue: 0.086),   // #121316
        sidebar: Color(red: 0.106, green: 0.114, blue: 0.133),      // #1B1D22
        card: Color(red: 0.133, green: 0.145, blue: 0.173),         // #22252C
        soft: Color(red: 0.165, green: 0.180, blue: 0.216),         // #2A2E37
        hairline: Color.white.opacity(0.09),
        accent: Color(red: 0.431, green: 0.620, blue: 1.000),       // #6E9EFF
        accentTint: Color(red: 0.431, green: 0.620, blue: 1.000).opacity(0.16),
        text: Color(red: 0.918, green: 0.925, blue: 0.937),         // #EAECEF
        textSecondary: Color(red: 0.580, green: 0.612, blue: 0.667),// #949CAA
        textMuted: Color(red: 0.431, green: 0.467, blue: 0.525),
        warning: Color(red: 0.961, green: 0.647, blue: 0.141)
    )

    static let light = DvPalette(
        background: Color(red: 0.957, green: 0.961, blue: 0.969),   // #F4F5F7
        sidebar: Color(red: 0.925, green: 0.933, blue: 0.945),
        card: .white,
        soft: Color(red: 0.945, green: 0.953, blue: 0.969),
        hairline: Color.black.opacity(0.08),
        accent: Color(red: 0.220, green: 0.427, blue: 0.878),       // #386DE0
        accentTint: Color(red: 0.220, green: 0.427, blue: 0.878).opacity(0.12),
        text: Color(red: 0.086, green: 0.098, blue: 0.125),
        textSecondary: Color(red: 0.345, green: 0.376, blue: 0.439),
        textMuted: Color(red: 0.510, green: 0.545, blue: 0.608),
        warning: Color(red: 0.800, green: 0.450, blue: 0.050)
    )
}

struct VellumStrings {
    let language: VellumLanguage

    private func tr(_ key: String) -> String {
        L10n.string(key, language: language)
    }

    private func trf(_ key: String, _ args: CVarArg...) -> String {
        let template = tr(key)
        return String(format: template, locale: Locale(identifier: language.rawValue), arguments: args)
    }

    // App & common
    var appName: String { tr("app.name") }
    var back: String { tr("nav.back") }
    var ok: String { tr("common.ok") }
    var done: String { tr("common.done") }
    var clear: String { tr("common.clear") }
    var delete: String { tr("common.delete") }
    var pin: String { tr("common.pin") }
    var unpin: String { tr("common.unpin") }
    var settings: String { tr("common.settings") }
    var theme: String { tr("common.theme") }

    // Home & library
    var openFile: String { tr("action.open_file") }
    var searchHint: String { tr("home.search_hint") }
    var allFiles: String { tr("home.all_files") }
    var pinned: String { tr("home.pinned") }
    var recent: String { tr("home.recent") }
    var emptyTitle: String { tr("home.empty_title") }
    var emptySubtitle: String { tr("home.empty_subtitle") }
    var importErrorTitle: String { tr("home.import_error_title") }
    func fileSizeKbOffline(_ kb: Int64) -> String { trf("file.size_kb_offline", kb) }
    func fileCardA11y(fileName: String, format: String) -> String {
        trf("a11y.file_card_offline", fileName, format)
    }

    // Settings
    var darkStudio: String { tr("settings.dark_studio") }
    var lightStudio: String { tr("settings.light_studio") }
    var languageLabel: String { tr("settings.language") }
    var pencilOnlyLabel: String { tr("settings.pencil_only") }

    // Vellum Bridge
    var bridgeName: String { tr("bridge.name") }
    var connectToComputer: String { tr("bridge.connect_to_computer") }
    var scanWifi: String { tr("bridge.scan_wifi") }
    var scanningWifi: String { tr("bridge.scanning_wifi") }
    var manualIpPin: String { tr("bridge.manual_ip_pin") }
    var pinPlaceholder: String { tr("bridge.pin_placeholder") }
    var importLive3d: String { tr("bridge.import_live_3d") }
    var connect: String { tr("bridge.connect") }
    var connected: String { tr("bridge.connected") }
    var offlineSavedHint: String { tr("bridge.offline_saved_hint") }
    var configureIndd: String { tr("bridge.configure_indd") }
    func syncFolderCount(_ count: Int) -> String { trf("bridge.sync_folder_count", count) }
    var bridgePinSaveFallback: String { tr("bridge.error.pin_save_fallback") }

    // PDF & Markup
    var markup: String { tr("viewer.markup") }
    var undo: String { tr("viewer.undo") }
    var markupEnableHint: String { tr("a11y.markup_enable_hint") }
    var markupDisableHint: String { tr("a11y.markup_disable_hint") }
    var previousPage: String { tr("a11y.previous_page") }
    var nextPage: String { tr("a11y.next_page") }
    func pageOfTotal(_ page: Int, _ total: Int) -> String { trf("a11y.page_of_total", page, total) }
    func pageNumber(_ page: Int) -> String { trf("a11y.page_number", page) }

    // 3D Viewer
    var partsLabel: String { tr("viewer.parts") }
    func partsCount(_ count: Int) -> String { trf("viewer.parts_count", count) }
    var showAll: String { tr("viewer.show_all") }
    var hideAll: String { tr("viewer.hide_all") }
    var gridLabel: String { tr("viewer.grid") }
    var shaded: String { tr("viewer.shaded") }
    var clay: String { tr("viewer.clay") }
    var wireframe: String { tr("viewer.wireframe") }
    var renderPicker: String { tr("viewer.render_picker") }
    var orthoShort: String { tr("viewer.ortho_short") }
    var perspShort: String { tr("viewer.persp_short") }
    var cameraIso: String { tr("viewer.camera.iso") }
    var cameraTop: String { tr("viewer.camera.top") }
    var cameraFront: String { tr("viewer.camera.front") }
    var cameraSide: String { tr("viewer.camera.side") }
    func elementNumbered(_ number: Int) -> String { trf("viewer.element_numbered", number) }
    func cameraViewA11y(_ name: String) -> String { trf("a11y.camera_view", name) }
    var shadingModeA11y: String { tr("a11y.shading_mode") }
    var orthoProjectionA11y: String { tr("a11y.ortho_projection") }
    var perspProjectionA11y: String { tr("a11y.persp_projection") }

    // Inspectors (SVG / INDD / IDML)
    var svgReadFailed: String { tr("svg.error.read_failed") }
    func svgUnsafeDisplay(_ detail: String) -> String { trf("svg.error.unsafe_display", detail) }
    var inddNoEmbeddedPreview: String { tr("indd.no_embedded_preview") }
    func inddAllPagesLoaded(_ count: Int) -> String { trf("indd.all_pages_loaded", count) }
    func inddPartialPagesLoaded(_ shown: Int, _ total: Int) -> String { trf("indd.partial_pages_loaded", shown, total) }
    func inddPreviewBanner(_ tool: String) -> String { trf("indd.preview_banner", tool) }
    var idmlNoStoryFrames: String { tr("idml.no_story_frames") }
}
