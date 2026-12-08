package com.tvbox.os.data

import org.junit.Assert.assertEquals
import org.junit.Test

class NetTest {

    @Test
    fun `url 编码中文与空格`() {
        assertEquals("%E6%B5%8B%E8%AF%95", Net.encode("测试"))
        assertEquals("%20", Net.encode(" "))
        assertEquals("abc-_.~", Net.encode("abc-_.~"))
        assertEquals("%26", Net.encode("&"))
    }

    @Test
    fun `拼装查询参数`() {
        val net = Net { "test" }
        assertEquals("http://a/api.php?ac=list&pg=1", net.buildUrl("http://a/api.php", mapOf("ac" to "list", "pg" to "1")))
        assertEquals("http://a/api.php?ac=list&wd=%E6%B5%8B%E8%AF%95",
            net.buildUrl("http://a/api.php", mapOf("ac" to "list", "wd" to "测试")))
        assertEquals("http://a/api.php?ac=list", net.buildUrl("http://a/api.php", mapOf("ac" to "list", "x" to null)))
    }
}
