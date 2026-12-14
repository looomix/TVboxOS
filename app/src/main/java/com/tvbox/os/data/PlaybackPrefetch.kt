package com.tvbox.os.data

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.cache.CacheDataSink
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * 下一集预取：只把开头一段（默认 32MB）写进点播缓存，切集时可以直接命中，
 * 省掉起播那几秒。只对直链、只在用户开启且当前是 WiFi 时调用。
 */
@OptIn(UnstableApi::class)
object PlaybackPrefetch {

    private const val MAX_BYTES = 32L * 1024 * 1024
    private const val BUFFER = 64 * 1024

    suspend fun run(
        context: Context,
        url: String,
        cacheKey: String,
        headers: Map<String, String>
    ): Boolean = withContext(Dispatchers.IO) {
        val cache = PlaybackCache.get(context) ?: return@withContext false
        var source: CacheDataSource? = null
        runCatching {
            val http = OkHttpDataSource.Factory(Repo.net.playerClient)
                .setUserAgent(Store.userAgent)
            if (headers.isNotEmpty()) http.setDefaultRequestProperties(headers)
            val upstream = HttpEofRecoveryDataSource.Factory(DefaultDataSource.Factory(context, http))
            source = CacheDataSource.Factory()
                .setCache(cache)
                .setUpstreamDataSourceFactory(upstream)
                .setCacheWriteDataSinkFactory(
                    CacheDataSink.Factory().setCache(cache).setFragmentSize(1024 * 1024)
                )
                .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
                .createDataSourceForDownloading()
            // CacheDataSink 必须知道长度，这里显式只要开头 MAX_BYTES；
            // 服务端不支持 Range 时只会多下一点，不会写坏缓存
            val spec = DataSpec(Uri.parse(url)).buildUpon().setKey(cacheKey).setLength(MAX_BYTES).build()
            source!!.open(spec)
            var total = 0L
            val buffer = ByteArray(BUFFER)
            while (total < MAX_BYTES) {
                currentCoroutineContext().ensureActive()
                val read = source!!.read(buffer, 0, buffer.size)
                if (read < 0) break
                total += read
            }
            PlaybackLog.log("prefetch", "已预取 ${total / 1024 / 1024}MB ${PlaybackLog.hostOf(url)}")
            true
        }.onFailure {
            if (it is kotlinx.coroutines.CancellationException) throw it
            PlaybackLog.log("prefetch", "预取失败 ${PlaybackLog.hostOf(url)}", it)
        }.getOrDefault(false).also {
            runCatching { source?.close() }
        }
    }
}
