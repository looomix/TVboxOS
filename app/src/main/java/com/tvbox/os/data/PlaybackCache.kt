package com.tvbox.os.data

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.cache.CacheDataSink
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import java.io.File

/**
 * 点播用的磁盘缓存。直播不写缓存（会无限增长），点播用稳定 cache key，
 * 回拖/重播/切回同一集可以直接命中已下载片段。
 */
@OptIn(UnstableApi::class)
object PlaybackCache {

    private var cache: SimpleCache? = null
    private var sizeMb = -1

    @Synchronized
    fun get(context: Context): SimpleCache? {
        val target = Store.exoCacheMb
        if (target <= 0) return null
        val dir = File(context.filesDir, "exo-cache")
        if (cache != null && sizeMb == target) return cache
        if (cache != null) {
            // 有播放器正在用这个目录时不能强拆，等下次进程再按新上限重建。
            // 这里同时把 sizeMb 记成新值，避免每次 get() 都重复判断和刷日志。
            if (SimpleCache.isCacheFolderLocked(dir)) {
                sizeMb = target
                PlaybackLog.log("cache", "缓存正在使用，新上限 $target MB 下次启动生效")
                return cache
            }
            runCatching { cache?.release() }.onFailure { PlaybackLog.log("cache", "释放缓存失败", it) }
            cache = null
        }
        cache = runCatching {
            SimpleCache(
                dir,
                LeastRecentlyUsedCacheEvictor(target.toLong() * 1024 * 1024),
                StandaloneDatabaseProvider(context.applicationContext)
            )
        }.onFailure { PlaybackLog.log("cache", "创建缓存失败", it) }.getOrNull()
        if (cache != null) {
            sizeMb = target
            PlaybackLog.log("cache", "缓存启用，上限 $target MB")
        }
        return cache
    }

    /** 缓存层包在 EOF 恢复层外：缓存命中直接读盘，未命中走可自愈的 upstream */
    fun dataSourceFactory(context: Context, upstream: DataSource.Factory): DataSource.Factory? {
        val cache = get(context) ?: return null
        return CacheDataSource.Factory()
            .setCache(cache)
            .setUpstreamDataSourceFactory(upstream)
            .setCacheWriteDataSinkFactory(
                CacheDataSink.Factory()
                    .setCache(cache)
                    .setFragmentSize(1024 * 1024)
            )
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }

    /** 必须带线路：同一集不同线路是不同文件，混用 cache key 会播出上一条线路的内容 */
    fun keyFor(siteKey: String, vodId: String, line: Int, episode: Int): String =
        "vod-${siteKey.ifBlank { "x" }}-${vodId.ifBlank { "x" }}-l$line-e$episode"
            .replace('|', '_')
            .replace('/', '_')

    fun usedBytes(): Long = runCatching { cache?.cacheSpace ?: 0L }.getOrDefault(0L)

    fun clear() {
        val c = cache ?: return
        var failed = 0
        runCatching {
            // keys 是快照，边遍历边删是安全的；单条失败不影响其它条目
            c.keys.forEach { key -> if (runCatching { c.removeResource(key) }.isFailure) failed++ }
        }.onFailure { PlaybackLog.log("cache", "清空缓存失败", it) }
        PlaybackLog.log("cache", "缓存已清空，失败 $failed 条")
    }
}
