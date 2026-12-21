package com.tvbox.os

import android.app.ActivityManager
import android.app.Application
import android.content.Context
import android.util.Log
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.tvbox.os.data.Downloads
import com.tvbox.os.data.Repo
import com.tvbox.os.data.Store
import com.tvbox.os.ui.theme.Palette
import com.tvbox.os.util.Crash
import com.tvbox.os.util.L10n
import com.tvbox.os.util.Perf

class App : Application(), ImageLoaderFactory {
    override fun onCreate() {
        super.onCreate()
        instance = this
        // 每步初始化单独兜底：任何一项磁盘/系统服务异常都不应阻塞用户进入首页
        step("Crash") { Crash.install(this) }
        val lowRam = runCatching {
            (getSystemService(ACTIVITY_SERVICE) as ActivityManager).isLowRamDevice
        }.getOrDefault(false)
        Perf.lowRam = lowRam
        Perf.reduceMotion = lowRam
        step("Store") { Store.init(this) }
        // 失败计数按「本次运行」统计，进程重启后必须归零，否则设置页数字会一直累积
        step("ClearSiteFailures") { if (Store.isReady) Store.clearSiteFailures() }
        step("CrashGuard") { Crash.beginSession(this) }
        step("Downloads") { Downloads.init(this) }
        step("Repo") { Repo.init() }
        // 冷启动先用上次缓存，首页立刻有内容；接口刷新放到后台做
        step("PrimeCache") { if (Store.isReady) Repo.primeFromCache() }
        step("Palette") { Palette.initFromStore() }
        step("L10n") { L10n.init() }
    }

    private inline fun step(name: String, block: () -> Unit) {
        runCatching(block).onFailure { Log.e(TAG, "初始化 $name 失败", it) }
    }

    /** 海报图限制内存占比，避免大列表滚动时 OOM；低内存设备进一步收紧 */
    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .memoryCache {
            MemoryCache.Builder(this)
                .maxSizePercent(if (Perf.lowRam) 0.10 else 0.18)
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
        private const val TAG = "TVboxApp"
        lateinit var instance: App
            private set

        val context: Context get() = instance.applicationContext
    }
}
