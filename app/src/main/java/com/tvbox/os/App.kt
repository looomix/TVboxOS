package com.tvbox.os

import android.app.ActivityManager
import android.app.Application
import android.content.Context
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.tvbox.os.data.Repo
import com.tvbox.os.data.Downloads
import com.tvbox.os.data.Store
import com.tvbox.os.util.Crash
import com.tvbox.os.util.Perf
import com.tvbox.os.ui.theme.Palette

class App : Application(), ImageLoaderFactory {
    override fun onCreate() {
        super.onCreate()
        instance = this
        Crash.install(this)
        val am = getSystemService(ACTIVITY_SERVICE) as ActivityManager
        Perf.reduceMotion = am.isLowRamDevice
        Store.init(this)
        // 失败计数按「本次运行」统计，进程重启后必须归零，否则设置页数字会一直累积
        runCatching { Store.clearSiteFailures() }
        Downloads.init(this)
        Repo.init()
        // 冷启动先用上次缓存，首页立刻有内容；接口刷新放到后台做
        runCatching { Repo.primeFromCache() }
        Palette.initFromStore()
        com.tvbox.os.util.L10n.init()
    }

    /** 海报图限制内存占比，避免大列表滚动时 OOM */
    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .memoryCache {
            MemoryCache.Builder(this)
                .maxSizePercent(0.18)
                .build()
        }
        .diskCache {
            DiskCache.Builder()
                .directory(cacheDir.resolve("image_cache"))
                .maxSizeBytes(64L * 1024 * 1024)
                .build()
        }
        .crossfade(true)
        .build()

    companion object {
        lateinit var instance: App
            private set

        val context: Context get() = instance.applicationContext
    }
}
