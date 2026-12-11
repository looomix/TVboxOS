package com.tvbox.os.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** TMDB 纯解析单测：不联网，验证搜索命中、详情合并、剧集解析与 JSON 往返。 */
class TmdbTest {

    @Test
    fun parseSearch_picksBestTitleMatch() {
        val json = """
            {"results":[
              {"id":1,"media_type":"movie","title":"答案是","release_date":"2020-01-01","vote_average":7.5},
              {"id":2,"media_type":"tv","name":"答案是 第二季","first_air_date":"2021-03-01","vote_average":8.1},
              {"id":3,"media_type":"person","name":"答案"}
            ]}
        """.trimIndent()
        val m = Tmdb.parseSearch(json, "答案是")
        assertNotNull(m)
        assertEquals(1, m!!.id)          // 完全命中优先于带后缀的剧集
        assertEquals("2020", m.year)
        assertEquals(7.5, m.rating, 0.01)
    }

    @Test
    fun parseSearch_prefersTvWithYearHint() {
        val json = """
            {"results":[
              {"id":10,"media_type":"tv","name":"答案是","first_air_date":"2021-03-01"},
              {"id":11,"media_type":"movie","title":"答案是","release_date":"2019-01-01"}
            ]}
        """.trimIndent()
        val m = Tmdb.parseSearch(json, "答案是", "2021")
        assertNotNull(m)
        assertEquals(10, m!!.id)
        assertEquals("tv", m.mediaType)
    }

    @Test
    fun parseDetail_mergesGenresAndKeepsFallback() {
        val base = Tmdb.Meta(id = 5, title = "原点", poster = "http://p", overview = "原简介")
        val json = """
            {"name":"新标题","overview":"","poster_path":"/x.jpg","vote_average":9.0,
             "first_air_date":"2022-05-01","genres":[{"name":"剧情"},{"name":"悬疑"}]}
        """.trimIndent()
        val full = Tmdb.parseDetail(json, base.copy(mediaType = "tv"))
        assertEquals("新标题", full.title)
        assertEquals("原简介", full.overview)   // 空简介保留旧值
        assertEquals("2022", full.year)
        assertEquals(listOf("剧情", "悬疑"), full.genres)
        assertEquals(9.0, full.rating, 0.01)
        assertTrue(full.poster.endsWith("/x.jpg"))
    }

    @Test
    fun parseEpisodes_readsList() {
        val json = """
            {"episodes":[
              {"season_number":1,"episode_number":1,"name":"开始","air_date":"2022-01-01"},
              {"season_number":1,"episode_number":2,"name":"进展","air_date":"2022-01-08"}
            ]}
        """.trimIndent()
        val eps = Tmdb.parseEpisodes(json)
        assertEquals(2, eps.size)
        assertEquals("开始", eps[0].name)
        assertEquals(2, eps[1].number)
        assertEquals("2022-01-08", eps[1].airDate)
    }

    @Test
    fun jsonRoundTrip_preservesMeta() {
        val m = Tmdb.Meta(
            id = 7, mediaType = "tv", title = "测试", overview = "简介",
            poster = "http://p", rating = 8.3, year = "2023",
            genres = listOf("喜剧"), fetchedAt = 123L
        )
        val back = Tmdb.fromJson(Tmdb.toJson(m))
        assertNotNull(back)
        assertEquals(7, back!!.id)
        assertEquals("测试", back.title)
        assertEquals(listOf("喜剧"), back.genres)
        assertEquals(123L, back.fetchedAt)
    }
}
