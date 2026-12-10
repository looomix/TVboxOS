package com.tvbox.os.util

import android.os.Handler
import android.os.Looper

/**
 * 局域网遥控命令总线：手机网页 -> LanConfigServer -> 当前前台页面。
 * 同一时刻只有一个页面注册监听，页面离开时自动注销。
 *
 * 命令来自 NanoHTTPD 的 worker 线程，必须切回主线程再动 Compose 状态和 ExoPlayer，
 * 否则跨线程调用播放器在部分机型上会直接抛 IllegalStateException。
 */
object RemoteBus {
    private val main = Handler(Looper.getMainLooper())

    @Volatile
    private var listener: ((String) -> Unit)? = null

    fun register(l: (String) -> Unit) {
        listener = l
    }

    fun unregister(l: (String) -> Unit) {
        if (listener === l) listener = null
    }

    fun send(command: String) {
        val route = Runnable { listener?.invoke(command) }
        if (Looper.myLooper() == Looper.getMainLooper()) route.run() else main.post(route)
    }
}
