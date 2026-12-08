package com.tvbox.os.data

import android.net.Uri
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.util.concurrent.TimeUnit

class Net {
    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    fun get(
        url: String,
        headers: Map<String, String> = emptyMap(),
        referer: String? = null,
        timeoutSec: Long = 0
    ): String {
        val builder = Request.Builder().url(url).get()
        builder.header("User-Agent", Store.userAgent)
        if (!referer.isNullOrBlank()) builder.header("Referer", referer)
        headers.forEach { (k, v) -> builder.header(k, v) }
        val clientToUse = if (timeoutSec > 0) {
            client.newBuilder().readTimeout(timeoutSec, TimeUnit.SECONDS).build()
        } else client
        val resp: Response = clientToUse.newCall(builder.build()).execute()
        resp.use { r ->
            val body = r.body ?: return ""
            val bytes = body.bytes()
            val charset = runCatching { body.contentType()?.charset() }.getOrNull()
            var text = runCatching { String(bytes, charset ?: Charsets.UTF_8) }.getOrDefault("")
            if (charset == null && text.count { it == '\uFFFD' } > 3) {
                text = runCatching { String(bytes, charset("GBK")) }.getOrDefault(text)
            }
            return text
        }
    }

    /** 只探测可达性与首字节延迟，用于直播源测速 */
    fun probe(url: String, timeoutMs: Int = 4000): Long {
        return try {
            val start = System.currentTimeMillis()
            val req = Request.Builder().url(url).header("User-Agent", Store.userAgent).get().build()
            client.newBuilder()
                .connectTimeout(timeoutMs.toLong(), TimeUnit.MILLISECONDS)
                .readTimeout(timeoutMs.toLong(), TimeUnit.MILLISECONDS)
                .build()
                .newCall(req).execute().use { resp ->
                    if (resp.code in 200..399) System.currentTimeMillis() - start else -1L
                }
        } catch (e: Exception) {
            -1L
        }
    }

    fun buildUrl(api: String, params: Map<String, String?>): String {
        val sb = StringBuilder(api)
        if (!api.contains("?")) sb.append('?') else if (!api.endsWith("&")) sb.append('&')
        params.forEach { (k, v) ->
            if (v != null) sb.append(k).append('=').append(Uri.encode(v)).append('&')
        }
        return sb.toString().trimEnd('&')
    }
}
