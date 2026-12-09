package com.tvbox.os.data

/**
 * 聚合搜索的合并规则：同一部片子在不同站点会重复出现，
 * 这里按归一化标题合并，保留第一个结果，并把来源站点记下来。
 */
object SearchMerge {

    data class Hit(val siteName: String, val vod: Vod)

    data class Merged(val vod: Vod, val sources: List<String>) {
        val sourceLabel: String get() = if (sources.size <= 1) sources.firstOrNull().orEmpty()
        else "${sources.size} 个源 · ${sources.first()}"
    }

    fun normalize(name: String): String = name.lowercase()
        .replace(Regex("第[一二三四五六七八九十0-9]+季"), "")
        .replace(Regex("[^a-z0-9\\u4e00-\\u9fa5]"), "")

    fun merge(hits: List<Hit>, keyword: String, limit: Int = 300): List<Merged> {
        val kw = normalize(keyword)
        val grouped = linkedMapOf<String, MutableList<Hit>>()
        hits.forEach { hit ->
            val key = normalize(hit.vod.name).ifBlank { hit.vod.siteKey + hit.vod.id }
            grouped.getOrPut(key) { mutableListOf() }.add(hit)
        }
        return grouped.values
            .map { group ->
                val first = group.first()
                Merged(
                    vod = first.vod.copy(remarks = first.vod.remarks.ifBlank { "" }),
                    sources = group.map { it.siteName }.filter { it.isNotBlank() }.distinct()
                )
            }
            .sortedWith(
                compareBy(
                    { m ->
                        val n = normalize(m.vod.name)
                        when {
                            kw.isBlank() -> 0
                            n.startsWith(kw) -> 0
                            n.contains(kw) -> 1
                            else -> 2
                        }
                    },
                    { m -> m.vod.name.length },
                    { m -> m.sources.size > 1 && m.sources.first().isNotBlank() }
                )
            )
            .take(limit)
    }
}
