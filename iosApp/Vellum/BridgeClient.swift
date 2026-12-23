import Foundation
import Darwin

enum BridgeClient {
    static let discoveryUDPPort: UInt16 = 8766

    static func discoverBridges(timeoutMs: Int = 1100) async -> [DiscoveredBridge] {
        await withCheckedContinuation { continuation in
            DispatchQueue.global(qos: .userInitiated).async {
                let result = scanUDP(port: discoveryUDPPort, timeoutMs: timeoutMs)
                continuation.resume(returning: result)
            }
        }
    }

    private static func broadcastTargets() -> [in_addr] {
        var addrs: [in_addr] = []
        var global = in_addr()
        if inet_pton(AF_INET, "255.255.255.255", &global) == 1 {
            addrs.append(global)
        }
        var ifaddrPtr: UnsafeMutablePointer<ifaddrs>?
        if getifaddrs(&ifaddrPtr) == 0, let first = ifaddrPtr {
            defer { freeifaddrs(first) }
            var cur: UnsafeMutablePointer<ifaddrs>? = first
            while let ptr = cur {
                let flags = Int32(ptr.pointee.ifa_flags)
                let isUp = (flags & IFF_UP) != 0
                let isLoopback = (flags & IFF_LOOPBACK) != 0
                let supportsBroadcast = (flags & IFF_BROADCAST) != 0
                if isUp, !isLoopback, supportsBroadcast,
                   let dst = ptr.pointee.ifa_dstaddr,
                   dst.pointee.sa_family == UInt8(AF_INET) {
                    let sinPtr = UnsafeRawPointer(dst).assumingMemoryBound(to: sockaddr_in.self)
                    addrs.append(sinPtr.pointee.sin_addr)
                }
                cur = ptr.pointee.ifa_next
            }
        }
        return addrs
    }

    private static func scanUDP(port: UInt16, timeoutMs: Int) -> [DiscoveredBridge] {
        let fd = Darwin.socket(AF_INET, SOCK_DGRAM, IPPROTO_UDP)
        guard fd >= 0 else { return [] }
        defer { Darwin.close(fd) }

        var yes: Int32 = 1
        Darwin.setsockopt(fd, SOL_SOCKET, SO_BROADCAST, &yes, socklen_t(MemoryLayout<Int32>.size))

        var tv = timeval(tv_sec: 0, tv_usec: 260_000)
        Darwin.setsockopt(fd, SOL_SOCKET, SO_RCVTIMEO, &tv, socklen_t(MemoryLayout<timeval>.size))

        let probe = Array("VELLUM_DISCOVER".utf8)
        for targetAddr in broadcastTargets() {
            var sin = sockaddr_in()
            sin.sin_len = UInt8(MemoryLayout<sockaddr_in>.size)
            sin.sin_family = sa_family_t(AF_INET)
            sin.sin_port = port.bigEndian
            sin.sin_addr = targetAddr

            _ = probe.withUnsafeBytes { rawBuf in
                withUnsafePointer(to: &sin) {
                    $0.withMemoryRebound(to: sockaddr.self, capacity: 1) { sa in
                        Darwin.sendto(fd, rawBuf.baseAddress, rawBuf.count, 0, sa, socklen_t(MemoryLayout<sockaddr_in>.size))
                    }
                }
            }
        }

        var found: [String: DiscoveredBridge] = [:]
        let deadline = Date().addingTimeInterval(Double(max(timeoutMs, 350)) / 1000.0)
        var recvBuf = [UInt8](repeating: 0, count: 4096)

        while Date() < deadline {
            var from = sockaddr_in()
            var fromLen = socklen_t(MemoryLayout<sockaddr_in>.size)
            let n = withUnsafeMutablePointer(to: &from) {
                $0.withMemoryRebound(to: sockaddr.self, capacity: 1) { sa in
                    Darwin.recvfrom(fd, &recvBuf, recvBuf.count, 0, sa, &fromLen)
                }
            }
            if n <= 0 { continue }
            let data = Data(recvBuf.prefix(n))
            guard let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
                  let app = json["app"] as? String,
                  app == "Vellum Bridge" else {
                continue
            }
            let host = (json["host"] as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
            let p = (json["port"] as? NSNumber)?.intValue ?? 8765
            let machine = (json["machine"] as? String ?? "Desktop").ifEmpty("Desktop")
            let pinReq = (json["pinRequired"] as? Bool) ?? false
            let acConn = (json["archicadConnected"] as? Bool) ?? false
            let acInfo = json["archicadInfo"] as? String ?? ""
            let proj = json["projectName"] as? String ?? ""
            if !host.isEmpty {
                let item = DiscoveredBridge(
                    host: host,
                    port: p,
                    machineName: machine,
                    pinRequired: pinReq,
                    archicadConnected: acConn,
                    archicadInfo: acInfo,
                    projectName: proj
                )
                found[item.id] = item
            }
        }
        return Array(found.values).sorted { $0.machineName < $1.machineName }
    }

    private static let nonRedirectingSession: URLSession = {
        URLSession(configuration: .ephemeral, delegate: NoRedirectDelegate(), delegateQueue: nil)
    }()

    static func normalizeBaseUrl(_ raw: String) -> String {
        var trimmed = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        while trimmed.hasSuffix("/") { trimmed.removeLast() }
        guard !trimmed.isEmpty else { return "" }
        if !trimmed.lowercased().hasPrefix("http://") && !trimmed.lowercased().hasPrefix("https://") {
            trimmed = "http://\(trimmed)"
        }
        return trimmed
    }

    /// Validates whether [host] is a permitted local/LAN destination for cleartext Bridge HTTP.
    ///
    /// Security limitation: single-label RFC 6762 `.local` hostnames (`<device>.local`) are accepted
    /// for convenience, but a `.local` name is NOT guaranteed to resolve to a private address on a
    /// hostile network. Pre-connect DNS resolution is intentionally avoided to prevent TOCTOU /
    /// DNS-rebinding mismatches between validation and `URLSession`; preferring numeric RFC1918/ULA
    /// IPs (returned by UDP discovery) avoids DNS resolution entirely.
    static func isAllowedLocalHost(_ host: String, allowLoopback: Bool = true) -> Bool {
        var clean = host.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        if clean.hasPrefix("[") && clean.hasSuffix("]") {
            clean = String(clean.dropFirst().dropLast())
        }
        if let pct = clean.firstIndex(of: "%") {
            clean = String(clean[..<pct])
        }
        guard !clean.isEmpty else { return false }

        if clean == "localhost" || clean == "localhost." {
            return allowLoopback
        }
        if isValidMdnsLocalHost(clean) {
            return true
        }

        // Structural IPv4 check via inet_pton (rejects octal/hex/single-integer obfuscation)
        var v4 = in_addr()
        if inet_pton(AF_INET, clean, &v4) == 1 {
            return isAllowedLocalIpv4(v4, allowLoopback: allowLoopback)
        }

        // Structural IPv6 check via inet_pton (loopback ::1, link-local fe80::/10, ULA fc00::/7, IPv4-mapped)
        var v6 = in6_addr()
        if inet_pton(AF_INET6, clean, &v6) == 1 {
            return isAllowedLocalIpv6(v6, allowLoopback: allowLoopback)
        }
        return false
    }

    static func validateBridgeURL(_ raw: String) throws -> URL {
        let normalized = normalizeBaseUrl(raw)
        guard !normalized.isEmpty, let url = URL(string: normalized), let scheme = url.scheme?.lowercased() else {
            throw NSError(domain: "VellumBridge", code: 400, userInfo: [NSLocalizedDescriptionKey: L10n.string("bridge.error.invalid_url")])
        }
        guard url.user == nil && url.password == nil else {
            throw NSError(domain: "VellumBridge", code: 400, userInfo: [NSLocalizedDescriptionKey: L10n.string("bridge.error.url_credentials")])
        }
        let host = url.host ?? ""
        guard scheme == "https" || (scheme == "http" && isAllowedLocalHost(host, allowLoopback: true)) else {
            throw NSError(
                domain: "VellumBridge",
                code: 403,
                userInfo: [NSLocalizedDescriptionKey: L10n.string("bridge.error.cleartext_lan_only")]
            )
        }
        return url
    }

    private static func isValidMdnsLocalHost(_ host: String) -> Bool {
        let trimmed = host.hasSuffix(".") ? String(host.dropLast()) : host
        guard trimmed.hasSuffix(".local") else { return false }
        let labels = trimmed.split(separator: ".", omittingEmptySubsequences: false)
        // Restrict strictly to single-label RFC 6762 mDNS names (<device>.local)
        guard labels.count == 2 else { return false }
        return labels.allSatisfy { label in
            guard !label.isEmpty, label.count <= 63, !label.hasPrefix("-"), !label.hasSuffix("-") else {
                return false
            }
            return label.unicodeScalars.allSatisfy { s in
                (s.value >= 97 && s.value <= 122) || (s.value >= 48 && s.value <= 57) || s == "-"
            }
        }
    }

    private static func isAllowedLocalIpv4(_ addr: in_addr, allowLoopback: Bool) -> Bool {
        let bytes = withUnsafeBytes(of: addr.s_addr) { Array($0) }
        guard bytes.count == 4 else { return false }
        let a = bytes[0]
        let b = bytes[1]
        if a == 10 { return true }                       // RFC1918 10.0.0.0/8
        if a == 172 && (16...31).contains(b) { return true } // RFC1918 172.16.0.0/12
        if a == 192 && b == 168 { return true }          // RFC1918 192.168.0.0/16
        if a == 169 && b == 254 { return true }          // RFC3927 Link-local 169.254.0.0/16
        if a == 127 { return allowLoopback }             // RFC1122 Loopback 127.0.0.0/8
        return false
    }

    private static func isAllowedLocalIpv6(_ addr: in6_addr, allowLoopback: Bool) -> Bool {
        let bytes = withUnsafeBytes(of: addr) { Array($0) }
        guard bytes.count == 16 else { return false }
        if bytes[0..<15].allSatisfy({ $0 == 0 }) && bytes[15] == 1 {
            return allowLoopback // ::1
        }
        if bytes[0] == 0xFE && (bytes[1] & 0xC0) == 0x80 {
            return true // fe80::/10 link-local
        }
        if (bytes[0] & 0xFE) == 0xFC {
            return true // fc00::/7 ULA
        }
        if bytes[0..<10].allSatisfy({ $0 == 0 }) && bytes[10] == 0xFF && bytes[11] == 0xFF {
            let a = bytes[12], b = bytes[13]
            if a == 10 { return true }
            if a == 172 && (16...31).contains(b) { return true }
            if a == 192 && b == 168 { return true }
            if a == 169 && b == 254 { return true }
            if a == 127 { return allowLoopback }
        }
        return false
    }

    static func fetchStatus(baseUrl: String, pin: String) async throws -> BridgeStatus {
        let data = try await request(baseUrl: baseUrl, path: "/api/status", method: "GET", pin: pin)
        guard let obj = try JSONSerialization.jsonObject(with: data) as? [String: Any],
              (obj["ok"] as? Bool) == true else {
            throw NSError(domain: "VellumBridge", code: 1, userInfo: [NSLocalizedDescriptionKey: L10n.string("bridge.error.invalid_status")])
        }
        let host = obj["host"] as? String ?? ""
        let port = (obj["port"] as? NSNumber)?.intValue ?? 8765
        let watchDir = obj["watchDir"] as? String ?? ""
        let ac = obj["archicad"] as? [String: Any] ?? [:]
        return BridgeStatus(
            hostLabel: host.isEmpty ? normalizeBaseUrl(baseUrl) : "\(host):\(port)",
            watchDir: watchDir,
            archicad: BridgeArchicadStatus(
                connected: (ac["connected"] as? Bool) ?? false,
                port: (ac["port"] as? NSNumber)?.intValue ?? 0,
                productInfo: ac["productInfo"] as? String ?? "",
                projectName: ac["projectName"] as? String ?? "",
                tapirReady: (ac["tapirReady"] as? Bool) ?? false
            )
        )
    }

    static func fetchFiles(baseUrl: String, pin: String) async throws -> [BridgeFileItem] {
        let data = try await request(baseUrl: baseUrl, path: "/api/files", method: "GET", pin: pin)
        guard let obj = try JSONSerialization.jsonObject(with: data) as? [String: Any],
              let arr = obj["files"] as? [[String: Any]] else {
            return []
        }
        return arr.compactMap { item in
            guard let name = item["name"] as? String, !name.isEmpty else { return nil }
            return BridgeFileItem(
                name: name,
                sizeBytes: (item["sizeBytes"] as? NSNumber)?.int64Value ?? 0,
                modifiedMs: (item["modifiedMs"] as? NSNumber)?.int64Value ?? 0,
                format: item["format"] as? String ?? ""
            )
        }
    }

    static func pullLiveArchicad3D(baseUrl: String, pin: String) async throws -> BridgePull3DResult {
        let data = try await request(baseUrl: baseUrl, path: "/api/archicad/pull3d", method: "POST", pin: pin, body: Data("{}".utf8), timeout: 60)
        guard let obj = try JSONSerialization.jsonObject(with: data) as? [String: Any],
              let fileName = obj["fileName"] as? String else {
            throw NSError(domain: "VellumBridge", code: 2, userInfo: [NSLocalizedDescriptionKey: L10n.string("bridge.error.invalid_3d_response")])
        }
        return BridgePull3DResult(
            fileName: fileName,
            elementCount: (obj["elementCount"] as? NSNumber)?.intValue ?? 0,
            triangleCount: (obj["triangleCount"] as? NSNumber)?.intValue ?? 0,
            sizeBytes: (obj["sizeBytes"] as? NSNumber)?.int64Value ?? 0,
            message: obj["message"] as? String ?? fileName
        )
    }

    static func configureIndesignPreviews(baseUrl: String, pin: String) async throws -> String {
        _ = try await request(baseUrl: baseUrl, path: "/api/indesign/optimize", method: "POST", pin: pin, body: Data("{}".utf8))
        return L10n.string("bridge.info.indd_configured")
    }

    static func formatHttpError(statusCode: Int, errorCode: String? = nil, serverMessage: String?) -> String {
        let normalizedCode = errorCode?.trimmingCharacters(in: .whitespacesAndNewlines).lowercased() ?? ""
        switch normalizedCode {
        case "invalid_pin":
            return L10n.string("bridge.error.invalid_pin")
        case "too_many_pin_attempts":
            return L10n.string("bridge.error.too_many_pin_attempts")
        case "invalid_filename":
            return L10n.string("bridge.error.invalid_filename")
        case "file_not_found":
            return L10n.string("bridge.error.file_not_found")
        case "unknown_endpoint":
            return L10n.string("bridge.error.unknown_endpoint")
        case "cross_origin_blocked":
            return L10n.string("bridge.error.cross_origin_blocked")
        default:
            break
        }
        // Backwards-compatible fallback for older Vellum Bridge servers without `errorCode`.
        switch statusCode {
        case 401:
            return L10n.string("bridge.error.invalid_pin")
        case 429:
            return L10n.string("bridge.error.too_many_pin_attempts")
        default:
            break
        }
        let trimmed = serverMessage?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        if !trimmed.isEmpty {
            return L10n.format("bridge.error.http_status_detail", statusCode, trimmed)
        }
        return L10n.format("bridge.error.http_status", statusCode)
    }

    static func downloadFile(baseUrl: String, pin: String, fileName: String) async throws -> Data {
        let encoded = fileName.addingPercentEncoding(withAllowedCharacters: .urlPathAllowed) ?? fileName
        return try await request(baseUrl: baseUrl, path: "/api/download/\(encoded)", method: "GET", pin: pin, timeout: 35)
    }

    private static func request(
        baseUrl: String,
        path: String,
        method: String,
        pin: String,
        body: Data? = nil,
        timeout: TimeInterval = 8
    ) async throws -> Data {
        let rootUrl = try validateBridgeURL(baseUrl)
        guard let url = URL(string: "\(rootUrl.absoluteString)\(path)") else {
            throw NSError(domain: "VellumBridge", code: 400, userInfo: [NSLocalizedDescriptionKey: L10n.string("bridge.error.invalid_url")])
        }
        var req = URLRequest(url: url, timeoutInterval: timeout)
        req.httpMethod = method
        let cleanPin = pin.trimmingCharacters(in: .whitespacesAndNewlines)
        if !cleanPin.isEmpty {
            req.setValue(cleanPin, forHTTPHeaderField: "X-Vellum-Pin")
        }
        if let body {
            req.httpBody = body
            req.setValue("application/json; charset=utf-8", forHTTPHeaderField: "Content-Type")
        }
        let (data, resp) = try await nonRedirectingSession.data(for: req)
        if let http = resp as? HTTPURLResponse, !(200...299).contains(http.statusCode) {
            let errObj = (try? JSONSerialization.jsonObject(with: data) as? [String: Any])
            let errorCode = errObj?["errorCode"] as? String
            let serverMsg = (errObj?["error"] as? String) ?? (errObj?["message"] as? String)
            let msg = formatHttpError(statusCode: http.statusCode, errorCode: errorCode, serverMessage: serverMsg)
            throw NSError(domain: "VellumBridge", code: http.statusCode, userInfo: [NSLocalizedDescriptionKey: msg])
        }
        return data
    }
}

private final class NoRedirectDelegate: NSObject, URLSessionTaskDelegate {
    func urlSession(
        _ session: URLSession,
        task: URLSessionTask,
        willPerformHTTPRedirection response: HTTPURLResponse,
        newRequest request: URLRequest,
        completionHandler: @escaping (URLRequest?) -> Void
    ) {
        completionHandler(nil)
    }
}

private extension String {
    func ifEmpty(_ fallback: String) -> String {
        isEmpty ? fallback : self
    }
}
