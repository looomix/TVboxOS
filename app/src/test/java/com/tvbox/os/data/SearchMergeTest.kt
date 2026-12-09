package com.tvbox.os.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchMergeTest {

    private fun vod(site: String, name: String, id: String = name) =
        Vod(site, id, name, "", "更新至 12 集")

    @Test
    fun `同名片子合并成一个结果`() {
        val hits = listOf(
            SearchMerge.Hit("站A", vod("a", "流浪地球 2")),
            SearchMerge.Hit("站B", vod("b", "流浪地球2")),
            SearchMerge.Hit("站C", vod("c", "流浪地球3"))
        )
        val merged = SearchMerge.merge(hits, "流浪地球")
        assertEquals(2, merged.size)
        val multi = merged.first { it.sources.size == 2 }
        assertEquals("站A", multi.sources.first())
        assertTrue(multi.sourceLabel.contains("2 个源"))
    }

    @Test
    fun `标题命中优先于无关结果`() {
        val hits = listOf(
            SearchMerge.Hit("站A", vod("a", "海边的曼彻斯特")),
            SearchMerge.Hit("站B", vod("b", "流浪地球")),
            SearchMerge.Hit("站C", vod("c", "流浪地球特辑"))
        )
        val merged = SearchMerge.merge(hits, "流浪地球")
        assertEquals("流浪地球", merged[0].vod.name)
        assertEquals("流浪地球特辑", merged[1].vod.name)
    }

    @Test
    fun `季数后缀视为同一部`() {
        val hits = listOf(
            SearchMerge.Hit("站A", vod("a", "庆余年 第二季")),
            SearchMerge.Hit("站B", vod("b", "庆余年第二季"))
        )
        assertEquals(1, SearchMerge.merge(hits, "庆余年").size)
    }

    @Test
    fun `空结果与空关键词都不崩`() {
        assertTrue(SearchMerge.merge(emptyList(), "x").isEmpty())
        val hits = listOf(SearchMerge.Hit("站A", vod("a", "三体")))
        assertEquals(1, SearchMerge.merge(hits, "").size)
        assertEquals("", SearchMerge.normalize("  "))
    }
}
