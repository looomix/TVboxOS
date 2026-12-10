package com.tvbox.os.util

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 兜底崩溃记录：写到 files/last_crash.txt，下次启动可在设置里查看。
 * 只记录，不上传，不做自动重启，避免把问题藏起来。
 */
object Crash {
    private const val FILE = "last_crash.txt"

    fun install(context: Context) {
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { write(app, thread, error) }
            // 没有上层处理器时不能把异常吞掉：进程留在半死状态反而会卡死界面
            if (previous != null) previous.uncaughtException(thread, error)
            else android.os.Process.killProcess(android.os.Process.myPid())
        }
    }

    private fun write(context: Context, thread: Thread, error: Throwable) {
        val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        val text = buildString {
            append(time).append("  thread=").append(thread.name).append('\n')
            append(error.javaClass.name).append(": ").append(error.message).append("\n\n")
            error.stackTrace.take(30).forEach { append("  at ").append(it).append('\n') }
            var cause = error.cause
            var depth = 0
            while (cause != null && depth < 3) {
                append("\nCaused by: ").append(cause.javaClass.name).append(": ").append(cause.message).append('\n')
                cause.stackTrace.take(12).forEach { append("  at ").append(it).append('\n') }
                cause = cause.cause
                depth++
            }
        }
        File(context.filesDir, FILE).writeText(text)
    }

    fun read(context: Context): String? {
        val f = File(context.filesDir, FILE)
        if (!f.exists()) return null
        return runCatching { f.readText() }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    fun clear(context: Context) {
        runCatching { File(context.filesDir, FILE).delete() }
    }
}
