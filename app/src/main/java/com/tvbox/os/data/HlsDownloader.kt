package com.tvbox.os.data

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import com.tvbox.os.util.tr

/**
 * HLS(m3u8) 离线下载器（#13 的延伸）。
 *
 * 背景：直播/点播线路大量使用 HLS，m3u8 只是「播放列表」而非媒体本身。
 * 直接把 m3u8 当普通文件下下来（几十 KB 文本）会显示「已完成」却无法播放——这是必须修掉的坑。
 *
 * 本工具：
 *  - 解析主播放列表（#EXT-X-STREAM-INF），自动挑最高码率的子流；
 *  - 解析媒体播放列表的 #EXT-X-KEY（AES-128 / 无加密）与 #EXT-X-MAP 初始化段；
 *  - 逐个下载分片，AES-128-CBC 实时解密，按顺序追加合并成单个文件（TS / fMP4 均可被 ExoPlayer 识别）；
 *  - 通过回调按「已完成分片数 / 总片数」上报进度。
 *
 * 失败即抛出异常由调用方置 FAILED；用户暂停时抛 CancellationException。
 */
object HlsDownloader {

    /** AES 密钥按 URI 缓存：长剧上千分片共用同一个 key，避免重复请求。 */
    private val keyCache = java.util.concurrent.ConcurrentHashMap<String, ByteArray>()

    /** 缓存上限，防止批量下载不同视频时无限增长 */
    private const val KEY_CACHE_MAX = 256

    /** 测试/重置时清空密钥缓存 */
    fun clearKeyCache() { keyCache.clear() }

    /** 判断地址是否 HLS：先看扩展名，必要时用极小 Range 请求嗅探首行 #EXTM3U。 */
    suspend fun looksLikeHls(client: OkHttpClient, url: String, userAgent: String): Boolean {
        val path = url.substringBefore('?').substringBefore('#').lowercase()
        // 不能只看 url 里是否含 "m3u8"：m3u8.php?url=… 这类解析接口也会命中
        if (path.endsWith(".m3u8") || path.trimEnd('/').substringAfterLast('/') == "m3u8") return true
        return runCatching {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", userAgent)
                .header("Range", "bytes=0-255")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use false
                val ct = resp.header("Content-Type").orEmpty().lowercase()
                if (ct.contains("mpegurl") || ct.contains("vnd.apple.mpegurl")) return@use true
                val head = resp.body?.byteStream()?.let { input ->
                    val buf = ByteArray(256)
                    val n = input.read(buf)
                    if (n <= 0) "" else String(buf, 0, n, Charsets.UTF_8)
                }.orEmpty()
                head.trimStart('\uFEFF', ' ', '\r', '\n').startsWith("#EXTM3U")
            }
        }.getOrDefault(false)
    }

    /**
     * 下载整条 HLS 流到 [outFile]。
     * @param onProgress (doneSegments, totalSegments)，用于 UI 进度条。
     */
    suspend fun download(
        client: OkHttpClient,
        url: String,
        outFile: File,
        userAgent: String,
        onProgress: (Long, Long) -> Unit
    ) {
        val master = fetchText(client, url, userAgent)
        val mediaUrl = resolveMediaPlaylist(master, url)
        val mediaText = if (mediaUrl == url) master else fetchText(client, mediaUrl, userAgent)
        val playlist = parseMedia(mediaText, mediaUrl)

        if (playlist.segments.isEmpty()) throw IllegalStateException(tr("HLS 播放列表里没有分片"))

        val total = playlist.segments.size.toLong()
        android.util.Log.i("HlsDownloader", "playlist mediaUrl=$mediaUrl segments=$total init=${playlist.initSegment != null}")
        onProgress(0, total)

        outFile.parentFile?.mkdirs()
        // 断点续传：把已完成分片数写在 .segidx 里；暂停/失败时保留，
        // 再次下载时从下一个分片继续，而不是从头重下整部剧。
        val idxFile = File(outFile.parentFile, outFile.name + ".segidx")
        val sameLen = runCatching { idxFile.readLines().firstOrNull()?.toInt() }.getOrNull() ?: 0
        val resumeCount = sameLen.coerceIn(0, total.toInt())
        val resume = resumeCount > 0 && outFile.exists() && outFile.length() > 0
        if (!resume) {
            runCatching { if (outFile.exists()) outFile.delete() }
            runCatching { if (idxFile.exists()) idxFile.delete() }
        }
        var written = if (resume) resumeCount else 0
        // 已写入的分片数基准：只有真正续传时才从 resumeCount 往后算。
        // 之前这里直接用 resumeCount，遇到「有 .segidx 但成品文件不在了、只好从头下」的情况，
        // 第 1 个分片就会把进度记成 resumeCount+1，中断后再续传会整段漏掉分片
        val writtenBase = written

        try {
            FileOutputStream(outFile, resume).use { fos ->
                // EXT-X-MAP：fMP4 初始化段必须先写入，否则后续分片无法解码
                if (written == 0) {
                    playlist.initSegment?.let { seg ->
                        if (!currentCoroutineContext().isActive) throw kotlinx.coroutines.CancellationException("paused")
                        val bytes = fetchBytes(client, seg.url, userAgent, seg.range)
                        fos.write(decryptIfNeeded(bytes, seg.key, seg.iv, client, userAgent, mediaUrl))
                    }
                }

                playlist.segments.drop(written).forEachIndexed { i, seg ->
                    if (!currentCoroutineContext().isActive) throw kotlinx.coroutines.CancellationException("paused")
                    val bytes = fetchBytes(client, seg.url, userAgent, seg.range)
                    fos.write(decryptIfNeeded(bytes, seg.key, seg.iv, client, userAgent, mediaUrl))
                    fos.flush()
                    written = writtenBase + i + 1
                    // 每个分片写完就落一次进度：进程被系统杀掉时索引也和中途落盘的文件严格对齐，
                    // idx 永远不超过文件里已有的分片数，续传不会重复或漏分片
                    runCatching { idxFile.writeText(written.toString()) }
                    onProgress(written.toLong(), total)
                }
            }
        } catch (e: Throwable) {
            // 保留进度索引，下次接着下
            runCatching { idxFile.writeText(written.toString()) }
            throw e
        }
        runCatching { idxFile.delete() }
    }

    // ---------- 播放列表解析 ----------

    private data class KeyInfo(val method: String, val uri: String, val iv: ByteArray?)
    private data class Segment(
        val url: String,
        val key: KeyInfo?,
        val iv: ByteArray?,
        /** EXT-X-BYTERANGE 的绝对字节区间；null 表示整段下载 */
        val range: LongRange? = null
    )
    private data class MediaPlaylist(val initSegment: Segment?, val segments: List<Segment>)

    /** 若是主播放列表，选出最高带宽子流地址；否则返回原地址。 */
    private fun resolveMediaPlaylist(text: String, baseUrl: String): String {
        if (!text.contains("#EXT-X-STREAM-INF")) return baseUrl
        var bestUrl: String? = null
        var bestBw = -1L
        val lines = text.lineSequence().map { it.trim() }.toList()
        var i = 0
        while (i < lines.size) {
            val line = lines[i]
            if (line.startsWith("#EXT-X-STREAM-INF")) {
                val bw = Regex("BANDWIDTH=(\\d+)").find(line)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
                var j = i + 1
                while (j < lines.size && (lines[j].isEmpty() || lines[j].startsWith("#"))) j++
                if (j < lines.size) {
                    val childUrl = resolveUrl(baseUrl, lines[j])
                    if (bw > bestBw) { bestBw = bw; bestUrl = childUrl }
                }
                i = j
            } else {
                i++
            }
        }
        return bestUrl ?: throw IllegalStateException(tr("主播放列表里没有找到子流"))
    }

    private fun parseMedia(text: String, baseUrl: String): MediaPlaylist {
        val lines = text.lineSequence().map { it.trim() }.toList()
        val segments = ArrayList<Segment>()
        var currentKey: KeyInfo? = null
        var initSegment: Segment? = null
        var mediaSequence = 0L
        // EXT-X-BYTERANGE 作用于紧随其后的那一条分片
        var pendingRange: LongRange? = null
        var nextOffset = 0L

        for (raw in lines) {
            if (raw.isEmpty()) continue
            when {
                raw.startsWith("#EXT-X-MEDIA-SEQUENCE:") -> {
                    mediaSequence = raw.substringAfter(':').trim().toLongOrNull() ?: 0L
                }
                raw.startsWith("#EXT-X-KEY:") -> currentKey = parseKey(raw)
                raw.startsWith("#EXT-X-MAP:") -> {
                    val uri = Regex("URI=\"([^\"]+)\"").find(raw)?.groupValues?.get(1)
                    if (!uri.isNullOrBlank()) {
                        // 加密的 init 段也必须给 IV，否则会把密文写进文件头
                        val iv = if (currentKey?.method == "AES-128") currentKey.iv ?: sequenceIv(0L) else null
                        initSegment = Segment(resolveUrl(baseUrl, uri), currentKey, iv)
                    }
                }
                raw.startsWith("#EXT-X-BYTERANGE:") -> {
                    val v = raw.substringAfter(':').trim()
                    val len = v.substringBefore('@').toLongOrNull() ?: 0L
                    val off = if (v.contains('@')) v.substringAfter('@').toLongOrNull() else null
                    if (len > 0) {
                        val start = off ?: nextOffset
                        pendingRange = start until (start + len)
                        nextOffset = start + len
                    }
                }
                raw.startsWith("#") -> Unit // 其它标签忽略
                else -> {
                    val iv = if (currentKey?.method == "AES-128") {
                        currentKey.iv ?: sequenceIv(mediaSequence + segments.size)
                    } else null
                    segments += Segment(resolveUrl(baseUrl, raw), currentKey, iv, pendingRange)
                    pendingRange = null
                }
            }
        }
        return MediaPlaylist(initSegment, segments)
    }

    private fun parseKey(line: String): KeyInfo? {
        val method = Regex("METHOD=([A-Z0-9-]+)").find(line)?.groupValues?.get(1) ?: "NONE"
        if (method == "NONE") return null
        val uri = Regex("URI=\"([^\"]+)\"").find(line)?.groupValues?.get(1) ?: return null
        val ivHex = Regex("IV=0x([0-9A-Fa-f]+)").find(line)?.groupValues?.get(1)
        return KeyInfo(method, uri, ivHex?.let { hexToBytes(it) })
    }

    private fun hexToBytes(hexRaw: String): ByteArray {
        val hex = if (hexRaw.length % 2 == 0) hexRaw else "0$hexRaw"
        return ByteArray(hex.length / 2) { i -> hex.substring(i * 2, i * 2 + 2).toInt(16).toByte() }
    }

    private fun sequenceIv(seq: Long): ByteArray {
        val iv = ByteArray(16)
        var v = seq
        for (i in 15 downTo 8) { iv[i] = (v and 0xFF).toByte(); v = v ushr 8 }
        return iv
    }

    // ---------- 下载与解密 ----------

    private fun decryptIfNeeded(
        bytes: ByteArray,
        key: KeyInfo?,
        iv: ByteArray?,
        client: OkHttpClient,
        userAgent: String,
        baseUrl: String
    ): ByteArray {
        if (key == null) return bytes
        // SAMPLE-AES / AES-256 等目前没有实现，必须明确失败：
        // 之前直接 return bytes 会把密文写入文件，用户看到「已完成」却播不了。
        if (key.method != "AES-128") {
            throw IllegalStateException(tr("HLS 加密方式 %s 暂不支持，无法离线缓存", key.method))
        }
        val realIv = iv ?: throw IllegalStateException(tr("AES-128 分片缺少 IV，无法解密"))
        // KEY 的 URI 可能是相对路径，必须以媒体播放列表地址为 base 解析，
        // 否则会向一个无效地址取密钥；取不到密钥/解密失败时必须抛错，
        // 绝不能把密文当明文写入，否则文件不可播却被标记完成。
        val keyUri = resolveUrl(baseUrl, key.uri)
        val keyBytes = keyCache[keyUri] ?: fetchBytes(client, keyUri, userAgent).also {
            require(it.size >= 16) { tr("AES 密钥长度不足") }
            if (keyCache.size < KEY_CACHE_MAX) keyCache[keyUri] = it
        }
        require(keyBytes.size >= 16) { tr("AES 密钥长度不足") }
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes.copyOf(16), "AES"), IvParameterSpec(realIv))
        return cipher.doFinal(bytes)
    }

    /** range 非空时按 EXT-X-BYTERANGE 只取该字节区间，避免整段文件被重复下载 */
    private fun fetchBytes(
        client: OkHttpClient,
        url: String,
        userAgent: String,
        range: LongRange? = null
    ): ByteArray {
        val builder = Request.Builder().url(url).header("User-Agent", userAgent)
        if (range != null) builder.header("Range", "bytes=${range.first}-${range.last}")
        val req = builder.build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw java.io.IOException("HTTP ${resp.code} @ $url")
            return resp.body?.bytes() ?: throw java.io.IOException(tr("空响应 @ %s", url))
        }
    }

    private fun fetchText(client: OkHttpClient, url: String, userAgent: String): String {
        val req = Request.Builder().url(url).header("User-Agent", userAgent).build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw java.io.IOException("HTTP ${resp.code} @ $url")
            return resp.body?.string() ?: throw java.io.IOException(tr("空播放列表 @ %s", url))
        }
    }

    private fun resolveUrl(base: String, ref: String): String {
        if (ref.startsWith("http://") || ref.startsWith("https://")) return ref
        return base.toHttpUrlOrNull()?.resolve(ref)?.toString() ?: ref
    }
}
