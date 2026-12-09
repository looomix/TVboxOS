package com.tvbox.os.util

/**
 * 页面滚动与焦点记忆：从详情/播放器返回时恢复列表位置与选中卡片。
 * 进程内存即可，不需要落盘。
 */
object UiMemory {
    private val scroll = mutableMapOf<String, Pair<Int, Int>>()
    private val focus = mutableMapOf<String, String>()

    fun scroll(key: String): Pair<Int, Int> = scroll[key] ?: (0 to 0)

    fun saveScroll(key: String, index: Int, offset: Int) {
        scroll[key] = index to offset
    }

    fun focus(key: String): String? = focus[key]

    fun saveFocus(key: String, id: String) {
        focus[key] = id
    }

    fun clear(key: String) {
        scroll.remove(key)
        focus.remove(key)
    }
}
