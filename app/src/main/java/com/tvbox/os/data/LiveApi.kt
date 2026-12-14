package com.tvbox.os.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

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
            val hit = caches[source.url]
            if (hit != null && now - hit.at < CACHE_MS) return@withContext hit.list
            val text = net.get(source.url)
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
            caches[source.url] = Cache(source.url, now, list)
            list
        }

    fun parseM3u(text: String, sourceName: String): List<LiveChannel> {
        val out = mutableListOf<LiveChannel>()
        var group = sourceName
        var logo = ""
        var tvgId = ""
        var tvgName = ""
        var pendingName = ""

        text.lineSequence().forEach { line ->
            val l = line.trim().removePrefix("\uFEFF")
            when {
                l.startsWith(EXTINF) -> {
                    val head = l.substringBefore(',')
                    group = attr(head, "group-title").ifBlank { group }
                    logo = attr(head, "tvg-logo")
                    tvgId = attr(head, "tvg-id")
                    tvgName = attr(head, "tvg-name")
                    pendingName = l.substringAfter(',', "").trim().ifBlank { tvgName }
                }
                l.startsWith("#EXTGRP") -> group = l.substringAfter(':').trim().ifBlank { group }
                l.startsWith("#") || l.isBlank() -> Unit
                isStreamUrl(l) -> {
                    out += LiveChannel(
                        name = pendingName.ifBlank { tvgName }.ifBlank { l.substringAfterLast('/') },
                        url = l,
                        group = group,
                        logo = logo,
                        tvgId = tvgId
                    )
                    pendingName = ""
                }
            }
        }
        return out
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
                    out += LiveChannel(name = "频道 ${out.size + 1}", url = line, group = group)
                }
                return@forEach
            }
            val name = line.substring(0, idx).trim()
            val url = line.substring(idx + 1).trim()
            if (isStreamUrl(url)) {
                out += LiveChannel(name = name.ifBlank { "频道 ${out.size + 1}" }, url = url, group = group)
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
