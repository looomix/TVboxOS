package com.tvbox.os.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 极简 XMLTV：保留整份节目表（只用于今明两天的时间轴，量不大）。
 * 表用不可变快照整体替换，读线程不会读到写了一半的数据。
 */
object Epg {
    data class Programme(val channel: String, val title: String, val start: Long, val stop: Long)

    @Volatile
    private var table: Map<String, List<Programme>> = emptyMap()

    /** 归一化频道名 -> 节目表，避免每次查频道都遍历所有 key 做正则替换 */
    @Volatile
    private var byNorm: Map<String, List<Programme>> = emptyMap()
    private var loadedUrl = ""

    val isLoaded: Boolean get() = table.isNotEmpty()

    suspend fun load(url: String, force: Boolean = false): Boolean = withContext(Dispatchers.IO) {
        if (!force && url == loadedUrl && table.isNotEmpty()) return@withContext true
        runCatching {
            val text = Repo.net.get(url, timeoutSec = 45)
            val parsed = parse(text)
            if (parsed.isEmpty()) return@withContext false
            byNorm = parsed.entries.associate { normalize(it.key) to it.value }
            table = parsed
            loadedUrl = url
            true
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
            if (ch.isBlank() || stop <= start) return@forEach
            out.getOrPut(ch) { mutableListOf() } += Programme(ch, title, start, stop)
        }
        out.values.forEach { it.sortBy { p -> p.start } }
        return out
    }

    fun now(channel: LiveChannel): String = currentTitle(programmes(channel), System.currentTimeMillis())

    /** 频道对应的节目列表，没有就空表 */
    fun programmes(channel: LiveChannel): List<Programme> = lookup(channel) ?: emptyList()

    /** 纯函数，便于测试 */
    fun currentTitle(list: List<Programme>, time: Long): String =
        list.firstOrNull { time in it.start until it.stop }?.title ?: ""

    /** 裁剪到 [from, to) 窗口，跨界的节目按边界截断，供时间轴直接绘制 */
    fun slice(list: List<Programme>, from: Long, to: Long): List<Programme> =
        list.filter { it.stop > from && it.start < to }.map {
            it.copy(start = maxOf(it.start, from), stop = minOf(it.stop, to))
        }

    private fun lookup(channel: LiveChannel): List<Programme>? {
        val key = channel.tvgId.ifBlank { channel.name }
        val snap = table
        return snap[key] ?: byNorm[normalize(channel.name)]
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
