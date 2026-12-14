package com.tvbox.os.data

import org.json.JSONObject

/**
 * 播放地址与请求头拆分。
 *
 * TVBox 生态里常见三种写法：
 * 1. `http://a/x.mp4|Referer=http://b/|User-Agent=Mozilla/5.0`
 * 2. `http://a/x.m3u8|Referer=http://b/&User-Agent=Mozilla/5.0`
 * 3. URL 前一行或多行 `#EXTVLCOPT:http-referer=...` / `#EXTVLCOPT:http-user-agent=...`
 *
 * 播放器只拿干净 URL，请求头单独交给数据源/mpv，避免把 `|` 当成 URL 的一部分。
 */
object PlaybackHeaders {

    data class Parsed(val url: String, val headers: Map<String, String>)

    fun parse(raw: String): Parsed {
        var text = raw.trim()
        val headers = LinkedHashMap<String, String>()

        // #EXTVLCOPT 一般写在地址前，逐行抽出后把最后一条 http 地址当真实地址
        if (text.contains("#EXTVLCOPT", ignoreCase = true)) {
            var lastHttp = ""
            text.lines().forEach { line ->
                val t = line.trim()
                if (t.startsWith("#EXTVLCOPT:", ignoreCase = true)) {
                    val opt = t.substringAfter(':').trim()
                    when {
                        opt.startsWith("http-user-agent=", ignoreCase = true) ->
                            headers["User-Agent"] = opt.substringAfter('=').trim()
                        opt.startsWith("http-referer=", ignoreCase = true) ->
                            headers["Referer"] = opt.substringAfter('=').trim()
                        opt.startsWith("http-header=", ignoreCase = true) -> {
                            val kv = opt.substringAfter('=').trim()
                            val k = kv.substringBefore(':', "").trim()
                            val v = kv.substringAfter(':', "").trim()
                            if (k.isNotBlank() && v.isNotBlank()) headers[k] = v
                        }
                    }
                } else if (t.startsWith("http://", true) || t.startsWith("https://", true)) {
                    lastHttp = t
                }
            }
            if (lastHttp.isNotBlank()) text = lastHttp
        }

        // 管道参数：第一段是地址，后面是 key=value
        if (text.contains('|')) {
            val parts = text.split('|')
            text = parts.first().trim()
            parts.drop(1).forEach { segment ->
                segment.split('&').forEach pairLoop@{ pair ->
                    val k = pair.substringBefore('=', "").trim()
                    val v = pair.substringAfter('=', "").trim()
                    if (k.isBlank() || v.isBlank()) return@pairLoop
                    when (k.lowercase()) {
                        "referer", "referrer" -> headers["Referer"] = v
                        "user-agent", "ua" -> headers["User-Agent"] = v
                        "cookie" -> headers["Cookie"] = v
                        "origin" -> headers["Origin"] = v
                        else -> headers[k] = v
                    }
                }
            }
        }

        return Parsed(text.trim(), headers)
    }

    /** 直播频道自带的 UA / Referer，与地址里解析出来的头合并（地址里的优先） */
    fun forChannel(channel: LiveChannel?, url: String): Parsed {
        val base = parse(url)
        val merged = LinkedHashMap<String, String>()
        channel?.ua?.takeIf { it.isNotBlank() }?.let { merged["User-Agent"] = it }
        channel?.referer?.takeIf { it.isNotBlank() }?.let { merged["Referer"] = it }
        merged.putAll(base.headers)
        return Parsed(base.url, merged)
    }

    fun toJson(headers: Map<String, String>): String =
        if (headers.isEmpty()) "" else JSONObject(headers).toString()

    fun fromJson(json: String?): Map<String, String> {
        if (json.isNullOrBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(json)
            val out = LinkedHashMap<String, String>()
            obj.keys().forEach { k ->
                val v = obj.optString(k)
                if (k.isNotBlank() && v.isNotBlank()) out[k] = v
            }
            out
        }.getOrDefault(emptyMap())
    }
}
