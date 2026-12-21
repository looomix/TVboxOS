package com.tvbox.os.data

import android.content.Context
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 播放诊断日志：内存里保留最近 200 条，设置页可导出。
 *
 * 只记录 host+path，不记录完整 URL 的 query，避免 token 泄漏。
 */
object PlaybackLog {

    private const val MAX_LINES = 200
    private const val TAG = "TVboxPlayback"
    private val lines = ArrayDeque<String>()
    private val timeFormat = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US)

    @Synchronized
    fun log(stage: String, message: String) {
        val line = "${timeFormat.format(Date())} [$stage] $message"
        if (lines.size >= MAX_LINES) lines.removeFirst()
        lines.addLast(line)
        Log.d(TAG, line)
    }

    @Synchronized
    fun log(stage: String, message: String, error: Throwable) {
        log(stage, "$message / ${error.javaClass.simpleName}: ${error.message}")
    }

    @Synchronized
    fun dump(): String = if (lines.isEmpty()) "暂无播放日志" else lines.joinToString("\n")

    @Synchronized
    fun clear() = lines.clear()

    fun export(context: Context): File? = runCatching {
        val dir = context.getExternalFilesDir(null) ?: context.filesDir
        File(dir, "playback-log.txt").apply {
            writeText(
                "TVboxOS 播放日志\n" +
                    // 不写厂商/机型等设备标识，只保留系统 API 级别用于排查兼容性
                    "系统：Android API ${android.os.Build.VERSION.SDK_INT}\n" +
                    "内核：${if (Store.effectiveKernel == 1) "mpv" else "ExoPlayer"}\n\n" +
                    dump()
            )
        }
    }.getOrNull()

    /** 只留 host + path，去掉可能带签名的 query */
    fun hostOf(url: String): String = runCatching {
        val uri = java.net.URI(url)
        val host = uri.host ?: ""
        val path = uri.path ?: ""
        (host + path).take(100).ifBlank { url.substringBefore('?').take(100) }
    }.getOrDefault(url.substringBefore('?').take(100))
}
