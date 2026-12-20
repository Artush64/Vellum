package com.designviewer.app

import com.designviewer.app.android.VellumBridgeClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.ServerSocket
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicBoolean

class VellumBridgeClientTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun normalizesBaseUrlAndParsesStatusAndFilesJson() {
        assertEquals("http://192.168.1.42:8765", VellumBridgeClient.normalizeBaseUrl(" 192.168.1.42:8765/ "))
        assertEquals("https://10.0.0.5:8443", VellumBridgeClient.normalizeBaseUrl("https://10.0.0.5:8443/"))

        val statusJson = """
            {"ok":true,"app":"Vellum Bridge","host":"192.168.1.42","port":8765,"watchDir":"C:\\Users\\demo\\Documents\\VellumSync","usbAutoPush":true,"usbConnected":false,"archicad":{"connected":true,"port":19723,"productInfo":"Archicad 30 INT","projectName":"Pavilion","tapirReady":true}}
        """.trimIndent()
        val parsed = VellumBridgeClient.parseStatusJson(statusJson)
        assertNotNull(parsed)
        assertEquals("192.168.1.42:8765", parsed!!.hostLabel)
        assertTrue(parsed.usbAutoPush)
        assertTrue(parsed.archicad.connected)
        assertTrue(parsed.archicad.tapirReady)
        assertEquals("Pavilion", parsed.archicad.projectName)
        assertEquals(19723, parsed.archicad.port)

        val filesJson = """{"ok":true,"files":[{"name":"Pavilion_Live3D.obj","sizeBytes":2048,"modifiedMs":1700000,"format":"3D"}]}"""
        val files = VellumBridgeClient.parseFilesJson(filesJson)
        assertEquals(1, files.size)
        assertEquals("Pavilion_Live3D.obj", files[0].name)
        assertEquals("3D", files[0].format)
    }

    @Test
    fun discoversLocalBridgeOverUdpBroadcastSocket() {
        val udpServer = DatagramSocket(0, InetAddress.getByName("127.0.0.1"))
        val running = AtomicBoolean(true)
        val worker = Thread {
            val buf = ByteArray(512)
            while (running.get()) {
                val pkt = DatagramPacket(buf, buf.size)
                try {
                    udpServer.receive(pkt)
                } catch (_: Exception) {
                    break
                }
                val msg = String(pkt.data, 0, pkt.length, StandardCharsets.UTF_8)
                if (msg.startsWith("VELLUM_DISCOVER")) {
                    val reply = """
                        {"app":"Vellum Bridge","host":"127.0.0.1","port":8765,"pinRequired":false,"machine":"STUDIO-PC","archicadConnected":true,"archicadInfo":"Archicad 30 INT","projectName":"Villa"}
                    """.trimIndent().toByteArray(StandardCharsets.UTF_8)
                    udpServer.send(DatagramPacket(reply, reply.size, pkt.address, pkt.port))
                }
            }
        }
        worker.isDaemon = true
        worker.start()

        try {
            val found = VellumBridgeClient.discoverBridges(
                udpPort = udpServer.localPort,
                timeoutMs = 700,
                includeLoopback = true
            )
            assertEquals(1, found.size)
            assertEquals("STUDIO-PC", found[0].machineName)
            assertFalse(found[0].pinRequired)
            assertTrue(found[0].archicadConnected)
            assertEquals("Villa", found[0].projectName)
            assertEquals("http://127.0.0.1:8765", found[0].baseUrl)
        } finally {
            running.set(false)
            runCatching { udpServer.close() }
        }
    }

    @Test
    fun roundTripsStatusFilesDownloadPull3DAndIndesignOptimize() {
        val sampleObj = "v 0 0 0\nv 1 0 0\nv 0 1 0\ng Wall\nf 1 2 3\n".toByteArray(StandardCharsets.UTF_8)
        val server = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
        val running = AtomicBoolean(true)
        val worker = Thread {
            while (running.get()) {
                val sock = try { server.accept() } catch (_: Exception) { break }
                sock.use { s ->
                    val reader = BufferedReader(InputStreamReader(s.getInputStream(), StandardCharsets.US_ASCII))
                    val requestLine = reader.readLine().orEmpty()
                    var pinHeader = ""
                    while (true) {
                        val h = reader.readLine() ?: break
                        if (h.isEmpty()) break
                        if (h.startsWith("X-Vellum-Pin:", ignoreCase = true)) {
                            pinHeader = h.substringAfter(':').trim()
                        }
                    }
                    val path = requestLine.split(' ').getOrNull(1).orEmpty()
                    val (code, body) = if (pinHeader != "4242") {
                        401 to """{"ok":false,"error":"Invalid PIN"}""".toByteArray()
                    } else when (path) {
                        "/api/status" -> 200 to """{"ok":true,"host":"127.0.0.1","port":${server.localPort},"watchDir":"test","usbAutoPush":false,"usbConnected":false,"archicad":{"connected":true,"port":19723,"productInfo":"Archicad 29","projectName":"Test","tapirReady":true}}""".toByteArray()
                        "/api/files" -> 200 to """{"ok":true,"files":[{"name":"Test_Live3D.obj","sizeBytes":${sampleObj.size},"modifiedMs":123,"format":"3D"}]}""".toByteArray()
                        "/api/download/Test_Live3D.obj" -> 200 to sampleObj
                        "/api/archicad/pull3d" -> 200 to """{"ok":true,"fileName":"Test_Live3D.obj","elementCount":42,"triangleCount":1200,"sizeBytes":${sampleObj.size},"message":"Streamed 42 elements"}""".toByteArray()
                        "/api/indesign/optimize" -> 200 to """{"ok":true,"message":"Full-document previews configured"}""".toByteArray()
                        else -> 404 to """{"ok":false,"error":"not found"}""".toByteArray()
                    }
                    val headers = "HTTP/1.1 $code OK\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n"
                    s.getOutputStream().use { out ->
                        out.write(headers.toByteArray(StandardCharsets.US_ASCII))
                        out.write(body)
                        out.flush()
                    }
                }
            }
        }
        worker.isDaemon = true
        worker.start()

        try {
            val url = "127.0.0.1:${server.localPort}"
            assertTrue(VellumBridgeClient.fetchStatus(url, "9999").isFailure)

            val st = VellumBridgeClient.fetchStatus(url, "4242").getOrThrow()
            assertEquals("127.0.0.1:${server.localPort}", st.hostLabel)
            assertTrue(st.archicad.tapirReady)

            val pull = VellumBridgeClient.pullLiveArchicad3D(url, "4242").getOrThrow()
            assertEquals("Test_Live3D.obj", pull.fileName)
            assertEquals(42, pull.elementCount)
            assertEquals(1200, pull.triangleCount)

            val outDir = tempFolder.newFolder("bridge_dl")
            val downloaded = VellumBridgeClient.downloadToLocalFile(url, "4242", pull.fileName, outDir).getOrThrow()
            assertTrue(downloaded.readText(StandardCharsets.UTF_8).contains("g Wall"))

            val optMsg = VellumBridgeClient.triggerIndesignOptimize(url, "4242").getOrThrow()
            assertEquals("Full-document previews configured", optMsg)
        } finally {
            running.set(false)
            runCatching { server.close() }
        }
    }

    @Test
    fun discoveryUsesPacketSenderIpAndValidatesUrlsAndEscapes() {
        // Spoofed "host": "8.8.8.8" in UDP JSON must be overridden by actual packet sender IP (127.0.0.1)
        val udpServer = DatagramSocket(0, InetAddress.getByName("127.0.0.1"))
        val running = AtomicBoolean(true)
        val worker = Thread {
            val buf = ByteArray(512)
            while (running.get()) {
                val pkt = DatagramPacket(buf, buf.size)
                try { udpServer.receive(pkt) } catch (_: Exception) { break }
                val msg = String(pkt.data, 0, pkt.length, StandardCharsets.UTF_8)
                if (msg.startsWith("VELLUM_DISCOVER")) {
                    val reply = """
                        {"app":"Vellum Bridge","host":"8.8.8.8","port":8765,"pinRequired":true,"machine":"SPOOF-TEST"}
                    """.trimIndent().toByteArray(StandardCharsets.UTF_8)
                    udpServer.send(DatagramPacket(reply, reply.size, pkt.address, pkt.port))
                }
            }
        }
        worker.isDaemon = true
        worker.start()

        try {
            val found = VellumBridgeClient.discoverBridges(
                udpPort = udpServer.localPort,
                timeoutMs = 700,
                includeLoopback = true
            )
            assertEquals(1, found.size)
            assertEquals("127.0.0.1", found[0].host)
        } finally {
            running.set(false)
            runCatching { udpServer.close() }
        }

        // Public cleartext HTTP URLs must be rejected; LAN HTTP & HTTPS must succeed
        assertTrue(runCatching { VellumBridgeClient.validateBridgeUrl("http://example.com:8765") }.isFailure)
        assertEquals("192.168.1.50", VellumBridgeClient.validateBridgeUrl("192.168.1.50:8765").host)
        assertEquals("example.com", VellumBridgeClient.validateBridgeUrl("https://example.com:8443").host)

        // JSON unescaping handles escaped backslashes before quotes properly
        assertEquals("""C:\temp\"file".obj""", VellumBridgeClient.unescapeJson("""C:\\temp\\\"file\".obj"""))
    }
}
