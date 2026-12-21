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

    var appName: String { "Vellum" }
    var openFile: String { language == .nl ? "Bestand openen" : "Open File" }
    var searchHint: String { language == .nl ? "Zoek op bestandsnaam…" : "Search files…" }
    var allFiles: String { language == .nl ? "Alle bestanden" : "All Files" }
    var pinned: String { language == .nl ? "Vastgezet" : "Pinned" }
    var recent: String { language == .nl ? "Recent" : "Recent" }
    var desktopBridge: String { "Desktop Bridge" }
    var settings: String { language == .nl ? "Instellingen" : "Settings" }
    var emptyTitle: String { language == .nl ? "Klaar voor offline review" : "Ready for offline review" }
    var emptySubtitle: String {
        language == .nl
        ? "Open PDF-, AI-, PSD-, InDesign-, SVG-, TIFF- of 3D-bestanden (.obj, .dae, .stl, .usdz), of haal live een Archicad-model op via Wi-Fi."
        : "Open PDF, AI, PSD, InDesign, SVG, TIFF, or 3D files (.obj, .dae, .stl, .usdz), or pull a live Archicad model over Wi-Fi."
    }
    var scanWifi: String { language == .nl ? "Scan Wi-Fi" : "Scan Wi-Fi" }
    var pullLive3d: String { language == .nl ? "Live 3D ophalen" : "Pull Live 3D" }
    var connect: String { language == .nl ? "Verbinden" : "Connect" }
    var connected: String { language == .nl ? "Verbonden" : "Connected" }
    var offlineSavedHint: String {
        language == .nl
        ? "Opgehaalde en geïmporteerde modellen blijven lokaal op je iPad staan en openen altijd 100% offline."
        : "Pulled and imported models stay saved locally on your iPad and open 100% offline anywhere."
    }
    var configureIndd: String {
        language == .nl ? "InDesign-voorvertoning instellen" : "Configure InDesign Previews"
    }
    var darkStudio: String { language == .nl ? "Donkere Studio" : "Dark Studio" }
    var lightStudio: String { language == .nl ? "Lichte Studio" : "Light Studio" }
    var languageLabel: String { language == .nl ? "Taal" : "Language" }
    var pencilOnlyLabel: String { language == .nl ? "Alleen Apple Pencil voor tekenen" : "Apple Pencil only for drawing" }
    var done: String { language == .nl ? "Gereed" : "Done" }
    var clear: String { language == .nl ? "Wissen" : "Clear" }
    var partsLabel: String { language == .nl ? "Onderdelen" : "Parts" }
    var showAll: String { language == .nl ? "Alles tonen" : "Show All" }
    var hideAll: String { language == .nl ? "Alles verbergen" : "Hide All" }
    var gridLabel: String { language == .nl ? "Raster" : "Grid" }
    var shaded: String { language == .nl ? "Schaduw" : "Shaded" }
    var clay: String { language == .nl ? "Klei" : "Clay" }
    var wireframe: String { language == .nl ? "Draad" : "Wire" }
    var markup: String { language == .nl ? "Aantekeningen" : "Markup" }
}
