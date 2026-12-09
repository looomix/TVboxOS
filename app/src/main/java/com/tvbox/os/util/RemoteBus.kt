package com.tvbox.os.util

/**
 * 局域网遥控命令总线：手机网页 -> LanConfigServer -> 当前前台页面。
 * 同一时刻只有一个页面注册监听，页面离开时自动注销。
 */
object RemoteBus {
    @Volatile
    private var listener: ((String) -> Unit)? = null

    fun register(l: (String) -> Unit) {
        listener = l
    }

    fun unregister(l: (String) -> Unit) {
        if (listener === l) listener = null
    }

    fun send(command: String) {
        listener?.invoke(command)
    }
}
