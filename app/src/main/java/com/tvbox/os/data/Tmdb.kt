package com.tvbox.os.data

import com.tvbox.os.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject

/**
 * TMDB 元数据客户端（v4 Bearer / v3 API Key 双认证）。
 *
 * - 无 Retrofit / 无 Moshi，复用现有 Net（OkHttp + DoH），org.json 解析，构建零新增依赖。
 * - 纯函数解析独立成 parse* ，便于 JVM 单测。
 * - 所有网络调用都有超时与失败回落，TMDB 不可用时详情页完全不受影响。
 * - 结果按 vodKey 落盘缓存 24h，避免每次进详情都请求。
 */
object Tmdb {

    private const val BASE = "https://api.themoviedb.org/3"
    private const val IMG = "https://image.tmdb.org/t/p/"
    private const val CACHE_MS = 24 * 3600_000L
    private const val TIMEOUT_MS = 8_000L

    data class Episode(
        val season: Int = 1,
        val number: Int = 0,
        val name: String = "",
        val airDate: String = "",
        val overview: String = ""
    )

    data class Meta(
        val id: Int = 0,
        val mediaType: String = "",
        val title: String = "",
        val originalTitle: String = "",
        val overview: String = "",
        val poster: String = "",
        val backdrop: String = "",
        val rating: Double = 0.0,
        val voteCount: Int = 0,
        val year: String = "",
        val genres: List<String> = emptyList(),
        val episodes: List<Episode> = emptyList(),
        val fetchedAt: Long = 0L
    ) {
        val hasValue: Boolean get() = title.isNotBlank() || overview.isNotBlank()
        val isFresh: Boolean get() = fetchedAt > 0 && System.currentTimeMillis() - fetchedAt < CACHE_MS
        val ratingText: String get() = if (rating > 0) String.format(java.util.Locale.US, "%.1f", rating) else "-"
    }

    /** 读缓存（详情页秒开用） */
    fun cached(key: String): Meta? = Store.tmdbCache(key)?.let { runCatching { fromJson(it) }.getOrNull() }

    /**
     * 一站式查询：搜索 -> 详情 -> 第一季剧集，合并后写缓存。
     * 任一步失败都返回已有信息，不抛异常。
     */
    suspend fun lookup(title: String, year: String = "", cacheKey: String = ""): Meta? {
        if (!configured()) return null
        val base = search(title, year) ?: return null
        val detailMeta = detail(base.id, base.mediaType) ?: base
        val withEps = if (detailMeta.mediaType == "tv") {
            val eps = season(detailMeta.id, 1)
            detailMeta.copy(episodes = eps)
        } else detailMeta
        val final = withEps.copy(fetchedAt = System.currentTimeMillis())
        if (cacheKey.isNotBlank()) runCatching { Store.setTmdbCache(cacheKey, toJson(final)) }
        return final
    }

    /** 凭证是否可用（内置或从设置页覆盖） */
    fun configured(): Boolean =
        Store.tmdbBearerOverride.isNotBlank() || BuildConfig.TMDB_BEARER.isNotBlank() || BuildConfig.TMDB_API_KEY.isNotBlank()

    /** v3 API Key 走 query 参数；Authorization 只接受 v4 token（eyJ 开头） */
    private fun keyPrefix(): String {
        // 设置页允许覆盖凭证：填的是 v4 token（eyJ 开头）就走 Authorization，填的是 v3 key 就落 api_key 参数。
        // 之前只看内置的 v3 key，用户手动填 v3 key 会被当成 Bearer 吞掉又不带 api_key，结果必然 401
        val override = Store.tmdbBearerOverride.trim()
        val v3Key = if (override.isNotBlank() && !override.startsWith("eyJ")) override else BuildConfig.TMDB_API_KEY
        return v3Key.takeIf { it.isNotBlank() }?.let { "api_key=$it&" } ?: ""
    }

    private fun authHeaders(): Map<String, String> {
        val bearer = Store.tmdbBearerOverride.ifBlank { BuildConfig.TMDB_BEARER }
        // v3 key 不是 JWT，塞进 Bearer 会让 TMDB 直接 401
        return if (bearer.startsWith("eyJ")) mapOf("Authorization" to "Bearer $bearer") else emptyMap()
    }

    suspend fun search(title: String, year: String = "", net: Net = Repo.net): Tmdb.Meta? =
        withContext(Dispatchers.IO) {
            withTimeoutOrNull(TIMEOUT_MS) {
                runCatching {
                    val q = java.net.URLEncoder.encode(title.trim(), "UTF-8")
                    val url = "$BASE/search/multi?${keyPrefix()}language=${com.tvbox.os.util.L10n.tmdbLanguage()}" +
                            "&query=$q&include_adult=false&page=1"
                    val text = net.get(url, headers = authHeaders(), timeoutSec = 8)
                    parseSearch(text, title, year)
                }.getOrNull()
            }
        }

    suspend fun detail(id: Int, mediaType: String, net: Net = Repo.net): Tmdb.Meta? =
        withContext(Dispatchers.IO) {
            withTimeoutOrNull(TIMEOUT_MS) {
                runCatching {
                    val type = if (mediaType == "tv") "tv" else "movie"
                    val url = "$BASE/$type/$id?${keyPrefix()}language=${com.tvbox.os.util.L10n.tmdbLanguage()}" +
                            "&append_to_response=external_ids"
                    val text = net.get(url, headers = authHeaders(), timeoutSec = 8)
                    parseDetail(text, Tmdb.Meta(id = id, mediaType = type))
                }.getOrNull()
            }
        }

    suspend fun season(id: Int, n: Int, net: Net = Repo.net): List<Tmdb.Episode> =
        withContext(Dispatchers.IO) {
            withTimeoutOrNull(TIMEOUT_MS) {
                runCatching {
                    val url = "$BASE/tv/$id/season/$n?${keyPrefix()}language=${com.tvbox.os.util.L10n.tmdbLanguage()}"
                    parseEpisodes(net.get(url, headers = authHeaders(), timeoutSec = 8))
                }.getOrDefault(emptyList())
            } ?: emptyList()
        }

    // ---------- 纯解析函数（可单测） ----------

    fun parseSearch(json: String, wanted: String, year: String = ""): Meta? = runCatching {
        val arr = JSONObject(json).optJSONArray("results") ?: return null
        if (arr.length() == 0) return null
        val wantNorm = SearchMerge.normalize(wanted)
        var best: JSONObject? = null
        var bestScore = -1.0
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val type = o.optString("media_type", "")
            if (type != "movie" && type != "tv") continue
            val name = o.optString(if (type == "tv") "name" else "title", "")
            val score = wantScore(wantNorm, SearchMerge.normalize(name)) +
                    (if (year.isNotBlank() && appearsYear(o, year)) 3.0 else 0.0)
            if (score > bestScore) { bestScore = score; best = o }
        }
        val o = best ?: return null
        val type = o.optString("media_type")
        Meta(
            id = o.optInt("id"),
            mediaType = type,
            title = o.optString(if (type == "tv") "name" else "title", ""),
            originalTitle = o.optString("original_name", "").ifBlank { o.optString("original_title", "") },
            overview = o.optString("overview", ""),
            poster = image(o.optString("poster_path", ""), "w342"),
            backdrop = image(o.optString("backdrop_path", ""), "w780"),
            rating = o.optDouble("vote_average", 0.0),
            voteCount = o.optInt("vote_count", 0),
            year = releaseYear(o.optString(if (type == "tv") "first_air_date" else "release_date", ""))
        )
    }.getOrNull()

    fun parseDetail(json: String, base: Meta): Meta = runCatching {
        val o = JSONObject(json)
        val genres = runCatching {
            val g = o.optJSONArray("genres") ?: JSONArray()
            (0 until g.length()).mapNotNull { g.optJSONObject(it)?.optString("name")?.takeIf { n -> n.isNotBlank() } }
        }.getOrDefault(emptyList())
        base.copy(
            title = o.optString(if (base.mediaType == "tv") "name" else "title", base.title),
            originalTitle = o.optString("original_name", "").ifBlank { o.optString("original_title", base.originalTitle) },
            overview = o.optString("overview", base.overview).ifBlank { base.overview },
            poster = image(o.optString("poster_path", ""), "w342").ifBlank { base.poster },
            backdrop = image(o.optString("backdrop_path", ""), "w780").ifBlank { base.backdrop },
            rating = o.optDouble("vote_average", base.rating),
            voteCount = o.optInt("vote_count", base.voteCount),
            year = releaseYear(o.optString(if (base.mediaType == "tv") "first_air_date" else "release_date", "")).ifBlank { base.year },
            genres = genres
        )
    }.getOrDefault(base)

    fun parseEpisodes(json: String): List<Episode> = runCatching {
        val arr = JSONObject(json).optJSONArray("episodes") ?: return emptyList()
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            Episode(
                season = o.optInt("season_number", 1),
                number = o.optInt("episode_number", i + 1),
                name = o.optString("name", ""),
                airDate = o.optString("air_date", ""),
                overview = o.optString("overview", "")
            )
        }
    }.getOrDefault(emptyList())

    private fun image(path: String, size: String): String =
        if (path.isNotBlank()) "$IMG$size$path" else ""

    private fun releaseYear(date: String): String =
        if (date.length >= 4) date.take(4) else ""

    private fun appearsYear(o: JSONObject, year: String): Boolean {
        val d = o.optString("first_air_date", "").ifBlank { o.optString("release_date", "") }
        return d.startsWith(year)
    }

    /** 标题匹配打分：完全=10，包含=5，其余按最长公共子串比例 */
    private fun wantScore(a: String, b: String): Double {
        if (a.isBlank() || b.isBlank()) return 0.0
        if (a == b) return 10.0
        if (a.contains(b) || b.contains(a)) return 5.0
        val max = maxOf(a.length, b.length)
        var best = 0
        for (i in a.indices) {
            for (j in b.indices) {
                var k = 0
                while (i + k < a.length && j + k < b.length && a[i + k] == b[j + k]) k++
                if (k > best) best = k
            }
        }
        return best.toDouble() / max
    }

    fun toJson(m: Meta): String = JSONObject().apply {
        put("id", m.id); put("mediaType", m.mediaType); put("title", m.title)
        put("originalTitle", m.originalTitle); put("overview", m.overview)
        put("poster", m.poster); put("backdrop", m.backdrop)
        put("rating", m.rating); put("voteCount", m.voteCount); put("year", m.year)
        put("genres", JSONArray(m.genres)); put("fetchedAt", m.fetchedAt)
        val eps = JSONArray()
        m.episodes.forEach { e ->
            eps.put(JSONObject().apply {
                put("season", e.season); put("number", e.number)
                put("name", e.name); put("airDate", e.airDate); put("overview", e.overview)
            })
        }
        put("episodes", eps)
    }.toString()

    fun fromJson(s: String): Meta? = runCatching {
        val o = JSONObject(s)
        val genres = runCatching {
            val g = o.optJSONArray("genres") ?: JSONArray()
            (0 until g.length()).map { g.optString(it) }
        }.getOrDefault(emptyList())
        val eps = runCatching {
            val arr = o.optJSONArray("episodes") ?: JSONArray()
            (0 until arr.length()).mapNotNull { i ->
                val e = arr.optJSONObject(i) ?: return@mapNotNull null
                Episode(e.optInt("season", 1), e.optInt("number", i + 1),
                    e.optString("name"), e.optString("airDate"), e.optString("overview"))
            }
        }.getOrDefault(emptyList())
        Meta(
            id = o.optInt("id"), mediaType = o.optString("mediaType"),
            title = o.optString("title"), originalTitle = o.optString("originalTitle"),
            overview = o.optString("overview"), poster = o.optString("poster"),
            backdrop = o.optString("backdrop"), rating = o.optDouble("rating"),
            voteCount = o.optInt("voteCount"), year = o.optString("year"),
            genres = genres, episodes = eps, fetchedAt = o.optLong("fetchedAt")
        )
    }.getOrNull()
}
