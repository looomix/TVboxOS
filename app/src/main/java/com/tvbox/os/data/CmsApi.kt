package com.tvbox.os.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 通用 CMS 采集接口（苹果CMS / 海洋CMS 等）网络层。
 * type 0 = XML，type 1 = JSON；解析全部交给 CmsParser（纯函数，可单测）。
 *
 * 现实里不同站点的参数癖好不一致：有的认 ac=list&t=，有的只认 ac=detail&t=，
 * 所以列表请求带多套参数回退，任一套拿到数据就用。
 */
object CmsApi {

    suspend fun categories(site: Site, net: Net = Repo.net): List<Pair<String, String>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val text = net.get(net.buildUrl(site.api, mapOf("ac" to "list")))
                if (site.type == 1) CmsParser.jsonCategories(text) else CmsParser.xmlCategories(text)
            }.getOrDefault(emptyList())
        }

    suspend fun list(site: Site, typeId: String, page: Int, net: Net = Repo.net): PageResult =
        withContext(Dispatchers.IO) {
            runCatching {
                var fallback: PageResult? = null
                var gotText = false
                val attempts = buildList {
                    if (typeId.isNotBlank()) {
                        add(mapOf("ac" to "list", "t" to typeId, "pg" to page.toString()))
                        add(mapOf("ac" to "detail", "t" to typeId, "pg" to page.toString()))
                    }
                    add(mapOf("ac" to "list", "pg" to page.toString()))
                }
                for (params in attempts) {
                    val text = runCatching { net.get(net.buildUrl(site.api, params)) }.getOrNull() ?: continue
                    gotText = true
                    val result = if (site.type == 1) CmsParser.jsonList(text, site, page)
                    else CmsParser.xmlList(text, site, page)
                    if (result.items.isNotEmpty()) return@runCatching result
                    val known = fallback
                    if (known == null || result.items.size > known.items.size) fallback = result
                }
                if (!gotText) runCatching { Store.bumpSiteFailure(site.key) }
                fallback ?: PageResult(emptyList(), page, 1, 0)
            }.getOrDefault(PageResult(emptyList(), page, 1, 0))
        }

    suspend fun detail(site: Site, id: String, net: Net = Repo.net): VodDetail? =
        withContext(Dispatchers.IO) {
            runCatching {
                val url = net.buildUrl(site.api, mapOf("ac" to "detail", "ids" to id))
                val text = net.get(url)
                if (site.type == 1) CmsParser.jsonDetail(text, site)
                else CmsParser.xmlDetail(text, site, id)
            }.getOrElse {
                runCatching { Store.bumpSiteFailure(site.key) }
                null
            }
        }

    suspend fun search(site: Site, keyword: String, net: Net = Repo.net): List<Vod> =
        withContext(Dispatchers.IO) {
            runCatching {
                val attempts = listOf(
                    mapOf("ac" to "detail", "wd" to keyword),
                    mapOf("ac" to "list", "wd" to keyword)
                )
                for (params in attempts) {
                    val text = runCatching { net.get(net.buildUrl(site.api, params)) }.getOrNull() ?: continue
                    val items = if (site.type == 1) CmsParser.jsonSearch(text, site)
                    else CmsParser.xmlSearch(text, site)
                    if (items.isNotEmpty()) return@runCatching items
                }
                emptyList()
            }.getOrDefault(emptyList())
        }
}
