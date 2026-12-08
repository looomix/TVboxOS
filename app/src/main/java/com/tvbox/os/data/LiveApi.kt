package com.tvbox.os.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object LiveApi {

    suspend fun load(source: LiveSource): List<LiveChannel> = withContext(Dispatchers.IO) {
        val text = Repo.net.get(source.url)
        val list = if (text.contains("#EXTINF") || text.contains("#EXTM3U")) {
            parseM3u(text, source.name)
        } else {
            parseTxt(text, source.name)
        }
        list.distinctBy { it.url }
    }

    fun parseM3u(text: String, sourceName: String): List<LiveChannel> {
        val out = mutableListOf<LiveChannel>()
        var group = sourceName
        var logo = ""
        var tvgId = ""
        var tvgName = ""
        var pendingName = ""

        text.lineSequence().forEach { line ->
            val l = line.trim()
            when {
                l.startsWith("#EXTINF") -> {
                    val attrs = l.substringBefore(',')
                    group = attr(attrs, "group-title").ifBlank { group }
                    logo = attr(attrs, "tvg-logo")
                    tvgId = attr(attrs, "tvg-id")
                    tvgName = attr(attrs, "tvg-name")
                    pendingName = l.substringAfter(',', "").trim().ifBlank { tvgName }
                }
                l.startsWith("#EXTGRP") -> group = l.substringAfter(':').trim().ifBlank { group }
                l.startsWith("#") || l.isBlank() -> Unit
                else -> {
                    if (l.startsWith("http") || l.startsWith("rtmp") || l.startsWith("rtsp") || l.startsWith("udp") || l.startsWith("rtp")) {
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
        }
        return out
    }

    fun parseTxt(text: String, sourceName: String): List<LiveChannel> {
        val out = mutableListOf<LiveChannel>()
        var group = sourceName
        text.lineSequence().forEach { raw ->
            val line = raw.trim().trimEnd('\r')
            if (line.isEmpty() || line.startsWith("#")) return@forEach
            if (line.contains("#genre#")) {
                group = line.substringBefore("#genre#").trim().ifBlank { sourceName }
                return@forEach
            }
            val idx = line.indexOf(',')
            if (idx <= 0) {
                if (line.startsWith("http")) out += LiveChannel(name = "频道 ${out.size + 1}", url = line, group = group)
                return@forEach
            }
            val name = line.substring(0, idx).trim()
            val url = line.substring(idx + 1).trim()
            if (url.startsWith("http") || url.startsWith("rtmp") || url.startsWith("rtsp") || url.startsWith("udp") || url.startsWith("rtp") || url.startsWith("m3u8")) {
                out += LiveChannel(name = name.ifBlank { "频道 ${out.size + 1}" }, url = url, group = group)
            }
        }
        return out
    }

    private fun attr(head: String, key: String): String {
        val m = Regex("$key=\"([^\"]*)\"", RegexOption.IGNORE_CASE).find(head) ?: return ""
        return m.groupValues[1]
    }
}
