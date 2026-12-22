import Foundation

/// Minimal native localization helper backed by compiled `.xcstrings` / `.lproj` bundles.
/// Supports explicit runtime language switching (independent of the system locale) without
/// force-unwraps or third-party dependencies.
enum L10n {
    static func bundle(for language: VellumLanguage, in baseBundle: Bundle = .main) -> Bundle {
        guard let path = baseBundle.path(forResource: language.rawValue, ofType: "lproj"),
              let localized = Bundle(path: path) else {
            return baseBundle
        }
        return localized
    }

    static func string(
        _ key: String,
        language: VellumLanguage,
        table: String = "Localizable",
        in baseBundle: Bundle = .main
    ) -> String {
        let targetBundle = bundle(for: language, in: baseBundle)
        return targetBundle.localizedString(forKey: key, value: key, table: table)
    }

    static func format(
        _ key: String,
        language: VellumLanguage,
        table: String = "Localizable",
        in baseBundle: Bundle = .main,
        _ args: CVarArg...
    ) -> String {
        let template = string(key, language: language, table: table, in: baseBundle)
        let locale = Locale(identifier: language.rawValue)
        return String(format: template, locale: locale, arguments: args)
    }

    static func detectSystemLanguage(
        preferredLanguages: [String] = Locale.preferredLanguages
    ) -> VellumLanguage {
        guard let first = preferredLanguages.first?.lowercased() else {
            return .en
        }
        return first.hasPrefix("nl") ? .nl : .en
    }
}
