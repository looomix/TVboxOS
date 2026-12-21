package com.tvbox.os.util

/** 运行期的降级开关：低内存设备关掉焦点缩放动画、降低图片缓存占用，减少掉帧与 OOM。 */
object Perf {
    @Volatile var reduceMotion: Boolean = false
    @Volatile var lowRam: Boolean = false
}