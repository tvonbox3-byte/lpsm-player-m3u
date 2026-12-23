package com.lpsm.player.data

import okhttp3.*
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.util.concurrent.TimeUnit

internal class PlaylistCookies : CookieJar {
    private val sessions = mutableMapOf<String, MutableList<Cookie>>()

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        val stored = sessions.getOrPut(url.host) { mutableListOf() }
        for (cookie in cookies) {
            stored.removeAll { it.name == cookie.name && it.path == cookie.path && it.domain == cookie.domain }
            if (cookie.expiresAt > System.currentTimeMillis()) stored.add(cookie)
        }
    }

    override fun loadForRequest(url: HttpUrl) = sessions[url.host].orEmpty()
        .filter { it.expiresAt > System.currentTimeMillis() && it.matches(url) }
        .sortedByDescending { it.path.length }
}

internal object PlaylistHttp {
    private val base = OkHttpClient.Builder()
        .followRedirects(false)
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .build()

    fun open(address: String, version: String): Response {
        val client = base.newBuilder().cookieJar(PlaylistCookies()).build()
        var url = PlaylistInput.address(address).toHttpUrlOrNull()
            ?: throw PlaylistFailure("Endereço da lista inválido.")
        repeat(9) { step ->
            val request = Request.Builder().url(url)
                .header("User-Agent", "LPSM/$version (Android)")
                .header("Accept", "application/x-mpegURL, application/vnd.apple.mpegurl, audio/x-mpegurl, text/plain, */*")
                .header("Accept-Encoding", "gzip")
                .header("Cache-Control", "no-cache")
                .build()
            val response = client.newCall(request).execute()
            if (response.isSuccessful) return response
            response.use {
                if (!it.isRedirect) {
                    val context = if (step > 0) " Após redirecionamento." else ""
                    throw PlaylistFailure(PlaylistInput.httpReason(it.code) + context)
                }
                val next = it.header("Location")?.let(url::resolve)
                    ?: throw PlaylistFailure("Redirecionamento inválido na lista.")
                if (url.isHttps && !next.isHttps) {
                    throw PlaylistFailure("A lista tentou trocar HTTPS por uma conexão sem proteção.")
                }
                url = next
            }
        }
        throw PlaylistFailure("Redirecionamentos demais na lista.")
    }
}
