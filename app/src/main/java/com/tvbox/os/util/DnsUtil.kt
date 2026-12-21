package com.tvbox.os.util

import java.net.InetAddress

import com.tvbox.os.data.Store
import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.dnsoverhttps.DnsOverHttps

/**
 * DNS / DoH 解析：设置里可选系统 DNS 或三个公开 DoH 服务，也可填自定义 DoH 地址。
 * 用 OkHttp 自带的 DnsOverHttps，避免引入额外依赖；解析失败时始终回落到系统 DNS。
 *
 * DoH 失败后 30 秒内直接走系统 DNS（负缓存），避免故障期间每个请求都先白等一次 8 秒超时。
 */
object DnsUtil {
    private const val NEGATIVE_TTL_MS = 30_000L
    private const val POSITIVE_TTL_MS = 60_000L
    private const val MAX_CACHE_ENTRIES = 512

    private data class Resolved(val at: Long, val addresses: List<InetAddress>)
    private val negativeUntil = java.util.concurrent.ConcurrentHashMap<String, Long>()
    private val positiveCache = java.util.concurrent.ConcurrentHashMap<String, Resolved>()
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
        val doh = runCatching {
            DnsOverHttps.Builder()
                .client(seed)
                .url(url)
                .includeIPv6(false)
                // bootstrap 不写死境外 IP（国内常不可达导致 DoH 自身解析失败），交给 seed 客户端用系统 DNS 解析 DoH 域名
                .build()
        }.getOrNull() ?: return Dns.SYSTEM
        // DoH 运行时解析失败时回退系统 DNS，兑现「始终回落」的承诺
        return object : Dns {
            override fun lookup(hostname: String): List<InetAddress> {
                val now = System.currentTimeMillis()
                val neg = negativeUntil[hostname]
                if (neg != null && now < neg) return Dns.SYSTEM.lookup(hostname)
                positiveCache[hostname]?.let { if (now - it.at < POSITIVE_TTL_MS) return it.addresses }
                return try {
                    val result = doh.lookup(hostname)
                    if (result.isEmpty()) throw java.net.UnknownHostException(hostname)
                    if (positiveCache.size >= MAX_CACHE_ENTRIES) {
                        positiveCache.clear()
                        negativeUntil.clear()
                    }
                    positiveCache[hostname] = Resolved(now, result)
                    negativeUntil.remove(hostname)
                    result
                } catch (e: Exception) {
                    if (negativeUntil.size >= MAX_CACHE_ENTRIES) negativeUntil.clear()
                    negativeUntil[hostname] = now + NEGATIVE_TTL_MS
                    Dns.SYSTEM.lookup(hostname)
                }
            }
        }
    }
}
