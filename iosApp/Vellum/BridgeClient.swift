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

    static func normalizeBaseUrl(_ raw: String) -> String {
        var trimmed = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        while trimmed.hasSuffix("/") { trimmed.removeLast() }
        guard !trimmed.isEmpty else { return "" }
        if !trimmed.lowercased().hasPrefix("http://") && !trimmed.lowercased().hasPrefix("https://") {
            trimmed = "http://\(trimmed)"
        }
        return trimmed
    }

    static func fetchStatus(baseUrl: String, pin: String) async throws -> BridgeStatus {
        let data = try await request(baseUrl: baseUrl, path: "/api/status", method: "GET", pin: pin)
        guard let obj = try JSONSerialization.jsonObject(with: data) as? [String: Any],
              (obj["ok"] as? Bool) == true else {
            throw NSError(domain: "VellumBridge", code: 1, userInfo: [NSLocalizedDescriptionKey: "Invalid status payload"])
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
            throw NSError(domain: "VellumBridge", code: 2, userInfo: [NSLocalizedDescriptionKey: "Invalid 3D stream response"])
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
        let data = try await request(baseUrl: baseUrl, path: "/api/indesign/optimize", method: "POST", pin: pin, body: Data("{}".utf8))
        let obj = try? JSONSerialization.jsonObject(with: data) as? [String: Any]
        return (obj?["message"] as? String) ?? "Configured InDesign previews"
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
        let root = normalizeBaseUrl(baseUrl)
        guard let url = URL(string: "\(root)\(path)") else {
            throw NSError(domain: "VellumBridge", code: 400, userInfo: [NSLocalizedDescriptionKey: "Invalid Bridge URL"])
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
        let (data, resp) = try await URLSession.shared.data(for: req)
        if let http = resp as? HTTPURLResponse, !(200...299).contains(http.statusCode) {
            let errObj = (try? JSONSerialization.jsonObject(with: data) as? [String: Any])
            let msg = (errObj?["error"] as? String) ?? (errObj?["message"] as? String) ?? "HTTP \(http.statusCode)"
            throw NSError(domain: "VellumBridge", code: http.statusCode, userInfo: [NSLocalizedDescriptionKey: msg])
        }
        return data
    }
}

private extension String {
    func ifEmpty(_ fallback: String) -> String {
        isEmpty ? fallback : self
    }
}
