package com.tvbox.os.util

import com.tvbox.os.data.Store
import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.dnsoverhttps.DnsOverHttps
import java.net.InetAddress

/**
 * DNS / DoH 解析：设置里可选系统 DNS 或三个公开 DoH 服务，也可填自定义 DoH 地址。
 * 用 OkHttp 自带的 DnsOverHttps，避免引入额外依赖；解析失败时始终回落到系统 DNS。
 */
object DnsUtil {
    /** 根据当前设置返回要用的 Dns 实现。seed 客户端只用于 DoH 启动时解析 DoH 域名本身。 */
    fun resolve(seed: OkHttpClient): Dns {
        // 单测里 Store 未 init，直接回落系统 DNS，避免 lateinit 抛异常
        if (!Store.isReady) return Dns.SYSTEM
        val custom = Store.dnsCustom.trim()
        val template: String? = when {
            custom.startsWith("http://") || custom.startsWith("https://") -> custom
            else -> when (Store.dnsMode) {
                1 -> "https://dns.google/dns-query"
                2 -> "https://cloudflare-dns.com/dns-query"
                3 -> "https://dns.quad9.net/dns-query"
                else -> null
            }
        }
        if (template.isNullOrBlank()) return Dns.SYSTEM
        val url = template.toHttpUrlOrNull() ?: return Dns.SYSTEM
        return runCatching {
            DnsOverHttps.Builder()
                .client(seed)
                .url(url)
                .bootstrapDnsHosts(
                    InetAddress.getByName("1.1.1.1"),
                    InetAddress.getByName("8.8.8.8")
                )
                .includeIPv6(false)
                .build()
        }.getOrDefault(Dns.SYSTEM)
    }
}
