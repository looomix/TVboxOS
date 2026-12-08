package com.tvbox.os.data

import android.text.Html
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * 通用 CMS 采集接口（苹果CMS / 海洋CMS 等）。
 * type 0 = XML，type 1 = JSON。两者都按“分类 / 列表 / 详情 / 搜索”四个动作实现。
 */
object CmsApi {

    suspend fun categories(site: Site): List<Pair<String, String>> = withContext(Dispatchers.IO) {
        runCatching {
            if (site.type == 1) jsonCategories(site) else xmlCategories(site)
        }.getOrDefault(emptyList())
    }

    suspend fun list(site: Site, typeId: String, page: Int): PageResult = withContext(Dispatchers.IO) {
        runCatching {
            if (site.type == 1) jsonList(site, typeId, page) else xmlList(site, typeId, page)
        }.getOrDefault(PageResult(emptyList(), page, 1, 0))
    }

    suspend fun detail(site: Site, id: String): VodDetail? = withContext(Dispatchers.IO) {
        runCatching {
            if (site.type == 1) jsonDetail(site, id) else xmlDetail(site, id)
        }.getOrNull()
    }

    suspend fun search(site: Site, keyword: String): List<Vod> = withContext(Dispatchers.IO) {
        runCatching {
            if (site.type == 1) jsonSearch(site, keyword) else xmlSearch(site, keyword)
        }.getOrDefault(emptyList())
    }

    // ---------------- JSON ----------------

    private fun jsonCategories(site: Site): List<Pair<String, String>> {
        val text = Repo.net.get(Repo.net.buildUrl(site.api, mapOf("ac" to "list")))
        val root = JSONObject(text)
        val arr = root.optJSONArray("class") ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optString("type_id")
            val name = o.optString("type_name")
            if (id.isBlank() || name.isBlank()) null else id to name
        }
    }

    private fun jsonList(site: Site, typeId: String, page: Int): PageResult {
        val url = Repo.net.buildUrl(
            site.api,
            mapOf("ac" to "list", "t" to typeId, "pg" to page.toString())
        )
        val root = JSONObject(Repo.net.get(url))
        val arr = root.optJSONArray("list") ?: JSONArray()
        val items = (0 until arr.length()).mapNotNull { i ->
            arr.optJSONObject(i)?.let { vodFromJson(site, it) }
        }
        return PageResult(
            items = items,
            page = root.optInt("page", page),
            pageCount = root.optInt("pagecount", 1),
            total = root.optInt("total", items.size)
        )
    }

    private fun jsonDetail(site: Site, id: String): VodDetail? {
        val url = Repo.net.buildUrl(site.api, mapOf("ac" to "detail", "ids" to id))
        val root = JSONObject(Repo.net.get(url))
        val obj = root.optJSONArray("list")?.optJSONObject(0) ?: return null
        val vod = vodFromJson(site, obj)
        val from = obj.optString("vod_play_from").split("$$$")
        val playUrl = obj.optString("vod_play_url").split("$$$")
        val lines = buildLines(from, playUrl)
        return VodDetail(
            vod = vod,
            content = cleanHtml(obj.optString("vod_content")),
            director = obj.optString("vod_director"),
            actor = obj.optString("vod_actor"),
            lines = lines
        )
    }

    private fun jsonSearch(site: Site, keyword: String): List<Vod> {
        val attempts = listOf("detail", "list")
        for (ac in attempts) {
            val url = Repo.net.buildUrl(site.api, mapOf("ac" to ac, "wd" to keyword))
            val text = runCatching { Repo.net.get(url) }.getOrNull() ?: continue
            val root = runCatching { JSONObject(text) }.getOrNull() ?: continue
            val arr = root.optJSONArray("list") ?: continue
            val items = (0 until arr.length()).mapNotNull { i ->
                arr.optJSONObject(i)?.let { vodFromJson(site, it) }
            }
            if (items.isNotEmpty()) return items
        }
        return emptyList()
    }

    // ---------------- XML ----------------

    private fun xmlCategories(site: Site): List<Pair<String, String>> {
        val text = Repo.net.get(Repo.net.buildUrl(site.api, mapOf("ac" to "list")))
        return Regex("<ty[^>]*id=\"(\\d+)\"[^>]*>([\\s\\S]*?)</ty>")
            .findAll(text)
            .map { it.groupValues[1] to cleanHtml(it.groupValues[2]) }
            .filter { it.second.isNotBlank() }
            .toList()
    }

    private fun xmlList(site: Site, typeId: String, page: Int): PageResult {
        val url = Repo.net.buildUrl(
            site.api,
            mapOf("ac" to "list", "t" to typeId, "pg" to page.toString())
        )
        val text = Repo.net.get(url)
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
        return PageResult(items, current, pageCount, items.size)
    }

    private fun xmlDetail(site: Site, id: String): VodDetail? {
        val url = Repo.net.buildUrl(site.api, mapOf("ac" to "detail", "ids" to id))
        val text = Repo.net.get(url)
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

        // 线路 1：<dd flag="xx">集1$url#集2$url</dd>
        val ddFlags = Regex("<dd[^>]*flag=\"([^\"]*)\"[^>]*>([\\s\\S]*?)</dd>").findAll(block)
            .map { it.groupValues[1] to it.groupValues[2] }.toList()
        // 线路 2：<play_url flag="xx">...</play_url>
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

    private fun xmlSearch(site: Site, keyword: String): List<Vod> {
        for (ac in listOf("detail", "list")) {
            val url = Repo.net.buildUrl(site.api, mapOf("ac" to ac, "wd" to keyword))
            val text = runCatching { Repo.net.get(url) }.getOrNull() ?: continue
            val items = blocks(text, "video").map { b ->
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
            if (items.isNotEmpty()) return items
        }
        return emptyList()
    }

    // ---------------- 公共 ----------------

    private fun vodFromJson(site: Site, o: JSONObject): Vod = Vod(
        siteKey = site.key,
        id = o.optString("vod_id"),
        name = cleanHtml(o.optString("vod_name")),
        pic = normalizePic(o.optString("vod_pic")),
        remarks = cleanHtml(o.optString("vod_remarks")),
        year = o.optString("vod_year"),
        area = o.optString("vod_area"),
        typeName = o.optString("vod_class")
    )

    private fun buildLines(from: List<String>, playUrl: List<String>): List<PlayLine> {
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

    private fun parseEpisodes(block: String): List<Episode> {
        if (block.isBlank()) return emptyList()
        val text = cdata(block).trim()
        return text.split("#")
            .mapNotNull { raw ->
                val piece = raw.trim().trimEnd(',', ';')
                if (piece.isBlank()) return@mapNotNull null
                val idx = piece.indexOf('$')
                when {
                    idx < 0 -> {
                        // 纯地址，用序号当名字
                        if (piece.startsWith("http")) Episode("正片", piece) else null
                    }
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

    private fun blocks(text: String, tagName: String): List<String> =
        Regex("<$tagName[^>]*>([\\s\\S]*?)</$tagName>").findAll(text)
            .map { it.groupValues[1] }
            .toList()

    private fun tag(block: String, name: String): String {
        val m = Regex("<$name[^>]*>([\\s\\S]*?)</$name>").find(block) ?: return ""
        return cdata(m.groupValues[1]).trim()
    }

    private fun cdata(s: String): String {
        var out = s.trim()
        out = out.replace(Regex("<![CDATA[([\\s\\S]*?)]]>")) { it.groupValues[1] }
        return out.replace("<![CDATA[", "").replace("]]>", "").trim()
    }

    fun cleanHtml(s: String): String {
        if (s.isBlank()) return ""
        val plain = runCatching { Html.fromHtml(s).toString() }.getOrDefault(s)
        return plain.replace(Regex("<[^>]+>"), "")
            .replace("&nbsp;", " ")
            .replace(Regex("[\\r\\n]{2,}"), "\n")
            .trim()
    }

    private fun normalizePic(pic: String): String {
        val p = pic.trim()
        return when {
            p.startsWith("//") -> "https:$p"
            p.startsWith("http") -> p
            else -> p
        }
    }
}
