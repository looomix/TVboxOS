package com.tvbox.os.util

import android.content.Context
import android.net.wifi.WifiManager
import com.tvbox.os.data.PlaybackLog
import com.tvbox.os.data.Store

/**
 * 播放期间保持 WiFi 高性能：电视盒子长时间直播时，系统可能为了省电
 * 让 WiFi 进入休眠，表现就是「放一会儿就卡住、退出再进又好了」。
 *
 * 用引用计数是因为多画面/切内核时可能同时有两个播放页持有锁，
 * 先退出的那个不能把后退出那个的锁也解掉。
 */
object PlaybackLocks {

    private var lock: WifiManager.WifiLock? = null
    private var refCount = 0

    @Synchronized
    fun acquire(context: Context) {
        refCount++
        if (!Store.wifiLock || lock != null) return
        runCatching {
            val manager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            val mode = if (android.os.Build.VERSION.SDK_INT >= 29) {
                WifiManager.WIFI_MODE_FULL_LOW_LATENCY
            } else {
                @Suppress("DEPRECATION")
                WifiManager.WIFI_MODE_FULL_HIGH_PERF
            }
            lock = manager.createWifiLock(mode, "tvbox:playback").apply {
                setReferenceCounted(false)
                acquire()
            }
            PlaybackLog.log("lock", "WiFi 高性能锁已获取")
        }.onFailure { PlaybackLog.log("lock", "获取 WiFi 锁失败", it) }
    }

    @Synchronized
    fun release() {
        refCount = (refCount - 1).coerceAtLeast(0)
        if (refCount > 0) return
        runCatching {
            if (lock?.isHeld == true) lock?.release()
        }.onFailure { PlaybackLog.log("lock", "释放 WiFi 锁失败", it) }
        lock = null
    }
}