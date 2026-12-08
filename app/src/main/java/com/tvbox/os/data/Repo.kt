package com.tvbox.os.data

import android.content.Context
import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

object Repo {
    lateinit var net: Net
        private set

    private val _config = mutableStateOf<AppConfig?>(null)
    private val _loading = mutableStateOf(false)
    private val _error = mutableStateOf<String?>(null)

    val config: AppConfig? get() = _config.value
    val loading: Boolean get() = _loading.value
    val error: String? get() = _error.value

    fun init(c: Context) {
        net = Net()
    }

    suspend fun reload(): Boolean = withContext(Dispatchers.IO) {
        val url = Store.configUrl
        if (url.isBlank()) {
            _error.value = "还没有配置接口地址"
            return@withContext false
        }
        _loading.value = true
        _error.value = null
        try {
            val cfg = ConfigRepo.load(url)
            if (cfg.playableSites.isEmpty() && cfg.lives.isEmpty()) {
                _error.value = "接口里没有可用的站点或直播源"
                _loading.value = false
                return@withContext false
            }
            _config.value = cfg
            Store.configCache = ConfigRepo.toJson(cfg)
            _loading.value = false
            true
        } catch (e: Exception) {
            _error.value = e.message ?: "配置加载失败"
            _loading.value = false
            false
        }
    }

    suspend fun loadFromUrl(url: String): Boolean {
        Store.configUrl = url
        return reload()
    }

    /** 从本地文本（粘贴的 JSON）导入，返回错误信息，null 表示成功 */
    fun loadFromText(text: String): String? {
        return try {
            val cfg = ConfigRepo.parseText(text)
            if (cfg.playableSites.isEmpty() && cfg.lives.isEmpty()) return "配置里没有站点"
            _config.value = cfg
            null
        } catch (e: Exception) {
            e.message ?: "解析失败"
        }
    }

    fun clear() {
        _config.value = null
    }

    /** 冷启动：有地址就拉，没地址就用上次缓存 */
    suspend fun boot(): Boolean = withContext(Dispatchers.IO) {
        if (Store.configUrl.isNotBlank()) {
            val ok = reload()
            if (ok) return@withContext true
        }
        val cache = Store.configCache
        if (cache.isNotBlank()) {
            val cfg = runCatching { ConfigRepo.parse(JSONObject(cache)) }.getOrNull()
            if (cfg != null && (cfg.sites.isNotEmpty() || cfg.lives.isNotEmpty())) {
                _config.value = cfg
                return@withContext true
            }
        }
        false
    }

    fun siteByKey(key: String): Site? = _config.value?.sites?.firstOrNull { it.key == key }
}

/**
 * 播放地址解析：先判直链，再依次尝试配置里的 JSON 解析接口。
 */
object Resolve {
    private val directRegex = Regex("\\.(m3u8|mp4|flv|mkv|avi|ts|mov)(\\?|$)|/m3u8", RegexOption.IGNORE_CASE)

    fun isDirect(url: String): Boolean = directRegex.containsMatchIn(url)

    suspend fun playable(raw: String): String = withContext(Dispatchers.IO) {
        if (raw.isBlank()) return@withContext raw
        if (isDirect(raw)) return@withContext raw
        val parses = Repo.config?.parses?.filter { it.usable }.orEmpty()
        for (p in parses) {
            val tryUrl = Repo.net.buildUrl(p.url, mapOf("url" to raw))
            val body = runCatching { Repo.net.get(tryUrl, timeoutSec = 12) }.getOrNull() ?: continue
            val real = runCatching {
                val json = JSONObject(body)
                json.optString("url").ifBlank { json.optString("data") }
            }.getOrNull()
            if (!real.isNullOrBlank() && real.startsWith("http")) return@withContext real
        }
        raw
    }
}
