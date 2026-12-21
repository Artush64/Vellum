package com.designviewer.app.android

import java.io.File
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

data class BridgeArchicadStatus(
    val connected: Boolean,
    val port: Int,
    val productInfo: String,
    val projectName: String = "",
    val tapirReady: Boolean = false
)

data class BridgeStatus(
    val hostLabel: String,
    val watchDir: String,
    val usbAutoPush: Boolean,
    val usbConnected: Boolean,
    val archicad: BridgeArchicadStatus
)

data class BridgeFileItem(
    val name: String,
    val sizeBytes: Long,
    val modifiedMs: Long,
    val format: String
)

data class DiscoveredBridge(
    val host: String,
    val port: Int,
    val machineName: String,
    val pinRequired: Boolean,
    val archicadConnected: Boolean,
    val archicadInfo: String,
    val projectName: String
) {
    val baseUrl: String get() = "http://$host:$port"
}

data class BridgePull3DResult(
    val fileName: String,
    val elementCount: Int,
    val triangleCount: Int,
    val sizeBytes: Long,
    val message: String
)

/**
 * Pure-Kotlin HTTP + UDP auto-discovery client for Vellum Bridge
 * (zero third-party dependencies so all JSON parsing & socket round-trips run in JVM unit tests).
 */
object VellumBridgeClient {

    const val DEFAULT_DISCOVERY_UDP_PORT = 8766
    private const val MAX_JSON_RESPONSE_BYTES = 4 * 1024 * 1024
    private const val MAX_DOWNLOAD_BYTES = 256L * 1024 * 1024

    fun normalizeBaseUrl(raw: String): String {
        val trimmed = raw.trim().trimEnd('/')
        if (trimmed.isEmpty()) return ""
        val withScheme = if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            trimmed
        } else {
            "http://$trimmed"
        }
        return withScheme.trimEnd('/')
    }

    /**
     * Checks whether [host] is a permitted local/LAN destination for cleartext Bridge HTTP.
     *
     * Security limitation: single-label mDNS `.local` hostnames (`<device>.local`, RFC 6762)
     * are accepted for desktop convenience, but a `.local` name is NOT cryptographically
     * guaranteed to resolve to a private address on a hostile network. Pre-connect DNS
     * resolution is intentionally avoided here because resolving once in app code and then
     * re-resolving inside `HttpURLConnection` creates a TOCTOU / DNS-rebinding window;
     * preferring direct RFC1918/ULA numeric IPs (which discovery returns) avoids DNS altogether.
     */
    internal fun isAllowedLocalHost(host: String, allowLoopback: Boolean = true): Boolean {
        val stripped = host.trim().lowercase().trim('[', ']')
        if (stripped.isEmpty()) return false
        val withoutZone = stripped.substringBefore('%')
        if (withoutZone.isEmpty()) return false

        if (withoutZone == "localhost" || withoutZone == "localhost.") {
            return allowLoopback
        }

        if (isValidMdnsLocalHost(withoutZone)) {
            return true
        }

        // Strict dotted-quad IPv4 literal check (rejects octal/hex/single-integer obfuscation)
        parseStrictIpv4Bytes(withoutZone)?.let { ipv4 ->
            return isAllowedLocalIpv4Bytes(ipv4, allowLoopback)
        }

        // Structural IPv6 literal check (no DNS lookup because we verify literal syntax first)
        if (withoutZone.contains(':') && isIpv6LiteralSyntax(withoutZone)) {
            val addr = runCatching { InetAddress.getByName(withoutZone) }.getOrNull() ?: return false
            val bytes = addr.address ?: return false
            return when (bytes.size) {
                4 -> isAllowedLocalIpv4Bytes(bytes, allowLoopback) // IPv4-mapped IPv6 (e.g. ::ffff:192.168.1.10)
                16 -> isAllowedLocalIpv6Bytes(bytes, allowLoopback)
                else -> false
            }
        }
        return false
    }

    private fun isValidMdnsLocalHost(host: String): Boolean {
        val trimmed = host.removeSuffix(".")
        if (!trimmed.endsWith(".local")) return false
        val labels = trimmed.split('.')
        // Restrict strictly to single-label RFC 6762 mDNS names (<device>.local)
        if (labels.size != 2) return false
        return labels.all { label ->
            label.isNotEmpty() &&
                label.length <= 63 &&
                !label.startsWith('-') &&
                !label.endsWith('-') &&
                label.all { ch -> ch in 'a'..'z' || ch in '0'..'9' || ch == '-' }
        }
    }

    private fun parseStrictIpv4Bytes(host: String): ByteArray? {
        val parts = host.split('.')
        if (parts.size != 4) return null
        val out = ByteArray(4)
        for (i in 0..3) {
            val p = parts[i]
            if (p.isEmpty() || p.length > 3 || !p.all { it in '0'..'9' }) return null
            if (p.length > 1 && p[0] == '0') return null // reject octal-style leading zeroes
            val v = p.toIntOrNull() ?: return null
            if (v !in 0..255) return null
            out[i] = v.toByte()
        }
        return out
    }

    private fun isAllowedLocalIpv4Bytes(bytes: ByteArray, allowLoopback: Boolean): Boolean {
        val a = bytes[0].toInt() and 0xFF
        val b = bytes[1].toInt() and 0xFF
        return when {
            a == 10 -> true // RFC1918 10.0.0.0/8
            a == 172 && b in 16..31 -> true // RFC1918 172.16.0.0/12
            a == 192 && b == 168 -> true // RFC1918 192.168.0.0/16
            a == 169 && b == 254 -> true // RFC3927 Link-local 169.254.0.0/16
            a == 127 -> allowLoopback // RFC1122 Loopback 127.0.0.0/8
            else -> false
        }
    }

    private fun isIpv6LiteralSyntax(host: String): Boolean {
        return host.all { ch -> ch in '0'..'9' || ch in 'a'..'f' || ch == ':' || ch == '.' }
    }

    private fun isAllowedLocalIpv6Bytes(bytes: ByteArray, allowLoopback: Boolean): Boolean {
        // Loopback ::1
        val isLoopback = (0 until 15).all { bytes[it].toInt() == 0 } && bytes[15].toInt() == 1
        if (isLoopback) return allowLoopback

        val b0 = bytes[0].toInt() and 0xFF
        val b1 = bytes[1].toInt() and 0xFF
        // Link-local fe80::/10
        if (b0 == 0xFE && (b1 and 0xC0) == 0x80) return true
        // Unique local address (ULA) fc00::/7
        if ((b0 and 0xFE) == 0xFC) return true

        // IPv4-mapped IPv6 ::ffff:a.b.c.d
        val isV4Mapped = (0 until 10).all { bytes[it].toInt() == 0 } &&
            (bytes[10].toInt() and 0xFF) == 0xFF &&
            (bytes[11].toInt() and 0xFF) == 0xFF
        if (isV4Mapped) {
            return isAllowedLocalIpv4Bytes(bytes.copyOfRange(12, 16), allowLoopback)
        }
        return false
    }

    internal fun validateBridgeUrl(rawUrl: String): URL {
        val normalized = normalizeBaseUrl(rawUrl)
        require(normalized.isNotEmpty()) { "Bridge URL is empty" }
        val url = URL(normalized)
        require(url.userInfo == null) { "Bridge URL must not contain embedded credentials" }
        val scheme = url.protocol.lowercase()
        require(scheme == "https" || (scheme == "http" && isAllowedLocalHost(url.host, allowLoopback = true))) {
            "Cleartext HTTP is only allowed for local LAN Vellum Bridge hosts"
        }
        return url
    }

    fun discoverBridges(
        udpPort: Int = DEFAULT_DISCOVERY_UDP_PORT,
        timeoutMs: Int = 1100,
        includeLoopback: Boolean = false
    ): List<DiscoveredBridge> {
        val discovered = LinkedHashMap<String, DiscoveredBridge>()
        val probe = "VELLUM_DISCOVER".toByteArray(StandardCharsets.UTF_8)
        val targets = LinkedHashSet<InetAddress>()
        runCatching { targets.add(InetAddress.getByName("255.255.255.255")) }
        runCatching {
            val ifaces = NetworkInterface.getNetworkInterfaces()
            while (ifaces != null && ifaces.hasMoreElements()) {
                val iface = ifaces.nextElement()
                if (!iface.isUp || iface.isLoopback) continue
                for (addr in iface.interfaceAddresses) {
                    val bc = addr.broadcast
                    if (bc is Inet4Address) targets.add(bc)
                }
            }
        }
        if (includeLoopback) {
            runCatching { targets.add(InetAddress.getByName("127.0.0.1")) }
        }

        val sock = runCatching {
            DatagramSocket().apply {
                broadcast = true
                soTimeout = 280
            }
        }.getOrNull() ?: return emptyList()

        try {
            for (target in targets) {
                runCatching {
                    sock.send(DatagramPacket(probe, probe.size, target, udpPort))
                }
            }
            val deadline = System.currentTimeMillis() + timeoutMs.coerceAtLeast(300)
            val buf = ByteArray(4096)
            while (System.currentTimeMillis() < deadline) {
                val pkt = DatagramPacket(buf, buf.size)
                try {
                    sock.receive(pkt)
                    val json = String(pkt.data, pkt.offset, pkt.length, StandardCharsets.UTF_8)
                    val parsed = parseDiscoveryJson(json)
                    val senderHost = pkt.address?.hostAddress.orEmpty()
                    if (parsed != null &&
                        parsed.port in 1..65535 &&
                        isAllowedLocalHost(senderHost, allowLoopback = includeLoopback)
                    ) {
                        val item = parsed.copy(host = senderHost)
                        discovered["${item.host}:${item.port}"] = item
                    }
                } catch (_: SocketTimeoutException) {
                    // Continue waiting until overall discovery deadline expires
                } catch (_: Exception) {
                    break
                }
            }
        } finally {
            runCatching { sock.close() }
        }
        return discovered.values.toList()
    }

    fun fetchStatus(baseUrl: String, pin: String = ""): Result<BridgeStatus> = runCatching {
        val url = "${normalizeBaseUrl(baseUrl)}/api/status"
        val json = httpGetText(url, pin)
        parseStatusJson(json) ?: error("Invalid status payload from Vellum Bridge")
    }

    fun fetchFiles(baseUrl: String, pin: String = ""): Result<List<BridgeFileItem>> = runCatching {
        val url = "${normalizeBaseUrl(baseUrl)}/api/files"
        val json = httpGetText(url, pin)
        parseFilesJson(json)
    }

    fun pullLiveArchicad3D(baseUrl: String, pin: String = ""): Result<BridgePull3DResult> = runCatching {
        val url = "${normalizeBaseUrl(baseUrl)}/api/archicad/pull3d"
        val json = httpPostText(url, pin, "{}", readTimeoutMs = 60_000)
        parsePull3DResultJson(json) ?: error("Invalid 3D stream response from Vellum Bridge")
    }

    fun triggerIndesignOptimize(baseUrl: String, pin: String = ""): Result<String> = runCatching {
        val url = "${normalizeBaseUrl(baseUrl)}/api/indesign/optimize"
        val json = httpPostText(url, pin, "{}", readTimeoutMs = 10_000)
        extractStringField(json, "message").orEmpty().ifBlank { "InDesign full-document previews configured" }
    }

    fun downloadToLocalFile(baseUrl: String, pin: String = "", fileName: String, destDir: File): Result<File> = runCatching {
        val cleanName = fileName.substringAfterLast('/').substringAfterLast('\\')
        require(cleanName.isNotEmpty() && !cleanName.contains("..")) { "Invalid filename" }
        val encoded = URLEncoder.encode(cleanName, "UTF-8").replace("+", "%20")
        val url = validateBridgeUrl("${normalizeBaseUrl(baseUrl)}/api/download/$encoded")
        destDir.mkdirs()
        val outFile = File(destDir, cleanName)
        require(outFile.canonicalFile.parentFile == destDir.canonicalFile) { "Invalid destination path" }
        val partFile = File(destDir, "$cleanName.part")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            instanceFollowRedirects = false
            connectTimeout = 5000
            readTimeout = 30000
            if (pin.isNotBlank()) setRequestProperty("X-Vellum-Pin", pin.trim())
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                error("HTTP $code downloading $cleanName")
            }
            var totalBytes = 0L
            conn.inputStream.use { input ->
                FileOutputStream(partFile).use { output ->
                    val buf = ByteArray(16_384)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        if (n == 0) continue
                        totalBytes += n
                        require(totalBytes <= MAX_DOWNLOAD_BYTES) { "Bridge download exceeds size limit" }
                        output.write(buf, 0, n)
                    }
                    output.flush()
                }
            }
            if (outFile.exists()) outFile.delete()
            if (!partFile.renameTo(outFile)) {
                partFile.copyTo(outFile, overwrite = true)
                partFile.delete()
            }
            outFile
        } catch (t: Throwable) {
            partFile.delete()
            throw t
        } finally {
            conn.disconnect()
        }
    }

    internal fun parseDiscoveryJson(json: String): DiscoveredBridge? {
        if (!json.contains("Vellum Bridge")) return null
        val host = extractStringField(json, "host").orEmpty()
        val port = extractLongField(json, "port")?.toInt() ?: 8765
        val machine = extractStringField(json, "machine").orEmpty().ifBlank { "Desktop" }
        val pinRequired = extractBoolField(json, "pinRequired") ?: false
        val acConnected = extractBoolField(json, "archicadConnected") ?: false
        val acInfo = extractStringField(json, "archicadInfo").orEmpty()
        val projectName = extractStringField(json, "projectName").orEmpty()
        return DiscoveredBridge(
            host = host,
            port = port,
            machineName = machine,
            pinRequired = pinRequired,
            archicadConnected = acConnected,
            archicadInfo = acInfo,
            projectName = projectName
        )
    }

    internal fun parseStatusJson(json: String): BridgeStatus? {
        if (!json.contains("\"ok\":true") && !json.contains("\"ok\": true")) return null
        val host = extractStringField(json, "host").orEmpty()
        val port = extractLongField(json, "port")?.toInt() ?: 8765
        val watchDir = extractStringField(json, "watchDir").orEmpty()
        val usbAuto = extractBoolField(json, "usbAutoPush") ?: false
        val usbConnected = extractBoolField(json, "usbConnected") ?: false
        val acConnected = extractNestedBool(json, "archicad", "connected") ?: false
        val acPort = extractNestedLong(json, "archicad", "port")?.toInt() ?: 0
        val acInfo = extractNestedString(json, "archicad", "productInfo").orEmpty()
        val acProj = extractNestedString(json, "archicad", "projectName").orEmpty()
        val acTapir = extractNestedBool(json, "archicad", "tapirReady") ?: false
        val hostLabel = if (host.isNotBlank()) "$host:$port" else ""
        return BridgeStatus(
            hostLabel = hostLabel,
            watchDir = watchDir,
            usbAutoPush = usbAuto,
            usbConnected = usbConnected,
            archicad = BridgeArchicadStatus(
                connected = acConnected,
                port = acPort,
                productInfo = acInfo,
                projectName = acProj,
                tapirReady = acTapir
            )
        )
    }

    internal fun parsePull3DResultJson(json: String): BridgePull3DResult? {
        if (!json.contains("\"ok\":true") && !json.contains("\"ok\": true")) return null
        val fileName = extractStringField(json, "fileName") ?: return null
        val elemCount = extractLongField(json, "elementCount")?.toInt() ?: 0
        val triCount = extractLongField(json, "triangleCount")?.toInt() ?: 0
        val sizeBytes = extractLongField(json, "sizeBytes") ?: 0L
        val msg = extractStringField(json, "message").orEmpty().ifBlank { fileName }
        return BridgePull3DResult(
            fileName = fileName,
            elementCount = elemCount,
            triangleCount = triCount,
            sizeBytes = sizeBytes,
            message = msg
        )
    }

    internal fun parseFilesJson(json: String): List<BridgeFileItem> {
        val marker = "\"files\""
        val idx = json.indexOf(marker)
        if (idx < 0) return emptyList()
        val arrStart = json.indexOf('[', idx)
        if (arrStart < 0) return emptyList()
        val arrEnd = findMatchingBracket(json, arrStart, '[', ']')
        if (arrEnd <= arrStart) return emptyList()
        val body = json.substring(arrStart + 1, arrEnd)
        val items = ArrayList<BridgeFileItem>()
        var cursor = 0
        while (cursor < body.length) {
            val objStart = body.indexOf('{', cursor)
            if (objStart < 0) break
            val objEnd = findMatchingBracket(body, objStart, '{', '}')
            if (objEnd <= objStart) break
            val slice = body.substring(objStart, objEnd + 1)
            val name = extractStringField(slice, "name")
            if (!name.isNullOrBlank()) {
                items.add(
                    BridgeFileItem(
                        name = name,
                        sizeBytes = extractLongField(slice, "sizeBytes") ?: 0L,
                        modifiedMs = extractLongField(slice, "modifiedMs") ?: 0L,
                        format = extractStringField(slice, "format").orEmpty()
                    )
                )
            }
            cursor = objEnd + 1
        }
        return items
    }

    private fun httpGetText(urlStr: String, pin: String): String {
        val url = validateBridgeUrl(urlStr)
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            instanceFollowRedirects = false
            connectTimeout = 4500
            readTimeout = 8000
            if (pin.isNotBlank()) setRequestProperty("X-Vellum-Pin", pin.trim())
        }
        return readHttpResponse(conn)
    }

    private fun httpPostText(urlStr: String, pin: String, jsonBody: String, readTimeoutMs: Int = 8000): String {
        val url = validateBridgeUrl(urlStr)
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            instanceFollowRedirects = false
            doOutput = true
            connectTimeout = 4500
            readTimeout = readTimeoutMs
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            if (pin.isNotBlank()) setRequestProperty("X-Vellum-Pin", pin.trim())
        }
        return try {
            conn.outputStream.use { it.write(jsonBody.toByteArray(StandardCharsets.UTF_8)) }
            readHttpResponse(conn)
        } finally {
            conn.disconnect()
        }
    }

    private fun readHttpResponse(conn: HttpURLConnection): String {
        try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else (conn.errorStream ?: conn.inputStream)
            val text = if (stream != null) {
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(8192)
                stream.use { s ->
                    while (true) {
                        val n = s.read(buf)
                        if (n < 0) break
                        if (n == 0) continue
                        require(out.size() + n <= MAX_JSON_RESPONSE_BYTES) { "Bridge response exceeds size limit" }
                        out.write(buf, 0, n)
                    }
                }
                String(out.toByteArray(), StandardCharsets.UTF_8)
            } else {
                ""
            }
            if (code !in 200..299) {
                val err = extractStringField(text, "error") ?: extractStringField(text, "message")
                error(err ?: "HTTP $code")
            }
            return text
        } finally {
            conn.disconnect()
        }
    }

    private fun findMatchingBracket(s: String, openIdx: Int, openCh: Char, closeCh: Char): Int {
        var depth = 0
        var inStr = false
        var escape = false
        for (i in openIdx until s.length) {
            val c = s[i]
            if (escape) {
                escape = false
                continue
            }
            if (c == '\\' && inStr) {
                escape = true
                continue
            }
            if (c == '"') {
                inStr = !inStr
                continue
            }
            if (!inStr) {
                if (c == openCh) depth++
                else if (c == closeCh) {
                    depth--
                    if (depth == 0) return i
                }
            }
        }
        return -1
    }

    private fun extractStringField(json: String, key: String): String? {
        val rx = Regex("\"${Regex.escape(key)}\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"")
        val match = rx.find(json) ?: return null
        return unescapeJson(match.groupValues[1])
    }

    private fun extractLongField(json: String, key: String): Long? {
        val rx = Regex("\"${Regex.escape(key)}\"\\s*:\\s*(-?\\d+)")
        return rx.find(json)?.groupValues?.get(1)?.toLongOrNull()
    }

    private fun extractBoolField(json: String, key: String): Boolean? {
        val rx = Regex("\"${Regex.escape(key)}\"\\s*:\\s*(true|false)")
        return when (rx.find(json)?.groupValues?.get(1)) {
            "true" -> true
            "false" -> false
            else -> null
        }
    }

    private fun extractNestedSection(json: String, parentKey: String): String? {
        val idx = json.indexOf("\"$parentKey\"")
        if (idx < 0) return null
        val start = json.indexOf('{', idx)
        if (start < 0) return null
        val end = findMatchingBracket(json, start, '{', '}')
        return if (end > start) json.substring(start, end + 1) else null
    }

    private fun extractNestedBool(json: String, parentKey: String, key: String): Boolean? =
        extractNestedSection(json, parentKey)?.let { extractBoolField(it, key) }

    private fun extractNestedLong(json: String, parentKey: String, key: String): Long? =
        extractNestedSection(json, parentKey)?.let { extractLongField(it, key) }

    private fun extractNestedString(json: String, parentKey: String, key: String): String? =
        extractNestedSection(json, parentKey)?.let { extractStringField(it, key) }

    internal fun unescapeJson(raw: String): String {
        if (!raw.contains('\\')) return raw
        val sb = StringBuilder(raw.length)
        var i = 0
        while (i < raw.length) {
            val ch = raw[i]
            if (ch == '\\' && i + 1 < raw.length) {
                when (val next = raw[i + 1]) {
                    '\\' -> { sb.append('\\'); i += 2; continue }
                    '"' -> { sb.append('"'); i += 2; continue }
                    '/' -> { sb.append('/'); i += 2; continue }
                    'n' -> { sb.append('\n'); i += 2; continue }
                    'r' -> { sb.append('\r'); i += 2; continue }
                    't' -> { sb.append('\t'); i += 2; continue }
                    else -> { sb.append(ch).append(next); i += 2; continue }
                }
            }
            sb.append(ch)
            i++
        }
        return sb.toString()
    }
}