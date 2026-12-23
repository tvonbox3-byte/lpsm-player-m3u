package com.lpsm.player.data

import org.junit.Assert.*
import org.junit.Test
import java.io.*
import java.util.zip.GZIPOutputStream

class PlaylistInputTest {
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
