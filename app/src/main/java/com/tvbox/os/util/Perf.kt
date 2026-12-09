package com.tvbox.os.util

/** 运行期的降级开关：低内存设备关掉焦点缩放动画，减少掉帧。 */
object Perf {
    @Volatile var reduceMotion: Boolean = false
}
