package com.tvbox.os.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.tvbox.os.util.tr

object LiveApi {

    private const val M3U = "#EXTM3U"
    private const val EXTINF = "#EXTINF"

    /** 同一个源在 10 分钟内直接复用：直播页刚拉过，点开播放器不必再下一次 400KB 的列表 */
    private const val CACHE_MS = 10 * 60 * 1000L

    private data class Cache(val url: String, val at: Long, val list: List<LiveChannel>)

    /** 多源 LRU 缓存：用户在多个直播源间切换时不再互相挤掉 */
    private val caches = object : LinkedHashMap<String, Cache>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Cache>?): Boolean = size > 8
    }

    /**
     * 按频道名保留的完整线路表（含备用地址），供失效自动换线使用。
     * UI 仍然只显示去重后的主线路，但切换失败时可以从这里取下一条。
     */
    private val backups = java.util.concurrent.ConcurrentHashMap<String, List<String>>()

    /** 取某频道的备用地址（不含当前失败地址） */
    fun fallbackUrls(channelName: String, failedUrl: String): List<String> {
        val all = backups[channelName.trim().lowercase()] ?: return emptyList()
        return all.filter { it != failedUrl }
    }

    suspend fun load(source: LiveSource, net: Net = Repo.net): List<LiveChannel> =
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val hit = synchronized(caches) { caches[source.url] }
            if (hit != null && now - hit.at < CACHE_MS) return@withContext hit.list
            val text = net.get(source.url)
            // #EXTM3U url-tvg="…"：节目单地址可以直接从源里带出来，用户不必手填
            runCatching {
                val tvg = Regex("url-tvg=\"([^\"]+)\"", RegexOption.IGNORE_CASE)
                    .find(text)?.groupValues?.get(1)?.trim().orEmpty()
                if (tvg.isNotBlank() && Store.epgUrl.isBlank() && Store.isReady) {
                    val abs = runCatching {
                        java.net.URI(source.url).resolve(tvg).toString()
                    }.getOrDefault(tvg)
                    Store.epgUrl = abs
                }
            }
            val parsed = if (text.contains(EXTINF) || text.contains(M3U)) {
                parseM3u(text, source.name)
            } else {
                parseTxt(text, source.name)
            }.distinctBy { it.url }

            // 记录每个频道的全部线路，备用地址不再丢弃
            parsed.groupBy { it.name.trim().lowercase() }.forEach { (name, list) ->
                backups[name] = list.map { it.url }
            }
            // UI 列表按台名只保留第一条，避免一片重复卡片
            val list = parsed.distinctBy { it.name.trim().lowercase() }
            synchronized(caches) { caches[source.url] = Cache(source.url, now, list) }
            list
        }

    fun parseM3u(text: String, sourceName: String): List<LiveChannel> {
        val out = mutableListOf<LiveChannel>()
        var group = sourceName
        var logo = ""
        var tvgId = ""
        var tvgName = ""
        var pendingName = ""
        var pendingUa = ""
        var pendingReferer = ""

        text.lineSequence().forEach { line ->
            val l = line.trim().removePrefix("\uFEFF")
            when {
                l.startsWith(EXTINF) -> {
                    // 台名在最后一个未被引号包裹的逗号之后；group-title 里带逗号时
                    // 用 substringBefore(',') 会把台名截半
                    val (head, name) = splitExtInf(l)
                    group = attr(head, "group-title").ifBlank { group }
                    logo = attr(head, "tvg-logo")
                    tvgId = attr(head, "tvg-id")
                    tvgName = attr(head, "tvg-name")
                    pendingName = name.ifBlank { tvgName }
                }
                l.startsWith("#EXTGRP") -> group = l.substringAfter(':').trim().ifBlank { group }
                l.startsWith("#EXTVLCOPT:") -> {
                    val opt = l.substringAfter(':').trim()
                    when {
                        opt.startsWith("http-user-agent=", ignoreCase = true) ->
                            pendingUa = opt.substringAfter('=').trim()
                        opt.startsWith("http-referer=", ignoreCase = true) ->
                            pendingReferer = opt.substringAfter('=').trim()
                    }
                }
                l.startsWith("#") || l.isBlank() -> Unit
                isStreamUrl(l) -> {
                    out += LiveChannel(
                        name = pendingName.ifBlank { tvgName }.ifBlank { l.substringAfterLast('/') },
                        url = l,
                        group = group,
                        logo = logo,
                        tvgId = tvgId,
                        ua = pendingUa,
                        referer = pendingReferer
                    )
                    pendingName = ""
                    pendingUa = ""
                    pendingReferer = ""
                }
            }
        }
        return out
    }

    /** 拆 #EXTINF：属性段 + 台名（逗号必须取引号外的最后一个） */
    private fun splitExtInf(line: String): Pair<String, String> {
        var inQuote = false
        var lastComma = -1
        for (i in line.indices) {
            val c = line[i]
            when {
                c == '"' -> inQuote = !inQuote
                c == ',' && !inQuote -> lastComma = i
            }
        }
        if (lastComma < 0) return line to ""
        return line.substring(0, lastComma) to line.substring(lastComma + 1).trim()
    }

    fun parseTxt(text: String, sourceName: String): List<LiveChannel> {
        val out = mutableListOf<LiveChannel>()
        var group = sourceName
        text.lineSequence().forEach { raw ->
            val line = raw.trim().removePrefix("\uFEFF").trimEnd('\r')
            if (line.isEmpty() || line.startsWith("#")) return@forEach
            if (line.contains("#genre#")) {
                // 分组行有的写「【卫视频道】,#genre#」，有的用全角逗号，尾巴要削干净
                group = line.substringBefore("#genre#").trim().trimEnd('，', ',', '、', ' ', '\t')
                    .ifBlank { sourceName }
                return@forEach
            }
            val idx = line.indexOf(',')
            if (idx <= 0) {
                if (isStreamUrl(line)) {
                    out += LiveChannel(name = tr("频道 %s", out.size + 1), url = line, group = group)
                }
                return@forEach
            }
            val name = line.substring(0, idx).trim()
            val url = line.substring(idx + 1).trim()
            if (isStreamUrl(url)) {
                out += LiveChannel(name = name.ifBlank { tr("频道 %s", out.size + 1) }, url = url, group = group)
            }
        }
        return out
    }

    private fun isStreamUrl(u: String): Boolean {
        val s = u.lowercase()
        return s.startsWith("http") || s.startsWith("rtmp") || s.startsWith("rtsp") ||
            s.startsWith("udp") || s.startsWith("rtp") || s.startsWith("m3u8")
    }

    private fun attr(head: String, key: String): String {
        val m = Regex("$key=\"([^\"]*)\"", RegexOption.IGNORE_CASE).find(head) ?: return ""
        return m.groupValues[1].trim()
    }
}
