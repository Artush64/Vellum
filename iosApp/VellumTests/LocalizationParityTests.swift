import XCTest
@testable import Vellum

final class LocalizationParityTests: XCTestCase {
    private let appBundle = Bundle(for: OfflineLibraryStore.self)

    func testEnglishAndDutchFoundationLookups() {
        XCTAssertEqual(L10n.string("action.open_file", language: .en, in: appBundle), "Open File")
        XCTAssertEqual(L10n.string("action.open_file", language: .nl, in: appBundle), "Bestand openen")

        XCTAssertEqual(L10n.string("bridge.connect_to_computer", language: .en, in: appBundle), "Connect to computer")
        XCTAssertEqual(L10n.string("bridge.connect_to_computer", language: .nl, in: appBundle), "Verbind met computer")

        XCTAssertEqual(L10n.string("bridge.import_live_3d", language: .en, in: appBundle), "Import live 3D from Archicad")
        XCTAssertEqual(L10n.string("bridge.import_live_3d", language: .nl, in: appBundle), "Live 3D importeren uit Archicad")

        XCTAssertEqual(L10n.string("common.settings", language: .en, in: appBundle), "Settings")
        XCTAssertEqual(L10n.string("common.settings", language: .nl, in: appBundle), "Instellingen")
    }

    func testPluralizedSyncFolderCount() {
        let enOne = L10n.format("bridge.sync_folder_count", language: .en, in: appBundle, 1)
        let enMany = L10n.format("bridge.sync_folder_count", language: .en, in: appBundle, 3)
        XCTAssertEqual(enOne, "Sync Folder (1 file)")
        XCTAssertEqual(enMany, "Sync Folder (3 files)")

        let nlOne = L10n.format("bridge.sync_folder_count", language: .nl, in: appBundle, 1)
        let nlMany = L10n.format("bridge.sync_folder_count", language: .nl, in: appBundle, 3)
        XCTAssertEqual(nlOne, "Sync-map (1 bestand)")
        XCTAssertEqual(nlMany, "Sync-map (3 bestanden)")
    }

    func testInfoPlistPermissionDescriptionIsLocalized() {
        let enDesc = L10n.string("NSLocalNetworkUsageDescription", language: .en, table: "InfoPlist", in: appBundle)
        let nlDesc = L10n.string("NSLocalNetworkUsageDescription", language: .nl, table: "InfoPlist", in: appBundle)

        XCTAssertFalse(enDesc.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
        XCTAssertFalse(nlDesc.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
        XCTAssertNotEqual(enDesc, "NSLocalNetworkUsageDescription")
        XCTAssertNotEqual(nlDesc, "NSLocalNetworkUsageDescription")
        XCTAssertNotEqual(enDesc, nlDesc)
    }

    func testSystemLanguageDetection() {
        XCTAssertEqual(L10n.detectSystemLanguage(preferredLanguages: ["nl-BE", "en-US"]), .nl)
        XCTAssertEqual(L10n.detectSystemLanguage(preferredLanguages: ["nl-NL"]), .nl)
        XCTAssertEqual(L10n.detectSystemLanguage(preferredLanguages: ["en-US"]), .en)
        XCTAssertEqual(L10n.detectSystemLanguage(preferredLanguages: ["fr-BE"]), .en)
        XCTAssertEqual(L10n.detectSystemLanguage(preferredLanguages: []), .en)
    }
}
