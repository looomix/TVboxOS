package com.tvbox.os.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * 纯解析层：不依赖 Android API，也不发网络请求。
 * 好处是可以用 JVM 单元测试直接跑真实样本，出错能在编译期/测试期暴露。
 */
object CmsParser {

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
        pic = normalizePic(o.optString("vod_pic")),
        remarks = cleanHtml(o.optString("vod_remarks")),
        year = o.optString("vod_year"),
        area = o.optString("vod_area"),
        typeName = o.optString("vod_class")
    )

    // ---------------- XML ----------------

    fun xmlCategories(text: String): List<Pair<String, String>> =
        Regex("<ty[^>]*id=\"(\\d+)\"[^>]*>([\\s\\S]*?)</ty>")
            .findAll(text)
            .map { it.groupValues[1] to cleanHtml(it.groupValues[2]) }
            .filter { it.second.isNotBlank() }
            .toList()

    fun xmlList(text: String, site: Site, page: Int): PageResult {
        val items = blocks(text, "video").map { b ->
            Vod(
                siteKey = site.key,
                id = tag(b, "id").ifBlank { tag(b, "vod_id") },
                name = tag(b, "name").ifBlank { tag(b, "vod_name") },
                pic = normalizePic(tag(b, "pic").ifBlank { tag(b, "vod_pic") }),
                remarks = tag(b, "note").ifBlank { tag(b, "vod_remarks") },
                year = tag(b, "year").ifBlank { tag(b, "vod_year") },
                area = tag(b, "area").ifBlank { tag(b, "vod_area") },
                typeName = tag(b, "type").ifBlank { tag(b, "vod_class") }
            )
        }.filter { it.id.isNotBlank() && it.name.isNotBlank() }

        val pageCount = Regex("<list[^>]*pagecount=\"(\\d+)\"").find(text)?.groupValues?.get(1)?.toIntOrNull() ?: 1
        val current = Regex("<list[^>]*page=\"(\\d+)\"").find(text)?.groupValues?.get(1)?.toIntOrNull() ?: page
        return PageResult(items, current, pageCount.coerceAtLeast(1), items.size)
    }

    fun xmlDetail(text: String, site: Site, id: String): VodDetail? {
        val block = blocks(text, "video").firstOrNull() ?: return null

        val vod = Vod(
            siteKey = site.key,
            id = tag(block, "id").ifBlank { tag(block, "vod_id") }.ifBlank { id },
            name = tag(block, "name").ifBlank { tag(block, "vod_name") },
            pic = normalizePic(tag(block, "pic").ifBlank { tag(block, "vod_pic") }),
            remarks = tag(block, "note").ifBlank { tag(block, "vod_remarks") },
            year = tag(block, "year").ifBlank { tag(block, "vod_year") },
            area = tag(block, "area").ifBlank { tag(block, "vod_area") },
            typeName = tag(block, "type").ifBlank { tag(block, "vod_class") }
        )
        if (vod.name.isBlank()) return null

        val content = tag(block, "des").ifBlank { tag(block, "content") }
            .ifBlank { tag(block, "vod_content") }

        val ddFlags = Regex("<dd[^>]*flag=\"([^\"]*)\"[^>]*>([\\s\\S]*?)</dd>").findAll(block)
            .map { it.groupValues[1] to it.groupValues[2] }.toList()
        val puFlags = Regex("<play_url[^>]*flag=\"([^\"]*)\"[^>]*>([\\s\\S]*?)</play_url>").findAll(block)
            .map { it.groupValues[1] to it.groupValues[2] }.toList()

        val pairs = if (ddFlags.isNotEmpty()) ddFlags else puFlags
        val lines = if (pairs.isNotEmpty()) {
            pairs.map { (flag, urlStr) -> PlayLine(flag.ifBlank { "线路" }, parseEpisodes(urlStr)) }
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
                pic = normalizePic(tag(b, "pic").ifBlank { tag(b, "vod_pic") }),
                remarks = tag(b, "note").ifBlank { tag(b, "vod_remarks") },
                year = tag(b, "year"),
                area = tag(b, "area"),
                typeName = tag(b, "type")
            )
        }.filter { it.id.isNotBlank() && it.name.isNotBlank() }

    // ---------------- 公共 ----------------

    fun buildLines(from: List<String>, playUrl: List<String>): List<PlayLine> {
        val lines = mutableListOf<PlayLine>()
        playUrl.forEachIndexed { index, block ->
            val eps = parseEpisodes(block)
            if (eps.isNotEmpty()) {
                val name = from.getOrNull(index)?.ifBlank { null } ?: "线路${index + 1}"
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
                    idx < 0 -> if (piece.startsWith("http")) Episode("正片", piece) else null
                    else -> {
                        val name = piece.substring(0, idx).trim().ifBlank { "正片" }
                        val url = piece.substring(idx + 1).trim()
                        if (url.startsWith("http") || url.startsWith("magnet") || url.startsWith("ftp")) {
                            Episode(name, url)
                        } else null
                    }
                }
            }
    }

    fun blocks(text: String, tagName: String): List<String> =
        Regex("<$tagName[^>]*>([\\s\\S]*?)</$tagName>").findAll(text)
            .map { it.groupValues[1] }
            .toList()

    fun tag(block: String, name: String): String {
        val m = Regex("<$name[^>]*>([\\s\\S]*?)</$name>").find(block) ?: return ""
        return cdata(m.groupValues[1]).trim()
    }

    fun cdata(s: String): String {
        var out = s.trim()
        out = out.replace(Regex("<![CDATA[([\\s\\S]*?)]]>")) { it.groupValues[1] }
        return out.replace("<![CDATA[", "").replace("]]>", "").trim()
    }

    /** 去标签 + 反转义，替代 android.text.Html，保证纯 JVM 可测 */
    fun cleanHtml(s: String): String {
        if (s.isBlank()) return ""
        var out = s
        // <br> / </p> 先换成换行，避免整段粘在一起
        out = out.replace(Regex("<(br|/p|/div)[^>]*>", RegexOption.IGNORE_CASE), "\n")
        out = out.replace(Regex("<[^>]+>"), "")
        out = unescape(out)
        return out.replace("\u00a0", " ")
            .replace(Regex("[\\r\\n]{2,}"), "\n")
            .replace(Regex("[ \\t]{2,}"), " ")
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
        out = Regex("&#x([0-9a-fA-F]+);").replace(out) { m ->
            val code = m.groupValues[1].toIntOrNull(16)
            if (code != null && code in 1..0xFFFF) Char(code).toString() else m.value
        }
        out = Regex("&#([0-9]+);").replace(out) { m ->
            val code = m.groupValues[1].toIntOrNull()
            if (code != null && code in 1..0xFFFF) Char(code).toString() else m.value
        }
        return out
    }

    private fun normalizePic(pic: String): String {
        val p = pic.trim()
        return when {
            p.startsWith("//") -> "https:$p"
            else -> p
        }
    }
}
