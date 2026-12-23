import SwiftUI
import SceneKit
import SceneKit.ModelIO
import ModelIO

struct ModelPartItem: Identifiable, Equatable {
    let id: Int
    let name: String
    var isVisible: Bool
}

struct Model3DViewer: View {
    let url: URL
    @EnvironmentObject var store: OfflineLibraryStore

    @State private var scene: SCNScene?
    @State private var parts: [ModelPartItem] = []
    @State private var renderMode: RenderMode3D = .shaded
    @State private var isOrthographic: Bool = false
    @State private var showGrid: Bool = true
    @State private var activePreset: CameraPreset3D? = .iso
    @State private var presetRevision: Int = 0
    @State private var showPartsSheet: Bool = false
    @State private var loadError: String?

    var body: some View {
        let p = store.palette
        let s = store.strings

        ZStack {
            p.background.ignoresSafeArea()

            if let scn = scene {
                SceneKitMetalView(
                    scene: scn,
                    renderMode: renderMode,
                    isOrthographic: isOrthographic,
                    showGrid: showGrid,
                    parts: parts,
                    targetPreset: activePreset,
                    presetRevision: presetRevision,
                    darkBackground: store.themeMode == .dark,
                    onManualOrbit: { activePreset = nil }
                )
                .ignoresSafeArea(edges: .bottom)

                VStack {
                    Spacer()
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 8) {
                            ForEach(CameraPreset3D.allCases, id: \.self) { preset in
                                let label = preset.localizedTitle(s)
                                Button(label) {
                                    activePreset = preset
                                    presetRevision += 1
                                }
                                .buttonStyle(.borderedProminent)
                                .tint(activePreset == preset ? p.accent : p.card)
                                .foregroundColor(activePreset == preset ? .black : p.text)
                                .accessibilityLabel(s.cameraViewA11y(label))
                            }

                            Divider().frame(height: 22)

                            Picker(s.renderPicker, selection: $renderMode) {
                                Text(s.shaded).tag(RenderMode3D.shaded)
                                Text(s.clay).tag(RenderMode3D.clay)
                                Text(s.wireframe).tag(RenderMode3D.wireframe)
                            }
                            .pickerStyle(.segmented)
                            .frame(width: 210)
                            .accessibilityLabel(s.shadingModeA11y)

                            Button {
                                isOrthographic.toggle()
                            } label: {
                                Label(isOrthographic ? s.orthoShort : s.perspShort, systemImage: isOrthographic ? "cube" : "viewfinder")
                            }
                            .buttonStyle(.bordered)
                            .tint(isOrthographic ? p.accent : p.textSecondary)
                            .accessibilityLabel(isOrthographic ? s.orthoProjectionA11y : s.perspProjectionA11y)

                            Divider().frame(height: 22)

                            Button {
                                showGrid.toggle()
                            } label: {
                                Label(s.gridLabel, systemImage: "grid")
                            }
                            .buttonStyle(.bordered)
                            .tint(showGrid ? p.accent : p.textSecondary)
                            .accessibilityLabel(s.gridLabel)

                            Button {
                                showPartsSheet.toggle()
                            } label: {
                                Label(s.partsCount(parts.count), systemImage: "square.stack.3d.up")
                            }
                            .buttonStyle(.bordered)
                            .accessibilityLabel(s.partsLabel)
                        }
                        .padding(.horizontal, 14)
                        .padding(.vertical, 10)
                    }
                    .background(.ultraThinMaterial, in: Capsule())
                    .overlay(Capsule().stroke(p.hairline, lineWidth: 1))
                    .padding(.horizontal, 16)
                    .padding(.bottom, 20)
                }
            } else if let err = loadError {
                VStack(spacing: 12) {
                    Image(systemName: "cube.transparent")
                        .font(.system(size: 40))
                        .foregroundColor(p.accent)
                    Text(err)
                        .foregroundColor(p.textSecondary)
                        .multilineTextAlignment(.center)
                }
                .padding(32)
            } else {
                ProgressView()
                    .tint(p.accent)
            }
        }
        .sheet(isPresented: $showPartsSheet) {
            NavigationStack {
                List {
                    Section {
                        HStack {
                            Button(s.showAll) {
                                for i in parts.indices { parts[i].isVisible = true }
                            }
                            Spacer()
                            Button(s.hideAll) {
                                for i in parts.indices { parts[i].isVisible = false }
                            }
                        }
                    }
                    Section(s.partsLabel) {
                        ForEach($parts) { $part in
                            Toggle(part.name, isOn: $part.isVisible)
                        }
                    }
                }
                .navigationTitle(s.partsLabel)
                .toolbar {
                    ToolbarItem(placement: .confirmationAction) {
                        Button(s.done) { showPartsSheet = false }
                    }
                }
            }
            .presentationDetents([.medium, .large])
        }
        .task(id: url) {
            await load3DModel()
        }
    }

    private func load3DModel() async {
        loadError = nil
        do {
            let loadedScene: SCNScene
            if url.pathExtension.lowercased() == "dae" || url.pathExtension.lowercased() == "usdz" {
                loadedScene = try SCNScene(url: url, options: [.checkConsistency: false])
            } else {
                let asset = MDLAsset(url: url)
                asset.loadTextures()
                loadedScene = SCNScene(mdlAsset: asset)
            }

            let root = loadedScene.rootNode
            let modelHolder = SCNNode()
            modelHolder.name = "VellumModelHolder"
            for child in root.childNodes {
                child.removeFromParentNode()
                modelHolder.addChildNode(child)
            }
            let (minV, maxV) = modelHolder.boundingBox
            let center = SCNVector3(
                (minV.x + maxV.x) * 0.5,
                (minV.y + maxV.y) * 0.5,
                (minV.z + maxV.z) * 0.5
            )
            let spanX = maxV.x - minV.x
            let spanY = maxV.y - minV.y
            let spanZ = maxV.z - minV.z
            let maxSpan = max(0.01, max(spanX, max(spanY, spanZ)))
            let scale: Float = 8.0 / maxSpan
            modelHolder.scale = SCNVector3(scale, scale, scale)
            modelHolder.position = SCNVector3(-center.x * scale, -minV.y * scale, -center.z * scale)
            root.addChildNode(modelHolder)

            // Collect top-level parts for toggling
            var collected: [ModelPartItem] = []
            var idx = 0
            func walk(_ node: SCNNode) {
                if node.geometry != nil {
                    let cleanName = (node.name?.trimmingCharacters(in: .whitespacesAndNewlines)).flatMap { $0.isEmpty ? nil : $0 }
                        ?? store.strings.elementNumbered(idx + 1)
                    node.setValue(idx, forKey: "vellumPartId")
                    collected.append(ModelPartItem(id: idx, name: cleanName, isVisible: true))
                    idx += 1
                }
                for c in node.childNodes { walk(c) }
            }
            walk(modelHolder)

            // Build studio grid + lighting + orbit camera pivot
            let gridNode = Self.makeGridNode(span: 14)
            gridNode.name = "VellumGroundGrid"
            root.addChildNode(gridNode)

            let ambient = SCNNode()
            ambient.light = SCNLight()
            ambient.light?.type = .ambient
            ambient.light?.intensity = 620
            root.addChildNode(ambient)

            let key = SCNNode()
            key.light = SCNLight()
            key.light?.type = .directional
            key.light?.intensity = 820
            key.eulerAngles = SCNVector3(-Float.pi / 3, Float.pi / 4, 0)
            root.addChildNode(key)

            let orbitPivot = SCNNode()
            orbitPivot.name = "VellumOrbitPivot"
            orbitPivot.position = SCNVector3(0, (spanY * scale) * 0.42, 0)
            orbitPivot.eulerAngles = SCNVector3(-26 * Float.pi / 180, 38 * Float.pi / 180, 0)

            let camNode = SCNNode()
            camNode.name = "VellumCamera"
            camNode.camera = SCNCamera()
            camNode.camera?.zNear = 0.05
            camNode.camera?.zFar = 500
            camNode.camera?.fieldOfView = 42
            camNode.position = SCNVector3(0, 0, 14)
            orbitPivot.addChildNode(camNode)
            root.addChildNode(orbitPivot)

            scene = loadedScene
            parts = collected
            activePreset = .iso
            presetRevision += 1
        } catch {
            loadError = error.localizedDescription
        }
    }

    private static func makeGridNode(span: Int) -> SCNNode {
        var vertices: [SCNVector3] = []
        let half = Float(span) * 0.5
        for i in 0...span {
            let t = -half + Float(i)
            vertices.append(SCNVector3(t, 0, -half))
            vertices.append(SCNVector3(t, 0, half))
            vertices.append(SCNVector3(-half, 0, t))
            vertices.append(SCNVector3(half, 0, t))
        }
        let src = SCNGeometrySource(vertices: vertices)
        let indices = Array(0..<Int32(vertices.count))
        let elem = SCNGeometryElement(indices: indices, primitiveType: .line)
        let geo = SCNGeometry(sources: [src], elements: [elem])
        let mat = SCNMaterial()
        mat.diffuse.contents = UIColor(white: 0.62, alpha: 0.28)
        mat.lightingModel = .constant
        geo.materials = [mat]
        return SCNNode(geometry: geo)
    }
}

private struct SceneKitMetalView: UIViewRepresentable {
    let scene: SCNScene
    let renderMode: RenderMode3D
    let isOrthographic: Bool
    let showGrid: Bool
    let parts: [ModelPartItem]
    let targetPreset: CameraPreset3D?
    let presetRevision: Int
    let darkBackground: Bool
    let onManualOrbit: () -> Void

    func makeCoordinator() -> Coordinator {
        Coordinator(onManualOrbit: onManualOrbit)
    }

    func makeUIView(context: Context) -> SCNView {
        let view = SCNView(
            frame: .zero,
            options: [SCNView.Option.preferredRenderingAPI.rawValue: SCNRenderingAPI.metal.rawValue]
        )
        view.scene = scene
        view.allowsCameraControl = false
        view.autoenablesDefaultLighting = false
        view.antialiasingMode = .multisampling4X
        if let cam = scene.rootNode.childNode(withName: "VellumCamera", recursively: true) {
            view.pointOfView = cam
        }

        let orbitPan = UIPanGestureRecognizer(target: context.coordinator, action: #selector(Coordinator.handleOrbit(_:)))
        orbitPan.maximumNumberOfTouches = 1
        view.addGestureRecognizer(orbitPan)

        let truckPan = UIPanGestureRecognizer(target: context.coordinator, action: #selector(Coordinator.handlePan(_:)))
        truckPan.minimumNumberOfTouches = 2
        view.addGestureRecognizer(truckPan)

        let pinch = UIPinchGestureRecognizer(target: context.coordinator, action: #selector(Coordinator.handlePinch(_:)))
        view.addGestureRecognizer(pinch)

        context.coordinator.scnView = view
        return view
    }

    func updateUIView(_ view: SCNView, context: Context) {
        view.scene = scene
        view.backgroundColor = darkBackground
            ? UIColor(red: 0.071, green: 0.075, blue: 0.086, alpha: 1)
            : UIColor(red: 0.957, green: 0.961, blue: 0.969, alpha: 1)

        view.debugOptions = renderMode == .wireframe ? [.showWireframe] : []
        scene.rootNode.childNode(withName: "VellumGroundGrid", recursively: true)?.isHidden = !showGrid
        if let cam = scene.rootNode.childNode(withName: "VellumCamera", recursively: true),
           let camera = cam.camera {
            camera.usesOrthographicProjection = isOrthographic
            camera.orthographicScale = Double(max(1.2, cam.position.z * 0.42))
        }

        let visMap = Dictionary(uniqueKeysWithValues: parts.map { ($0.id, $0.isVisible) })
        if let holder = scene.rootNode.childNode(withName: "VellumModelHolder", recursively: true) {
            holder.enumerateChildNodes { node, _ in
                if let pid = node.value(forKey: "vellumPartId") as? Int,
                   let vis = visMap[pid] {
                    node.isHidden = !vis
                }
                if let mats = node.geometry?.materials {
                    let key = ObjectIdentifier(node)
                    if context.coordinator.originalMaterials[key] == nil {
                        context.coordinator.originalMaterials[key] = mats.map { $0.diffuse.contents }
                    }
                    let originals = context.coordinator.originalMaterials[key] ?? []
                    for (idx, mat) in mats.enumerated() {
                        if renderMode == .clay {
                            mat.diffuse.contents = UIColor(red: 0.90, green: 0.89, blue: 0.87, alpha: 1)
                        } else if idx < originals.count, let orig = originals[idx] {
                            mat.diffuse.contents = orig
                        }
                    }
                }
            }
        }

        if let preset = targetPreset, context.coordinator.lastPresetRevision != presetRevision {
            context.coordinator.lastPresetRevision = presetRevision
            applyAnimatedPreset(preset, in: scene)
        }
    }

    private func applyAnimatedPreset(_ preset: CameraPreset3D, in scene: SCNScene) {
        guard let pivot = scene.rootNode.childNode(withName: "VellumOrbitPivot", recursively: true),
              let cam = scene.rootNode.childNode(withName: "VellumCamera", recursively: true) else { return }

        let (yawDeg, pitchDeg): (Float, Float) = switch preset {
        case .iso: (38, 26)
        case .top: (0, 86)
        case .front: (0, 4)
        case .side: (90, 4)
        }

        SCNTransaction.begin()
        SCNTransaction.animationDuration = 0.24
        SCNTransaction.animationTimingFunction = CAMediaTimingFunction(name: .easeInEaseOut)
        pivot.eulerAngles = SCNVector3(-pitchDeg * .pi / 180, yawDeg * .pi / 180, 0)
        cam.position = SCNVector3(0, 0, 14)
        cam.camera?.orthographicScale = Double(14.0 * 0.42)
        SCNTransaction.commit()
    }

    final class Coordinator: NSObject {
        weak var scnView: SCNView?
        let onManualOrbit: () -> Void
        var lastPresetRevision: Int = -1
        var originalMaterials: [ObjectIdentifier: [Any?]] = [:]
        private var lastPanPoint: CGPoint = .zero
        private var startDist: Float = 14

        init(onManualOrbit: @escaping () -> Void) {
            self.onManualOrbit = onManualOrbit
        }

        @objc func handleOrbit(_ g: UIPanGestureRecognizer) {
            guard let view = scnView,
                  let pivot = view.scene?.rootNode.childNode(withName: "VellumOrbitPivot", recursively: true) else { return }
            let pt = g.translation(in: view)
            if g.state == .began {
                lastPanPoint = pt
                onManualOrbit()
                return
            }
            let dx = Float(pt.x - lastPanPoint.x)
            let dy = Float(pt.y - lastPanPoint.y)
            lastPanPoint = pt
            let newYaw = pivot.eulerAngles.y - dx * 0.008
            let newPitch = max(-86 * .pi / 180, min(86 * .pi / 180, pivot.eulerAngles.x - dy * 0.008))
            pivot.eulerAngles = SCNVector3(newPitch, newYaw, 0)
        }

        @objc func handlePan(_ g: UIPanGestureRecognizer) {
            guard let view = scnView,
                  let pivot = view.scene?.rootNode.childNode(withName: "VellumOrbitPivot", recursively: true) else { return }
            let pt = g.translation(in: view)
            if g.state == .began {
                lastPanPoint = pt
                onManualOrbit()
                return
            }
            let dx = Float(pt.x - lastPanPoint.x) * 0.012
            let dy = Float(pt.y - lastPanPoint.y) * 0.012
            lastPanPoint = pt
            pivot.position.x -= dx
            pivot.position.y += dy
        }

        @objc func handlePinch(_ g: UIPinchGestureRecognizer) {
            guard let view = scnView,
                  let cam = view.scene?.rootNode.childNode(withName: "VellumCamera", recursively: true) else { return }
            if g.state == .began {
                startDist = cam.position.z
                onManualOrbit()
                return
            }
            let nextZ = max(2.2, min(42.0, startDist / Float(max(0.1, g.scale))))
            cam.position.z = nextZ
            cam.camera?.orthographicScale = Double(max(1.2, nextZ * 0.42))
        }
    }
}
