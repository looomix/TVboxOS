package com.tvbox.os.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveApiTest {

    private val m3u = """
        #EXTM3U
        #EXTINF:-1 tvg-id="cctv1" tvg-name="CCTV-1" tvg-logo="http://logo/1.png" group-title="央视",CCTV-1 综合
        http://live.example.com/cctv1.m3u8
        #EXTINF:-1 group-title="卫视",湖南卫视
        http://live.example.com/hunan.m3u8
        #EXTGRP:地方台
        #EXTINF:-1,北京卫视
        http://live.example.com/beijing.m3u8
        #EXTINF:-1,坏行
        not-a-url
    """.trimIndent()

    private val txt = """
        # 注释行
        央视#genre# 
        CCTV-1,http://live.example.com/1.m3u8
        CCTV-2, http://live.example.com/2.m3u8 
        卫视#genre#
        湖南卫视,http://live.example.com/hn.m3u8
        纯地址
        http://live.example.com/raw.m3u8
        坏数据,ftp://x
    """.trimIndent()

    @Test
    fun `m3u 分组 logo 与名称`() {
        val list = LiveApi.parseM3u(m3u, "默认源")
        assertEquals(3, list.size)
        assertEquals("CCTV-1 综合", list[0].name)
        assertEquals("央视", list[0].group)
        assertEquals("cctv1", list[0].tvgId)
        assertEquals("http://logo/1.png", list[0].logo)
        assertEquals("湖南卫视", list[1].name)
        assertEquals("地方台", list[2].group)
    }

    @Test
    fun `txt 分组与纯地址`() {
        val list = LiveApi.parseTxt(txt, "默认源")
        assertEquals(4, list.size)
        assertEquals("CCTV-1", list[0].name)
        assertEquals("央视", list[0].group)
        assertEquals("央视", list[1].group)
        assertEquals("卫视", list[2].group)
        assertEquals("http://live.example.com/raw.m3u8", list[3].url)
        assertTrue(list.none { it.url.startsWith("ftp") })
    }

    @Test
    fun `分组名末尾的全角逗号会被清掉`() {
        val src = "【卫视频道】，#genre#\n湖南卫视,http://live.example.com/hn.m3u8\n东方卫视,http://live.example.com/df.m3u8"
        val list = LiveApi.parseTxt(src, "默认源")
        assertEquals(2, list.size)
        assertEquals("【卫视频道】", list[0].group)
        assertEquals("【卫视频道】", list[1].group)
    }

    @Test
    fun `空内容返回空列表`() {
        assertTrue(LiveApi.parseM3u("", "x").isEmpty())
        assertTrue(LiveApi.parseTxt("", "x").isEmpty())
    }
}
