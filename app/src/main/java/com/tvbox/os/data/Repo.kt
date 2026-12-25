package com.tvbox.os.data

import androidx.compose.runtime.mutableStateOf
import com.tvbox.os.util.friendlyError
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicInteger
import com.tvbox.os.util.tr

object Repo {
    lateinit var net: Net
        private set

    private val _config = mutableStateOf<AppConfig?>(null)
    private val _error = mutableStateOf<String?>(null)

    val config: AppConfig? get() = _config.value
    val error: String? get() = _error.value

    fun init() {
        net = Net()
    }

    /**
     * 冷启动先把上次缓存同步读出来，首页可以立刻显示内容，不必等网络刷新。
     * 没有缓存（或缓存里既没站点也没直播源）时返回 false，界面按空配置直接进首页，由用户去设置里导入源。
     */
    fun primeFromCache(): Boolean {
        if (_config.value != null) return true
        val cache = Store.configCache
        if (cache.isBlank()) return false
        val cfg = runCatching { ConfigRepo.parse(JSONObject(cache)) }.getOrNull() ?: return false
        if (cfg.playableSites.isEmpty() && cfg.lives.isEmpty()) return false
        _config.value = cfg
        return true
    }

    suspend fun reload(): Boolean = reload(Store.configUrl)

    /**
     * 配置加载互斥 + 代次校验：
     * 启动 boot、每日自动刷新、设置保存、局域网推送可能同时触发 reload。
     * 同一时刻只允许一个请求写状态；新请求会把旧请求「作废」，旧请求即使后来返回也不得覆盖新配置。
     */
    private val reloadMutex = Mutex()
    private val reloadGeneration = AtomicInteger(0)

    private suspend fun reload(url: String): Boolean = withContext(Dispatchers.IO) {
        if (url.isBlank()) {
            _error.value = tr("还没有配置接口地址")
            return@withContext false
        }
        val gen = reloadGeneration.incrementAndGet()
        reloadMutex.withLock {
            // 排队期间已有更新的请求，直接放弃：本次调用没有真正应用任何配置，一律返回 false。
            // 不能返回「当前有配置就算成功」——否则 loadFromUrl 会误以为新地址加载成功并把它保存下来，
            // 实际生效的却是别的请求拉回来的旧地址配置
            if (gen != reloadGeneration.get()) return@withLock false
            _error.value = null
            // 整体兜底：大配置源（数百 KB + 上百站点）在慢网下解析也要时间，
            // 给到 45 秒，仍保留超时回落缓存，避免死链时无限转圈。
            val done = withTimeoutOrNull(45_000L) { loadAndApply(url, gen) }
            if (done == null) {
                if (gen != reloadGeneration.get()) return@withLock false
                val ok = useCache(tr("接口响应超时"), gen)
                if (!ok && gen == reloadGeneration.get()) _error.value = tr("接口响应超时，检查网络或换个地址")
                return@withLock ok
            }
            done
        }
    }

    private suspend fun loadAndApply(url: String, gen: Int): Boolean {
        return try {
            // 首屏最多等 12 秒，超时就回落到上次缓存
            val cfg = ConfigRepo.load(url, timeoutSec = 12)
            if (gen != reloadGeneration.get()) return false
            if (cfg.playableSites.isEmpty() && cfg.lives.isEmpty()) {
                val ok = useCache(tr("接口里没有可用的站点或直播源"), gen)
                if (!ok && gen == reloadGeneration.get()) _error.value = tr("接口里没有可用的站点或直播源")
                return _config.value != null
            }
            _config.value = cfg
            CmsApi.clearCache()
            Store.configCache = ConfigRepo.toJson(cfg)
            Store.configAt = System.currentTimeMillis()
            true
        } catch (e: Exception) {
            if (gen != reloadGeneration.get()) return false
            val reason = friendlyError(e, tr("配置加载失败"))
            val ok = useCache(reason, gen)
            if (!ok && gen == reloadGeneration.get()) _error.value = reason
            ok
        }
    }

    /** 拉取失败时用上次缓存顶上，并保留错误提示，避免直接空白 */
    private fun useCache(reason: String, gen: Int = reloadGeneration.get()): Boolean {
        if (gen != reloadGeneration.get()) return false
        val cache = Store.configCache
        if (cache.isBlank()) return false
        val cfg = runCatching { ConfigRepo.parse(JSONObject(cache)) }.getOrNull() ?: return false
        if (cfg.playableSites.isEmpty() && cfg.lives.isEmpty()) return false
        _config.value = cfg
        _error.value = tr("%s（已使用上次缓存）", reason)
        return true
    }

    /**
     * 新地址只有在真的拉到配置后才落盘。
     * 否则用户填错一次，原来的好地址就被覆盖了，下次启动还得先失败一次再走缓存。
     */
    suspend fun loadFromUrl(url: String): Boolean {
        val target = url.trim()
        if (target.isBlank()) {
            _error.value = tr("接口地址不能为空")
            return false
        }
        val ok = reload(target)
        if (ok && _error.value == null) Store.configUrl = target
        return ok
    }

    /** 从本地文本（粘贴的 JSON）导入，返回错误信息，null 表示成功；支持多仓 JSON */
    suspend fun loadFromText(text: String): String? = withContext(Dispatchers.IO) {
        reloadGeneration.incrementAndGet()
        reloadMutex.withLock {
            try {
                val cfg = ConfigRepo.loadFromText(text)
                if (cfg.playableSites.isEmpty() && cfg.lives.isEmpty()) return@withLock tr("配置里没有可用的站点或直播源")
                _config.value = cfg
                CmsApi.clearCache()
                Store.configCache = ConfigRepo.toJson(cfg)
                Store.configAt = System.currentTimeMillis()
                _error.value = null
                null
            } catch (e: Exception) {
                e.message ?: tr("解析失败")
            }
        }
    }

    /** 冷启动：有地址就拉，没地址就用上次缓存 */
    suspend fun boot(): Boolean = withContext(Dispatchers.IO) {
        if (Store.configUrl.isNotBlank()) {
            val ok = reload(Store.configUrl)
            if (ok) return@withContext true
        }
        val cache = Store.configCache
        if (cache.isNotBlank()) {
            val cfg = runCatching { ConfigRepo.parse(JSONObject(cache)) }.getOrNull()
            // 与 loadAndApply 保持一致：只有爬虫站的缓存不算可用，否则会进到全空的首页
            if (cfg != null && (cfg.playableSites.isNotEmpty() || cfg.lives.isNotEmpty())) {
                if (_config.value == null) _config.value = cfg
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
    /** 只看路径本身是否以媒体后缀结尾，避免把 m3u8.php?url=… 这类解析接口误判成直链 */
    private val directExtRegex = Regex("\\.(m3u8|mp4|flv|mkv|avi|ts|mov)$", RegexOption.IGNORE_CASE)

    /** 单个解析接口最多等 5 秒，解析接口常年失联，不能让它把播放拖住 */
    private const val PARSE_TIMEOUT_MS = 5000L

    /** 最多试 4 个解析接口，再多也是白等 */
    private const val MAX_PARSES = 4

    /** 地址其实是网页时抛这个，界面上直接给出人话 */
    class NotAStreamException(message: String) : RuntimeException(message)

    fun isDirect(url: String): Boolean {
        val path = url.substringBefore('?').substringBefore('#')
        if (directExtRegex.containsMatchIn(path)) return true
        // 少数直播源把 m3u8 直接当路径段（https://host/m3u8/123），没有后缀
        return path.trimEnd('/').substringAfterLast('/').equals("m3u8", ignoreCase = true)
    }

    suspend fun playable(raw: String): String = withContext(Dispatchers.IO) {
        if (raw.isBlank()) return@withContext raw
        if (isDirect(raw)) return@withContext raw
        val parses = Repo.config?.parses?.filter { it.usable }.orEmpty().take(MAX_PARSES)
        for (p in parses) {
            val tryUrl = Repo.net.buildUrl(p.url, mapOf("url" to raw))
            val body = withTimeoutOrNull(PARSE_TIMEOUT_MS) {
                runCatching { Repo.net.get(tryUrl, timeoutSec = 5) }.getOrNull()
            } ?: continue
            val real = runCatching {
                val json = JSONObject(body)
                json.optString("url").ifBlank { json.optString("data") }
            }.getOrNull()
            if (!real.isNullOrBlank() && real.startsWith("http")) return@withContext real
        }
        // 解析接口没结果，再确认一下这个地址是不是网页（分享页/详情页），是就明确告诉用户
        if (looksLikeHtml(raw)) {
            throw NotAStreamException(tr("这条线路是站点网页，需要站点自带的解析，本应用暂不支持；换一条线路或换个站点试试"))
        }
        raw
    }

    private fun looksLikeHtml(url: String): Boolean {
        val type = Repo.net.contentType(url) ?: return false
        return type.contains("text/html") || type.contains("application/xhtml")
    }
}
