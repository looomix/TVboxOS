package com.tvbox.os.data

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import okhttp3.OkHttpClient

/**
 * 每条媒体独立取请求头的数据源工厂。
 *
 * OkHttpDataSource.Factory#setDefaultRequestProperties 是「合并」语义，设置空 Map 清不掉
 * 上一次频道的 UA/Referer，直播切台会出现「用上一个频道的头去请求新频道」的串台问题。
 * 这里每次 createDataSource() 都用当前请求头新建一个工厂，天然做到按条隔离。
 */
@OptIn(UnstableApi::class)
class PlayerHttpDataSourceFactory(
    private val client: OkHttpClient,
    private val userAgent: String
) : DataSource.Factory {

    @Volatile
    private var headers: Map<String, String> = emptyMap()

    fun setHeaders(value: Map<String, String>) {
        headers = value
    }

    override fun createDataSource(): DataSource {
        val snapshot = headers
        val factory = OkHttpDataSource.Factory(client).setUserAgent(userAgent)
        if (snapshot.isNotEmpty()) factory.setDefaultRequestProperties(snapshot)
        return factory.createDataSource()
    }
}