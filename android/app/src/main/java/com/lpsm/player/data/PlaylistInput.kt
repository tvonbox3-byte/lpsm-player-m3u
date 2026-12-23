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

    fun httpReason(code: Int): String = when (code) {
        401 -> "HTTP 401 • A lista recusou as credenciais."
        403 -> "HTTP 403 • O servidor recusou o acesso à lista."
        404 -> "HTTP 404 • Lista não encontrada."
        429 -> "HTTP 429 • Muitas solicitações. Aguarde antes de tentar novamente."
        in 500..599 -> "HTTP $code • Erro no servidor da lista."
        in 100..499 -> "HTTP $code • Não foi possível baixar a lista."
        else -> "Resposta HTTP inválida ao baixar a lista."
    }

    fun reason(error: Exception): String = when (error) {
        is PlaylistFailure -> error.message.orEmpty()
        is java.net.ConnectException -> "Não foi possível conectar ao servidor da lista."
        is java.net.NoRouteToHostException -> "Servidor da lista inacessível nesta rede."
        is java.net.SocketException -> "A conexão foi encerrada durante o carregamento da lista."
        is java.io.EOFException -> "O download da lista terminou antes do esperado."
        is java.util.zip.ZipException -> "A lista compactada está danificada."
        is java.net.ProtocolException -> "Resposta HTTP inválida ao carregar a lista."
        is java.net.UnknownHostException -> "Endereço da lista não encontrado na rede."
        is java.net.SocketTimeoutException -> "O servidor da lista demorou para responder."
        is javax.net.ssl.SSLException -> "Não foi possível validar a conexão segura da lista."
        is java.net.MalformedURLException -> "Endereço da lista inválido."
        is java.io.IOException -> "Não foi possível ler a resposta do servidor da lista."
        else -> "Não foi possível processar a lista."
    }
}
