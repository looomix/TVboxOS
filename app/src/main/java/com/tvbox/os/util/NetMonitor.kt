package com.tvbox.os.util

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.os.Build
import android.os.Handler
import android.os.Looper

/**
 * 网络切换监听：WiFi 掉线/恢复时通知播放器，避免「网回来了但播放器已经报错停住」。
 * Android 7.0 以下没有默认网络回调，直接不注册（老设备行为不变）。
 *
 * 注意：ConnectivityManager 的回调跑在 ConnectivityThread（非主线程），
 * 而回调里会读写 ExoPlayer / Compose 状态，必须在主线程执行，
 * 否则会抛 "Player is accessed on the wrong thread" 直接把进程崩掉。
 */
object NetMonitor {

    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

    fun register(
        context: Context,
        onLost: () -> Unit,
        onAvailable: () -> Unit
    ): AutoCloseable? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return null
        val manager = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return null
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onLost(network: Network) {
                mainHandler.post { runCatching { onLost() } }
            }

            override fun onAvailable(network: Network) {
                mainHandler.post { runCatching { onAvailable() } }
            }
        }
        return runCatching {
            manager.registerDefaultNetworkCallback(callback)
            AutoCloseable { runCatching { manager.unregisterNetworkCallback(callback) } }
        }.getOrNull()
    }
}