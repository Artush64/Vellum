import Foundation
import Security

enum KeychainRollbackAction: Equatable {
    case restorePrevious
    case deleteNew
}

enum KeychainError: Error, LocalizedError, Equatable {
    case encodingFailed
    case unexpectedData
    case osStatus(OSStatus)
    case verificationFailed
    case rollbackFailed(action: KeychainRollbackAction, verificationError: String, rollbackError: String)

    var errorDescription: String? {
        switch self {
        case .encodingFailed:
            return "Could not encode secret for Keychain storage."
        case .unexpectedData:
            return "Keychain returned unexpected secret data."
        case .osStatus(let status):
            return "Keychain operation failed (OSStatus \(status))."
        case .verificationFailed:
            return "Keychain verification failed after saving the Bridge PIN."
        case .rollbackFailed(let action, let verificationError, let rollbackError):
            switch action {
            case .restorePrevious:
                return "Keychain verification failed (\(verificationError)), and restoring the previous Bridge PIN also failed (\(rollbackError))."
            case .deleteNew:
                return "Keychain verification failed (\(verificationError)), and deleting the newly created Bridge PIN entry also failed (\(rollbackError))."
            }
        }
    }
}

/// Minimal Security-framework Keychain abstraction so credential lifecycle behavior
/// can be verified deterministically in XCTest (Wave 5B) without mocking global state.
protocol SecretKeychainStoring {
    func read(account: String) throws -> String?
    func save(_ value: String, account: String) throws
    func delete(account: String) throws
    func saveAndVerify(_ value: String, account: String) throws
}

extension SecretKeychainStoring {
    /// Saves `value` to Keychain and verifies it via read-back.
    /// Captures the prior value before overwriting so any read-back failure or mismatch
    /// restores the previous value (or deletes the new entry if none existed).
    /// Throws `KeychainError.rollbackFailed` if recovery itself fails.
    func saveAndVerify(_ value: String, account: String) throws {
        let previousValue = try read(account: account)
        try save(value, account: account)
        do {
            let readBack = try read(account: account)
            guard readBack == value else {
                throw KeychainError.verificationFailed
            }
        } catch let verificationError {
            do {
                if let previousValue {
                    try save(previousValue, account: account)
                } else {
                    try delete(account: account)
                }
            } catch let rollbackError {
                throw KeychainError.rollbackFailed(
                    action: previousValue != nil ? .restorePrevious : .deleteNew,
                    verificationError: verificationError.localizedDescription,
                    rollbackError: rollbackError.localizedDescription
                )
            }
            throw verificationError
        }
    }
}

/// Minimal Security-framework Keychain wrapper for storing the Vellum Bridge pairing PIN
/// with `kSecAttrAccessibleWhenUnlockedThisDeviceOnly` (excluded from unencrypted backups
/// and never transferred to other devices).
struct KeychainStore: SecretKeychainStoring {
    let service: String

    init(service: String = "com.vellumstudio.app.secrets") {
        self.service = service
    }

    func read(account: String) throws -> String? {
        let query: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
            kSecAttrAccount as String: account,
            kSecReturnData as String: true,
            kSecMatchLimit as String: kSecMatchLimitOne
        ]
        var item: CFTypeRef?
        let status = SecItemCopyMatching(query as CFDictionary, &item)
        if status == errSecItemNotFound {
            return nil
        }
        guard status == errSecSuccess else {
            throw KeychainError.osStatus(status)
        }
        guard let data = item as? Data, let value = String(data: data, encoding: .utf8) else {
            throw KeychainError.unexpectedData
        }
        return value
    }

    func save(_ value: String, account: String) throws {
        guard let data = value.data(using: .utf8) else {
            throw KeychainError.encodingFailed
        }
        let query: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
            kSecAttrAccount as String: account
        ]
        let attributes: [String: Any] = [
            kSecValueData as String: data,
            kSecAttrAccessible as String: kSecAttrAccessibleWhenUnlockedThisDeviceOnly
        ]

        let updateStatus = SecItemUpdate(query as CFDictionary, attributes as CFDictionary)
        if updateStatus == errSecSuccess {
            return
        }
        if updateStatus != errSecItemNotFound {
            throw KeychainError.osStatus(updateStatus)
        }

        var addQuery = query
        addQuery[kSecValueData as String] = data
        addQuery[kSecAttrAccessible as String] = kSecAttrAccessibleWhenUnlockedThisDeviceOnly
        let addStatus = SecItemAdd(addQuery as CFDictionary, nil)
        if addStatus == errSecDuplicateItem {
            let retryUpdate = SecItemUpdate(query as CFDictionary, attributes as CFDictionary)
            guard retryUpdate == errSecSuccess else {
                throw KeychainError.osStatus(retryUpdate)
            }
            return
        }
        guard addStatus == errSecSuccess else {
            throw KeychainError.osStatus(addStatus)
        }
    }

    func delete(account: String) throws {
        let query: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
            kSecAttrAccount as String: account
        ]
        let status = SecItemDelete(query as CFDictionary)
        guard status == errSecSuccess || status == errSecItemNotFound else {
            throw KeychainError.osStatus(status)
        }
    }
}
