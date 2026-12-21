import SwiftUI
import PencilKit
import WebKit
import Compression

struct RasterOrSvgViewer: View {
    let file: LocalDesignFile
    let url: URL
    @EnvironmentObject var store: OfflineLibraryStore
    @State private var uiImage: UIImage?
    @State private var svgContent: String?
    @State private var markupMode = false
    @State private var canvasView = PKCanvasView()

    var body: some View {
        let p = store.palette
        let s = store.strings
        ZStack {
            p.background.ignoresSafeArea()

            if file.format == .svg, let svg = svgContent {
                SvgWebView(svgHtml: svg)
                    .ignoresSafeArea(edges: .bottom)
            } else if let img = uiImage {
                ZoomableImageWithPencil(
                    image: img,
                    markupEnabled: markupMode,
                    pencilOnly: store.pencilOnlyDrawing,
                    canvasView: canvasView
                )
            } else {
                ProgressView().tint(p.accent)
            }

            if file.format != .svg {
                VStack {
                    Spacer()
                    HStack(spacing: 12) {
                        Button {
                            markupMode.toggle()
                        } label: {
                            Label(s.markup, systemImage: markupMode ? "pencil.tip.crop.circle.fill" : "pencil.tip.crop.circle")
                        }
                        .buttonStyle(.borderedProminent)
                        .tint(markupMode ? p.accent : p.card)
                        .foregroundColor(markupMode ? .black : p.text)
                        if markupMode {
                            Button(s.clear) { canvasView.drawing = PKDrawing() }
                                .buttonStyle(.bordered)
                        }
                    }
                    .padding(.horizontal, 16)
                    .padding(.vertical, 10)
                    .background(.ultraThinMaterial, in: Capsule())
                    .padding(.bottom, 20)
                }
            }
        }
        .task(id: url) {
            if file.format == .svg, let text = try? String(contentsOf: url, encoding: .utf8) {
                svgContent = """
                <html><head><meta name="viewport" content="width=device-width,initial-scale=1.0,maximum-scale=8.0,user-scalable=yes">
                <style>html,body{margin:0;padding:16px;background:transparent;display:flex;align-items:center;justify-content:center;min-height:100vh;}svg{max-width:100%;height:auto;}</style>
                </head><body>\(text)</body></html>
                """
            } else if let data = try? Data(contentsOf: url) {
                uiImage = UIImage(data: data)
            }
        }
    }
}

private struct SvgWebView: UIViewRepresentable {
    let svgHtml: String
    func makeUIView(context: Context) -> WKWebView {
        let wv = WKWebView()
        wv.isOpaque = false
        wv.backgroundColor = .clear
        return wv
    }
    func updateUIView(_ uiView: WKWebView, context: Context) {
        uiView.loadHTMLString(svgHtml, baseURL: nil)
    }
}

private struct ZoomableImageWithPencil: UIViewRepresentable {
    let image: UIImage
    let markupEnabled: Bool
    let pencilOnly: Bool
    let canvasView: PKCanvasView

    func makeCoordinator() -> Coordinator { Coordinator() }

    func makeUIView(context: Context) -> UIScrollView {
        let scroll = UIScrollView()
        scroll.minimumZoomScale = 0.5
        scroll.maximumZoomScale = 8.0
        scroll.delegate = context.coordinator

        let content = UIView(frame: CGRect(origin: .zero, size: image.size))
        let iv = UIImageView(image: image)
        iv.frame = content.bounds
        iv.contentMode = .scaleAspectFit
        content.addSubview(iv)

        canvasView.frame = content.bounds
        canvasView.backgroundColor = .clear
        canvasView.isOpaque = false
        content.addSubview(canvasView)

        scroll.addSubview(content)
        scroll.contentSize = image.size
        context.coordinator.contentView = content
        return scroll
    }

    func updateUIView(_ scroll: UIScrollView, context: Context) {
        canvasView.drawingPolicy = pencilOnly ? .pencilOnly : .anyInput
        canvasView.isUserInteractionEnabled = markupEnabled
        if scroll.bounds.width > 0 && context.coordinator.didFitOnce == false {
            let sx = scroll.bounds.width / max(1, image.size.width)
            let sy = scroll.bounds.height / max(1, image.size.height)
            let fit = min(sx, sy) * 0.94
            scroll.minimumZoomScale = min(fit, 0.5)
            scroll.zoomScale = fit
            context.coordinator.didFitOnce = true
        }
    }

    final class Coordinator: NSObject, UIScrollViewDelegate {
        var contentView: UIView?
        var didFitOnce = false
        func viewForZooming(in scrollView: UIScrollView) -> UIView? { contentView }
    }
}

// MARK: - InDesign (.indd) Multi-Page Preview & Metadata Inspector

struct InddPreviewInspector: View {
    let url: URL
    @EnvironmentObject var store: OfflineLibraryStore
    @State private var previews: [UIImage] = []
    @State private var pageCountMeta: Int?
    @State private var selectedPage: Int = 0
    @State private var creatorTool: String = ""

    var body: some View {
        let p = store.palette
        ZStack {
            p.background.ignoresSafeArea()

            VStack(spacing: 14) {
                if !previews.isEmpty {
                    Image(uiImage: previews[min(selectedPage, previews.count - 1)])
                        .resizable()
                        .scaledToFit()
                        .frame(maxWidth: .infinity, maxHeight: .infinity)
                        .clipShape(RoundedRectangle(cornerRadius: 12))
                        .padding(16)

                    if previews.count > 1 {
                        ScrollView(.horizontal, showsIndicators: false) {
                            HStack(spacing: 10) {
                                ForEach(previews.indices, id: \.self) { idx in
                                    Button {
                                        selectedPage = idx
                                    } label: {
                                        Image(uiImage: previews[idx])
                                            .resizable()
                                            .scaledToFill()
                                            .frame(width: 64, height: 84)
                                            .clipShape(RoundedRectangle(cornerRadius: 8))
                                            .overlay(
                                                RoundedRectangle(cornerRadius: 8)
                                                    .stroke(selectedPage == idx ? p.accent : p.hairline, lineWidth: selectedPage == idx ? 2.5 : 1)
                                            )
                                    }
                                    .accessibilityLabel("Page \(idx + 1)")
                                }
                            }
                            .padding(.horizontal, 16)
                        }
                        .frame(height: 92)
                    }

                    previewBanner(p: p)
                        .padding(.horizontal, 16)
                        .padding(.bottom, 16)
                } else {
                    Text(store.language == .nl ? "Geen ingesloten voorvertoning gevonden. Exporteer als PDF voor volledige weergave." : "No embedded preview found in file. Export as PDF for full vector quality.")
                        .foregroundColor(p.textSecondary)
                        .padding(32)
                }
            }
        }
        .task(id: url) {
            await parseInddAsync()
        }
    }

    @ViewBuilder
    private func previewBanner(p: DvPalette) -> some View {
        let total = pageCountMeta ?? previews.count
        let msg: String = {
            if previews.count >= total && previews.count > 1 {
                return store.language == .nl
                    ? "Alle \(previews.count) ingesloten pagina's geladen."
                    : "All \(previews.count) embedded pages loaded."
            } else if total > previews.count {
                return store.language == .nl
                    ? "Toont \(previews.count) van \(total) pagina's. Zet in InDesign Voorvertoning op Alle pagina's of exporteer als PDF."
                    : "Showing \(previews.count) of \(total) pages. Set InDesign File Handling → Preview to All Pages, or export PDF."
            } else {
                return store.language == .nl
                    ? "InDesign-voorvertoning (\(creatorTool.isEmpty ? "INDD" : creatorTool)). Exporteer als PDF voor vectorzoom."
                    : "InDesign preview (\(creatorTool.isEmpty ? "INDD" : creatorTool)). Export as PDF for vector zoom."
            }
        }()
        HStack(spacing: 10) {
            Image(systemName: "info.circle.fill").foregroundColor(p.accent)
            Text(msg).font(.footnote).foregroundColor(p.textSecondary)
            Spacer()
        }
        .padding(12)
        .background(p.card, in: RoundedRectangle(cornerRadius: 12))
    }

    private func parseInddAsync() async {
        let targetUrl = url
        let parsed: ([UIImage], Int?, String) = await Task.detached(priority: .userInitiated) {
            guard let data = try? Data(contentsOf: targetUrl) else { return ([], nil, "") }
            let latin = String(data: data, encoding: .isoLatin1) ?? ""
            var extracted: [UIImage] = []

            // Parse <xmpGImg:image> Base64 RGB thumbnails cleanly across XMP packets
            if let regex = try? NSRegularExpression(pattern: "<xmpGImg:image>([A-Za-z0-9+/=\\r\\n\\s&#xA;]+)</xmpGImg:image>") {
                let matches = regex.matches(in: latin, range: NSRange(latin.startIndex..., in: latin))
                for m in matches.prefix(40) {
                    if let r = Range(m.range(at: 1), in: latin) {
                        let b64 = latin[r]
                            .replacingOccurrences(of: "&#xA;", with: "")
                            .components(separatedBy: .whitespacesAndNewlines)
                            .joined()
                        if let imgData = Data(base64Encoded: b64), let img = UIImage(data: imgData) {
                            extracted.append(img)
                        }
                    }
                }
            }
            var pageMeta: Int?
            if let npRx = try? NSRegularExpression(pattern: "<xmpTPg:NPages>(\\d+)</xmpTPg:NPages>"),
               let m = npRx.firstMatch(in: latin, range: NSRange(latin.startIndex..., in: latin)),
               let r = Range(m.range(at: 1), in: latin) {
                pageMeta = Int(latin[r])
            }
            var tool = ""
            if let ctRx = try? NSRegularExpression(pattern: "<xmp:CreatorTool>([^<]+)</xmp:CreatorTool>"),
               let m = ctRx.firstMatch(in: latin, range: NSRange(latin.startIndex..., in: latin)),
               let r = Range(m.range(at: 1), in: latin) {
                tool = String(latin[r])
            }
            return (extracted, pageMeta, tool)
        }.value

        previews = parsed.0
        pageCountMeta = parsed.1
        creatorTool = parsed.2
    }
}

struct IdmlTextViewer: View {
    let url: URL
    @EnvironmentObject var store: OfflineLibraryStore
    @State private var extractedText: String = ""

    var body: some View {
        let p = store.palette
        ScrollView {
            Text(extractedText.isEmpty ? "No readable XML story frames extracted." : extractedText)
                .font(.body)
                .foregroundColor(p.text)
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(24)
        }
        .background(p.background.ignoresSafeArea())
        .task(id: url) {
            let targetUrl = url
            let result = await Task.detached(priority: .userInitiated) {
                guard let data = try? Data(contentsOf: targetUrl) else { return "" }
                return Self.extractReadableIdmlStrings(data: data)
            }.value
            extractedText = result
        }
    }

    private nonisolated static func extractReadableIdmlStrings(data: Data) -> String {
        // Lightweight ZIP local entry inflation using Apple Compression framework
        var cursor = 0
        let bytes = [UInt8](data)
        var texts: [String] = []
        while cursor + 30 < bytes.count {
            if bytes[cursor] == 0x50, bytes[cursor + 1] == 0x4B, bytes[cursor + 2] == 0x03, bytes[cursor + 3] == 0x04 {
                let flags = Int(bytes[cursor + 6]) | (Int(bytes[cursor + 7]) << 8)
                let compMethod = Int(bytes[cursor + 8]) | (Int(bytes[cursor + 9]) << 8)
                var compSize = Int(bytes[cursor + 18]) | (Int(bytes[cursor + 19]) << 8) | (Int(bytes[cursor + 20]) << 16) | (Int(bytes[cursor + 21]) << 24)
                let nameLen = Int(bytes[cursor + 26]) | (Int(bytes[cursor + 27]) << 8)
                let extraLen = Int(bytes[cursor + 28]) | (Int(bytes[cursor + 29]) << 8)
                let nameStart = cursor + 30
                let dataStart = nameStart + nameLen + extraLen
                if compSize == 0 && (flags & 0x08) != 0 && dataStart < bytes.count {
                    // Locate next ZIP signature when bit 3 data descriptor defers compSize
                    var scan = dataStart
                    while scan + 4 <= bytes.count {
                        if bytes[scan] == 0x50, bytes[scan + 1] == 0x4B,
                           (bytes[scan + 2] == 0x03 && bytes[scan + 3] == 0x04) ||
                           (bytes[scan + 2] == 0x01 && bytes[scan + 3] == 0x02) ||
                           (bytes[scan + 2] == 0x07 && bytes[scan + 3] == 0x08) {
                            break
                        }
                        scan += 1
                    }
                    compSize = max(0, scan - dataStart)
                }
                if dataStart + compSize <= bytes.count && nameLen > 0 {
                    let name = String(bytes: bytes[nameStart..<(nameStart + nameLen)], encoding: .utf8) ?? ""
                    if name.hasPrefix("Stories/") && name.hasSuffix(".xml") && compSize > 0 {
                        let slice = Data(bytes[dataStart..<(dataStart + compSize)])
                        let xmlData: Data? = compMethod == 0 ? slice : inflateRawDeflate(slice)
                        if let xmlData, let str = String(data: xmlData, encoding: .utf8) {
                            if let rx = try? NSRegularExpression(pattern: "<Content>([^<]+)</Content>") {
                                let ms = rx.matches(in: str, range: NSRange(str.startIndex..., in: str))
                                let joined = ms.compactMap { m -> String? in
                                    guard let r = Range(m.range(at: 1), in: str) else { return nil }
                                    return String(str[r])
                                }.joined(separator: " ")
                                if !joined.isEmpty { texts.append(joined) }
                            }
                        }
                    }
                    cursor = dataStart + max(1, compSize)
                    continue
                }
            }
            cursor += 1
        }
        return texts.joined(separator: "\n\n")
    }

    private nonisolated static func inflateRawDeflate(_ compressed: Data) -> Data? {
        let cap = max(262_144, compressed.count * 16)
        let dst = UnsafeMutablePointer<UInt8>.allocate(capacity: cap)
        defer { dst.deallocate() }
        let decoded = compressed.withUnsafeBytes { raw -> Int in
            guard let ptr = raw.baseAddress?.assumingMemoryBound(to: UInt8.self) else { return 0 }
            return compression_decode_buffer(dst, cap, ptr, compressed.count, nil, COMPRESSION_ZLIB)
        }
        guard decoded > 0 else { return nil }
        return Data(bytes: dst, count: decoded)
    }
}
