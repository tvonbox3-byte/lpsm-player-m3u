package com.lpsm.player.data

import java.io.BufferedInputStream
import java.io.BufferedReader
import java.io.InputStream
import java.util.zip.GZIPInputStream

internal class PlaylistFailure(message: String) : IllegalStateException(message)

internal object PlaylistInput {
    private val escapedSeparator = Regex("""(?:\\&|&amp;)(?=(?:username|password|type|output)=)""", RegexOption.IGNORE_CASE)

    fun address(raw: String): String {
        val url = raw.trim()
        if (!url.substringBefore('?').endsWith("/get.php", true) || '?' !in url) return url
        val query = url.substringAfter('?').substringBefore('#')
        return url.substringBefore('?') + "?" + query.replace(escapedSeparator, "&") +
            url.substringAfter('?').drop(query.length)
    }

    fun decoded(input: InputStream): InputStream {
        val stream = BufferedInputStream(input)
        stream.mark(2)
        val gzip = stream.read() == 0x1f && stream.read() == 0x8b
        stream.reset()
        return if (gzip) GZIPInputStream(stream) else stream
    }

    fun preview(reader: BufferedReader): String {
        reader.mark(8193)
        val buffer = CharArray(8192)
        var size = 0
        while (size < buffer.size) {
            val count = reader.read(buffer, size, buffer.size - size)
            if (count <= 0) break
            size += count
            if (String(buffer, 0, size).any { it != '\uFEFF' && !it.isWhitespace() }) break
        }
        reader.reset()
        return String(buffer, 0, size)
    }

    fun reason(error: Exception): String = when (error) {
        is PlaylistFailure -> error.message.orEmpty()
        is java.net.UnknownHostException -> "Endereço da lista não encontrado na rede."
        is java.net.SocketTimeoutException -> "O servidor da lista demorou para responder."
        is javax.net.ssl.SSLException -> "Não foi possível validar a conexão segura da lista."
        is java.net.MalformedURLException -> "Endereço da lista inválido."
        is java.io.IOException -> "Falha de conexão ou transferência interrompida."
        else -> "Não foi possível processar a lista."
    }
}
