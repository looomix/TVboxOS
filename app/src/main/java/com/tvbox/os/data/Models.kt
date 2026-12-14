package com.tvbox.os.data

/** 一个点播站点。type: 0=XML CMS, 1=JSON CMS, 3=JS/JAR 爬虫（本应用暂不支持） */
data class Site(
    val key: String,
    val name: String,
    val type: Int,
    val api: String,
    /** 站点自己声明是否参与聚合搜索，0 表示不要搜它 */
    val searchable: Boolean = true,
    /** TVBox 配置里的附加参数（如 "?ac=list&t=1"），拼在 api 后面使用 */
    val ext: String = ""
) {
    val supported: Boolean get() = type == 0 || type == 1

    /** api + ext 拼好的真实请求地址，ext 可能以 ? / & 开头，也可能是裸参数 */
    val fullApi: String
        get() {
            val e = ext.trim()
            if (e.isEmpty()) return api
            val base = api.trim()
            return when {
                e.startsWith("?") || e.startsWith("&") -> base + e
                base.contains("?") -> if (base.endsWith("&") || base.endsWith("?")) base + e else "$base&$e"
                else -> "$base?$e"
            }
        }
}

/** 直播源，url 可以是 m3u / txt / 远端聚合 */
data class LiveSource(val name: String, val url: String, val type: Int = 0)

/** 解析接口，type 0=webview 嗅探（不支持），1=返回 JSON 的解析 API */
data class ParseBean(val name: String, val type: Int, val url: String) {
    val usable: Boolean get() = type == 1 && url.startsWith("http")
}

data class AppConfig(
    val sites: List<Site> = emptyList(),
    val lives: List<LiveSource> = emptyList(),
    val parses: List<ParseBean> = emptyList(),
    val wallpaper: String = "",
    val fromUrl: String = "",
    val fetchedAt: Long = 0L
) {
    val playableSites: List<Site> get() = sites.filter { it.supported }
    val unsupportedCount: Int get() = sites.count { !it.supported }
}

data class Vod(
    val siteKey: String,
    val id: String,
    val name: String,
    val pic: String = "",
    val remarks: String = "",
    val year: String = "",
    val area: String = "",
    val typeName: String = ""
)

data class Episode(val name: String, val url: String)

data class PlayLine(val name: String, val episodes: List<Episode>)

data class VodDetail(
    val vod: Vod,
    val content: String = "",
    val director: String = "",
    val actor: String = "",
    val lines: List<PlayLine> = emptyList()
)

data class LiveChannel(
    val name: String,
    val url: String,
    val group: String = "",
    val logo: String = "",
    val tvgId: String = "",
    /** #EXTVLCOPT:http-user-agent，部分源必须带特定 UA 才给流 */
    val ua: String = "",
    /** #EXTVLCOPT:http-referer */
    val referer: String = ""
)

data class PageResult(val items: List<Vod>, val page: Int, val pageCount: Int, val total: Int)

data class HistoryItem(
    val siteKey: String,
    val vodId: String,
    val name: String,
    val pic: String,
    val lineIndex: Int,
    val epIndex: Int,
    val position: Long,
    val duration: Long,
    val updatedAt: Long
)
