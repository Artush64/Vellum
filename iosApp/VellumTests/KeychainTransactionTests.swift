import XCTest
@testable import Vellum

private final class MockKeychainStore: SecretKeychainStoring {
    var storage: [String: String] = [:]
    var readResults: [Result<String?, Error>] = []
    var saveErrors: [Error?] = []
    var deleteErrors: [Error?] = []

    var readCount = 0
    var saveHistory: [(account: String, value: String)] = []
    var deleteHistory: [String] = []

    func read(account: String) throws -> String? {
        readCount += 1
        if !readResults.isEmpty {
            return try readResults.removeFirst().get()
        }
        return storage[account]
    }

    func save(_ value: String, account: String) throws {
        saveHistory.append((account: account, value: value))
        if !saveErrors.isEmpty, let error = saveErrors.removeFirst() {
            throw error
        }
        storage[account] = value
    }

    func delete(account: String) throws {
        deleteHistory.append(account)
        if !deleteErrors.isEmpty, let error = deleteErrors.removeFirst() {
            throw error
        }
        storage.removeValue(forKey: account)
    }
}

final class KeychainTransactionTests: XCTestCase {
    private let pinAccount = "vellum_bridge_pin"
    private let prefsKey = "vellum_ios_prefs_v1"

    private func makeIsolatedDefaults() throws -> (defaults: UserDefaults, suiteName: String) {
        let suiteName = "com.vellumstudio.tests.\(UUID().uuidString)"
        let defaults = try XCTUnwrap(UserDefaults(suiteName: suiteName))
        defaults.removePersistentDomain(forName: suiteName)
        return (defaults, suiteName)
    }

    // 1. Successful transactional save & verify (initial save + replacing an existing PIN)
    @MainActor
    func testSaveAndVerifySucceedsForInitialSaveAndReplacement() throws {
        let (defaults, suiteName) = try makeIsolatedDefaults()
        defer { defaults.removePersistentDomain(forName: suiteName) }

        let mock = MockKeychainStore()
        let store = OfflineLibraryStore(keychain: mock, userDefaults: defaults)

        let firstOk = store.saveBridgeCredentials(host: "http://192.168.1.10:8765", pin: "1111")
        XCTAssertTrue(firstOk)
        XCTAssertEqual(store.savedBridgeHost, "http://192.168.1.10:8765")
        XCTAssertEqual(store.savedBridgePin, "1111")
        XCTAssertTrue(store.isBridgePinPersisted)
        XCTAssertNil(store.bridgeCredentialError)
        XCTAssertEqual(mock.storage[pinAccount], "1111")
        let firstPrefs = defaults.dictionary(forKey: prefsKey) as? [String: String]
        XCTAssertEqual(firstPrefs?["bridgeHost"], "http://192.168.1.10:8765")
        XCTAssertNil(firstPrefs?["bridgePin"])

        let secondOk = store.saveBridgeCredentials(host: "http://192.168.1.20:8765", pin: "2222")
        XCTAssertTrue(secondOk)
        XCTAssertEqual(store.savedBridgeHost, "http://192.168.1.20:8765")
        XCTAssertEqual(store.savedBridgePin, "2222")
        XCTAssertTrue(store.isBridgePinPersisted)
        XCTAssertNil(store.bridgeCredentialError)
        XCTAssertEqual(mock.storage[pinAccount], "2222")
        let secondPrefs = defaults.dictionary(forKey: prefsKey) as? [String: String]
        XCTAssertEqual(secondPrefs?["bridgeHost"], "http://192.168.1.20:8765")
        XCTAssertNil(secondPrefs?["bridgePin"])
    }

    // 2. Read-back mismatch with existing PIN restores previous value and preserves pairing across relaunch
    @MainActor
    func testReadBackMismatchRestoresPreviousPinAndPreservesPairing() throws {
        let (defaults, suiteName) = try makeIsolatedDefaults()
        defer { defaults.removePersistentDomain(forName: suiteName) }

        let mock = MockKeychainStore()
        let store = OfflineLibraryStore(keychain: mock, userDefaults: defaults)
        XCTAssertTrue(store.saveBridgeCredentials(host: "http://192.168.1.10:8765", pin: "1111"))

        // Pre-write read returns "1111"; post-write read-back returns corrupted value "9999".
        mock.readResults = [.success("1111"), .success("9999")]

        let updated = store.saveBridgeCredentials(host: "http://192.168.1.20:8765", pin: "2222")
        XCTAssertFalse(updated)
        XCTAssertEqual(mock.storage[pinAccount], "1111")
        XCTAssertEqual(store.savedBridgeHost, "http://192.168.1.10:8765")
        XCTAssertEqual(store.savedBridgePin, "1111")
        XCTAssertTrue(store.isBridgePinPersisted)
        XCTAssertEqual(store.bridgeCredentialError, KeychainError.verificationFailed.errorDescription)

        let prefs = defaults.dictionary(forKey: prefsKey) as? [String: String]
        XCTAssertEqual(prefs?["bridgeHost"], "http://192.168.1.10:8765")
        XCTAssertNil(prefs?["bridgePin"])

        // Simulated relaunch pairs original host with restored original PIN.
        let relaunched = OfflineLibraryStore(keychain: mock, userDefaults: defaults)
        XCTAssertEqual(relaunched.savedBridgeHost, "http://192.168.1.10:8765")
        XCTAssertEqual(relaunched.savedBridgePin, "1111")
        XCTAssertTrue(relaunched.isBridgePinPersisted)
    }

    // 3. Read-back error with existing PIN restores previous value and preserves pairing across relaunch
    @MainActor
    func testReadBackErrorRestoresPreviousPinAndPreservesPairing() throws {
        let (defaults, suiteName) = try makeIsolatedDefaults()
        defer { defaults.removePersistentDomain(forName: suiteName) }

        let mock = MockKeychainStore()
        let store = OfflineLibraryStore(keychain: mock, userDefaults: defaults)
        XCTAssertTrue(store.saveBridgeCredentials(host: "http://192.168.1.10:8765", pin: "1111"))

        let readError = KeychainError.osStatus(-25308)
        mock.readResults = [.success("1111"), .failure(readError)]

        let updated = store.saveBridgeCredentials(host: "http://192.168.1.20:8765", pin: "2222")
        XCTAssertFalse(updated)
        XCTAssertEqual(mock.storage[pinAccount], "1111")
        XCTAssertEqual(store.savedBridgeHost, "http://192.168.1.10:8765")
        XCTAssertEqual(store.savedBridgePin, "1111")
        XCTAssertTrue(store.isBridgePinPersisted)
        XCTAssertEqual(store.bridgeCredentialError, readError.errorDescription)

        let relaunched = OfflineLibraryStore(keychain: mock, userDefaults: defaults)
        XCTAssertEqual(relaunched.savedBridgeHost, "http://192.168.1.10:8765")
        XCTAssertEqual(relaunched.savedBridgePin, "1111")
        XCTAssertTrue(relaunched.isBridgePinPersisted)
    }

    // 4. Verification failure with no previous PIN deletes the newly created entry
    @MainActor
    func testVerificationFailureWithNoPreviousPinDeletesNewEntry() throws {
        let (defaults, suiteName) = try makeIsolatedDefaults()
        defer { defaults.removePersistentDomain(forName: suiteName) }

        let mock = MockKeychainStore()
        let store = OfflineLibraryStore(keychain: mock, userDefaults: defaults)
        mock.readResults = [.success(nil), .success("corrupted")]

        let saved = store.saveBridgeCredentials(host: "http://192.168.1.20:8765", pin: "2222")
        XCTAssertFalse(saved)
        XCTAssertNil(mock.storage[pinAccount])
        XCTAssertEqual(mock.deleteHistory, [pinAccount])
        XCTAssertEqual(store.savedBridgeHost, "")
        XCTAssertEqual(store.savedBridgePin, "")
        XCTAssertFalse(store.isBridgePinPersisted)
        XCTAssertNotNil(store.bridgeCredentialError)
        let prefs = defaults.dictionary(forKey: prefsKey) as? [String: String]
        XCTAssertNil(prefs?["bridgeHost"])
    }

    // 5a. Rollback failure when restoring an existing PIN reports explicit rollbackFailed error
    @MainActor
    func testRollbackFailureWhenRestoringExistingPinReportsExplicitError() throws {
        let (defaults, suiteName) = try makeIsolatedDefaults()
        defer { defaults.removePersistentDomain(forName: suiteName) }

        let mock = MockKeychainStore()
        let store = OfflineLibraryStore(keychain: mock, userDefaults: defaults)
        XCTAssertTrue(store.saveBridgeCredentials(host: "http://192.168.1.10:8765", pin: "1111"))

        let restoreError = KeychainError.osStatus(-25291)
        mock.readResults = [.success("1111"), .success("mismatch")]
        mock.saveErrors = [nil, restoreError]

        let updated = store.saveBridgeCredentials(host: "http://192.168.1.20:8765", pin: "2222")
        XCTAssertFalse(updated)
        XCTAssertFalse(store.isBridgePinPersisted)
        XCTAssertEqual(store.savedBridgeHost, "http://192.168.1.10:8765")
        XCTAssertEqual(store.savedBridgePin, "1111")
        let prefs = defaults.dictionary(forKey: prefsKey) as? [String: String]
        XCTAssertEqual(prefs?["bridgeHost"], "http://192.168.1.10:8765")

        let errorMessage = try XCTUnwrap(store.bridgeCredentialError)
        XCTAssertTrue(errorMessage.contains("restoring the previous Bridge PIN also failed"))
        XCTAssertFalse(errorMessage.contains("1111"))
        XCTAssertFalse(errorMessage.contains("2222"))
    }

    // 5b. Rollback failure when deleting a newly created entry reports explicit rollbackFailed error
    func testRollbackFailureWhenDeletingNewEntryReportsExplicitError() {
        let mock = MockKeychainStore()
        let deleteError = KeychainError.osStatus(-25291)
        mock.readResults = [.success(nil), .success("mismatch")]
        mock.deleteErrors = [deleteError]

        XCTAssertThrowsError(try mock.saveAndVerify("2222", account: pinAccount)) { error in
            XCTAssertEqual(
                error as? KeychainError,
                .rollbackFailed(
                    action: .deleteNew,
                    verificationError: KeychainError.verificationFailed.localizedDescription,
                    rollbackError: deleteError.localizedDescription
                )
            )
            let description = error.localizedDescription
            XCTAssertTrue(description.contains("deleting the newly created Bridge PIN entry also failed"))
            XCTAssertFalse(description.contains("restoring the previous Bridge PIN"))
            XCTAssertFalse(description.contains("2222"))
        }
        XCTAssertEqual(mock.deleteHistory, [pinAccount])
    }

    // 6. Initial read failure prevents save and preserves existing credentials and error propagation
    @MainActor
    func testInitialReadFailurePreventsSaveAndPreservesCredentials() throws {
        let (defaults, suiteName) = try makeIsolatedDefaults()
        defer { defaults.removePersistentDomain(forName: suiteName) }

        let mock = MockKeychainStore()
        let store = OfflineLibraryStore(keychain: mock, userDefaults: defaults)
        XCTAssertTrue(store.saveBridgeCredentials(host: "http://192.168.1.10:8765", pin: "1111"))

        mock.saveHistory.removeAll()
        mock.deleteHistory.removeAll()

        let readError = KeychainError.osStatus(-25308)
        mock.readResults = [.failure(readError)]

        let updated = store.saveBridgeCredentials(host: "http://192.168.1.20:8765", pin: "2222")
        XCTAssertFalse(updated)
        XCTAssertTrue(mock.saveHistory.isEmpty)
        XCTAssertTrue(mock.deleteHistory.isEmpty)
        XCTAssertEqual(mock.storage[pinAccount], "1111")
        XCTAssertEqual(store.savedBridgeHost, "http://192.168.1.10:8765")
        XCTAssertEqual(store.savedBridgePin, "1111")
        XCTAssertTrue(store.isBridgePinPersisted)
        XCTAssertEqual(store.bridgeCredentialError, readError.errorDescription)

        let prefs = defaults.dictionary(forKey: prefsKey) as? [String: String]
        XCTAssertEqual(prefs?["bridgeHost"], "http://192.168.1.10:8765")
        XCTAssertNil(prefs?["bridgePin"])

        // Direct call propagates the exact read error without attempting any save.
        mock.readResults = [.failure(readError)]
        XCTAssertThrowsError(try mock.saveAndVerify("2222", account: pinAccount)) { error in
            XCTAssertEqual(error as? KeychainError, readError)
        }
        XCTAssertTrue(mock.saveHistory.isEmpty)
    }

    // 7. Primary save failure skips rollback, preserves existing credentials, and propagates original error
    @MainActor
    func testPrimarySaveFailureSkipsRollbackAndPreservesCredentials() throws {
        let (defaults, suiteName) = try makeIsolatedDefaults()
        defer { defaults.removePersistentDomain(forName: suiteName) }

        let mock = MockKeychainStore()
        let store = OfflineLibraryStore(keychain: mock, userDefaults: defaults)
        XCTAssertTrue(store.saveBridgeCredentials(host: "http://192.168.1.10:8765", pin: "1111"))

        mock.saveHistory.removeAll()
        mock.deleteHistory.removeAll()

        let saveError = KeychainError.osStatus(-25291)
        mock.saveErrors = [saveError]

        let updated = store.saveBridgeCredentials(host: "http://192.168.1.20:8765", pin: "2222")
        XCTAssertFalse(updated)
        XCTAssertEqual(mock.saveHistory.count, 1)
        XCTAssertEqual(mock.saveHistory.first?.value, "2222")
        XCTAssertTrue(mock.deleteHistory.isEmpty)
        XCTAssertEqual(mock.storage[pinAccount], "1111")
        XCTAssertEqual(store.savedBridgeHost, "http://192.168.1.10:8765")
        XCTAssertEqual(store.savedBridgePin, "1111")
        XCTAssertTrue(store.isBridgePinPersisted)
        XCTAssertEqual(store.bridgeCredentialError, saveError.errorDescription)

        let prefs = defaults.dictionary(forKey: prefsKey) as? [String: String]
        XCTAssertEqual(prefs?["bridgeHost"], "http://192.168.1.10:8765")
        XCTAssertNil(prefs?["bridgePin"])

        // Direct call propagates the exact save error without attempting rollback.
        mock.saveHistory.removeAll()
        mock.deleteHistory.removeAll()
        mock.saveErrors = [saveError]
        XCTAssertThrowsError(try mock.saveAndVerify("2222", account: pinAccount)) { error in
            XCTAssertEqual(error as? KeychainError, saveError)
        }
        XCTAssertEqual(mock.saveHistory.count, 1)
        XCTAssertTrue(mock.deleteHistory.isEmpty)
    }
}
