package com.tvbox.os.util

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.Build
import java.net.Inet4Address
import java.net.NetworkInterface
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.tvbox.os.BuildConfig

fun Context.isTvUi(): Boolean {
    if (BuildConfig.FLAVOR == "tv") return true
    val mode = resources.configuration.uiMode and Configuration.UI_MODE_TYPE_MASK
    return mode == Configuration.UI_MODE_TYPE_TELEVISION
}

fun formatDuration(ms: Long): String {
    if (ms <= 0) return "00:00"
    val total = ms / 1000
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) String.format(java.util.Locale.US, "%d:%02d:%02d", h, m, s)
    else String.format(java.util.Locale.US, "%02d:%02d", m, s)
}

/** 取本机局域网 IPv4。用 NetworkInterface 枚举，兼容 API 21，也不依赖额外权限 */
fun localIpAddress(): String? {
    return try {
        NetworkInterface.getNetworkInterfaces()?.toList()?.asSequence()
            ?.filter { it.isUp && !it.isLoopback }
            ?.flatMap { it.inetAddresses.asSequence() }
            ?.firstOrNull { !it.isLoopbackAddress && it is Inet4Address }
            ?.hostAddress
    } catch (e: Exception) {
        null
    }
}

fun deviceName(): String = "${Build.MANUFACTURER} ${Build.MODEL}"

/**
 * 把底层异常翻译成人话。
 *
 * 直接把 `e.message` 甩到界面上，用户会看到
 * 「Failed to connect to /127.0.0.1:8899」这种原文，既看不懂也定位不了。
 * 这里只做常见几类的归类，其余保持原样但补一句可操作的建议。
 */
fun friendlyError(t: Throwable?, fallback: String = tr("加载失败")): String {
    val raw = t?.message?.trim().orEmpty()
    val cls = t?.javaClass?.simpleName.orEmpty()
    return when {
        t == null -> fallback
        raw.contains("Failed to connect", true) ||
            raw.contains("Connection refused", true) -> tr("连不上这个地址，检查网络或地址是否还能访问")
        raw.contains("Unable to resolve host", true) ||
            raw.contains("UnknownHost", true) -> tr("域名解析不了，可能是网络受限或地址写错了")
        raw.contains("timed out", true) || raw.contains("timeout", true) -> tr("请求超时，网络慢或服务器没响应")
        raw.contains("SSL", true) || raw.contains("certificate", true) -> tr("证书校验失败，换个地址或稍后再试")
        raw.contains("404", true) -> tr("地址不存在（404），检查链接是否完整")
        raw.contains("403", true) -> tr("被服务器拒绝了（403），可能需要换线路")
        raw.contains("5", true) && cls.contains("Http") -> tr("服务器出错，稍后再试")
        raw.isNotBlank() && raw.any { it.code in 0x4e00..0x9fff } -> raw   // 已经是中文就别包一层
        raw.isNotBlank() -> "$fallback（$raw）"
        else -> fallback
    }
}

object Qr {
    fun bitmap(text: String, size: Int = 640): Bitmap? {
        return try {
            val hints = mapOf(
                EncodeHintType.CHARACTER_SET to "UTF-8",
                EncodeHintType.MARGIN to 1
            )
            val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size, hints)
            val bmp = Bitmap.createBitmap(matrix.width, matrix.height, Bitmap.Config.ARGB_8888)
            // 逐像素 setPixel 在 480×480 上是 23 万次 JNI 调用，打开配置弹窗会明显卡顿；
            // 先拼成一行 int[] 再一次 setPixels，效率高一个数量级
            val row = IntArray(matrix.width)
            for (y in 0 until matrix.height) {
                for (x in 0 until matrix.width) {
                    row[x] = if (matrix.get(x, y)) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
                }
                bmp.setPixels(row, 0, matrix.width, 0, y, matrix.width, 1)
            }
            bmp
        } catch (e: Exception) {
            null
        }
    }
}
