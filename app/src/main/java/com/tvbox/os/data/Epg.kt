package com.tvbox.os.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 极简 XMLTV：只保留「现在在播什么」，用于频道列表提示，不占内存存整份节目单。
 */
object Epg {
    data class Programme(val channel: String, val title: String, val start: Long, val stop: Long)

    private val table = mutableMapOf<String, MutableList<Programme>>()
    private var loadedUrl = ""

    val isLoaded: Boolean get() = table.isNotEmpty()

    suspend fun load(url: String, force: Boolean = false): Boolean = withContext(Dispatchers.IO) {
        if (!force && url == loadedUrl && table.isNotEmpty()) return@withContext true
        runCatching {
            val text = Repo.net.get(url, timeoutSec = 45)
            val parsed = parse(text)
            table.clear()
            parsed.forEach { (k, v) -> table[k] = v.toMutableList() }
            loadedUrl = url
            table.isNotEmpty()
        }.getOrDefault(false)
    }

    /** 纯解析，供单测直接调用 */
    fun parse(text: String): Map<String, List<Programme>> {
        val out = mutableMapOf<String, MutableList<Programme>>()
        Regex("<programme([^>]*)>([\\s\\S]*?)</programme>").findAll(text).forEach { m ->
            val head = m.groupValues[1]
            val body = m.groupValues[2]
            val ch = attr(head, "channel")
            val start = parseTime(attr(head, "start")) ?: return@forEach
            val stop = parseTime(attr(head, "stop")) ?: return@forEach
            val title = Regex("<title[^>]*>([\\s\\S]*?)</title>")
                .find(body)?.groupValues?.get(1)
                ?.replace(Regex("<[^>]+>"), "")?.trim()
                ?: return@forEach
            if (ch.isBlank()) return@forEach
            out.getOrPut(ch) { mutableListOf() } += Programme(ch, title, start, stop)
        }
        out.values.forEach { it.sortBy { p -> p.start } }
        return out
    }

    fun now(channel: LiveChannel): String {
        val list = lookup(channel) ?: return ""
        return currentTitle(list, System.currentTimeMillis())
    }

    fun next(channel: LiveChannel): String {
        val list = lookup(channel) ?: return ""
        val t = System.currentTimeMillis()
        return list.firstOrNull { it.start > t }?.title ?: ""
    }

    /** 纯函数，便于测试 */
    fun currentTitle(list: List<Programme>, time: Long): String =
        list.firstOrNull { time in it.start..it.stop }?.title ?: ""

    private fun lookup(channel: LiveChannel): List<Programme>? {
        val key = channel.tvgId.ifBlank { channel.name }
        return table[key] ?: table.entries.firstOrNull { normalize(it.key) == normalize(channel.name) }?.value
    }

    private fun normalize(s: String) =
        s.lowercase().replace(Regex("[^a-z0-9\\u4e00-\\u9fa5]"), "")

    private fun attr(head: String, key: String): String =
        Regex("$key=\"([^\"]*)\"").find(head)?.groupValues?.get(1) ?: ""

    private fun parseTime(raw: String): Long? {
        val t = raw.trim()
        if (t.isEmpty()) return null
        return runCatching { SimpleDateFormat("yyyyMMddHHmmss Z", Locale.US).parse(t)?.time }.getOrNull()
            ?: runCatching { SimpleDateFormat("yyyyMMddHHmmss", Locale.US).parse(t.take(14))?.time }.getOrNull()
    }
}
