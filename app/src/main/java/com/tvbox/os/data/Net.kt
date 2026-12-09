package com.tvbox.os.data

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.util.concurrent.TimeUnit

/**
 * 网络层。UA 通过构造参数注入，默认取设置里的值，方便单测时替换。
 */
class Net(private val userAgent: () -> String = { Store.userAgent }) {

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
        builder.header("User-Agent", userAgent())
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
            // 老站点常是 GBK：UTF-8 解出大量替换符时回退一次
            if (charset == null && text.count { it == '\uFFFD' } > 3) {
                text = runCatching { String(bytes, charset("GBK")) }.getOrDefault(text)
            }
            return text
        }
    }

    /** 取原始字节：字幕这类需要自己判断 UTF-8 / GBK 的文件用 */
    fun getBytes(url: String, referer: String? = null, timeoutSec: Long = 0): ByteArray? = runCatching {
        val builder = Request.Builder().url(url).get().header("User-Agent", userAgent())
        if (!referer.isNullOrBlank()) builder.header("Referer", referer)
        val clientToUse = if (timeoutSec > 0) {
            client.newBuilder().readTimeout(timeoutSec, TimeUnit.SECONDS).build()
        } else client
        clientToUse.newCall(builder.build()).execute().use { resp ->
            if (!resp.isSuccessful) null else resp.body?.bytes()
        }
    }.getOrNull()

    /** 只探测可达性与首字节延迟，用于直播源测速 */
    fun probe(url: String, timeoutMs: Int = 4000): Long {
        return try {
            val start = System.currentTimeMillis()
            val req = Request.Builder().url(url).header("User-Agent", userAgent()).get().build()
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
            if (v != null) sb.append(k).append('=').append(encode(v)).append('&')
        }
        return sb.toString().trimEnd('&')
    }

    companion object {
        private const val SAFE = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_.~"

        /** 自己实现百分号编码，避免依赖 android.net.Uri，方便 JVM 测试 */
        fun encode(s: String): String {
            val sb = StringBuilder()
            for (b in s.toByteArray(Charsets.UTF_8)) {
                val c = b.toInt() and 0xFF
                sb.append(if (c.toChar() in SAFE) c.toChar() else "%${"%02X".format(c)}")
            }
            return sb.toString()
        }
    }
}
