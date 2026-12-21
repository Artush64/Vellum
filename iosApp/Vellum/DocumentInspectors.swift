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
    @State private var svgError: String?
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
            } else if file.format == .svg, let err = svgError {
                Text(err)
                    .font(.body)
                    .foregroundColor(p.textSecondary)
                    .multilineTextAlignment(.center)
                    .padding(32)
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
            if file.format == .svg {
                svgError = nil
                svgContent = nil
                guard let text = try? String(contentsOf: url, encoding: .utf8) else {
                    svgError = store.language == .nl ? "Kon SVG-bestand niet lezen." : "Could not read SVG file."
                    return
                }
                do {
                    svgContent = try SvgSecurity.wrapSanitizedHtml(text)
                } catch {
                    svgError = store.language == .nl
                        ? "Dit SVG-bestand kon niet veilig worden weergegeven: \(error.localizedDescription)"
                        : "This SVG file could not be displayed safely: \(error.localizedDescription)"
                }
            } else if let data = try? Data(contentsOf: url) {
                uiImage = UIImage(data: data)
            }
        }
    }
}

enum SvgSecurityError: Error, LocalizedError, Equatable {
    case emptyInput
    case dtdOrEntityForbidden
    case invalidRootElement
    case malformedXml(String)

    var errorDescription: String? {
        switch self {
        case .emptyInput:
            return "SVG file is empty."
        case .dtdOrEntityForbidden:
            return "SVG DTD and entity declarations are not permitted."
        case .invalidRootElement:
            return "File root element is not <svg>."
        case .malformedXml(let msg):
            return "Malformed SVG XML (\(msg))."
        }
    }
}

/// Allowlist-based XML sanitizer for offline SVG rendering inside a JS-disabled,
/// CSP-restricted `WKWebView`. Rejects DTDs, entities, scripts, embedded documents,
/// event handlers, and external URLs (including CSS `url(...)` and `@import`).
enum SvgSecurity {
    static let contentSecurityPolicy =
        "default-src 'none'; style-src 'unsafe-inline'; img-src data:; font-src 'none'; script-src 'none'; connect-src 'none'; frame-src 'none'; base-uri 'none'; form-action 'none';"

    private static let allowedElements: Set<String> = [
        "svg", "g", "defs", "title", "desc",
        "path", "rect", "circle", "ellipse", "line", "polyline", "polygon",
        "text", "tspan",
        "lineargradient", "radialgradient", "stop",
        "clippath", "mask", "pattern", "symbol", "use", "image", "style"
    ]

    private static let allowedAttributes: Set<String> = [
        "id", "class", "style", "xmlns", "xmlns:xlink", "version",
        "x", "y", "x1", "y1", "x2", "y2", "cx", "cy", "r", "rx", "ry",
        "dx", "dy", "width", "height", "viewbox", "preserveaspectratio",
        "d", "points", "transform",
        "fill", "fill-opacity", "fill-rule",
        "stroke", "stroke-opacity", "stroke-width", "stroke-linecap",
        "stroke-linejoin", "stroke-miterlimit", "stroke-dasharray", "stroke-dashoffset",
        "opacity", "color", "display", "visibility",
        "clip-path", "clip-rule", "mask",
        "font-family", "font-size", "font-weight", "font-style", "text-anchor", "dominant-baseline", "letter-spacing",
        "offset", "stop-color", "stop-opacity",
        "gradientunits", "gradienttransform", "spreadmethod", "fx", "fy",
        "patternunits", "patterncontentunits", "patterntransform",
        "href", "xlink:href"
    ]

    static func sanitizeSvg(_ rawSvg: String) throws -> String {
        let trimmed = rawSvg.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty, let data = trimmed.data(using: .utf8) else {
            throw SvgSecurityError.emptyInput
        }
        let upper = trimmed.uppercased()
        if upper.contains("<!DOCTYPE") || upper.contains("<!ENTITY") {
            throw SvgSecurityError.dtdOrEntityForbidden
        }

        let sanitizer = SvgAllowlistParser()
        let parser = XMLParser(data: data)
        parser.shouldProcessNamespaces = false
        parser.shouldReportNamespacePrefixes = false
        parser.shouldResolveExternalEntities = false
        parser.delegate = sanitizer

        let ok = parser.parse()
        if let err = sanitizer.fatalError {
            throw err
        }
        if !ok {
            let reason = parser.parserError?.localizedDescription ?? "parse failed"
            throw SvgSecurityError.malformedXml(reason)
        }
        guard sanitizer.sawSvgRoot else {
            throw SvgSecurityError.invalidRootElement
        }
        return sanitizer.output
    }

    static func wrapSanitizedHtml(_ rawSvg: String) throws -> String {
        let safeSvg = try sanitizeSvg(rawSvg)
        return """
        <html><head>
        <meta http-equiv="Content-Security-Policy" content="\(contentSecurityPolicy)">
        <meta name="viewport" content="width=device-width,initial-scale=1.0,maximum-scale=8.0,user-scalable=yes">
        <style>html,body{margin:0;padding:16px;background:transparent;display:flex;align-items:center;justify-content:center;min-height:100vh;}svg{max-width:100%;height:auto;}</style>
        </head><body>\(safeSvg)</body></html>
        """
    }

    fileprivate static func isSafeCss(_ css: String) -> Bool {
        // Conservatively reject CSS escapes, comments, and control characters
        // so obfuscated keywords (e.g. `\69 mport`, `ur/*x*/l(...)`) cannot bypass checks.
        if css.contains("\\") || css.contains("/*") || css.contains("*/") {
            return false
        }
        for scalar in css.unicodeScalars {
            if scalar.value < 0x20 && scalar != "\t" && scalar != "\n" && scalar != "\r" {
                return false
            }
        }

        let lower = css.lowercased()
        let forbidden = [
            "@import", "@font-face", "@charset", "@namespace",
            "expression(", "javascript:", "vbscript:", "behavior:", "-moz-binding",
            "http:", "https:", "file:", "ftp:", "data:", "//", "src:"
        ]
        if forbidden.contains(where: { lower.contains($0) }) {
            return false
        }

        // Check every url(...) call: reject unclosed parens and allow ONLY local fragment IDs (e.g. url(#gradient1)).
        if let openRx = try? NSRegularExpression(pattern: "(?i)\\burl\\s*\\(") {
            let fullRange = NSRange(css.startIndex..., in: css)
            let matches = openRx.matches(in: css, range: fullRange)
            guard let idRx = try? NSRegularExpression(pattern: "^#[A-Za-z_][A-Za-z0-9_.:-]*$") else {
                return false
            }
            for match in matches {
                guard let afterOpen = Range(match.range, in: css)?.upperBound else { return false }
                guard let closeIdx = css[afterOpen...].firstIndex(of: ")") else { return false }
                let inner = css[afterOpen..<closeIdx]
                    .trimmingCharacters(in: CharacterSet.whitespacesAndNewlines.union(CharacterSet(charactersIn: "\"'")))
                let innerRange = NSRange(inner.startIndex..., in: inner)
                if idRx.firstMatch(in: inner, range: innerRange) == nil {
                    return false
                }
            }
        }
        return true
    }

    fileprivate static func sanitizeAttribute(elementLower: String, name: String, value: String) -> String? {
        let lowerName = name.lowercased()
        if lowerName.hasPrefix("on") { return nil }
        guard allowedAttributes.contains(lowerName) else { return nil }

        if lowerName == "style" {
            return isSafeCss(value) ? value : nil
        }
        if lowerName == "href" || lowerName == "xlink:href" {
            let v = value.trimmingCharacters(in: .whitespacesAndNewlines)
            if v.hasPrefix("#") && v.count >= 2 {
                return v
            }
            if elementLower == "image" && isSafeRasterDataUri(v) {
                return v
            }
            return nil
        }
        if lowerName == "fill" || lowerName == "stroke" || lowerName == "clip-path" || lowerName == "mask" {
            return isSafeCss(value) ? value : nil
        }
        let lowerValue = value.lowercased()
        if lowerValue.contains("javascript:") || lowerValue.contains("vbscript:") {
            return nil
        }
        return value
    }

    fileprivate static func isSafeRasterDataUri(_ value: String) -> Bool {
        let lower = value.lowercased()
        return lower.hasPrefix("data:image/png;base64,") ||
            lower.hasPrefix("data:image/jpeg;base64,") ||
            lower.hasPrefix("data:image/jpg;base64,") ||
            lower.hasPrefix("data:image/webp;base64,")
    }

    fileprivate static func escapeXml(_ s: String) -> String {
        s.replacingOccurrences(of: "&", with: "&amp;")
            .replacingOccurrences(of: "<", with: "&lt;")
            .replacingOccurrences(of: ">", with: "&gt;")
            .replacingOccurrences(of: "\"", with: "&quot;")
            .replacingOccurrences(of: "'", with: "&#39;")
    }

    fileprivate static func isAllowedElement(_ lower: String) -> Bool {
        allowedElements.contains(lower)
    }
}

private final class SvgAllowlistParser: NSObject, XMLParserDelegate {
    var output = ""
    var fatalError: SvgSecurityError?
    var sawSvgRoot = false
    private var elementStack: [String] = []
    private var skippedDepth = 0
    private var isFirstElement = true
    private var styleBuffer = ""

    func parser(
        _ parser: XMLParser,
        didStartElement elementName: String,
        namespaceURI: String?,
        qualifiedName qName: String?,
        attributes attributeDict: [String: String] = [:]
    ) {
        let lower = elementName.lowercased()
        if isFirstElement {
            isFirstElement = false
            guard lower == "svg" else {
                fatalError = .invalidRootElement
                parser.abortParsing()
                return
            }
            sawSvgRoot = true
        }

        if skippedDepth > 0 || !SvgSecurity.isAllowedElement(lower) {
            skippedDepth += 1
            return
        }

        elementStack.append(lower)
        if lower == "style" {
            styleBuffer = ""
        }
        output.append("<")
        output.append(elementName)
        for (attrName, attrVal) in attributeDict.sorted(by: { $0.key < $1.key }) {
            if let safeVal = SvgSecurity.sanitizeAttribute(elementLower: lower, name: attrName, value: attrVal) {
                output.append(" ")
                output.append(attrName)
                output.append("=\"")
                output.append(SvgSecurity.escapeXml(safeVal))
                output.append("\"")
            }
        }
        output.append(">")
    }

    func parser(
        _ parser: XMLParser,
        didEndElement elementName: String,
        namespaceURI: String?,
        qualifiedName qName: String?
    ) {
        if skippedDepth > 0 {
            skippedDepth -= 1
            return
        }
        if let open = elementStack.popLast(), open == elementName.lowercased() {
            if open == "style" {
                // Validate the entire buffered <style> body atomically to prevent chunk-splitting bypasses.
                if SvgSecurity.isSafeCss(styleBuffer) {
                    output.append(SvgSecurity.escapeXml(styleBuffer))
                }
                styleBuffer = ""
            }
            output.append("</")
            output.append(elementName)
            output.append(">")
        }
    }

    func parser(_ parser: XMLParser, foundCharacters string: String) {
        guard skippedDepth == 0 else { return }
        if elementStack.last == "style" {
            styleBuffer.append(string)
            return
        }
        output.append(SvgSecurity.escapeXml(string))
    }

    func parser(_ parser: XMLParser, foundCDATA CDATABlock: Data) {
        guard skippedDepth == 0 else { return }
        guard elementStack.last == "style" else { return }
        guard let text = String(data: CDATABlock, encoding: .utf8) else {
            fatalError = .malformedXml("Invalid UTF-8 in CDATA")
            parser.abortParsing()
            return
        }
        styleBuffer.append(text)
    }

    func parser(
        _ parser: XMLParser,
        foundElementDeclarationWithName elementName: String,
        model: String
    ) {
        fatalError = .dtdOrEntityForbidden
        parser.abortParsing()
    }

    func parser(
        _ parser: XMLParser,
        foundInternalEntityDeclarationWithName name: String,
        value: String?
    ) {
        fatalError = .dtdOrEntityForbidden
        parser.abortParsing()
    }

    func parser(
        _ parser: XMLParser,
        foundExternalEntityDeclarationWithName name: String,
        publicID: String?,
        systemID: String?
    ) {
        fatalError = .dtdOrEntityForbidden
        parser.abortParsing()
    }

    func parser(
        _ parser: XMLParser,
        foundUnparsedEntityDeclarationWithName name: String,
        publicID: String?,
        systemID: String?,
        notationName: String?
    ) {
        fatalError = .dtdOrEntityForbidden
        parser.abortParsing()
    }
}

private struct SvgWebView: UIViewRepresentable {
    let svgHtml: String

    func makeCoordinator() -> Coordinator { Coordinator() }

    func makeUIView(context: Context) -> WKWebView {
        let prefs = WKWebpagePreferences()
        prefs.allowsContentJavaScript = false
        let config = WKWebViewConfiguration()
        config.defaultWebpagePreferences = prefs
        config.preferences.javaScriptCanOpenWindowsAutomatically = false

        let wv = WKWebView(frame: .zero, configuration: config)
        wv.isOpaque = false
        wv.backgroundColor = .clear
        wv.navigationDelegate = context.coordinator
        return wv
    }

    func updateUIView(_ uiView: WKWebView, context: Context) {
        if context.coordinator.lastLoadedHtml != svgHtml {
            context.coordinator.lastLoadedHtml = svgHtml
            uiView.loadHTMLString(svgHtml, baseURL: nil)
        }
    }

    final class Coordinator: NSObject, WKNavigationDelegate {
        var lastLoadedHtml: String?

        func webView(
            _ webView: WKWebView,
            decidePolicyFor navigationAction: WKNavigationAction,
            decisionHandler: @escaping (WKNavigationActionPolicy) -> Void
        ) {
            if let url = navigationAction.request.url, url.absoluteString != "about:blank" {
                decisionHandler(.cancel)
                return
            }
            decisionHandler(.allow)
        }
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
