import SwiftUI
import UniformTypeIdentifiers

private enum SidebarSection: Hashable {
    case all, pinned, recent
}

struct HomeView: View {
    @EnvironmentObject var store: OfflineLibraryStore

    @State private var section: SidebarSection = .all
    @State private var selectedFormat: DesignFormat?
    @State private var searchQuery = ""
    @State private var openedFile: LocalDesignFile?
    @State private var showImporter = false
    @State private var showBridge = false
    @State private var showSettings = false
    @State private var importError: String?

    private var filteredFiles: [LocalDesignFile] {
        store.files.filter { item in
            let secOk = switch section {
            case .all, .recent: true
            case .pinned: item.isPinned
            }
            let fmtOk = selectedFormat == nil || item.format == selectedFormat
            let qOk = searchQuery.isEmpty || item.fileName.localizedCaseInsensitiveContains(searchQuery)
            return secOk && fmtOk && qOk
        }
    }

    var body: some View {
        let p = store.palette
        let s = store.strings

        NavigationStack {
            if let file = openedFile {
                DocumentViewerHost(file: file) {
                    openedFile = nil
                }
            } else {
                NavigationSplitView {
                    List {
                        HStack(spacing: 10) {
                            Image("BrandMark")
                                .resizable()
                                .frame(width: 30, height: 30)
                                .clipShape(RoundedRectangle(cornerRadius: 8))
                            Text(s.appName)
                                .font(.title3.weight(.semibold))
                        }
                        .listRowBackground(Color.clear)

                        Section {
                            sidebarRow(title: s.allFiles, systemImage: "folder", target: .all, palette: p)
                            sidebarRow(title: s.pinned, systemImage: "pin", target: .pinned, palette: p)
                            sidebarRow(title: s.recent, systemImage: "clock", target: .recent, palette: p)
                        }

                        Section {
                            Button {
                                showBridge = true
                            } label: {
                                Label(s.bridgeName, systemImage: "icloud.and.arrow.down")
                            }
                            Button {
                                showSettings = true
                            } label: {
                                Label(s.settings, systemImage: "gearshape")
                            }
                        }
                    }
                    .navigationTitle(s.appName)
                } detail: {
                    VStack(spacing: 0) {
                        // Top bar + format filters
                        ScrollView(.horizontal, showsIndicators: false) {
                            HStack(spacing: 8) {
                                FilterChip(title: s.allFiles, selected: selectedFormat == nil, palette: p) {
                                    selectedFormat = nil
                                }
                                ForEach(DesignFormat.allCases) { fmt in
                                    FilterChip(title: fmt.rawValue, selected: selectedFormat == fmt, palette: p) {
                                        selectedFormat = fmt
                                    }
                                }
                            }
                            .padding(.horizontal, 20)
                            .padding(.vertical, 12)
                        }

                        if filteredFiles.isEmpty {
                            Spacer()
                            VStack(spacing: 14) {
                                Image(systemName: "doc.viewfinder")
                                    .font(.system(size: 46))
                                    .foregroundColor(p.accent)
                                Text(s.emptyTitle)
                                    .font(.title2.weight(.semibold))
                                    .foregroundColor(p.text)
                                Text(s.emptySubtitle)
                                    .font(.body)
                                    .foregroundColor(p.textSecondary)
                                    .multilineTextAlignment(.center)
                                    .frame(maxWidth: 480)
                                HStack(spacing: 12) {
                                    Button {
                                        showImporter = true
                                    } label: {
                                        Label(s.openFile, systemImage: "plus")
                                    }
                                    .buttonStyle(.borderedProminent)
                                    .tint(p.accent)
                                    .foregroundColor(.black)

                                    Button {
                                        showBridge = true
                                    } label: {
                                        Label(s.connectToComputer, systemImage: "wifi")
                                    }
                                    .buttonStyle(.bordered)
                                }
                            }
                            .padding(32)
                            Spacer()
                        } else {
                            ScrollView {
                                LazyVGrid(
                                    columns: [GridItem(.adaptive(minimum: 220, maximum: 280), spacing: 16)],
                                    spacing: 16
                                ) {
                                    ForEach(filteredFiles) { file in
                                        FileCard(file: file, palette: p, strings: s) {
                                            openedFile = file
                                        } onTogglePin: {
                                            store.togglePin(file)
                                        } onDelete: {
                                            store.removeItem(file)
                                        }
                                    }
                                }
                                .padding(20)
                            }
                        }
                    }
                    .background(p.background.ignoresSafeArea())
                    .searchable(text: $searchQuery, prompt: s.searchHint)
                    .toolbar {
                        ToolbarItemGroup(placement: .primaryAction) {
                            Button {
                                showBridge = true
                            } label: {
                                Label(s.connectToComputer, systemImage: "icloud.and.arrow.down")
                            }
                            Button {
                                showImporter = true
                            } label: {
                                Label(s.openFile, systemImage: "plus")
                            }
                        }
                    }
                }
            }
        }
        .preferredColorScheme(store.themeMode == .dark ? .dark : .light)
        .fileImporter(
            isPresented: $showImporter,
            allowedContentTypes: [
                .pdf, .image, .svg, .tiff, .data,
                UTType(filenameExtension: "ai") ?? .data,
                UTType(filenameExtension: "psd") ?? .data,
                UTType(filenameExtension: "indd") ?? .data,
                UTType(filenameExtension: "idml") ?? .data,
                UTType(filenameExtension: "obj") ?? .data,
                UTType(filenameExtension: "dae") ?? .data,
                UTType(filenameExtension: "stl") ?? .data,
                UTType(filenameExtension: "usdz") ?? .data
            ],
            allowsMultipleSelection: false
        ) { result in
            switch result {
            case .success(let urls):
                if let url = urls.first {
                    do {
                        openedFile = try store.importExternalURL(url)
                    } catch {
                        importError = error.localizedDescription
                    }
                }
            case .failure(let err):
                importError = err.localizedDescription
            }
        }
        .sheet(isPresented: $showBridge) {
            BridgeSyncSheet { imported in
                openedFile = imported
            }
            .environment(\.locale, store.locale)
        }
        .sheet(isPresented: $showSettings) {
            SettingsSheet()
                .environment(\.locale, store.locale)
        }
        .onOpenURL { incoming in
            if let imported = try? store.importExternalURL(incoming) {
                openedFile = imported
            }
        }
        .alert(s.importErrorTitle, isPresented: .constant(importError != nil)) {
            Button(s.ok) { importError = nil }
        } message: {
            Text(importError ?? "")
        }
    }

    private func sidebarRow(
        title: String,
        systemImage: String,
        target: SidebarSection,
        palette: DvPalette
    ) -> some View {
        let isSelected = section == target
        return Button {
            section = target
        } label: {
            Label(title, systemImage: systemImage)
                .foregroundColor(isSelected ? palette.accent : palette.text)
                .frame(maxWidth: .infinity, alignment: .leading)
                .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .listRowBackground(isSelected ? palette.accent.opacity(0.16) : Color.clear)
        .accessibilityAddTraits(isSelected ? .isSelected : [])
    }
}

private struct DocumentViewerHost: View {
    let file: LocalDesignFile
    let onClose: () -> Void
    @EnvironmentObject var store: OfflineLibraryStore

    var body: some View {
        let url = store.urlFor(file)
        let s = store.strings
        Group {
            switch file.format {
            case .pdf, .ai:
                PdfAiViewer(url: url)
            case .model3d:
                Model3DViewer(url: url)
            case .indd:
                InddPreviewInspector(url: url)
            case .idml:
                IdmlTextViewer(url: url)
            case .psd, .svg, .tiff:
                RasterOrSvgViewer(file: file, url: url)
            }
        }
        .navigationTitle(file.fileName)
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .topBarLeading) {
                Button(action: onClose) {
                    Label(s.back, systemImage: "chevron.left")
                }
            }
            ToolbarItem(placement: .topBarTrailing) {
                ShareLink(item: url) {
                    Image(systemName: "square.and.arrow.up")
                }
            }
        }
    }
}

private struct FilterChip: View {
    let title: String
    let selected: Bool
    let palette: DvPalette
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            Text(title)
                .font(.footnote.weight(.semibold))
                .padding(.horizontal, 12)
                .padding(.vertical, 6)
                .background(selected ? palette.accent : palette.card, in: Capsule())
                .foregroundColor(selected ? .black : palette.textSecondary)
                .overlay(Capsule().stroke(palette.hairline, lineWidth: selected ? 0 : 1))
        }
        .accessibilityAddTraits(selected ? .isSelected : [])
    }
}

private struct FileCard: View {
    let file: LocalDesignFile
    let palette: DvPalette
    let strings: VellumStrings
    let onOpen: () -> Void
    let onTogglePin: () -> Void
    let onDelete: () -> Void

    var body: some View {
        Button(action: onOpen) {
            VStack(alignment: .leading, spacing: 10) {
                ZStack(alignment: .topLeading) {
                    RoundedRectangle(cornerRadius: 12)
                        .fill(palette.soft)
                        .frame(height: 126)
                        .overlay(
                            Text(file.format.rawValue)
                                .font(.title2.weight(.bold))
                                .foregroundColor(file.format.badgeColor.opacity(0.65))
                        )
                    Text(file.format.rawValue)
                        .font(.caption2.weight(.bold))
                        .padding(.horizontal, 8)
                        .padding(.vertical, 4)
                        .background(file.format.badgeColor, in: RoundedRectangle(cornerRadius: 6))
                        .foregroundColor(.white)
                        .padding(8)
                }

                Text(file.fileName)
                    .font(.subheadline.weight(.semibold))
                    .foregroundColor(palette.text)
                    .lineLimit(1)

                Text(strings.fileSizeKbOffline(max(1, file.sizeBytes / 1024)))
                    .font(.caption)
                    .foregroundColor(palette.textSecondary)
            }
            .padding(12)
            .background(palette.card, in: RoundedRectangle(cornerRadius: 16))
            .overlay(RoundedRectangle(cornerRadius: 16).stroke(palette.hairline, lineWidth: 1))
        }
        .buttonStyle(.plain)
        .contextMenu {
            Button(file.isPinned ? strings.unpin : strings.pin, systemImage: "pin", action: onTogglePin)
            Button(strings.delete, systemImage: "trash", role: .destructive, action: onDelete)
        }
        .accessibilityElement(children: .combine)
        .accessibilityLabel(strings.fileCardA11y(fileName: file.fileName, format: file.format.rawValue))
    }
}

private struct SettingsSheet: View {
    @EnvironmentObject var store: OfflineLibraryStore
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        let s = store.strings
        NavigationStack {
            Form {
                Picker(s.theme, selection: $store.themeMode) {
                    Text(s.darkStudio).tag(StudioThemeMode.dark)
                    Text(s.lightStudio).tag(StudioThemeMode.light)
                }
                Picker(s.languageLabel, selection: $store.language) {
                    Text("English").tag(VellumLanguage.en)
                    Text("Nederlands").tag(VellumLanguage.nl)
                }
                Toggle(s.pencilOnlyLabel, isOn: $store.pencilOnlyDrawing)
            }
            .navigationTitle(s.settings)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button(s.done) {
                        store.savePrefs()
                        dismiss()
                    }
                }
            }
        }
    }
}
