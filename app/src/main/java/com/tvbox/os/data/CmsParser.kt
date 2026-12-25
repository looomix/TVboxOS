package com.tvbox.os.data

import org.json.JSONArray
import org.json.JSONObject
import com.tvbox.os.util.tr

/**
 * 纯解析层：不依赖 Android API，也不发网络请求。
 * 好处是可以用 JVM 单元测试直接跑真实样本，出错能在编译期/测试期暴露。
 */
object CmsParser {

    // 预编译正则：XML 站点一页 20 条 × 7 个字段，原来每条都要现编 140 多次，
    // 低端盒子上翻页会明显卡顿。这里按标签名缓存，只编译一次。
    private val regexCache = java.util.concurrent.ConcurrentHashMap<String, Regex>()
    private fun tagRegex(name: String): Regex = regexCache.getOrPut(name) {
        Regex("<$name[^>]*>([\\s\\S]*?)</$name>")
    }

    private val TY_REGEX = Regex("<ty[^>]*id=\"(\\d+)\"[^>]*>([\\s\\S]*?)</ty>")
    private val PAGE_COUNT_REGEX = Regex("<list[^>]*pagecount=\"(\\d+)\"")
    private val PAGE_REGEX = Regex("<list[^>]*page=\"(\\d+)\"")
    private val DD_REGEX = Regex("<dd[^>]*flag=\"([^\"]*)\"[^>]*>([\\s\\S]*?)</dd>")
    private val PLAY_URL_REGEX = Regex("<play_url[^>]*flag=\"([^\"]*)\"[^>]*>([\\s\\S]*?)</play_url>")
    private val CDATA_REGEX = Regex("<!\\[CDATA\\[([\\s\\S]*?)]]>")
    private val BR_REGEX = Regex("<(br|/p|/div)[^>]*>", RegexOption.IGNORE_CASE)
    private val TAG_STRIP_REGEX = Regex("<[^>]+>")
    private val HEX_ENTITY_REGEX = Regex("&#x([0-9a-fA-F]+);")
    private val DEC_ENTITY_REGEX = Regex("&#([0-9]+);")
    private val MULTI_NL_REGEX = Regex("[\\r\\n]{2,}")
    private val MULTI_SPACE_REGEX = Regex("[ \\t]{2,}")

    // ---------------- JSON ----------------

    fun jsonCategories(text: String): List<Pair<String, String>> {
        val root = runCatching { JSONObject(text) }.getOrNull() ?: return emptyList()
        val arr = root.optJSONArray("class") ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optString("type_id")
            val name = o.optString("type_name")
            if (id.isBlank() || name.isBlank()) null else id to name
        }
    }

    fun jsonList(text: String, site: Site, page: Int): PageResult {
        val root = runCatching { JSONObject(text) }.getOrNull()
            ?: return PageResult(emptyList(), page, 1, 0)
        val arr = root.optJSONArray("list") ?: JSONArray()
        val items = (0 until arr.length()).mapNotNull { i ->
            arr.optJSONObject(i)?.let { vodFromJson(site, it) }
        }.filter { it.id.isNotBlank() && it.name.isNotBlank() }
        return PageResult(
            items = items,
            page = root.optInt("page", page),
            pageCount = root.optInt("pagecount", 1).coerceAtLeast(1),
            total = root.optInt("total", items.size)
        )
    }

    fun jsonDetail(text: String, site: Site): VodDetail? {
        val root = runCatching { JSONObject(text) }.getOrNull() ?: return null
        val obj = root.optJSONArray("list")?.optJSONObject(0) ?: return null
        val vod = vodFromJson(site, obj)
        if (vod.name.isBlank()) return null
        val from = obj.optString("vod_play_from").split("$$$")
        val playUrl = obj.optString("vod_play_url").split("$$$")
        return VodDetail(
            vod = vod,
            content = cleanHtml(obj.optString("vod_content")),
            director = obj.optString("vod_director"),
            actor = obj.optString("vod_actor"),
            lines = buildLines(from, playUrl)
        )
    }

    fun jsonSearch(text: String, site: Site): List<Vod> {
        val root = runCatching { JSONObject(text) }.getOrNull() ?: return emptyList()
        val arr = root.optJSONArray("list") ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            arr.optJSONObject(i)?.let { vodFromJson(site, it) }
        }.filter { it.id.isNotBlank() && it.name.isNotBlank() }
    }

    fun vodFromJson(site: Site, o: JSONObject): Vod = Vod(
        siteKey = site.key,
        id = o.optString("vod_id"),
        name = cleanHtml(o.optString("vod_name")),
        pic = normalizePic(o.optString("vod_pic"), site.api),
        remarks = cleanHtml(o.optString("vod_remarks")),
        year = o.optString("vod_year"),
        area = o.optString("vod_area"),
        // 苹果 CMS 标准字段是 type_name，vod_class 只是少数站的别名
        typeName = o.optString("type_name").ifBlank { o.optString("vod_class") }
    )

    // ---------------- XML ----------------

    fun xmlCategories(text: String): List<Pair<String, String>> =
        TY_REGEX.findAll(text)
            .map { it.groupValues[1] to cleanHtml(it.groupValues[2]) }
            .filter { it.second.isNotBlank() }
            .toList()

    fun xmlList(text: String, site: Site, page: Int): PageResult {
        val items = blocks(text, "video").map { b ->
            Vod(
                siteKey = site.key,
                id = tag(b, "id").ifBlank { tag(b, "vod_id") },
                name = tag(b, "name").ifBlank { tag(b, "vod_name") },
                pic = normalizePic(tag(b, "pic").ifBlank { tag(b, "vod_pic") }, site.api),
                remarks = tag(b, "note").ifBlank { tag(b, "vod_remarks") },
                year = tag(b, "year").ifBlank { tag(b, "vod_year") },
                area = tag(b, "area").ifBlank { tag(b, "vod_area") },
                typeName = tag(b, "type").ifBlank { tag(b, "vod_class") }
            )
        }.filter { it.id.isNotBlank() && it.name.isNotBlank() }

        val pageCount = PAGE_COUNT_REGEX.find(text)?.groupValues?.get(1)?.toIntOrNull() ?: 1
        val current = PAGE_REGEX.find(text)?.groupValues?.get(1)?.toIntOrNull() ?: page
        return PageResult(items, current, pageCount.coerceAtLeast(1), items.size)
    }

    fun xmlDetail(text: String, site: Site, id: String): VodDetail? {
        val block = blocks(text, "video").firstOrNull() ?: return null

        val vod = Vod(
            siteKey = site.key,
            id = tag(block, "id").ifBlank { tag(block, "vod_id") }.ifBlank { id },
            name = tag(block, "name").ifBlank { tag(block, "vod_name") },
            pic = normalizePic(tag(block, "pic").ifBlank { tag(block, "vod_pic") }, site.api),
            remarks = tag(block, "note").ifBlank { tag(block, "vod_remarks") },
            year = tag(block, "year").ifBlank { tag(block, "vod_year") },
            area = tag(block, "area").ifBlank { tag(block, "vod_area") },
            typeName = tag(block, "type").ifBlank { tag(block, "vod_class") }
        )
        if (vod.name.isBlank()) return null

        val content = tag(block, "des").ifBlank { tag(block, "content") }
            .ifBlank { tag(block, "vod_content") }

        val ddFlags = DD_REGEX.findAll(block)
            .map { it.groupValues[1] to it.groupValues[2] }.toList()
        val puFlags = PLAY_URL_REGEX.findAll(block)
            .map { it.groupValues[1] to it.groupValues[2] }.toList()

        val pairs = if (ddFlags.isNotEmpty()) ddFlags else puFlags
        val lines = if (pairs.isNotEmpty()) {
            pairs.map { (flag, urlStr) -> PlayLine(flag.ifBlank { tr("线路") }, parseEpisodes(urlStr)) }
                .filter { it.episodes.isNotEmpty() }
        } else {
            buildLines(
                tag(block, "vod_play_from").split("$$$"),
                tag(block, "vod_play_url").split("$$$")
            )
        }

        return VodDetail(
            vod = vod,
            content = cleanHtml(content),
            director = tag(block, "director").ifBlank { tag(block, "vod_director") },
            actor = tag(block, "actor").ifBlank { tag(block, "vod_actor") },
            lines = lines
        )
    }

    fun xmlSearch(text: String, site: Site): List<Vod> =
        blocks(text, "video").map { b ->
            Vod(
                siteKey = site.key,
                id = tag(b, "id").ifBlank { tag(b, "vod_id") },
                name = tag(b, "name").ifBlank { tag(b, "vod_name") },
                pic = normalizePic(tag(b, "pic").ifBlank { tag(b, "vod_pic") }, site.api),
                remarks = tag(b, "note").ifBlank { tag(b, "vod_remarks") },
                year = tag(b, "year"),
                area = tag(b, "area"),
                typeName = tag(b, "type").ifBlank { tag(b, "vod_class") }
            )
        }.filter { it.id.isNotBlank() && it.name.isNotBlank() }

    // ---------------- 公共 ----------------

    fun buildLines(from: List<String>, playUrl: List<String>): List<PlayLine> {
        val lines = mutableListOf<PlayLine>()
        playUrl.forEachIndexed { index, block ->
            val eps = parseEpisodes(block)
            if (eps.isNotEmpty()) {
                val name = from.getOrNull(index)?.ifBlank { null } ?: tr("线路%s", index + 1)
                lines += PlayLine(name.trim(), eps)
            }
        }
        return lines
    }

    fun parseEpisodes(block: String): List<Episode> {
        if (block.isBlank()) return emptyList()
        val text = cdata(block).trim()
        return text.split("#")
            .mapNotNull { raw ->
                val piece = raw.trim().trimEnd(',', ';')
                if (piece.isBlank()) return@mapNotNull null
                val idx = piece.indexOf('$')
                when {
                    idx < 0 -> if (piece.startsWith("http")) Episode(tr("正片"), piece) else null
                    else -> {
                        val name = piece.substring(0, idx).trim().ifBlank { tr("正片") }
                        val url = piece.substring(idx + 1).trim()
                        if (url.startsWith("http") || url.startsWith("magnet") || url.startsWith("ftp")) {
                            Episode(name, url)
                        } else null
                    }
                }
            }
    }

    fun blocks(text: String, tagName: String): List<String> =
        tagRegex(tagName).findAll(text).map { it.groupValues[1] }.toList()

    fun tag(block: String, name: String): String {
        val m = tagRegex(name).find(block) ?: return ""
        return cdata(m.groupValues[1]).trim()
    }

    fun cdata(s: String): String {
        var out = s.trim()
        out = CDATA_REGEX.replace(out) { it.groupValues[1] }
        return out.replace("<![CDATA[", "").replace("]]>", "").trim()
    }

    /** 去标签 + 反转义，替代 android.text.Html，保证纯 JVM 可测 */
    fun cleanHtml(s: String): String {
        if (s.isBlank()) return ""
        var out = s
        // <br> / </p> 先换成换行，避免整段粘在一起
        out = BR_REGEX.replace(out, "\n")
        out = TAG_STRIP_REGEX.replace(out, "")
        out = unescape(out)
        return out.replace("\u00a0", " ")
            .replace(MULTI_NL_REGEX, "\n")
            .replace(MULTI_SPACE_REGEX, " ")
            .lines()
            .joinToString("\n") { it.trim() }
            .trim()
    }

    private fun unescape(s: String): String {
        var out = s
        listOf(
            "&lt;" to "<", "&gt;" to ">", "&quot;" to "\"", "&apos;" to "'",
            "&#39;" to "'", "&nbsp;" to " ", "&amp;" to "&", "&#47;" to "/"
        ).forEach { (k, v) -> out = out.replace(k, v) }
        out = HEX_ENTITY_REGEX.replace(out) { m ->
            val code = m.groupValues[1].toIntOrNull(16)
            if (code != null && code in 1..0xFFFF) Char(code).toString() else m.value
        }
        out = DEC_ENTITY_REGEX.replace(out) { m ->
            val code = m.groupValues[1].toIntOrNull()
            if (code != null && code in 1..0xFFFF) Char(code).toString() else m.value
        }
        return out
    }

    /** 封面可能是 //host/x.jpg、/upload/x.jpg 或完整 URL，相对路径要补上站点 host，否则 Coil 加载失败 */
    private fun normalizePic(pic: String, api: String = ""): String {
        val p = pic.trim()
        if (p.isEmpty()) return p
        if (p.startsWith("//")) return "https:$p"
        if (p.startsWith("http://") || p.startsWith("https://")) return p
        val base = runCatching { java.net.URI(api.trim()) }.getOrNull()
        val scheme = base?.scheme ?: "https"
        val host = base?.host ?: return p
        if (host.isBlank()) return p
        // 接口带非默认端口时（http://host:8080/api.php）必须保留端口，否则拼出来的封面地址是错的
        val authority = if (base.port > 0) "$host:${base.port}" else host
        return if (p.startsWith("/")) "$scheme://$authority$p" else "$scheme://$authority/$p"
    }
}
