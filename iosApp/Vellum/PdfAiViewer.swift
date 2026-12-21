import SwiftUI
import PDFKit
import PencilKit

struct PdfAiViewer: View {
    let url: URL
    @EnvironmentObject var store: OfflineLibraryStore
    @State private var document: PDFDocument?
    @State private var currentPageIndex: Int = 0
    @State private var markupMode: Bool = false
    @State private var canvasView = PKCanvasView()
    @State private var undoTick: Int = 0

    var body: some View {
        let p = store.palette
        let s = store.strings
        ZStack {
            p.background.ignoresSafeArea()

            if let doc = document {
                PdfKitRepresentable(
                    document: doc,
                    fileURL: url,
                    store: store,
                    pageIndex: $currentPageIndex,
                    markupEnabled: markupMode,
                    pencilOnly: store.pencilOnlyDrawing,
                    canvasView: canvasView
                )
                .ignoresSafeArea(edges: .bottom)

                VStack {
                    Spacer()
                    HStack(spacing: 12) {
                        Button {
                            withAnimation(.easeInOut(duration: 0.2)) {
                                markupMode.toggle()
                            }
                        } label: {
                            Label(s.markup, systemImage: markupMode ? "pencil.tip.crop.circle.fill" : "pencil.tip.crop.circle")
                                .font(.subheadline.weight(.semibold))
                        }
                        .buttonStyle(.borderedProminent)
                        .tint(markupMode ? p.accent : p.card)
                        .foregroundColor(markupMode ? .black : p.text)
                        .accessibilityLabel(s.markup)
                        .accessibilityHint(markupMode ? "Disable Apple Pencil markup" : "Enable Apple Pencil markup")

                        if markupMode {
                            Button {
                                canvasView.undoManager?.undo()
                                undoTick += 1
                            } label: {
                                Image(systemName: "arrow.uturn.backward")
                            }
                            .buttonStyle(.bordered)
                            .accessibilityLabel("Undo")

                            Button {
                                canvasView.drawing = PKDrawing()
                                try? FileManager.default.removeItem(at: PdfKitRepresentable.drawingFileURL(store: store, fileURL: url, page: currentPageIndex))
                            } label: {
                                Text(s.clear)
                            }
                            .buttonStyle(.bordered)
                            .accessibilityLabel(s.clear)
                        }

                        Divider().frame(height: 22)

                        Button {
                            currentPageIndex = max(0, currentPageIndex - 1)
                        } label: {
                            Image(systemName: "chevron.left")
                        }
                        .disabled(currentPageIndex <= 0)
                        .accessibilityLabel("Previous page")

                        Text("\(currentPageIndex + 1) / \(max(1, doc.pageCount))")
                            .font(.footnote.monospacedDigit())
                            .foregroundColor(p.text)
                            .accessibilityLabel("Page \(currentPageIndex + 1) of \(max(1, doc.pageCount))")

                        Button {
                            currentPageIndex = min(max(0, doc.pageCount - 1), currentPageIndex + 1)
                        } label: {
                            Image(systemName: "chevron.right")
                        }
                        .disabled(currentPageIndex >= doc.pageCount - 1)
                        .accessibilityLabel("Next page")
                    }
                    .padding(.horizontal, 16)
                    .padding(.vertical, 10)
                    .background(.ultraThinMaterial, in: Capsule())
                    .overlay(Capsule().stroke(p.hairline, lineWidth: 1))
                    .padding(.bottom, 20)
                }
            } else {
                ProgressView()
                    .tint(p.accent)
            }
        }
        .onAppear {
            document = PDFDocument(url: url)
        }
    }
}

private struct PdfKitRepresentable: UIViewRepresentable {
    let document: PDFDocument
    let fileURL: URL
    let store: OfflineLibraryStore
    @Binding var pageIndex: Int
    let markupEnabled: Bool
    let pencilOnly: Bool
    let canvasView: PKCanvasView

    static func drawingFileURL(store: OfflineLibraryStore, fileURL: URL, page: Int) -> URL {
        let dir = store.offlineDirectory.appendingPathComponent("markups", isDirectory: true)
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        let safe = fileURL.lastPathComponent.replacingOccurrences(of: "/", with: "_")
        return dir.appendingPathComponent("\(safe)_p\(page).pkdrawing")
    }

    func makeCoordinator() -> Coordinator {
        Coordinator(pageIndex: $pageIndex, fileURL: fileURL, store: store)
    }

    func makeUIView(context: Context) -> UIView {
        let container = UIView()
        let pdfView = PDFView()
        pdfView.translatesAutoresizingMaskIntoConstraints = false
        pdfView.autoScales = true
        pdfView.displayMode = .singlePageContinuous
        pdfView.displayDirection = .vertical
        pdfView.document = document
        container.addSubview(pdfView)

        canvasView.translatesAutoresizingMaskIntoConstraints = false
        canvasView.backgroundColor = .clear
        canvasView.isOpaque = false
        canvasView.drawingPolicy = pencilOnly ? .pencilOnly : .anyInput
        canvasView.isUserInteractionEnabled = markupEnabled
        canvasView.delegate = context.coordinator
        container.addSubview(canvasView)

        NSLayoutConstraint.activate([
            pdfView.leadingAnchor.constraint(equalTo: container.leadingAnchor),
            pdfView.trailingAnchor.constraint(equalTo: container.trailingAnchor),
            pdfView.topAnchor.constraint(equalTo: container.topAnchor),
            pdfView.bottomAnchor.constraint(equalTo: container.bottomAnchor),
            canvasView.leadingAnchor.constraint(equalTo: container.leadingAnchor),
            canvasView.trailingAnchor.constraint(equalTo: container.trailingAnchor),
            canvasView.topAnchor.constraint(equalTo: container.topAnchor),
            canvasView.bottomAnchor.constraint(equalTo: container.bottomAnchor)
        ])

        context.coordinator.pdfView = pdfView
        context.coordinator.loadDrawing(into: canvasView, page: pageIndex)
        context.coordinator.attachNotifications(pdfView: pdfView)
        return container
    }

    func updateUIView(_ uiView: UIView, context: Context) {
        canvasView.drawingPolicy = pencilOnly ? .pencilOnly : .anyInput
        canvasView.isUserInteractionEnabled = markupEnabled
        if context.coordinator.loadedPageIndex != pageIndex {
            context.coordinator.saveDrawing(canvasView.drawing, page: context.coordinator.loadedPageIndex)
            context.coordinator.loadDrawing(into: canvasView, page: pageIndex)
        }
        if let window = uiView.window {
            let picker = PKToolPicker.shared(for: window)
            picker?.setVisible(markupEnabled, forFirstResponder: canvasView)
            picker?.addObserver(canvasView)
            if markupEnabled {
                canvasView.becomeFirstResponder()
            } else {
                canvasView.resignFirstResponder()
            }
        }
        if let pdfView = context.coordinator.pdfView,
           let target = document.page(at: pageIndex),
           pdfView.currentPage != target {
            pdfView.go(to: target)
        }
    }

    final class Coordinator: NSObject, PKCanvasViewDelegate {
        @Binding var pageIndex: Int
        let fileURL: URL
        let store: OfflineLibraryStore
        weak var pdfView: PDFView?
        var loadedPageIndex: Int = -1
        private var isSwitchingPage = false
        private var observer: NSObjectProtocol?

        init(pageIndex: Binding<Int>, fileURL: URL, store: OfflineLibraryStore) {
            _pageIndex = pageIndex
            self.fileURL = fileURL
            self.store = store
        }

        func loadDrawing(into canvasView: PKCanvasView, page: Int) {
            guard page >= 0 else { return }
            isSwitchingPage = true
            defer { isSwitchingPage = false }
            loadedPageIndex = page
            let dest = PdfKitRepresentable.drawingFileURL(store: store, fileURL: fileURL, page: page)
            if let data = try? Data(contentsOf: dest),
               let loaded = try? PKDrawing(data: data) {
                canvasView.drawing = loaded
            } else {
                canvasView.drawing = PKDrawing()
            }
        }

        func saveDrawing(_ drawing: PKDrawing, page: Int) {
            guard page >= 0 else { return }
            let dest = PdfKitRepresentable.drawingFileURL(store: store, fileURL: fileURL, page: page)
            if drawing.strokes.isEmpty {
                try? FileManager.default.removeItem(at: dest)
            } else {
                let data = drawing.dataRepresentation()
                try? data.write(to: dest, options: .atomic)
            }
        }

        func canvasViewDrawingDidChange(_ canvasView: PKCanvasView) {
            guard !isSwitchingPage, loadedPageIndex >= 0 else { return }
            saveDrawing(canvasView.drawing, page: loadedPageIndex)
        }

        func attachNotifications(pdfView: PDFView) {
            observer = NotificationCenter.default.addObserver(
                forName: .PDFViewPageChanged,
                object: pdfView,
                queue: .main
            ) { [weak self, weak pdfView] _ in
                guard let self, let pdfView,
                      let doc = pdfView.document,
                      let page = pdfView.currentPage else { return }
                let idx = doc.index(for: page)
                if idx != NSNotFound && idx != self.pageIndex {
                    self.pageIndex = idx
                }
            }
        }

        deinit {
            if let observer {
                NotificationCenter.default.removeObserver(observer)
            }
        }
    }
}
