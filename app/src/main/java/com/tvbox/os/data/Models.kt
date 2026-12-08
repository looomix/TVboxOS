package com.tvbox.os.data

/** 一个点播站点。type: 0=XML CMS, 1=JSON CMS, 3=JS/JAR 爬虫（本应用暂不支持） */
data class Site(
    val key: String,
    val name: String,
    val type: Int,
    val api: String,
    val searchable: Boolean = true,
    val quickSearch: Boolean = true,
    val ext: String = ""
) {
    val supported: Boolean get() = type == 0 || type == 1
}

/** 直播源，url 可以是 m3u / txt / 远端聚合 */
data class LiveSource(val name: String, val url: String, val type: Int = 0)

/** 解析接口，type 0=webview 嗅探（不支持），1=返回 JSON 的解析 API */
data class ParseBean(val name: String, val type: Int, val url: String, val ext: String = "") {
    val usable: Boolean get() = type == 1 && url.startsWith("http")
}

data class AppConfig(
    val sites: List<Site> = emptyList(),
    val lives: List<LiveSource> = emptyList(),
    val parses: List<ParseBean> = emptyList(),
    val wallpaper: String = "",
    val spider: String = "",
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
    val tvgId: String = ""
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

data class RepoEntry(val name: String, val url: String)
