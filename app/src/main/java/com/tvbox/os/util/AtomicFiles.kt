package com.tvbox.os.util

import android.os.Build
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * 同目录临时文件 → 目标文件的原子替换。
 *
 * 之前直接用 java.nio.file.Files.move（API 26+），在 Android 5.0~7.1（minSdk 21）上会抛
 * NoClassDefFoundError / NoSuchMethodError，导致写入直接失败。这里优先用所有版本都有的
 * File.renameTo（同分区 POSIX rename，本身是原子替换），失败时在 API 26+ 再尝试 NIO。
 */
object AtomicFiles {
    fun replace(src: File, dst: File): Boolean {
        if (!src.exists()) return false
        // 同目录 rename 在 Android/Linux 上是原子替换，并且覆盖已有目标文件
        if (runCatching { src.renameTo(dst) }.getOrDefault(false)) return true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && moveNio(src, dst)) return true
        // 最后兜底：删除旧目标后再重命名一次（仍失败则保留 src 供排查）
        return runCatching {
            if (dst.exists()) dst.delete()
            src.renameTo(dst)
        }.getOrDefault(false)
    }

    @androidx.annotation.RequiresApi(Build.VERSION_CODES.O)
    private fun moveNio(src: File, dst: File): Boolean =
        runCatching {
            Files.move(
                src.toPath(), dst.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE
            )
        }.isSuccess || runCatching {
            Files.move(src.toPath(), dst.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }.isSuccess
}