import XCTest
@testable import Vellum

final class LocalizationParityTests: XCTestCase {
    private let appBundle = Bundle(for: OfflineLibraryStore.self)

    private let allRequiredKeys: [String] = [
        "a11y.camera_view",
        "a11y.file_card_offline",
        "a11y.markup_disable_hint",
        "a11y.markup_enable_hint",
        "a11y.next_page",
        "a11y.ortho_projection",
        "a11y.page_number",
        "a11y.page_of_total",
        "a11y.persp_projection",
        "a11y.previous_page",
        "a11y.shading_mode",
        "action.open_file",
        "app.name",
        "bridge.configure_indd",
        "bridge.connect",
        "bridge.connect_to_computer",
        "bridge.connected",
        "bridge.error.cleartext_lan_only",
        "bridge.error.cross_origin_blocked",
        "bridge.error.file_not_found",
        "bridge.error.http_status",
        "bridge.error.http_status_detail",
        "bridge.error.invalid_3d_response",
        "bridge.error.invalid_filename",
        "bridge.error.invalid_pin",
        "bridge.error.invalid_status",
        "bridge.error.invalid_url",
        "bridge.error.pin_save_fallback",
        "bridge.error.too_many_pin_attempts",
        "bridge.error.unknown_endpoint",
        "bridge.error.url_credentials",
        "bridge.import_live_3d",
        "bridge.info.indd_configured",
        "bridge.manual_ip_pin",
        "bridge.name",
        "bridge.offline_saved_hint",
        "bridge.pin_placeholder",
        "bridge.scan_wifi",
        "bridge.scanning_wifi",
        "bridge.sync_folder_count",
        "common.clear",
        "common.delete",
        "common.done",
        "common.ok",
        "common.pin",
        "common.settings",
        "common.theme",
        "common.unpin",
        "file.size_kb_offline",
        "home.all_files",
        "home.empty_subtitle",
        "home.empty_title",
        "home.import_error_title",
        "home.pinned",
        "home.recent",
        "home.search_hint",
        "idml.no_story_frames",
        "indd.all_pages_loaded",
        "indd.no_embedded_preview",
        "indd.partial_pages_loaded",
        "indd.preview_banner",
        "keychain.error.encoding",
        "keychain.error.os_status",
        "keychain.error.rollback_delete_failed",
        "keychain.error.rollback_restore_failed",
        "keychain.error.unexpected_data",
        "keychain.error.verification_failed",
        "nav.back",
        "settings.dark_studio",
        "settings.language",
        "settings.light_studio",
        "settings.pencil_only",
        "svg.error.dtd_forbidden",
        "svg.error.empty",
        "svg.error.invalid_root",
        "svg.error.invalid_utf8_cdata",
        "svg.error.malformed_xml",
        "svg.error.parse_failed",
        "svg.error.read_failed",
        "svg.error.unsafe_display",
        "viewer.camera.front",
        "viewer.camera.iso",
        "viewer.camera.side",
        "viewer.camera.top",
        "viewer.clay",
        "viewer.element_numbered",
        "viewer.grid",
        "viewer.hide_all",
        "viewer.markup",
        "viewer.ortho_short",
        "viewer.parts",
        "viewer.parts_count",
        "viewer.persp_short",
        "viewer.render_picker",
        "viewer.shaded",
        "viewer.show_all",
        "viewer.undo",
        "viewer.wireframe"
    ]

    func testAllRequiredKeysExistAndAreNonBlankInBothLanguages() {
        for key in allRequiredKeys {
            let en = L10n.string(key, language: .en, in: appBundle)
            let nl = L10n.string(key, language: .nl, in: appBundle)

            XCTAssertFalse(en.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty, "Blank EN value for \(key)")
            XCTAssertFalse(nl.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty, "Blank NL value for \(key)")
            XCTAssertNotEqual(en, key, "Missing EN translation for \(key)")
            XCTAssertNotEqual(nl, key, "Missing NL translation for \(key)")
        }
    }

    func testCanonicalVellumTerminology() {
        XCTAssertEqual(L10n.string("bridge.name", language: .en, in: appBundle), "Vellum Bridge")
        XCTAssertEqual(L10n.string("bridge.name", language: .nl, in: appBundle), "Vellum Bridge")
        XCTAssertEqual(L10n.string("bridge.connect_to_computer", language: .en, in: appBundle), "Connect to computer")
        XCTAssertEqual(L10n.string("bridge.connect_to_computer", language: .nl, in: appBundle), "Verbind met computer")
        XCTAssertEqual(L10n.string("bridge.import_live_3d", language: .en, in: appBundle), "Import live 3D from Archicad")
        XCTAssertEqual(L10n.string("bridge.import_live_3d", language: .nl, in: appBundle), "Live 3D importeren uit Archicad")
        XCTAssertEqual(L10n.string("common.settings", language: .en, in: appBundle), "Settings")
        XCTAssertEqual(L10n.string("common.settings", language: .nl, in: appBundle), "Instellingen")

        XCTAssertFalse(L10n.string("home.empty_subtitle", language: .en, in: appBundle).lowercased().contains("pull"))
        XCTAssertFalse(L10n.string("bridge.offline_saved_hint", language: .en, in: appBundle).lowercased().contains("pulled"))
    }

    func testPluralizedAndFormattedStrings() {
        XCTAssertEqual(L10n.format("bridge.sync_folder_count", language: .en, in: appBundle, 1), "Sync Folder (1 file)")
        XCTAssertEqual(L10n.format("bridge.sync_folder_count", language: .en, in: appBundle, 3), "Sync Folder (3 files)")
        XCTAssertEqual(L10n.format("bridge.sync_folder_count", language: .nl, in: appBundle, 1), "Sync-map (1 bestand)")
        XCTAssertEqual(L10n.format("bridge.sync_folder_count", language: .nl, in: appBundle, 3), "Sync-map (3 bestanden)")

        XCTAssertEqual(L10n.format("a11y.page_of_total", language: .en, in: appBundle, 2, 10), "Page 2 of 10")
        XCTAssertEqual(L10n.format("a11y.page_of_total", language: .nl, in: appBundle, 2, 10), "Pagina 2 van 10")
        XCTAssertEqual(L10n.format("indd.partial_pages_loaded", language: .en, in: appBundle, 2, 8).contains("2"), true)
        XCTAssertEqual(L10n.format("indd.partial_pages_loaded", language: .nl, in: appBundle, 2, 8).contains("8"), true)
        XCTAssertEqual(L10n.format("file.size_kb_offline", language: .en, in: appBundle, 42), "42 KB · Offline")
        XCTAssertEqual(L10n.format("viewer.element_numbered", language: .nl, in: appBundle, 4), "Onderdeel 4")
        XCTAssertEqual(L10n.format("bridge.error.http_status_detail", language: .en, in: appBundle, 401, "Invalid PIN"), "Vellum Bridge error (HTTP 401): Invalid PIN")
        XCTAssertEqual(L10n.format("bridge.error.http_status_detail", language: .nl, in: appBundle, 401, "Invalid PIN"), "Vellum Bridge-fout (HTTP 401): Invalid PIN")
        XCTAssertEqual(L10n.format("a11y.file_card_offline", language: .en, in: appBundle, "Plan.pdf", "PDF"), "Plan.pdf, PDF, available offline")
        XCTAssertEqual(L10n.format("a11y.file_card_offline", language: .nl, in: appBundle, "Plan.pdf", "PDF"), "Plan.pdf, PDF, offline beschikbaar")
        XCTAssertEqual(L10n.format("viewer.parts_count", language: .en, in: appBundle, 5), "Parts (5)")
        XCTAssertEqual(L10n.format("viewer.parts_count", language: .nl, in: appBundle, 5), "Onderdelen (5)")
        XCTAssertEqual(L10n.format("indd.preview_banner", language: .en, in: appBundle, "InDesign"), "InDesign preview (InDesign). Export as PDF for vector zoom.")
        XCTAssertEqual(L10n.format("indd.preview_banner", language: .nl, in: appBundle, "InDesign"), "InDesign-voorvertoning (InDesign). Exporteer als PDF voor vectorzoom.")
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

    @MainActor
    func testLanguagePreferencePersistenceAndImmediateLocaleUpdate() {
        let suiteName = "com.vellumstudio.app.l10n.tests.\(UUID().uuidString)"
        guard let defaults = UserDefaults(suiteName: suiteName) else {
            XCTFail("Failed to create test UserDefaults suite")
            return
        }
        defer { defaults.removePersistentDomain(forName: suiteName) }

        let store = OfflineLibraryStore(keychain: InMemoryTestKeychain(), userDefaults: defaults)
        store.language = .nl
        XCTAssertEqual(store.locale.identifier, "nl")
        XCTAssertEqual(L10n.currentLanguage, .nl)
        store.savePrefs()

        let reloaded = OfflineLibraryStore(keychain: InMemoryTestKeychain(), userDefaults: defaults)
        XCTAssertEqual(reloaded.language, .nl)
        XCTAssertEqual(reloaded.locale.identifier, "nl")

        // Verify exact legacy preference key contract is preserved
        let rawPrefs = defaults.dictionary(forKey: "vellum_ios_prefs_v1") as? [String: String]
        XCTAssertEqual(rawPrefs?["lang"], "nl")
    }

    func testLocalizedErrorsFollowActiveLanguage() {
        let previous = L10n.currentLanguage
        defer { L10n.currentLanguage = previous }

        L10n.currentLanguage = .en
        XCTAssertTrue((SvgSecurityError.emptyInput.errorDescription ?? "").contains("empty"))
        XCTAssertTrue((KeychainError.verificationFailed.errorDescription ?? "").contains("Keychain"))
        XCTAssertEqual(BridgeClient.formatHttpError(statusCode: 500, serverMessage: "  Archicad offline  "), "Vellum Bridge error (HTTP 500): Archicad offline")
        XCTAssertEqual(BridgeClient.formatHttpError(statusCode: 502, serverMessage: "   "), "HTTP 502")
        XCTAssertEqual(BridgeClient.formatHttpError(statusCode: 503, serverMessage: nil), "HTTP 503")
        XCTAssertEqual(SvgSecurityError.malformedXml(L10n.string("svg.error.parse_failed", in: appBundle)).errorDescription, "Malformed SVG XML (parse failed).")

        L10n.currentLanguage = .nl
        XCTAssertTrue((SvgSecurityError.emptyInput.errorDescription ?? "").contains("leeg"))
        XCTAssertTrue((KeychainError.verificationFailed.errorDescription ?? "").contains("Sleutelhanger"))
        XCTAssertEqual(BridgeClient.formatHttpError(statusCode: 500, serverMessage: "  Archicad offline  "), "Vellum Bridge-fout (HTTP 500): Archicad offline")
        XCTAssertEqual(BridgeClient.formatHttpError(statusCode: 502, serverMessage: "   "), "HTTP 502")
        XCTAssertEqual(BridgeClient.formatHttpError(statusCode: 503, serverMessage: nil), "HTTP 503")
        XCTAssertEqual(SvgSecurityError.malformedXml(L10n.string("svg.error.parse_failed", in: appBundle)).errorDescription, "Ongeldige SVG-XML (parsen mislukt).")
    }

    func testBridgeKnownAndUnknownHttpErrorLocalization() {
        let previous = L10n.currentLanguage
        defer { L10n.currentLanguage = previous }

        L10n.currentLanguage = .en
        XCTAssertEqual(
            BridgeClient.formatHttpError(statusCode: 401, errorCode: "invalid_pin", serverMessage: "Invalid pairing PIN"),
            "Invalid pairing PIN. Check the PIN shown in Vellum Bridge."
        )
        XCTAssertEqual(
            BridgeClient.formatHttpError(statusCode: 401, errorCode: nil, serverMessage: "Invalid PIN"),
            "Invalid pairing PIN. Check the PIN shown in Vellum Bridge."
        )
        XCTAssertEqual(
            BridgeClient.formatHttpError(statusCode: 429, errorCode: "too_many_pin_attempts", serverMessage: "Too many failed PIN attempts"),
            "Too many failed PIN attempts. Wait a moment and try again."
        )
        XCTAssertEqual(
            BridgeClient.formatHttpError(statusCode: 429, errorCode: nil, serverMessage: "Too many failed PIN attempts"),
            "Too many failed PIN attempts. Wait a moment and try again."
        )
        XCTAssertEqual(
            BridgeClient.formatHttpError(statusCode: 404, errorCode: "file_not_found", serverMessage: "File not found"),
            "The requested file is no longer available in Vellum Bridge."
        )
        XCTAssertEqual(
            BridgeClient.formatHttpError(statusCode: 400, errorCode: "invalid_filename", serverMessage: "Invalid filename"),
            "Invalid file name."
        )
        XCTAssertEqual(
            BridgeClient.formatHttpError(statusCode: 403, errorCode: "cross_origin_blocked", serverMessage: "Cross-origin POST blocked"),
            "Request blocked by Vellum Bridge security settings."
        )
        XCTAssertEqual(
            BridgeClient.formatHttpError(statusCode: 403, errorCode: nil, serverMessage: "Cross-origin POST blocked"),
            "Vellum Bridge error (HTTP 403): Cross-origin POST blocked"
        )
        XCTAssertEqual(
            BridgeClient.formatHttpError(statusCode: 404, errorCode: "unknown_endpoint", serverMessage: "Unknown endpoint"),
            "This Vellum Bridge version does not support that action."
        )
        XCTAssertEqual(
            BridgeClient.formatHttpError(statusCode: 404, errorCode: nil, serverMessage: "Unknown endpoint"),
            "Vellum Bridge error (HTTP 404): Unknown endpoint"
        )
        XCTAssertEqual(
            BridgeClient.formatHttpError(statusCode: 400, errorCode: "some_future_code", serverMessage: "No active Archicad window"),
            "Vellum Bridge error (HTTP 400): No active Archicad window"
        )
        XCTAssertEqual(
            BridgeClient.formatHttpError(statusCode: 500, errorCode: nil, serverMessage: "  Archicad offline  "),
            "Vellum Bridge error (HTTP 500): Archicad offline"
        )
        XCTAssertEqual(BridgeClient.formatHttpError(statusCode: 502, errorCode: nil, serverMessage: "   "), "HTTP 502")
        XCTAssertEqual(BridgeClient.formatHttpError(statusCode: 503, errorCode: nil, serverMessage: nil), "HTTP 503")

        L10n.currentLanguage = .nl
        XCTAssertEqual(
            BridgeClient.formatHttpError(statusCode: 401, errorCode: "invalid_pin", serverMessage: "Invalid pairing PIN"),
            "Ongeldige koppelcode. Controleer de pincode in Vellum Bridge."
        )
        XCTAssertEqual(
            BridgeClient.formatHttpError(statusCode: 401, errorCode: nil, serverMessage: "Invalid PIN"),
            "Ongeldige koppelcode. Controleer de pincode in Vellum Bridge."
        )
        XCTAssertEqual(
            BridgeClient.formatHttpError(statusCode: 429, errorCode: "too_many_pin_attempts", serverMessage: "Too many failed PIN attempts"),
            "Te veel mislukte pincodepogingen. Wacht even en probeer het opnieuw."
        )
        XCTAssertEqual(
            BridgeClient.formatHttpError(statusCode: 429, errorCode: nil, serverMessage: "Too many failed PIN attempts"),
            "Te veel mislukte pincodepogingen. Wacht even en probeer het opnieuw."
        )
        XCTAssertEqual(
            BridgeClient.formatHttpError(statusCode: 404, errorCode: "file_not_found", serverMessage: "File not found"),
            "Het gevraagde bestand is niet meer beschikbaar in Vellum Bridge."
        )
        XCTAssertEqual(
            BridgeClient.formatHttpError(statusCode: 400, errorCode: "invalid_filename", serverMessage: "Invalid filename"),
            "Ongeldige bestandsnaam."
        )
        XCTAssertEqual(
            BridgeClient.formatHttpError(statusCode: 403, errorCode: "cross_origin_blocked", serverMessage: "Cross-origin POST blocked"),
            "Verzoek geblokkeerd door de beveiligingsinstellingen van Vellum Bridge."
        )
        XCTAssertEqual(
            BridgeClient.formatHttpError(statusCode: 403, errorCode: nil, serverMessage: "Cross-origin POST blocked"),
            "Vellum Bridge-fout (HTTP 403): Cross-origin POST blocked"
        )
        XCTAssertEqual(
            BridgeClient.formatHttpError(statusCode: 404, errorCode: "unknown_endpoint", serverMessage: "Unknown endpoint"),
            "Deze versie van Vellum Bridge ondersteunt deze actie niet."
        )
        XCTAssertEqual(
            BridgeClient.formatHttpError(statusCode: 404, errorCode: nil, serverMessage: "Unknown endpoint"),
            "Vellum Bridge-fout (HTTP 404): Unknown endpoint"
        )
        XCTAssertEqual(
            BridgeClient.formatHttpError(statusCode: 400, errorCode: "some_future_code", serverMessage: "No active Archicad window"),
            "Vellum Bridge-fout (HTTP 400): No active Archicad window"
        )
        XCTAssertEqual(
            BridgeClient.formatHttpError(statusCode: 500, errorCode: nil, serverMessage: "  Archicad offline  "),
            "Vellum Bridge-fout (HTTP 500): Archicad offline"
        )
        XCTAssertEqual(BridgeClient.formatHttpError(statusCode: 502, errorCode: nil, serverMessage: "   "), "HTTP 502")
        XCTAssertEqual(BridgeClient.formatHttpError(statusCode: 503, errorCode: nil, serverMessage: nil), "HTTP 503")
    }
}

private final class InMemoryTestKeychain: SecretKeychainStoring {
    private var values: [String: String] = [:]
    func read(account: String) throws -> String? { values[account] }
    func save(_ value: String, account: String) throws { values[account] = value }
    func delete(account: String) throws { values.removeValue(forKey: account) }
    func saveAndVerify(_ value: String, account: String) throws { values[account] = value }
}
