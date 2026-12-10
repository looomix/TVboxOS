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
            apply(parsed)
            loadedUrl = url
            true
        }.getOrDefault(false)
    }

    /** 装入解析结果，供 load 与单测共用 */
    internal fun apply(parsed: Map<String, List<Programme>>) {
        byNorm = parsed.entries.associate { normalize(it.key) to it.value }
        table = parsed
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

    /**
     * 频道 → 节目表。
     * iptv-org 的 tvg-id 形如 CCTV10.cn@SD，而多数 XMLTV 的 channel id 只有 CCTV10，
     * 所以先按 tvg-id 的几段前缀试精确匹配，再退回频道名归一化匹配。
     */
    private fun lookup(channel: LiveChannel): List<Programme>? {
        val snap = table
        if (snap.isEmpty()) return null
        for (key in tvKeys(channel)) {
            snap[key]?.let { return it }
        }
        for (key in listOf(channel.name, channel.tvgId)) {
            if (key.isBlank()) continue
            byNorm[normalize(key)]?.let { return it }
        }
        // 英文台名（iptv-org 这类源）先换成中文台名，再按归一化命中
        for (key in listOf(channel.name, channel.tvgId)) {
            if (key.isBlank()) continue
            val cn = alias(normalize(key)) ?: continue
            byNorm[normalize(cn)]?.let { return it }
        }
        return null
    }


    /**
     * 英文/拼音台名归一化后 → 中文台名。
     * iptv-org 这类源只有英文台名，而多数中文 XMLTV 的 channel id 是中文台名，
     * 只靠归一化永远碰不上，这里补一张常见台的小映射表（命中不了就走空）。
     */
    private val ALIAS = mapOf(
        "anhuitv" to "安徽卫视",
        "beijingsatellitetv" to "北京卫视",
        "bingtuansatellitetv" to "兵团卫视",
        "hunantv" to "湖南卫视",
        "jiangsusatellitetv" to "江苏卫视",
        "jiangxitv" to "江西卫视",
        "liaoningtv" to "辽宁卫视",
        "neimonggoltv" to "内蒙古卫视",
        "ningxiasatellitechannel" to "宁夏卫视",
        "qinghaitv" to "青海卫视",
        "shandongsatellitetv" to "山东卫视",
        "shanxitv" to "山西卫视",
        "shenzhensatellitetv" to "深圳卫视",
        "sichuansatellitetv" to "四川卫视",
        "tianjintv" to "天津卫视",
        "xizangtvchinese" to "西藏卫视",
        "yanbiansatellitetv" to "延边卫视",
        "yunnansatellitetv" to "云南卫视",
        "zhejiangsatellitetv" to "浙江卫视",
        "kangbatv" to "康巴卫视",
        "xiamenstartvchina" to "厦门卫视",
        "guangdongsatellitetv" to "广东卫视",
        "guangxitv" to "广西卫视",
        "guizhoutv" to "贵州卫视",
        "hainantv" to "海南卫视",
        "hebeitv" to "河北卫视",
        "heilongjiangtv" to "黑龙江卫视"
    )

    /** 英文台名对应的中文台名，没有映射就返回 null */
    internal fun alias(norm: String): String? = ALIAS[norm]

    /** tvg-id 可能带 .地区@清晰度 后缀，逐段截短后作为候选 key */
    internal fun tvKeys(channel: LiveChannel): List<String> {
        val raw = channel.tvgId.trim()
        if (raw.isEmpty()) return emptyList()
        val out = linkedSetOf(raw, raw.substringBefore('@'), raw.substringBefore('.'))
        out += out.toList().map { it.substringBefore('@').substringBefore('.') }
        return out.filter { it.isNotBlank() }.toList()
    }

    /** 归一化：去掉括号里的清晰度/后缀、常见清晰度词，再压掉标点与空白 */
    internal fun normalize(s: String) = s.lowercase()
        .replace(Regex("\\s*[(（\\[【][^)）\\]】]*[)）\\]】]"), "")
        .replace(Regex("(高清|超清|标清|蓝光|4k|8k|fhd|uhd|hd|sd)"), "")
        .replace(Regex("[^a-z0-9\\u4e00-\\u9fa5]"), "")

    private fun attr(head: String, key: String): String =
        Regex("$key=\"([^\"]*)\"").find(head)?.groupValues?.get(1) ?: ""

    private fun parseTime(raw: String): Long? {
        val t = raw.trim()
        if (t.isEmpty()) return null
        return runCatching { SimpleDateFormat("yyyyMMddHHmmss Z", Locale.US).parse(t)?.time }.getOrNull()
            ?: runCatching { SimpleDateFormat("yyyyMMddHHmmss", Locale.US).parse(t.take(14))?.time }.getOrNull()
    }
}
