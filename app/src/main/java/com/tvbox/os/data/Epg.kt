package com.tvbox.os.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * 极简 XMLTV 节目单。
 * - 正则逐段扫描 <programme>（不是 XmlPullParser，注意大文件内存占用，已加体积上限）；
 * - 解析结果快照整体替换，读线程不会读到写了一半的数据；
 * - 解析结果落盘缓存，离线/拉取失败时仍可用最近一次节目单；
 * - 支持时区偏移（设置页可调），解决部分 XMLTV 时间差 8 小时的问题。
 */
object Epg {
    data class Programme(val channel: String, val title: String, val start: Long, val stop: Long)

    @Volatile
    private var table: Map<String, List<Programme>> = emptyMap()

    /** 归一化频道名 -> 节目表 */
    @Volatile
    private var byNorm: Map<String, List<Programme>> = emptyMap()
    private var loadedUrl = ""

    /** 最近一次加载是否成功（空表也算成功，避免每次进直播页都重拉） */
    @Volatile
    private var loadedOk = false

    /** 单次能接受的节目单上限，防止误填一个几百 MB 的地址把内存打爆 */
    private const val MAX_CHARS = 32 * 1024 * 1024

    val isLoaded: Boolean get() = table.isNotEmpty()

    private const val CACHE_FILE = "epg_cache.json"

    suspend fun load(url: String, force: Boolean = false): Boolean = withContext(Dispatchers.IO) {
        if (!force && url == loadedUrl && loadedOk) return@withContext true
        val text = fetchText(url)
        val parsed = if (text.isNullOrBlank()) emptyMap() else parse(text, Store.epgOffsetMin)
        android.util.Log.i(
            "Epg",
            "load url=$url textLen=${text?.length ?: 0} channels=${parsed.size} programmes=${parsed.values.sumOf { it.size }}"
        )
        if (!text.isNullOrBlank()) {
            if (parsed.isNotEmpty()) {
                apply(parsed)
                loadedUrl = url
                loadedOk = true
                Store.epgFetchedAt = System.currentTimeMillis()
                cache(parsed)
                return@withContext true
            }
            // 解析成功但确实是空表（源暂时没节目）：也标记成功，避免每次进页都重拉 45 秒
            if (text.trimStart().startsWith("<")) {
                apply(emptyMap())
                loadedUrl = url
                loadedOk = true
                Store.epgFetchedAt = System.currentTimeMillis()
                return@withContext true
            }
        }
        // 拉取失败：回落磁盘缓存，保证节目单不会白屏
        val ok = loadCache()
        if (ok) {
            loadedUrl = url
            loadedOk = true
        }
        ok
    }

    /**
     * 拉取节目单文本。
     * 不少 XMLTV 源直接提供 .gz 压缩包，当文本读会得到乱码，
     * 因此按 gzip 魔数（1F 8B）判定并解压后再交给解析器。
     */
    private fun fetchText(url: String): String? {
        val bytes = runCatching { Repo.net.getBytes(url, timeoutSec = 45) }.getOrNull()
            ?: return null
        if (bytes.size >= 2 && bytes[0] == 0x1F.toByte() && bytes[1] == 0x8B.toByte()) {
            return runCatching {
                java.util.zip.GZIPInputStream(bytes.inputStream()).use {
                    Repo.net.readCapped(it, -1).toString(Charsets.UTF_8)
                }
            }.getOrNull()
        }
        return String(bytes, Charsets.UTF_8)
    }

    internal fun apply(parsed: Map<String, List<Programme>>) {
        byNorm = parsed.entries.associate { normalize(it.key) to it.value }
        table = parsed
    }

    /** 纯解析（默认无偏移），供单测直接调用 */
    fun parse(text: String): Map<String, List<Programme>> = parse(text, 0)

    /**
     * 解析 XMLTV，可指定时区偏移分钟数。
     * 用正则逐段扫描 <programme>...</programme>，在 JVM 单测与 Android 上行为一致，
     * 且只保留单个 programme 片段，不会一次性把整个文档复制成大量子串。
     */
    fun parse(text: String, offsetMin: Int): Map<String, List<Programme>> {
        val out = mutableMapOf<String, MutableList<Programme>>()
        if (text.isBlank()) return out
        if (text.length > MAX_CHARS) {
            android.util.Log.w("Epg", "节目单过大（${text.length} 字符），已跳过解析")
            return out
        }
        runCatching {
            val blockRegex = Regex("<programme\\b([^>]*)>(.*?)</programme>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
            val attrRegex = Regex("([\\w:-]+)\\s*=\\s*\"([^\"]*)\"")
            val titleRegex = Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
            val stripTagRegex = Regex("<[^>]+>")
            // 有些源用数字 channel id，真正的台名在 <channel><display-name> 里。
            // 只用 channel 属性当键的话，节目表会整片匹配不上，这里先建 id -> 台名 的映射。
            val idNames = channelIdNames(text, attrRegex)
            blockRegex.findAll(text).forEach { m ->
                val attrs = attrRegex.findAll(m.groupValues[1]).associate { it.groupValues[1] to it.groupValues[2] }
                val rawCh = attrs["channel"].orEmpty()
                val ch = idNames[rawCh] ?: rawCh
                val start = parseTime(attrs["start"], offsetMin)
                val stop = parseTime(attrs["stop"], offsetMin)
                val title = titleRegex.find(m.groupValues[2])?.groupValues?.getOrNull(1)
                    ?.replace(stripTagRegex, "")?.trim().orEmpty()
                if (ch.isNotBlank() && title.isNotBlank() && start != null && stop != null && stop > start) {
                    out.getOrPut(ch) { mutableListOf() } += Programme(ch, title, start, stop)
                }
            }
        }.onFailure { android.util.Log.w("Epg", "EPG 解析失败", it) }
        out.values.forEach { it.sortBy { p -> p.start } }
        return out
    }

    /** <channel id="539631"><display-name>天津影视</display-name></channel> -> 539631 to 天津影视 */
    private fun channelIdNames(text: String, attrRegex: Regex): Map<String, String> {
        val map = mutableMapOf<String, String>()
        if (!text.contains("<channel", ignoreCase = true)) return map
        val chRegex = Regex("<channel\\b([^>]*)>(.*?)</channel>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        val nameRegex = Regex("<display-name[^>]*>(.*?)</display-name>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        chRegex.findAll(text).forEach { m ->
            val id = attrRegex.findAll(m.groupValues[1]).firstOrNull { it.groupValues[1] == "id" }
                ?.groupValues?.getOrNull(2).orEmpty()
            val name = nameRegex.find(m.groupValues[2])?.groupValues?.getOrNull(1)
                ?.replace(Regex("<[^>]+>"), "")?.trim().orEmpty()
            if (id.isNotBlank() && name.isNotBlank()) map[id] = name
        }
        return map
    }

    fun now(channel: LiveChannel): String = currentTitle(programmes(channel), System.currentTimeMillis())

    fun programmes(channel: LiveChannel): List<Programme> = lookup(channel) ?: emptyList()

    fun currentTitle(list: List<Programme>, time: Long): String =
        list.firstOrNull { time in it.start until it.stop }?.title ?: ""

    fun slice(list: List<Programme>, from: Long, to: Long): List<Programme> =
        list.filter { it.stop > from && it.start < to }.map {
            it.copy(start = maxOf(it.start, from), stop = minOf(it.stop, to))
        }

    private fun lookup(channel: LiveChannel): List<Programme>? {
        val snap = table
        if (snap.isEmpty()) return null
        for (key in tvKeys(channel)) snap[key]?.let { return it }
        for (key in listOf(channel.name, channel.tvgId)) {
            if (key.isBlank()) continue
            byNorm[normalize(key)]?.let { return it }
        }
        for (key in listOf(channel.name, channel.tvgId)) {
            if (key.isBlank()) continue
            val cn = alias(normalize(key)) ?: continue
            byNorm[normalize(cn)]?.let { return it }
        }
        return null
    }

    private val ALIAS = mapOf(
        "anhuitv" to "安徽卫视", "beijingsatellitetv" to "北京卫视",
        "bingtuansatellitetv" to "兵团卫视", "hunantv" to "湖南卫视",
        "jiangsusatellitetv" to "江苏卫视", "jiangxitv" to "江西卫视",
        "liaoningtv" to "辽宁卫视", "neimonggoltv" to "内蒙古卫视",
        "ningxiasatellitechannel" to "宁夏卫视", "qinghaitv" to "青海卫视",
        "shandongsatellitetv" to "山东卫视", "shanxitv" to "山西卫视",
        "shenzhensatellitetv" to "深圳卫视", "sichuansatellitetv" to "四川卫视",
        "tianjintv" to "天津卫视", "xizangtvchinese" to "西藏卫视",
        "yanbiansatellitetv" to "延边卫视", "yunnansatellitetv" to "云南卫视",
        "zhejiangsatellitetv" to "浙江卫视", "kangbatv" to "康巴卫视",
        "xiamenstartvchina" to "厦门卫视", "guangdongsatellitetv" to "广东卫视",
        "guangxitv" to "广西卫视", "guizhoutv" to "贵州卫视",
        "hainantv" to "海南卫视", "hebeitv" to "河北卫视", "heilongjiangtv" to "黑龙江卫视"
    )

    internal fun alias(norm: String): String? = ALIAS[norm]

    internal fun tvKeys(channel: LiveChannel): List<String> {
        val raw = channel.tvgId.trim()
        if (raw.isEmpty()) return emptyList()
        val out = linkedSetOf(raw, raw.substringBefore('@'), raw.substringBefore('.'))
        out += out.toList().map { it.substringBefore('@').substringBefore('.') }
        return out.filter { it.isNotBlank() }.toList()
    }

    internal fun normalize(s: String) = s.lowercase()
        .replace(Regex("\\s*[(（\\[【][^)）\\]】]*[)）\\]】]"), "")
        .replace(Regex("(高清|超清|标清|蓝光|4k|8k|fhd|uhd|hd|sd)"), "")
        .replace(Regex("[^a-z0-9\\u4e00-\\u9fa5]"), "")

    private fun jsonStr(s: String): String = org.json.JSONObject().put("v", s).toString().removePrefix("{\"v\":").removeSuffix("}")

    private fun parseTime(raw: String?, offsetMin: Int): Long? {
        if (raw.isNullOrBlank()) return null
        val t = raw.trim()
        // XMLTV 时区有三种写法：+0800 / +08:00 / Z；SimpleDateFormat 的 Z 只认无冒号形式，
        // 这里统一去掉时区里的冒号，再按「带时区 → 不带时区(按 UTC)」顺序解析。
        val normalized = Regex("([+-]\\d{2}):(\\d{2})$").replace(t) { m -> "${m.groupValues[1]}${m.groupValues[2]}" }
        val base = runCatching { SimpleDateFormat("yyyyMMddHHmmss Z", Locale.US).parse(normalized)?.time }.getOrNull()
            ?: runCatching { SimpleDateFormat("yyyyMMddHHmmss 'Z'", Locale.US).apply {
                timeZone = java.util.TimeZone.getTimeZone("UTC")
            }.parse(normalized)?.time }.getOrNull()
            ?: runCatching { SimpleDateFormat("yyyyMMddHHmmss", Locale.US).apply {
                timeZone = java.util.TimeZone.getTimeZone("UTC")
            }.parse(normalized.take(14))?.time }.getOrNull()
            ?: return null
        return base + offsetMin * 60_000L
    }

    // ---------- 磁盘缓存：只存近 3 天窗口内的节目，控制体积 ----------
    private fun cacheDir(): java.io.File? =
        if (Store.isReady) java.io.File(com.tvbox.os.App.instance.filesDir, "data").apply { mkdirs() } else null

    private fun cache(map: Map<String, List<Programme>>) {
        val dir = cacheDir() ?: return
        runCatching {
            val from = System.currentTimeMillis() - 6 * 3600_000L
            val to = from + 3 * 24 * 3600_000L
            val sb = StringBuilder("[")
            var first = true
            map.values.flatten().asSequence().filter { it.stop > from && it.start < to }.forEach { p ->
                if (!first) sb.append(',')
                first = false
                sb.append("{\"c\":${jsonStr(p.channel)},\"t\":${jsonStr(p.title)},")
                    .append("\"s\":${p.start},\"e\":${p.stop}}")
            }
            sb.append("]")
            // 原子写：先写 tmp 再 rename，断电不会留下半截节目单
            val target = java.io.File(dir, CACHE_FILE)
            val tmp = java.io.File(dir, "$CACHE_FILE.tmp")
            tmp.writeText(sb.toString())
            val moved = runCatching {
                java.nio.file.Files.move(
                    tmp.toPath(), target.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                    java.nio.file.StandardCopyOption.ATOMIC_MOVE
                )
            }.isSuccess
            if (!moved) runCatching {
                java.nio.file.Files.move(tmp.toPath(), target.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING)
            }
        }
    }

    private fun loadCache(): Boolean {
        val dir = cacheDir() ?: return false
        val f = java.io.File(dir, CACHE_FILE)
        if (!f.exists()) return false
        return runCatching {
            val arr = org.json.JSONArray(f.readText())
            val out = mutableMapOf<String, MutableList<Programme>>()
            (0 until arr.length()).forEach { i ->
                val o = arr.optJSONObject(i) ?: return@forEach
                val ch = o.optString("c")
                val title = o.optString("t")
                val s = o.optLong("s")
                val e = o.optLong("e")
                if (ch.isNotBlank() && title.isNotBlank() && e > s) {
                    out.getOrPut(ch) { mutableListOf() } += Programme(ch, title, s, e)
                }
            }
            if (out.isEmpty()) false else { apply(out); true }
        }.getOrDefault(false)
    }
}
