package com.lpsm.player.data

import org.junit.Assert.*
import org.junit.Test
import java.io.*
import java.util.zip.GZIPOutputStream

class PlaylistInputTest {
    @Test fun redirectSessionAndRefusal() {
        val server = java.net.ServerSocket(0, 4, java.net.InetAddress.getByName("127.0.0.1"))
        val calls = java.util.concurrent.atomic.AtomicInteger()
        kotlin.concurrent.thread(isDaemon = true) {
            repeat(3) {
                server.accept().use { socket ->
                    val reader = socket.getInputStream().bufferedReader()
                    val lines = generateSequence { reader.readLine() }.takeWhile { it.isNotEmpty() }.toList()
                    val status = when {
                        lines.first().startsWith("GET /get.php ") ->
                            "302 Found\r\nLocation: /list\r\nSet-Cookie: session=test; Path=/"
                        else -> {
                            calls.incrementAndGet()
                            if ("Cookie: session=test" in lines && "User-Agent: LPSM/2.2.37 (Android)" in lines)
                                "200 OK" else "403 Forbidden"
                        }
                    }
                    socket.getOutputStream().write("HTTP/1.1 $status\r\nConnection: close\r\nContent-Length: 0\r\n\r\n".toByteArray())
                }
            }
        }
        try {
            val host = "http://127.0.0.1:${server.localPort}"
            PlaylistHttp.open("$host/get.php", "2.2.37").use { assertEquals(200, it.code) }
            val error = assertThrows(PlaylistFailure::class.java) {
                PlaylistHttp.open("$host/list", "2.2.37").close()
            }
            assertTrue(error.message!!.contains("403"))
            assertEquals(2, calls.get())
        } finally {
            server.close()
        }
    }
    @Test fun httpErrorsKeepStatus() {
        for (code in listOf(401, 403, 404, 429, 503)) {
            val error = PlaylistFailure(PlaylistInput.httpReason(code))
            assertTrue(PlaylistInput.reason(error).startsWith("HTTP $code "))
        }
    }

    @Test fun connectionErrorsAreDistinct() {
        val errors = listOf(java.net.ConnectException("private"), java.net.SocketTimeoutException("private"),
            java.net.SocketException("private"), EOFException("private"), java.util.zip.ZipException("private"))
        val messages = errors.map(PlaylistInput::reason)
        assertEquals(errors.size, messages.distinct().size)
        assertFalse(messages.any { "private" in it })
    }
    @Test fun copiedLinks() {
        val url = "http://example.invalid/get.php?username=demo&password=Ab%26C+1&type=m3u_plus&output=hls"
        for (separator in listOf("&", "\\&", "&amp;")) {
            assertEquals(url, PlaylistInput.address(url.replace("&", separator)))
        }
    }

    @Test fun compressedList() {
        val bytes = ByteArrayOutputStream()
        GZIPOutputStream(bytes).bufferedWriter().use {
            it.write("#EXTM3U\n#EXTINF:-1 group-title=\"TV\",Canal\nhttp://example.invalid/live/1.m3u8\n")
        }
        val reader = PlaylistInput.decoded(bytes.toByteArray().inputStream()).bufferedReader()
        assertTrue(PlaylistInput.preview(reader).startsWith("#EXTM3U"))
        assertEquals(1, M3uParser.parse(reader, liveOnly = true).size)
    }

    @Test fun fragmentedHeader() {
        val reader = BufferedReader(StringReader("\uFEFF\n#EXTM3U"), 2)
        assertTrue(PlaylistInput.preview(reader).contains("#"))
        assertEquals(0xfeff, reader.read())
    }

    @Test fun hidesNetworkDetails() {
        assertFalse(PlaylistInput.reason(IOException("private")).contains("private"))
    }
}
