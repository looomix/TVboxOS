package com.tvbox.os.data

import android.content.Context
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import com.tvbox.os.util.tr

/**
 * 离线下载管理器（#13）。
 *
 * - 剧集批量入队、限并发下载，支持断点续传（HTTP Range）。
 * - 暂停 / 继续 / 重试 / 删除，进度通过 StateFlow 暴露给 Compose。
 * - 任务列表持久化到 files/data/downloads.json；进程被杀后再启动，未完成的标记为暂停，可手动续传。
 * - 下载目录在 files/downloads，不写外部存储，无需运行时权限。
 *
 * 线程安全：下载协程（IO）与 UI 线程会同时读写任务表，所有对 [internal] 与持久化文件的访问
 * 统一走 [lock] 互斥，避免 ConcurrentModificationException 与进度/状态互相覆盖。
 */
object Downloads {
    const val QUEUED = 0
    const val DOWNLOADING = 1
    const val PAUSED = 2
    const val DONE = 3
    const val FAILED = 4

    data class Task(
        val id: String,
        val title: String,
        val epName: String,
        val rawUrl: String,
        val fileName: String,
        val status: Int = QUEUED,
        val bytes: Long = 0L,
        val total: Long = 0L,
        val error: String = ""
    ) {
        val localFile: File get() = dir.resolve(fileName)
        val exists: Boolean get() = localFile.exists() && localFile.length() > 0
    }

    private lateinit var dir: File
    private lateinit var indexFile: File
    @Volatile private var ready = false

    /** 保护 internal 及其持久化；注意持锁期间不做网络 IO */
    private val lock = Any()
    private val internal = mutableListOf<Task>()
    private val _tasks = MutableStateFlow<List<Task>>(emptyList())
    val tasks: StateFlow<List<Task>> = _tasks

    private val running = ConcurrentHashMap<String, Job>()
    /** 延迟落盘的写任务，连续操作只写最后一次 */
    private var persistJob: Job? = null
    @Volatile private var persistVersion = 0
    private val maxConcurrent = 2
    /** HLS 总大小事先未知，启动前至少要求这么多剩余空间，避免下到一半把存储写满 */
    private const val HLS_MIN_FREE_BYTES = 64L * 1024 * 1024
    /** HTTP 下载除文件本身外额外预留的缓冲空间 */
    private const val MIN_FREE_RESERVE_BYTES = 16L * 1024 * 1024
    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, _ -> }
    )
    /** 复用 Repo.net 的连接池与 DNS（DoH），避免「能播不能下」 */
    private val client by lazy {
        Repo.net.client.newBuilder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    fun init(context: Context) {
        if (ready) return
        dir = File(context.filesDir, "downloads").apply { mkdirs() }
        indexFile = File(context.filesDir, "data/downloads.json").apply { parentFile?.mkdirs() }
        load()
        ready = true
    }

    fun localFile(task: Task): File = dir.resolve(task.fileName)

    /** 已下载完成占用的字节数 */
    fun downloadedBytes(): Long = synchronized(lock) {
        internal.filter { it.status == DONE }.sumOf { runCatching { it.localFile.length() }.getOrDefault(0) }
    }

    fun enqueue(items: List<Task>) {
        ensureReady()
        var added = false
        synchronized(lock) {
            for (t in items) {
                if (t.rawUrl.isBlank()) continue
                // 同一 id 或同一个本地文件不重复入队
                if (internal.any { it.id == t.id || it.fileName == t.fileName }) continue
                internal.add(0, t.copy(status = QUEUED, bytes = existingBytes(t.fileName)))
                added = true
            }
            if (added) { emitLocked(); persistLocked() }
        }
        if (added) schedule()
    }

    fun pause(id: String) {
        ensureReady()
        running[id]?.cancel()
        running.remove(id)
        synchronized(lock) {
            updateLocked(id) { it.copy(status = PAUSED) }
            persistLocked()
        }
        schedule()
    }

    fun resume(id: String) {
        ensureReady()
        synchronized(lock) {
            updateLocked(id) { it.copy(status = QUEUED, error = "") }
            persistLocked()
        }
        schedule()
    }

    /** 重试：清空进度与本地残片 */
    fun retry(id: String) {
        ensureReady()
        // 先取消可能仍在运行的旧任务，避免对同一文件并发写
        running[id]?.cancel()
        running.remove(id)
        val victim = synchronized(lock) {
            val t = internal.firstOrNull { it.id == id } ?: return
            updateLocked(id) { it.copy(status = QUEUED, bytes = 0, total = 0, error = "") }
            persistLocked()
            t
        }
        // 先删残片再调度，避免新任务把旧残片当断点续传；删除放 IO 不卡 UI
        scope.launch {
            runCatching { localFile(victim).delete() }
            schedule()
        }
    }

    fun remove(id: String) {
        ensureReady()
        running[id]?.cancel()
        running.remove(id)
        val victim = synchronized(lock) {
            val t = internal.firstOrNull { it.id == id }
            internal.removeAll { it.id == id }
            emitLocked(); persistLocked()
            t
        }
        // 删除文件放在 IO，避免用户连点「删除」时卡主线程
        if (victim != null) deleteLater(localFile(victim))
        schedule()
    }

    fun clearDone() {
        ensureReady()
        val done = synchronized(lock) {
            val list = internal.filter { it.status == DONE }
            internal.removeAll { it.status == DONE }
            emitLocked(); persistLocked()
            list
        }
        done.forEach { deleteLater(localFile(it)) }
    }

    /** 当前仓库里是否已有这条任务 */
    fun contains(id: String): Boolean = synchronized(lock) {
        ready && internal.any { it.id == id && it.status != FAILED }
    }

    private fun ensureReady() {
        check(ready) { tr("Downloads 未在 App.onCreate 初始化") }
    }

    private fun existingBytes(fileName: String): Long =
        runCatching { dir.resolve(fileName).length() }.getOrDefault(0L)

    /** 统一失败出口：置 FAILED、记录人话原因，并清掉已写下的残片，避免占空间又骗人 */
    private fun markFailed(id: String, reason: String) {
        android.util.Log.w("Downloads", "failed id=$id reason=$reason")
        synchronized(lock) {
            val t = internal.firstOrNull { it.id == id } ?: return
            // 任务已被 pause/remove/retry 改过状态（旧任务取消后的滞后回调）：不能再覆盖成失败
            if (t.status != DOWNLOADING) return
            runCatching { localFile(t).delete() }
            updateLocked(id) { it.copy(status = FAILED, bytes = 0, total = 0, error = reason.take(80)) }
            persistLocked()
        }
    }

    /**
     * 校验下回来的文件到底是不是媒体。
     * 源站的错误页 / 网页 / JSON 都会以 HTTP 200 返回，不校验就会标成「已完成」，
     * 用户点播放才发现根本放不出来——这是必须拦住的假成功。
     * @return 不可用的原因；null 表示看起来是正常媒体
     */
    internal fun mediaRejectReason(file: File, contentType: String?): String? {
        val len = runCatching { file.length() }.getOrDefault(0L)
        if (len <= 0L) return tr("下到的文件是空的")
        val ct = contentType.orEmpty().lowercase()
        if (ct.contains("text/html") || ct.contains("application/xhtml") ||
            ct.contains("application/json") || ct.contains("text/plain")
        ) return tr("源返回的是网页/文本，不是视频（这条线路可能在站点内解析）")
        val head = ByteArray(512)
        val n = runCatching { file.inputStream().use { it.read(head) } }.getOrDefault(-1)
        if (n > 0) {
            val text = String(head, 0, n, Charsets.UTF_8).trimStart('\uFEFF', ' ', '\r', '\n', '\t')
            if (text.startsWith("<") || text.startsWith("{") || text.startsWith("#EXTM3U"))
                return tr("源返回的是网页或播放列表，不是视频（这条线路可能在站点内解析）")
        }
        if (len < 1024L) return tr("下到的文件只有 %s 字节，不是有效视频", len)
        return null
    }

    /** 调用方必须已持有 [lock] */
    private fun updateLocked(id: String, transform: (Task) -> Task) {
        val idx = internal.indexOfFirst { it.id == id }
        if (idx >= 0) { internal[idx] = transform(internal[idx]); emitLocked() }
    }

    /** 调用方必须已持有 [lock] */
    private fun emitLocked() {
        _tasks.value = internal.toList()
    }

    /** 启动尽可能多的排队任务，最多 maxConcurrent 个同时跑 */
    private fun schedule() {
        val active = running.values.count { it.isActive }
        if (active >= maxConcurrent) return
        val queued = synchronized(lock) {
            internal.filter { it.status == QUEUED && !running.containsKey(it.id) }
        }
        for (t in queued) {
            if (running.values.count { it.isActive } >= maxConcurrent) break
            // 用 CompletableDeferred 握手，把 job 引用安全交给 run，
            // 避免「launch 已调度但 running[id] 尚未赋值」时 finally 误判。
            val handoff = CompletableDeferred<kotlinx.coroutines.Job>()
            val job = scope.launch { run(t.id, handoff.await()) }
            running[t.id] = job
            handoff.complete(job)
        }
    }

    /**
     * 跑单个任务。所有出口（成功/失败/提前返回）都必须回到这里统一收尾，
     * 否则任务不会被移出 running、也不会补位调度，整条队列会卡在 maxConcurrent 上不动。
     */
    private suspend fun run(id: String, me: kotlinx.coroutines.Job) = withContext(Dispatchers.IO) {
        try {
            runInner(id)
        } finally {
            // pause/remove/retry 会先 cancel 并移除旧 Job、再让 resume 注册新 Job；
            // 这里只移除仍指向自己的引用，避免旧任务收尾时误删新 Job。
            running.remove(id, me)
            schedule()
        }
    }

    private suspend fun runInner(id: String) {
        // 在锁内取快照并立刻标记下载中，避免同一任务被重复调度
        val snapshot = synchronized(lock) {
            val t = internal.firstOrNull { it.id == id } ?: return@synchronized null
            updateLocked(id) { it.copy(status = DOWNLOADING, error = "") }
            persistLocked()
            t
        } ?: return

        val real: String = try {
            // 解析线路（网页/分享链 -> 真直链），失败则用原地址再试
            Resolve.playable(snapshot.rawUrl)
        } catch (e: Resolve.NotAStreamException) {
            // 这条线路本身就是网页：再下下去只会得到一份 HTML，绝不能当「已完成」
            markFailed(id, e.message ?: tr("这条线路是站点网页，无法离线缓存"))
            return
        } catch (_: Throwable) {
            snapshot.rawUrl
        }
        if (real.isBlank()) {
            markFailed(id, tr("没有可用的下载地址"))
            return
        }

        val file = localFile(snapshot)

        // HLS(m3u8) 不能当普通文件下载——那样只会拿到几十 KB 的播放列表文本。
        // 走专用下载器：解析分片、AES 解密、合并成可播放文件。
        try {
            if (HlsDownloader.looksLikeHls(client, real, Store.userAgent)) {
                val free = runCatching { dir.usableSpace }.getOrDefault(0L)
                if (free in 1 until HLS_MIN_FREE_BYTES) {
                    markFailed(id, tr("存储空间不足，无法下载"))
                    return
                }
                android.util.Log.i("Downloads", "HLS start id=${snapshot.id} url=$real")
                HlsDownloader.download(client, real, file, Store.userAgent) { done, total ->
                    synchronized(lock) {
                        updateLocked(id) { it.copy(bytes = done, total = total) }
                    }
                }
                val size = runCatching { file.length() }.getOrDefault(0L)
                val reject = mediaRejectReason(file, null)
                if (reject != null) {
                    markFailed(id, reject)
                    return
                }
                android.util.Log.i("Downloads", "HLS done id=${snapshot.id} size=$size bytes file=${file.name}")
                synchronized(lock) {
                    updateLocked(id) { it.copy(status = DONE, bytes = size, total = size, error = "") }
                    persistLocked()
                }
                return
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            android.util.Log.i("Downloads", "HLS paused id=${snapshot.id}")
            synchronized(lock) {
                // 与 HTTP 分支一致：只有仍在下载中的任务才转 PAUSED；
                // 已被 retry/resume/remove 改过状态的不覆盖，否则旧任务收尾会把新状态冲掉
                updateLocked(id) {
                    if (it.status == DOWNLOADING)
                        it.copy(status = PAUSED, bytes = runCatching { file.length() }.getOrDefault(0L))
                    else it
                }
                persistLocked()
            }
            return
        } catch (e: Throwable) {
            markFailed(id, e.message?.take(60) ?: tr("HLS 下载失败"))
            return
        }

        var done = runCatching { file.length() }.getOrDefault(0L)
        var total = done
        try {
            val reqBuilder = Request.Builder().url(real).header("User-Agent", Store.userAgent)
            if (done > 0) reqBuilder.header("Range", "bytes=$done-")
            val response = client.newCall(reqBuilder.build()).execute()
            response.use { resp ->
                if (!resp.isSuccessful && resp.code != 206) {
                    throw java.io.IOException("HTTP ${resp.code}")
                }
                val body = resp.body ?: throw java.io.IOException(tr("空响应"))
                val append = resp.code == 206 && done > 0
                if (!append) { done = 0; runCatching { file.delete() } }
                val contentLen = body.contentLength()
                total = if (append && contentLen > 0) done + contentLen else contentLen.coerceAtLeast(0)
                // 写入前检查剩余空间：空间不足立即失败，避免写到一半把手机存储塞满
                if (contentLen > 0) {
                    val need = contentLen - if (append) done else 0L
                    val free = runCatching { dir.usableSpace }.getOrDefault(0L)
                    if (need > 0 && free in 1 until (need + MIN_FREE_RESERVE_BYTES)) {
                        throw java.io.IOException(tr("存储空间不足，无法下载"))
                    }
                }

                val out = FileOutputStream(file, append)
                out.use { fos ->
                    val input = body.byteStream()
                    val buf = ByteArray(64 * 1024)
                    var n: Int
                    var lastEmit = 0L
                    while (input.read(buf).also { n = it } != -1) {
                        if (!kotlinx.coroutines.currentCoroutineContext().isActive) throw kotlinx.coroutines.CancellationException("paused")
                        fos.write(buf, 0, n)
                        done += n
                        val now = System.currentTimeMillis()
                        if (now - lastEmit > 250) {
                            synchronized(lock) {
                                updateLocked(id) { it.copy(bytes = done, total = total) }
                            }
                            lastEmit = now
                        }
                    }
                    fos.flush()
                }
                if (total <= 0) total = done
                // 校验内容：源站错误页/网页同样会以 200 返回，不能当成功
                val reject = mediaRejectReason(file, resp.header("Content-Type"))
                if (reject != null) {
                    markFailed(id, reject)
                    return
                }
                // 有些 CDN 忽略 Range 从 0 回传，done 已按实际写入累计，直接用它
                synchronized(lock) {
                    updateLocked(id) { it.copy(status = DONE, bytes = done, total = if (total >= done) total else done, error = "") }
                    persistLocked()
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            synchronized(lock) {
                // 只有仍在下载中的任务才因取消转 PAUSED；若已被用户 resume/remove 改过状态则不覆盖
                updateLocked(id) {
                    if (it.status == DOWNLOADING)
                        it.copy(status = PAUSED, bytes = runCatching { file.length() }.getOrDefault(0L), total = total)
                    else it
                }
                persistLocked()
            }
        } catch (e: Throwable) {
            synchronized(lock) {
                updateLocked(id) {
                    // 已被 pause/retry/remove 改过状态的旧任务不覆盖（同 CancellationException 分支）
                    if (it.status != DOWNLOADING) return@updateLocked it
                    val msg = e.message.orEmpty()
                    val reason = if (msg.contains("ENOSPC", true) || msg.contains("No space left", true))
                        tr("存储空间不足，无法下载") else (e.message?.take(60) ?: tr("下载失败"))
                    it.copy(
                        status = FAILED,
                        bytes = runCatching { file.length() }.getOrDefault(0L),
                        total = total,
                        error = reason
                    )
                }
                persistLocked()
            }
        }
    }

    // ---------- 持久化（调用方需持有 lock，除 load 在 init 单线程调用） ----------
    private fun load() {
        val text = runCatching { indexFile.readText() }.getOrNull() ?: return
        runCatching {
            val arr = JSONArray(text)
            internal.clear()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                var status = o.optInt("status", PAUSED)
                // 进程重启后不可能还在下载，一律回到暂停，用户可续传
                if (status == DOWNLOADING || status == QUEUED) status = PAUSED
                var task = Task(
                    id = o.optString("id"),
                    title = o.optString("title"),
                    epName = o.optString("epName"),
                    rawUrl = o.optString("rawUrl"),
                    fileName = o.optString("fileName"),
                    status = status,
                    bytes = o.optLong("bytes"),
                    total = o.optLong("total"),
                    error = o.optString("error")
                )
                if (task.fileName.isBlank() || task.id.isBlank()) continue
                val len = runCatching { localFile(task).length() }.getOrDefault(0L)
                // 重启后核对磁盘：已完成文件被清理/写坏就标失败让用户重试，未完成但残片丢失则清零续传
                if (task.status == DONE) {
                    val expected = if (task.total > 0) task.total else task.bytes
                    if (len <= 0 || (expected > 0 && len != expected)) {
                        task = task.copy(status = FAILED, bytes = len, error = tr("文件校验失败，已损坏或被清理，请重试"))
                    } else {
                        task = task.copy(bytes = len, total = len)
                    }
                } else if (len <= 0 && task.bytes > 0) {
                    task = task.copy(bytes = 0)
                }
                internal += task
            }
            emitLocked()
        }
    }

    /** 调用方必须已持有 [lock]：只安排一次延迟落盘，真正写文件在 IO 线程做，避免卡 UI */
    private fun persistLocked() {
        if (!ready) return
        val version = ++persistVersion
        persistJob?.cancel()
        persistJob = scope.launch {
            delay(150)
            val text = synchronized(lock) {
                // 期间又有新改动，让更新的那次去写，避免旧快照把新状态覆盖回去
                if (version != persistVersion) null else buildIndexJsonLocked()
            } ?: return@launch
            writeIndexFile(text)
        }
    }

    private fun buildIndexJsonLocked(): String {
        val arr = JSONArray()
        internal.forEach {
            arr.put(JSONObject().apply {
                put("id", it.id); put("title", it.title); put("epName", it.epName)
                put("rawUrl", it.rawUrl); put("fileName", it.fileName)
                put("status", it.status); put("bytes", it.bytes); put("total", it.total)
                put("error", it.error)
            })
        }
        return arr.toString()
    }

    private fun writeIndexFile(text: String) {
        runCatching {
            val tmp = File(indexFile.parentFile, "downloads.json.tmp")
            tmp.writeText(text)
            if (!com.tvbox.os.util.AtomicFiles.replace(tmp, indexFile)) tmp.delete()
        }
    }

    /** 文件删除放到 IO 线程，避免在主线程上做磁盘操作 */
    private fun deleteLater(file: File) {
        scope.launch { runCatching { file.delete() } }
    }

    /** 生成安全文件名：片名 + 集名 + 地址哈希，避免重名和非法字符 */
    fun taskId(siteKey: String, vodId: String, lineIndex: Int, epName: String): String =
        "$siteKey|$vodId|$lineIndex|$epName"

    fun fileNameFor(title: String, epName: String, rawUrl: String): String {
        val safe = { s: String -> s.replace(Regex("[\\\\/:*?\"<>|\\r\\n]"), "_").take(60) }
        // SHA-256 截取 16 位十六进制，避免 String.hashCode() 32 位碰撞导致不同剧集互相覆盖
        val digest = java.security.MessageDigest.getInstance("SHA-256")
            .digest((title + epName + rawUrl).toByteArray(Charsets.UTF_8))
        val hash = digest.joinToString("") { "%02x".format(it) }.take(16)
        return "${safe(title)}_${safe(epName)}_$hash.mp4"
    }
}
