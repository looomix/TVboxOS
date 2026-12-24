package com.tvbox.os.ui

import com.tvbox.os.data.LiveChannel
import com.tvbox.os.data.SearchMerge
import com.tvbox.os.data.Vod

/**
 * 页面状态记忆（进程内，不落盘）。
 *
 * AnimatedContent 切到详情页时会把列表页从组合里移除，原本 `remember` 的分类、页码、
 * 已加载列表、搜索结果和滚动位置会全部销毁：返回后只能从第 1 页重新请求，
 * 搜索页还会把所有站点再搜一遍。把关键状态暂存在这里，返回时直接恢复。
 * 页面真正出栈（点返回离开）时由 MainShell 清理对应条目，避免越攒越多。
 */
object ScreenMemory {
    class BrowseState {
        var loaded = false
        var categories: List<Pair<String, String>> = emptyList()
        var selectedId = ""
        var selectedName = ""
        var list: List<Vod> = emptyList()
        var page = 1
        var pageCount = 1
        var scrollIndex = 0
        var scrollOffset = 0
    }

    class SearchState {
        var keyword = ""
        var resultKeyword = ""
        var results: List<SearchMerge.Merged> = emptyList()
        var searched = false
        var strict = false
        var failedCount = 0
        var searchedCount = 0
        var cancelled = false
        var scrollIndex = 0
        var scrollOffset = 0
        /** 自动搜索是否已经跑过：从详情返回时不能再搜一遍 */
        var autoRan = false
    }

    class LiveState {
        var loadedUrl = ""
        var selectedSource = 0
        var channels: List<LiveChannel> = emptyList()
        var filter = "全部"
        var onlyOk = false
        var sortByLatency = false
        var latency: Map<String, Long> = emptyMap()
        var failedSources: Set<String> = emptySet()
        var scrollIndex = 0
        var scrollOffset = 0
    }

    private val browseStates = HashMap<String, BrowseState>()
    private val searchStates = HashMap<String, SearchState>()
    val live = LiveState()

    fun browse(key: String): BrowseState = browseStates.getOrPut(key) { BrowseState() }
    fun clearBrowse(key: String) {
        browseStates.remove(key)
    }

    fun search(key: String): SearchState = searchStates.getOrPut(key) { SearchState() }
    fun clearSearch(key: String) {
        searchStates.remove(key)
    }
}