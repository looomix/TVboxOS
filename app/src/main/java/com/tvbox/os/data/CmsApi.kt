package com.tvbox.os.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import com.tvbox.os.util.tr

/**
 * 通用 CMS 采集接口（苹果CMS / 海洋CMS 等）网络层。
 * 解析全部交给 CmsParser（纯函数，可单测）。
 *
 * 现实里不同站点的参数癖好不一致：有的认 ac=list&t=，有的只认 ac=detail&t=，
 * 所以列表请求带多套参数回退，任一套拿到数据就用。返回格式按内容嗅探，
 * 配置里的 type 只作为兜底（配置写错 type 时依然能解析）。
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

    /** 搜索的整体上限：搜索页会并发问几十个站点，单站给更短的预算 */
    private const val SEARCH_TOTAL_MS = 10_000L

    private fun looksJson(text: String): Boolean {
        val c = text.trimStart().firstOrNull()
        return c == '{' || c == '['
    }

    private fun looksXml(text: String): Boolean = text.trimStart().firstOrNull() == '<'

    /** 内容嗅探优先，type 只作为兜底：配置里 type 标错时仍能按真实格式解析 */
    private fun useJson(site: Site, text: String): Boolean = when {
        looksJson(text) -> true
        looksXml(text) -> false
        else -> site.type == 1
    }

    suspend fun categories(site: Site, net: Net = Repo.net): List<Pair<String, String>> =
        withContext(Dispatchers.IO) {
            withTimeoutOrNull(TOTAL_MS) {
                runCatching {
                    val text = net.get(
                        net.buildUrl(site.fullApi, mapOf("ac" to "list")),
                        timeoutSec = REQ_TIMEOUT_SEC
                    )
                    if (useJson(site, text)) CmsParser.jsonCategories(text)
                    else CmsParser.xmlCategories(text)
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
                            net.get(net.buildUrl(site.fullApi, params), timeoutSec = REQ_TIMEOUT_SEC)
                        }.getOrNull() ?: continue
                        gotText = true
                        val result = if (useJson(site, text)) CmsParser.jsonList(text, site, page)
                        else CmsParser.xmlList(text, site, page)
                        if (result.items.isNotEmpty()) return@runCatching result
                        val known = fallback
                        if (known == null || result.items.size > known.items.size) fallback = result
                    }
                    if (!gotText) {
                        runCatching { Store.bumpSiteFailure(site.key) }
                        throw CmsSiteException(tr("站点没有响应，可能已失效"))
                    }
                    fallback ?: PageResult(emptyList(), page, 1, 0)
                }.getOrElse { throw it }
            }
            if (outcome == null) {
                runCatching { Store.bumpSiteFailure(site.key) }
                throw CmsSiteException(tr("请求超时，站点可能已失效"))
            }
            outcome
        }

    suspend fun detail(site: Site, id: String, net: Net = Repo.net): VodDetail? =
        withContext(Dispatchers.IO) {
            withTimeoutOrNull(TOTAL_MS) {
                runCatching {
                    // 少数 CMS 只认 id=，先试 ids= 再回退 id=
                    val attempts = listOf(
                        mapOf("ac" to "detail", "ids" to id),
                        mapOf("ac" to "detail", "id" to id)
                    )
                    var gotText = false
                    var best: VodDetail? = null
                    for (params in attempts) {
                        val text = runCatching {
                            net.get(net.buildUrl(site.fullApi, params), timeoutSec = REQ_TIMEOUT_SEC)
                        }.getOrNull() ?: continue
                        gotText = true
                        val parsed = if (useJson(site, text)) CmsParser.jsonDetail(text, site)
                        else CmsParser.xmlDetail(text, site, id)
                        if (parsed != null) {
                            // 有播放线路的优先返回；只有简介的详情先留着兜底
                            if (parsed.lines.isNotEmpty()) return@runCatching parsed
                            if (best == null) best = parsed
                        }
                    }
                    if (!gotText) throw CmsSiteException(tr("站点没有响应，可能已失效"))
                    best
                }.getOrElse {
                    runCatching { Store.bumpSiteFailure(site.key) }
                    null
                }
            }
        }

    suspend fun search(site: Site, keyword: String, net: Net = Repo.net): List<Vod> =
        withContext(Dispatchers.IO) {
            val outcome = withTimeoutOrNull(SEARCH_TOTAL_MS) {
                var gotText = false
                val attempts = listOf(
                    mapOf("ac" to "detail", "wd" to keyword),
                    mapOf("ac" to "list", "wd" to keyword)
                )
                for (params in attempts) {
                    val text = runCatching {
                        net.get(net.buildUrl(site.fullApi, params), timeoutSec = REQ_TIMEOUT_SEC)
                    }.getOrNull() ?: continue
                    gotText = true
                    val items = if (useJson(site, text)) CmsParser.jsonSearch(text, site)
                    else CmsParser.xmlSearch(text, site)
                    if (items.isNotEmpty()) return@withTimeoutOrNull items
                }
                if (!gotText) throw CmsSiteException(tr("站点没有响应，可能已失效"))
                emptyList<Vod>()
            }
            if (outcome == null) {
                runCatching { Store.bumpSiteFailure(site.key) }
                throw CmsSiteException(tr("请求超时，站点可能已失效"))
            }
            outcome
        }
}
