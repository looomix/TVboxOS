package com.tvbox.os.util

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.os.Build

/**
 * 网络切换监听：WiFi 掉线/恢复时通知播放器，避免「网回来了但播放器已经报错停住」。
 * Android 7.0 以下没有默认网络回调，直接不注册（老设备行为不变）。
 */
object NetMonitor {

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
                onLost()
            }

            override fun onAvailable(network: Network) {
                onAvailable()
            }
        }
        return runCatching {
            manager.registerDefaultNetworkCallback(callback)
            AutoCloseable { runCatching { manager.unregisterNetworkCallback(callback) } }
        }.getOrNull()
    }
}
