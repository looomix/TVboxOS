package com.tvbox.os.data

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import com.tvbox.os.util.DnsUtil
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit
import com.tvbox.os.util.tr

/**
 * 网络层。UA 通过构造参数注入，默认取设置里的值，方便单测时替换。
 * [applyDns] 控制是否套用设置里的 DoH（单测里关闭以保持确定性）。
 */
class Net(
    applyDns: Boolean = true,
    private val userAgent: () -> String = { Store.userAgent }
) {

    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .followRedirects(true)
        .followSslRedirects(true)
        .apply {
            if (applyDns) {
                val seed = OkHttpClient.Builder()
                    .connectTimeout(8, TimeUnit.SECONDS)
                    .readTimeout(8, TimeUnit.SECONDS)
                    .build()
                dns(DnsUtil.resolve(seed))
            }
        }
        .build()

    /**
     * 播放专用连接池：与接口/下载分开，避免批量请求把播放连接抢光；
     * 读超时放宽到 40s，慢源不会在 25s 被误杀。
     */
    val playerClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(40, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .followRedirects(true)
            .followSslRedirects(true)
            .connectionPool(okhttp3.ConnectionPool(8, 30, TimeUnit.SECONDS))
            .apply {
                if (applyDns) {
                    val seed = OkHttpClient.Builder()
                        .connectTimeout(8, TimeUnit.SECONDS)
                        .readTimeout(8, TimeUnit.SECONDS)
                        .build()
                    dns(DnsUtil.resolve(seed))
                }
            }
            .build()
    }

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
        val resp: Response = clientFor(timeoutSec).newCall(builder.build()).execute()
        resp.use { r ->
            // 非 2xx 直接抛错：脏站点返回的 404/403 页面当配置解析只会得到空结果
            if (!r.isSuccessful) throw IOException("HTTP ${r.code}")
            val body = r.body ?: return ""
            var bytes = readCapped(body.byteStream(), body.contentLength())
            // XMLTV/直播源常直接给 gzip 二进制（无 Content-Encoding 头），按魔数判断解压
            if (bytes.size >= 2 && (bytes[0] == 0x1f.toByte() && bytes[1] == 0x8b.toByte())) {
                // 解压后也要限流：压缩比极高的源可把 16MB 压缩包解压成数 GB，直接 readBytes 会 OOM
                bytes = java.util.zip.GZIPInputStream(java.io.ByteArrayInputStream(bytes)).use { readCapped(it, -1) }
            }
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
        clientFor(timeoutSec).newCall(builder.build()).execute().use { resp ->
            if (!resp.isSuccessful) null else resp.body?.let { readCapped(it.byteStream(), it.contentLength()) }
        }
    }.getOrNull()

    /** 只探测可达性与首字节延迟，用于直播源测速 */
    fun probe(url: String, timeoutMs: Int = 4000): Long {
        return try {
            val start = System.currentTimeMillis()
            val req = Request.Builder().url(url).header("User-Agent", userAgent()).get().build()
            timeoutClient(timeoutMs)
                .newCall(req).execute().use { resp ->
                    if (resp.code in 200..399) System.currentTimeMillis() - start else -1L
                }
        } catch (e: Exception) {
            -1L
        }
    }

    /** 只看响应头，用于判断「播放地址」其实是网页而不是流 */
    fun contentType(url: String, timeoutMs: Int = 4000): String? = runCatching {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", userAgent())
            .header("Range", "bytes=0-2047")
            .get()
            .build()
        timeoutClient(timeoutMs)
            .newCall(req).execute().use { resp ->
                resp.body?.contentType()?.let { "${it.type}/${it.subtype}" }
            }
    }.getOrNull()

    fun buildUrl(api: String, params: Map<String, String?>): String {
        val sb = StringBuilder(api)
        if (!api.contains("?")) sb.append('?') else if (!api.endsWith("&")) sb.append('&')
        params.forEach { (k, v) ->
            if (v != null) sb.append(k).append('=').append(encode(v)).append('&')
        }
        return sb.toString().trimEnd('&')
    }

    /** 按超时值缓存派生 client：newBuilder 共享连接池/线程池，只省掉重复分配 */
    private val secClients = java.util.concurrent.ConcurrentHashMap<Long, OkHttpClient>()
    private val msClients = java.util.concurrent.ConcurrentHashMap<Int, OkHttpClient>()

    private fun clientFor(timeoutSec: Long): OkHttpClient =
        if (timeoutSec > 0) secClients.getOrPut(timeoutSec) {
            client.newBuilder()
                .connectTimeout(timeoutSec, TimeUnit.SECONDS)
                .readTimeout(timeoutSec, TimeUnit.SECONDS)
                .build()
        } else client

    private fun timeoutClient(timeoutMs: Int): OkHttpClient =
        msClients.getOrPut(timeoutMs) {
            client.newBuilder()
                .connectTimeout(timeoutMs.toLong(), TimeUnit.MILLISECONDS)
                .readTimeout(timeoutMs.toLong(), TimeUnit.MILLISECONDS)
                .build()
        }

    /** 边读边计数，防止异常大响应把内存打爆 */
    internal fun readCapped(input: java.io.InputStream, length: Long): ByteArray {
        if (length > MAX_BYTES) throw IOException(tr("响应过大（%s MB）", length / 1024 / 1024))
        val expect = if (length in 1..MAX_BYTES) length.toInt() else 8192
        val out = ByteArrayOutputStream(expect)
        val buf = ByteArray(8192)
        var total = 0L
        input.use { stream ->
            while (true) {
                val n = stream.read(buf)
                if (n < 0) break
                total += n
                if (total > MAX_BYTES) throw IOException(tr("响应过大（超过 %s MB）", MAX_BYTES / 1024 / 1024))
                out.write(buf, 0, n)
            }
        }
        return out.toByteArray()
    }

    companion object {
        /** 单个响应上限：配置文件、直播列表、字幕都远小于这个量级 */
        const val MAX_BYTES = 16L * 1024 * 1024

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
