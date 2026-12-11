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

    /** 按 key 保存监听器：主界面与播放器可同时注册，播放器关闭只注销自己，不影响主界面 */
    private val listeners = java.util.concurrent.ConcurrentHashMap<String, (String) -> Unit>()

    fun register(key: String, l: (String) -> Unit) {
        listeners[key] = l
    }

    fun unregister(key: String) {
        listeners.remove(key)
    }

    fun send(command: String) {
        val route = Runnable {
            // 播放器优先：存在时只发给播放器，避免主界面同时响应导致双重动作
            val target = listeners["player"] ?: listeners["main"]
            target?.invoke(command)
        }
        if (Looper.myLooper() == Looper.getMainLooper()) route.run() else main.post(route)
    }
}
