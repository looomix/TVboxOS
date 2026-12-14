package com.tvbox.os.util

/**
 * 页面滚动与焦点记忆：从详情/播放器返回时恢复列表位置与选中卡片。
 * 进程内存即可，不需要落盘。
 *
 * 原来是无上限的 mutableMapOf：长期逛站点/搜索会一直往里塞 key，
 * 相当于慢性内存泄漏。这里改成按访问顺序淘汰的 LRU，只保留最近用过的页面。
 */
object UiMemory {
    private const val MAX_ENTRIES = 24

    private fun <V> lru(): LinkedHashMap<String, V> =
        object : LinkedHashMap<String, V>(16, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, V>?): Boolean =
                size > MAX_ENTRIES
        }

    private val scroll = lru<Pair<Int, Int>>()
    private val focus = lru<String>()

    @Synchronized
    fun scroll(key: String): Pair<Int, Int> = scroll[key] ?: (0 to 0)

    @Synchronized
    fun saveScroll(key: String, index: Int, offset: Int) {
        scroll[key] = index to offset
    }

    @Synchronized
    fun focus(key: String): String? = focus[key]

    @Synchronized
    fun saveFocus(key: String, id: String) {
        focus[key] = id
    }
}
