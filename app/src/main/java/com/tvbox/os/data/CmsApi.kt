package com.tvbox.os.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 通用 CMS 采集接口（苹果CMS / 海洋CMS 等）网络层。
 * type 0 = XML，type 1 = JSON；解析全部交给 CmsParser（纯函数，可单测）。
 *
 * 现实里不同站点的参数癖好不一致：有的认 ac=list&t=，有的只认 ac=detail&t=，
 * 所以列表请求带多套参数回退，任一套拿到数据就用。
 *
 * 这里给每个动作加了整体超时：脏站点挂住不返回时，界面最多等 12 秒，
 * 而不是按 OkHttp 的读超时（25 秒）× 回退次数一路干等。
 */
/** 站点请求失败（网络不通、整体超时等），message 直接可展示给用户 */
class CmsSiteException(message: String) : Exception(message)

object CmsApi {

    /** 单次请求的读超时 */
    private const val REQ_TIMEOUT_SEC = 8L

    /** 一次界面动作的整体上限 */
    private const val TOTAL_MS = 12_000L

    suspend fun categories(site: Site, net: Net = Repo.net): List<Pair<String, String>> =
        withContext(Dispatchers.IO) {
            withTimeoutOrNull(TOTAL_MS) {
                runCatching {
                    val text = net.get(net.buildUrl(site.api, mapOf("ac" to "list")), timeoutSec = REQ_TIMEOUT_SEC)
                    if (site.type == 1) CmsParser.jsonCategories(text) else CmsParser.xmlCategories(text)
                }.getOrDefault(emptyList())
            } ?: emptyList()
        }

    suspend fun list(site: Site, typeId: String, page: Int, net: Net = Repo.net): PageResult =
        withContext(Dispatchers.IO) {
            val outcome = withTimeoutOrNull(TOTAL_MS) {
                runCatching {
                    var fallback: PageResult? = null
                    var gotText = false
                    // JSON 采集站优先 ac=detail：苹果 CMS 的 detail 列表既带 vod_pic 又带分页，
                    // 而 ac=list 常省略封面，会让列表页整片空海报。XML 站仍先用 list（其 detail 多要求 ids）。
                    val pg = page.toString()
                    val attempts = buildList {
                        if (typeId.isNotBlank()) {
                            if (site.type == 1) {
                                add(mapOf("ac" to "detail", "t" to typeId, "pg" to pg))
                                add(mapOf("ac" to "list", "t" to typeId, "pg" to pg))
                            } else {
                                add(mapOf("ac" to "list", "t" to typeId, "pg" to pg))
                                add(mapOf("ac" to "detail", "t" to typeId, "pg" to pg))
                            }
                            add(mapOf("ac" to "list", "pg" to pg))
                        } else {
                            if (site.type == 1) {
                                add(mapOf("ac" to "detail", "pg" to pg))
                                add(mapOf("ac" to "list", "pg" to pg))
                            } else {
                                add(mapOf("ac" to "list", "pg" to pg))
                                add(mapOf("ac" to "detail", "pg" to pg))
                            }
                        }
                    }
                    for (params in attempts) {
                        val text = runCatching {
                            net.get(net.buildUrl(site.api, params), timeoutSec = REQ_TIMEOUT_SEC)
                        }.getOrNull() ?: continue
                        gotText = true
                        val result = if (site.type == 1) CmsParser.jsonList(text, site, page)
                        else CmsParser.xmlList(text, site, page)
                        if (result.items.isNotEmpty()) return@runCatching result
                        val known = fallback
                        if (known == null || result.items.size > known.items.size) fallback = result
                    }
                    if (!gotText) {
                        runCatching { Store.bumpSiteFailure(site.key) }
                        throw CmsSiteException("站点没有响应，可能已失效")
                    }
                    fallback ?: PageResult(emptyList(), page, 1, 0)
                }.getOrElse { throw it }
            }
            if (outcome == null) {
                runCatching { Store.bumpSiteFailure(site.key) }
                throw CmsSiteException("请求超时，站点可能已失效")
            }
            outcome
        }

    suspend fun detail(site: Site, id: String, net: Net = Repo.net): VodDetail? =
        withContext(Dispatchers.IO) {
            withTimeoutOrNull(TOTAL_MS) {
                runCatching {
                    val url = net.buildUrl(site.api, mapOf("ac" to "detail", "ids" to id))
                    val text = net.get(url, timeoutSec = REQ_TIMEOUT_SEC)
                    if (site.type == 1) CmsParser.jsonDetail(text, site)
                    else CmsParser.xmlDetail(text, site, id)
                }.getOrElse {
                    runCatching { Store.bumpSiteFailure(site.key) }
                    null
                }
            }
        }

    suspend fun search(site: Site, keyword: String, net: Net = Repo.net): List<Vod> =
        withContext(Dispatchers.IO) {
            // 搜索页会并发问几十个站点，单站给更短的整体预算
            withTimeoutOrNull(10_000L) {
                runCatching {
                    val attempts = listOf(
                        mapOf("ac" to "detail", "wd" to keyword),
                        mapOf("ac" to "list", "wd" to keyword)
                    )
                    for (params in attempts) {
                        val text = runCatching {
                            net.get(net.buildUrl(site.api, params), timeoutSec = REQ_TIMEOUT_SEC)
                        }.getOrNull() ?: continue
                        val items = if (site.type == 1) CmsParser.jsonSearch(text, site)
                        else CmsParser.xmlSearch(text, site)
                        if (items.isNotEmpty()) return@runCatching items
                    }
                    emptyList()
                }.getOrDefault(emptyList())
            } ?: emptyList()
        }
}
