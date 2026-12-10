package com.tvbox.os.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object LiveApi {

    private const val M3U = "#EXTM3U"
    private const val EXTINF = "#EXTINF"

    /** 同一个源在 10 分钟内直接复用：直播页刚拉过，点开播放器不必再下一次 400KB 的列表 */
    private const val CACHE_MS = 10 * 60 * 1000L

    private data class Cache(val url: String, val at: Long, val list: List<LiveChannel>)

    @Volatile
    private var cache: Cache? = null

    suspend fun load(source: LiveSource, net: Net = Repo.net): List<LiveChannel> =
        withContext(Dispatchers.IO) {
            val hit = cache
            if (hit != null && hit.url == source.url &&
                System.currentTimeMillis() - hit.at < CACHE_MS
            ) {
                return@withContext hit.list
            }
            val text = net.get(source.url)
            val parsed = if (text.contains(EXTINF) || text.contains(M3U)) {
                parseM3u(text, source.name)
            } else {
                parseTxt(text, source.name)
            }
            val list = parsed
                .distinctBy { it.url }
                // 中文源常给同一个台挂几十条备用地址（东方卫视出现过 39 条），
                // 全部铺到列表就是一片重复卡片，这里按台名只保留第一条
                .distinctBy { it.name.trim().lowercase() }
            cache = Cache(source.url, System.currentTimeMillis(), list)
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
