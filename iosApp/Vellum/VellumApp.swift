import SwiftUI

@main
struct VellumApp: App {
    @StateObject private var store = OfflineLibraryStore()

    var body: some Scene {
        WindowGroup {
            HomeView()
                .environmentObject(store)
                .environment(\.locale, store.locale)
        }
    }
}
