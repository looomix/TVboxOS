package com.tvbox.os.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 极简 XMLTV 节目单：只保留“现在在播什么”，用于频道列表提示。
 */
object Epg {
    data class Programme(val channel: String, val title: String, val start: Long, val stop: Long)

    private val table = mutableMapOf<String, MutableList<Programme>>()
    private var loadedUrl = ""
    private val fmt = SimpleDateFormat("yyyyMMddHHmmss Z", Locale.US)

    val isLoaded: Boolean get() = table.isNotEmpty()

    suspend fun load(url: String, force: Boolean = false): Boolean = withContext(Dispatchers.IO) {
        if (!force && url == loadedUrl && table.isNotEmpty()) return@withContext true
        runCatching {
            val text = Repo.net.get(url, timeoutSec = 45)
            table.clear()
            Regex("<programme([^>]*)>([\\s\\S]*?)</programme>").findAll(text).forEach { m ->
                val head = m.groupValues[1]
                val body = m.groupValues[2]
                val ch = attr(head, "channel")
                val start = parseTime(attr(head, "start")) ?: return@forEach
                val stop = parseTime(attr(head, "stop")) ?: return@forEach
                val title = Regex("<title[^>]*>([\\s\\S]*?)</title>").find(body)?.groupValues?.get(1)
                    ?.replace(Regex("<[^>]+>"), "")?.trim() ?: return@forEach
                table.getOrPut(ch) { mutableListOf() } += Programme(ch, title, start, stop)
            }
            table.values.forEach { it.sortBy { p -> p.start } }
            loadedUrl = url
            table.isNotEmpty()
        }.getOrDefault(false)
    }

    fun now(channel: LiveChannel): String {
        val key = channel.tvgId.ifBlank { channel.name }
        val list = table[key] ?: table.entries.firstOrNull { normalize(it.key) == normalize(channel.name) }?.value
        if (list.isNullOrEmpty()) return ""
        val t = System.currentTimeMillis()
        val current = list.firstOrNull { t in it.start..it.stop } ?: return ""
        return current.title
    }

    fun next(channel: LiveChannel): String {
        val key = channel.tvgId.ifBlank { channel.name }
        val list = table[key] ?: table.entries.firstOrNull { normalize(it.key) == normalize(channel.name) }?.value
        if (list.isNullOrEmpty()) return ""
        val t = System.currentTimeMillis()
        val nxt = list.firstOrNull { it.start > t } ?: return ""
        return nxt.title
    }

    private fun normalize(s: String) = s.lowercase().replace(Regex("[^a-z0-9\\u4e00-\\u9fa5]"), "")

    private fun attr(head: String, key: String): String {
        return Regex("$key=\"([^\"]*)\"").find(head)?.groupValues?.get(1) ?: ""
    }

    private fun parseTime(raw: String): Long? = runCatching { fmt.parse(raw.trim())?.time }.getOrNull()
        ?: runCatching { SimpleDateFormat("yyyyMMddHHmmss", Locale.US).parse(raw.trim().take(14))?.time }
            .getOrNull()
}
