import Foundation
import SwiftUI

enum DesignFormat: String, Codable, CaseIterable, Identifiable {
    case ai = "AI"
    case pdf = "PDF"
    case psd = "PSD"
    case indd = "INDD"
    case idml = "IDML"
    case svg = "SVG"
    case tiff = "TIF"
    case model3d = "3D"

    var id: String { rawValue }

    var badgeColor: Color {
        switch self {
        case .ai: return Color(red: 1.0, green: 0.604, blue: 0.0)
        case .pdf: return Color(red: 0.914, green: 0.255, blue: 0.255)
        case .psd: return Color(red: 0.192, green: 0.659, blue: 1.0)
        case .indd, .idml: return Color(red: 1.0, green: 0.200, blue: 0.400)
        case .svg: return Color(red: 0.220, green: 0.780, blue: 0.560)
        case .tiff: return Color(red: 0.620, green: 0.450, blue: 0.960)
        case .model3d: return Color(red: 0.431, green: 0.620, blue: 1.0)
        }
    }

    static func detect(fileName: String) -> DesignFormat {
        let ext = (fileName as NSString).pathExtension.lowercased()
        switch ext {
        case "ai": return .ai
        case "pdf": return .pdf
        case "psd": return .psd
        case "indd": return .indd
        case "idml": return .idml
        case "svg": return .svg
        case "tif", "tiff": return .tiff
        case "obj", "dae", "stl", "glb", "gltf", "usdz", "pln", "pla": return .model3d
        default: return .pdf
        }
    }
}

struct LocalDesignFile: Identifiable, Codable, Equatable, Hashable {
    let id: String
    var fileName: String
    var relativeFileName: String
    var format: DesignFormat
    var sizeBytes: Int64
    var modifiedMs: Int64
    var isPinned: Bool
}

struct DiscoveredBridge: Identifiable, Equatable {
    var id: String { "\(host):\(port)" }
    let host: String
    let port: Int
    let machineName: String
    let pinRequired: Bool
    let archicadConnected: Bool
    let archicadInfo: String
    let projectName: String

    var baseUrl: String { "http://\(host):\(port)" }
}

struct BridgeArchicadStatus: Equatable {
    let connected: Bool
    let port: Int
    let productInfo: String
    let projectName: String
    let tapirReady: Bool
}

struct BridgeStatus: Equatable {
    let hostLabel: String
    let watchDir: String
    let archicad: BridgeArchicadStatus
}

struct BridgeFileItem: Identifiable, Equatable {
    var id: String { name }
    let name: String
    let sizeBytes: Int64
    let modifiedMs: Int64
    let format: String
}

struct BridgePull3DResult: Equatable {
    let fileName: String
    let elementCount: Int
    let triangleCount: Int
    let sizeBytes: Int64
    let message: String
}

enum CameraPreset3D: String, CaseIterable {
    case iso = "Iso"
    case top = "Top"
    case front = "Front"
    case side = "Side"
}

enum RenderMode3D: String, CaseIterable {
    case shaded
    case clay
    case wireframe
}

@MainActor
final class OfflineLibraryStore: ObservableObject {
    @Published var files: [LocalDesignFile] = []
    @Published var themeMode: StudioThemeMode = .dark
    @Published var language: VellumLanguage = .en
    @Published var pencilOnlyDrawing: Bool = true
    @Published var savedBridgeHost: String = ""
    @Published var savedBridgePin: String = ""

    private let fm = FileManager.default

    var palette: DvPalette {
        themeMode == .dark ? .dark : .light
    }

    var strings: VellumStrings {
        VellumStrings(language: language)
    }

    var offlineDirectory: URL {
        let docs = fm.urls(for: .documentDirectory, in: .userDomainMask).first!
        let dir = docs.appendingPathComponent("VellumOffline", isDirectory: true)
        if !fm.fileExists(atPath: dir.path) {
            try? fm.createDirectory(at: dir, withIntermediateDirectories: true)
        }
        return dir
    }

    private var indexURL: URL {
        offlineDirectory.appendingPathComponent("library_index.json")
    }

    private let prefsKey = "vellum_ios_prefs_v1"

    init() {
        loadPrefs()
        loadIndex()
    }

    func urlFor(_ item: LocalDesignFile) -> URL {
        offlineDirectory.appendingPathComponent(item.relativeFileName)
    }

    @discardableResult
    func importExternalURL(_ url: URL) throws -> LocalDesignFile {
        let access = url.startAccessingSecurityScopedResource()
        defer { if access { url.stopAccessingSecurityScopedResource() } }
        let fileName = url.lastPathComponent
        let dest = offlineDirectory.appendingPathComponent(fileName)
        if fm.fileExists(atPath: dest.path) {
            try? fm.removeItem(at: dest)
        }
        try fm.copyItem(at: url, to: dest)
        return registerSavedFile(fileName: fileName, fileURL: dest)
    }

    @discardableResult
    func saveDownloadedFile(data: Data, fileName: String) throws -> LocalDesignFile {
        let safeName = (fileName as NSString).lastPathComponent
        let dest = offlineDirectory.appendingPathComponent(safeName)
        try data.write(to: dest, options: .atomic)
        return registerSavedFile(fileName: safeName, fileURL: dest)
    }

    private func registerSavedFile(fileName: String, fileURL: URL) -> LocalDesignFile {
        let attrs = (try? fm.attributesOfItem(atPath: fileURL.path)) ?? [:]
        let size = (attrs[.size] as? NSNumber)?.int64Value ?? 0
        let nowMs = Int64(Date().timeIntervalSince1970 * 1000)
        let wasPinned = files.first(where: { $0.relativeFileName == fileName })?.isPinned ?? false

        files.removeAll { $0.relativeFileName == fileName }
        let item = LocalDesignFile(
            id: fileName,
            fileName: fileName,
            relativeFileName: fileName,
            format: DesignFormat.detect(fileName: fileName),
            sizeBytes: size,
            modifiedMs: nowMs,
            isPinned: wasPinned
        )
        files.insert(item, at: 0)
        saveIndex()
        return item
    }

    func togglePin(_ item: LocalDesignFile) {
        guard let idx = files.firstIndex(where: { $0.id == item.id }) else { return }
        files[idx].isPinned.toggle()
        saveIndex()
    }

    func removeItem(_ item: LocalDesignFile) {
        let fileURL = urlFor(item)
        try? fm.removeItem(at: fileURL)
        files.removeAll { $0.id == item.id }
        saveIndex()
    }

    func saveBridgeCredentials(host: String, pin: String) {
        savedBridgeHost = host
        savedBridgePin = pin
        savePrefs()
    }

    func savePrefs() {
        let dict: [String: String] = [
            "theme": themeMode.rawValue,
            "lang": language.rawValue,
            "pencilOnly": pencilOnlyDrawing ? "1" : "0",
            "bridgeHost": savedBridgeHost,
            "bridgePin": savedBridgePin
        ]
        UserDefaults.standard.set(dict, forKey: prefsKey)
    }

    private func loadPrefs() {
        guard let dict = UserDefaults.standard.dictionary(forKey: prefsKey) as? [String: String] else { return }
        if let t = dict["theme"], let m = StudioThemeMode(rawValue: t) { themeMode = m }
        if let l = dict["lang"], let lang = VellumLanguage(rawValue: l) { language = lang }
        if let p = dict["pencilOnly"] { pencilOnlyDrawing = (p != "0") }
        savedBridgeHost = dict["bridgeHost"] ?? ""
        savedBridgePin = dict["bridgePin"] ?? ""
    }

    private func loadIndex() {
        guard let data = try? Data(contentsOf: indexURL),
              let decoded = try? JSONDecoder().decode([LocalDesignFile].self, from: data) else {
            return
        }
        files = decoded.filter { fm.fileExists(atPath: urlFor($0).path) }
    }

    private func saveIndex() {
        if let data = try? JSONEncoder().encode(files) {
            try? data.write(to: indexURL, options: .atomic)
        }
    }
}
