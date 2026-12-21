import SwiftUI

struct BridgeSyncSheet: View {
    @EnvironmentObject var store: OfflineLibraryStore
    @Environment(\.dismiss) private var dismiss

    let onOpenedLocalFile: (LocalDesignFile) -> Void

    @State private var hostInput: String = ""
    @State private var pinInput: String = ""
    @State private var discovered: [DiscoveredBridge] = []
    @State private var isScanning = false
    @State private var isConnecting = false
    @State private var isPulling3D = false
    @State private var showManual = false
    @State private var status: BridgeStatus?
    @State private var files: [BridgeFileItem] = []
    @State private var errorMsg: String?
    @State private var infoMsg: String?

    var body: some View {
        let p = store.palette
        let s = store.strings
        NavigationStack {
            List {
                Section {
                    HStack {
                        Text(isScanning ? (store.language == .nl ? "Zoeken op Wi-Fi…" : "Scanning Wi-Fi…") : s.desktopBridge)
                            .font(.subheadline.weight(.semibold))
                        Spacer()
                        Button {
                            Task { await scanWifi(autoConnect: false) }
                        } label: {
                            Label(s.scanWifi, systemImage: "wifi")
                        }
                        .accessibilityLabel(s.scanWifi)
                    }

                    ForEach(discovered) { item in
                        Button {
                            hostInput = item.baseUrl
                            if item.pinRequired && pinInput.isEmpty {
                                showManual = true
                            } else {
                                Task { await connect(url: item.baseUrl, pin: item.pinRequired ? pinInput : "") }
                            }
                        } label: {
                            HStack(spacing: 12) {
                                Image(systemName: "desktopcomputer")
                                    .foregroundColor(item.archicadConnected ? .green : p.accent)
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(item.machineName).foregroundColor(p.text)
                                    Text(item.archicadConnected ? "\(item.host) · \(item.archicadInfo)" : item.host)
                                        .font(.caption)
                                        .foregroundColor(p.textSecondary)
                                }
                                Spacer()
                                Text(status?.hostLabel == "\(item.host):\(item.port)" ? s.connected : s.connect)
                                    .font(.caption.weight(.semibold))
                                    .foregroundColor(p.accent)
                            }
                        }
                    }

                    DisclosureGroup(store.language == .nl ? "Handmatig IP / PIN" : "Manual IP / PIN", isExpanded: $showManual) {
                        TextField("http://192.168.1.42:8765", text: $hostInput)
                            .textInputAutocapitalization(.never)
                            .autocorrectionDisabled()
                        SecureField("PIN (optional)", text: $pinInput)
                        Button(s.connect) {
                            Task { await connect(url: hostInput, pin: pinInput) }
                        }
                        .disabled(isConnecting || hostInput.trimmingCharacters(in: .whitespaces).isEmpty)
                    }
                }

                if let st = status {
                    Section {
                        HStack {
                            Circle()
                                .fill(st.archicad.connected ? Color.green : Color.orange)
                                .frame(width: 9, height: 9)
                            Text(st.archicad.connected ? st.archicad.productInfo : st.hostLabel)
                                .font(.subheadline.weight(.medium))
                        }

                        if st.archicad.connected && st.archicad.tapirReady {
                            Button {
                                Task { await pull3D() }
                            } label: {
                                HStack {
                                    Label(s.pullLive3d, systemImage: "square.and.arrow.down.on.square")
                                    Spacer()
                                    if isPulling3D { ProgressView() }
                                }
                            }
                            .disabled(isPulling3D)
                        }

                        Button(s.configureIndd) {
                            Task { await optimizeIndesign() }
                        }

                        Text(s.offlineSavedHint)
                            .font(.caption)
                            .foregroundColor(p.textSecondary)
                    }

                    if !files.isEmpty {
                        Section("Sync Folder (\(files.count))") {
                            ForEach(files) { f in
                                Button {
                                    Task { await openSynced(f.name) }
                                } label: {
                                    HStack {
                                        VStack(alignment: .leading) {
                                            Text(f.name).foregroundColor(p.text)
                                            Text("\(f.format) · \(max(1, f.sizeBytes / 1024)) KB")
                                                .font(.caption)
                                                .foregroundColor(p.textSecondary)
                                        }
                                        Spacer()
                                        Image(systemName: "arrow.down.circle")
                                            .foregroundColor(p.accent)
                                    }
                                }
                            }
                        }
                    }
                }

                if let err = errorMsg {
                    Section {
                        Text(err).foregroundColor(.red).font(.footnote)
                    }
                }
                if let msg = infoMsg {
                    Section {
                        Text(msg).foregroundColor(p.accent).font(.footnote)
                    }
                }
            }
            .navigationTitle(s.desktopBridge)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button(s.done) { dismiss() }
                }
            }
        }
        .task {
            hostInput = store.savedBridgeHost
            pinInput = store.savedBridgePin
            if !hostInput.isEmpty {
                await connect(url: hostInput, pin: pinInput)
                await scanWifi(autoConnect: false)
            } else {
                await scanWifi(autoConnect: true)
            }
        }
    }

    private func scanWifi(autoConnect: Bool) async {
        isScanning = true
        let found = await BridgeClient.discoverBridges()
        isScanning = false
        discovered = found
        if autoConnect && status == nil, let single = found.first, found.count == 1, !single.pinRequired {
            hostInput = single.baseUrl
            await connect(url: single.baseUrl, pin: "")
        } else if found.isEmpty && hostInput.isEmpty {
            showManual = true
        }
    }

    private func connect(url: String, pin: String) async {
        isConnecting = true
        errorMsg = nil
        infoMsg = nil
        do {
            let st = try await BridgeClient.fetchStatus(baseUrl: url, pin: pin)
            let list = try await BridgeClient.fetchFiles(baseUrl: url, pin: pin)
            guard store.saveBridgeCredentials(host: url, pin: pin) else {
                status = nil
                files = []
                showManual = true
                errorMsg = store.bridgeCredentialError ?? "Could not securely save Bridge PIN to Keychain."
                isConnecting = false
                return
            }
            status = st
            files = list
            showManual = false
        } catch {
            status = nil
            errorMsg = error.localizedDescription
        }
        isConnecting = false
    }

    private func pull3D() async {
        isPulling3D = true
        errorMsg = nil
        do {
            let res = try await BridgeClient.pullLiveArchicad3D(baseUrl: hostInput, pin: pinInput)
            let data = try await BridgeClient.downloadFile(baseUrl: hostInput, pin: pinInput, fileName: res.fileName)
            let local = try store.saveDownloadedFile(data: data, fileName: res.fileName)
            isPulling3D = false
            dismiss()
            onOpenedLocalFile(local)
        } catch {
            errorMsg = error.localizedDescription
            isPulling3D = false
        }
    }

    private func optimizeIndesign() async {
        errorMsg = nil
        do {
            infoMsg = try await BridgeClient.configureIndesignPreviews(baseUrl: hostInput, pin: pinInput)
        } catch {
            errorMsg = error.localizedDescription
        }
    }

    private func openSynced(_ name: String) async {
        do {
            let data = try await BridgeClient.downloadFile(baseUrl: hostInput, pin: pinInput, fileName: name)
            let local = try store.saveDownloadedFile(data: data, fileName: name)
            dismiss()
            onOpenedLocalFile(local)
        } catch {
            errorMsg = error.localizedDescription
        }
    }
}
