package com.tvbox.os.util

import android.content.Context
import android.os.Build
import com.tvbox.os.BuildConfig
import com.tvbox.os.data.Store
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 兜底崩溃记录：写到 files/last_crash.txt（保留最近 3 次），下次启动可在设置里查看。
 * 只记录 App 自身的版本/语言/主题/页面等排查信息，不采集设备标识，不上传，不做自动重启。
 *
 * 连续崩溃保护：如果连续两个会话都在启动 30 秒内崩溃，下一个会话进入「安全模式」，
 * 由调用方关闭高风险视觉效果（如在线壁纸），避免用户陷入「一打开就闪退」的死循环。
 */
object Crash {
    private const val FILE = "last_crash.txt"
    private const val PREFS = "crash_guard"
    private const val KEY_BOOT_AT = "boot_at"
    private const val KEY_EARLY_CRASH = "early_crash"
    private const val KEY_STREAK = "streak"
    private const val KEY_SAFE_NOTICE_AT = "safe_notice_at"
    private const val EARLY_CRASH_WINDOW_MS = 30_000L
    private const val MAX_FILE_CHARS = 18_000
    private const val MAX_BLOCKS = 3
    private const val SEP = "\n\n──────── 上一次 ────────\n\n"

    /** 本次进程是否处于连续崩溃后的安全模式（隐藏在线壁纸等高风险显示项） */
    @Volatile var safeMode: Boolean = false
        private set

    /** 当前页面标识（例如 home / live / settings），由 MainShell 更新，仅用于崩溃排查 */
    @Volatile var currentPage: String = ""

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

    /**
     * App.onCreate 第一阶段调用：记录本次启动时间，并根据上一次会话是否「启动即崩」判断是否进入安全模式。
     * @return true 表示进入安全模式
     */
    fun beginSession(context: Context): Boolean {
        val sp = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val streak = if (sp.getBoolean(KEY_EARLY_CRASH, false)) sp.getInt(KEY_STREAK, 0) + 1 else 0
        val safe = streak >= 2
        safeMode = safe
        val editor = sp.edit()
            .putLong(KEY_BOOT_AT, now)
            .putBoolean(KEY_EARLY_CRASH, false)
            .putInt(KEY_STREAK, if (safe) 0 else streak)
        if (safe) editor.putLong(KEY_SAFE_NOTICE_AT, now)
        editor.apply()
        return safe
    }

    /** 最近一次进入安全模式的时间，没有则为 0 */
    fun safeNoticeAt(context: Context): Long =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getLong(KEY_SAFE_NOTICE_AT, 0L)

    private fun write(context: Context, thread: Thread, error: Throwable) {
        val sp = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val bootAt = sp.getLong(KEY_BOOT_AT, 0L)
        if (bootAt > 0 && now - bootAt in 0..EARLY_CRASH_WINDOW_MS) {
            // 用 commit 而不是 apply：崩溃后进程马上退出，异步写可能来不及落盘
            runCatching { sp.edit().putBoolean(KEY_EARLY_CRASH, true).commit() }
        }
        val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(now))
        val text = buildString {
            append(time).append("  thread=").append(thread.name).append('\n')
            append("ver=").append(BuildConfig.VERSION_NAME)
                .append("  api=").append(Build.VERSION.SDK_INT)
                .append("  page=").append(currentPage.ifBlank { "-" })
            if (Store.isReady) {
                runCatching {
                    append("  lang=").append(Store.language)
                    append("  theme=").append(Store.theme)
                }
            }
            append('\n')
            append(error.javaClass.name).append(": ").append(error.message).append("\n\n")
            error.stackTrace.take(24).forEach { append("  at ").append(it).append('\n') }
            var cause = error.cause
            var depth = 0
            while (cause != null && depth < 3) {
                append("\nCaused by: ").append(cause.javaClass.name).append(": ").append(cause.message).append('\n')
                cause.stackTrace.take(10).forEach { append("  at ").append(it).append('\n') }
                cause = cause.cause
                depth++
            }
        }
        val f = File(context.filesDir, FILE)
        val oldBlocks = runCatching { f.readText() }.getOrNull()
            ?.split(SEP)?.filter { it.isNotBlank() }?.take(MAX_BLOCKS - 1).orEmpty()
        val merged = (listOf(text) + oldBlocks).take(MAX_BLOCKS).joinToString(SEP).take(MAX_FILE_CHARS)
        runCatching { f.writeText(merged) }
    }

    /** 读取最近几次崩溃记录（最新在前） */
    fun read(context: Context): String? {
        val f = File(context.filesDir, FILE)
        if (!f.exists()) return null
        return runCatching { f.readText() }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    fun clear(context: Context) {
        runCatching { File(context.filesDir, FILE).delete() }
        safeMode = false
        runCatching {
            context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY_EARLY_CRASH, false).putInt(KEY_STREAK, 0)
                .remove(KEY_SAFE_NOTICE_AT).apply()
        }
    }
}