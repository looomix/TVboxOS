package com.tvbox.os.util

import fi.iki.elonen.NanoHTTPD
import java.util.UUID

/**
 * 局域网遥控 + 配置页：电视上开启后显示二维码，手机扫码后既可推送接口地址，
 * 也可当遥控器（方向/确认/返回/数字选台）和搜索输入法。
 * 只监听传入的局域网地址（默认 0.0.0.0 由调用方决定），
 * 并在请求入口拒绝非内网/回环来源，避免移动数据或 VPN 侧被访问。
 */
class LanConfigServer(private val port: Int = 8899, host: String? = null) :
    NanoHTTPD(host?.takeIf { it.isNotBlank() } ?: "0.0.0.0", port) {

    var onSubmit: ((String) -> Unit)? = null
    var current: () -> String = { "" }

    /** 一次性会话 token：从 12 位提升到 24 位，显著提高暴力猜测成本 */
    val token: String = UUID.randomUUID().toString().replace("-", "") +
        UUID.randomUUID().toString().replace("-", "").take(8)
    private val startedAt = System.currentTimeMillis()

    /** 失败计数：连续 token 校验失败达到阈值后临时封禁该来源，防暴力枚举 */
    private val failCounts = java.util.concurrent.ConcurrentHashMap<String, Int>()
    private val blockedUntil = java.util.concurrent.ConcurrentHashMap<String, Long>()

    /** 二维码应指向的地址（带 token）；端口用实际监听端口 */
    fun urlFor(ip: String, actualPort: Int): String = "http://$ip:$actualPort/?t=$token"

    private fun expired(): Boolean = System.currentTimeMillis() - startedAt > SESSION_MS

    /** 来源 IP（取 X-Forwarded-For 首段或远程地址），仅用于失败限速 */
    private fun clientIp(session: IHTTPSession): String =
        session.headers["x-forwarded-for"]?.split(",")?.firstOrNull()?.trim()
            ?: session.remoteIpAddress ?: "unknown"

    /** 是否内网/回环地址（192.168/10./172.16-31/127./::1） */
    private fun isPrivateAddress(ip: String): Boolean {
        if (ip == "unknown") return false
        if (ip == "::1" || ip.startsWith("127.")) return true
        // IPv4 映射的 IPv6，如 ::ffff:192.168.1.2
        val v4 = ip.removePrefix("::ffff:")
        val parts = v4.split(".")
        if (parts.size != 4) return false
        val a = parts[0].toIntOrNull() ?: return false
        val b = parts[1].toIntOrNull() ?: return false
        return when {
            a == 10 -> true
            a == 192 && b == 168 -> true
            a == 172 && b in 16..31 -> true
            a == 169 && b == 254 -> true
            else -> false
        }
    }

    private fun rateLimited(ip: String): Boolean {
        val until = blockedUntil[ip] ?: 0L
        if (until > System.currentTimeMillis()) return true
        if (until > 0L && until <= System.currentTimeMillis()) {
            // 封禁结束，清零重新计数
            blockedUntil.remove(ip)
            failCounts.remove(ip)
        }
        return false
    }

    private fun noteFailure(ip: String) {
        val n = (failCounts[ip] ?: 0) + 1
        failCounts[ip] = n
        // 10 次失败后封禁 60 秒
        if (n >= 10) blockedUntil[ip] = System.currentTimeMillis() + 60_000L
    }

    private fun valid(session: IHTTPSession): Boolean {
        if (expired()) return false
        val ip = clientIp(session)
        if (rateLimited(ip)) return false
        val ok = session.parameters["t"]?.firstOrNull() == token
        if (!ok) noteFailure(ip) else failCounts.remove(ip)
        return ok
    }

    override fun serve(session: IHTTPSession): Response {
        val uri = session.uri ?: "/"
        // 只允许内网 / 回环来源，避免服务跑在移动数据或 VPN 网卡上被外部访问
        if (!isPrivateAddress(clientIp(session))) {
            return newFixedLengthResponse(Response.Status.FORBIDDEN, "text/plain", "lan only")
        }
        if (uri == "/ping") return newFixedLengthResponse(Response.Status.OK, "text/plain", "ok")
        if (expired()) return page("<p class='err'>${tr("会话已过期，请在电视上重新打开二维码。")}</p>", "", "")

        when (uri) {
            "/save" -> {
                if (!valid(session)) return forbidden()
                val url = session.parameters["url"]?.firstOrNull()?.trim().orEmpty()
                if (url.startsWith("https://") || url.startsWith("http://")) {
                    onSubmit?.invoke(url)
                    return page("<p class='ok'>${tr("已发送给电视，请回到电视查看。")}</p>", url, token)
                }
                return page("<p class='err'>${tr("地址要以 http(s) 开头。")}</p>", url, token)
            }
            "/cmd" -> {
                if (!valid(session)) return forbidden()
                val key = session.parameters["key"]?.firstOrNull().orEmpty()
                if (key.isNotBlank()) RemoteBus.send("key:$key")
                return newFixedLengthResponse(Response.Status.OK, "text/plain", "ok")
            }
            "/search" -> {
                if (!valid(session)) return forbidden()
                val kw = session.parameters["kw"]?.firstOrNull()?.trim().orEmpty()
                if (kw.isNotBlank()) RemoteBus.send("search:$kw")
                return page(
                    if (kw.isBlank()) "<p class='err'>${tr("先输入片名。")}</p>"
                    else "<p class='ok'>${tr("已发送「%s」到电视。", escape(kw))}</p>",
                    "", token
                )
            }
            else -> return page("", current(), token)
        }
    }

    private fun forbidden(): Response =
        newFixedLengthResponse(Response.Status.FORBIDDEN, "text/plain", "invalid session")

    private fun page(extra: String, value: String, token: String): Response {
        val t = if (token.isBlank()) "" else "&t=$token"
        val digits = (1..9).joinToString("") { "<button onclick=\"cmd('$it')\">$it</button>" } +
            "<button onclick=\"cmd('0')\">0</button>"
        val langTag = L10n.locale().toLanguageTag().ifBlank { "zh-CN" }
        val html = """
<!doctype html><html lang="$langTag"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1">
<title>${tr("TVbox OS 遥控")}</title>
<style>
*{box-sizing:border-box}body{margin:0;background:#0b0d12;color:#edeff5;font-family:-apple-system,system-ui,sans-serif;padding:20px;max-width:520px;margin:0 auto}
h1{font-size:20px;margin:0 0 4px}h2{font-size:14px;margin:24px 0 8px;color:#9aa4b8;font-weight:600}
p.sub{color:#9aa4b8;font-size:13px;margin:0 0 18px}
input{width:100%;background:#141822;border:1px solid #262e3e;color:#edeff5;border-radius:10px;padding:13px;font-size:15px}
button{background:#1b2330;color:#edeff5;border:1px solid #2b3648;border-radius:10px;padding:12px;font-size:15px;cursor:pointer}
button:active{background:#2e7bff}
.primary{background:#2e7bff;border-color:#2e7bff;width:100%;margin-top:12px}
.pad{display:grid;grid-template-columns:repeat(3,1fr);gap:8px;margin-top:8px}
.pad button{min-height:52px;font-size:18px}
.num{display:grid;grid-template-columns:repeat(3,1fr);gap:8px}
.num button{min-height:44px;font-size:15px}
.ok{color:#57c3a7;font-size:14px;margin-top:14px}.err{color:#ff6b6b;font-size:14px;margin-top:14px}
.tip{color:#6c778c;font-size:12px;line-height:1.6;margin-top:22px}
hr{border:0;border-top:1px solid #202736;margin:22px 0}
</style></head><body>
<h1>${tr("TVbox OS 遥控")}</h1><p class="sub">${tr("手机与电视同一 WiFi。会话 5 分钟后自动失效。")}</p>
$extra
<h2>${tr("搜索片名（发到电视搜索框）")}</h2>
<form method="get" action="/search" onsubmit="return kw.value.trim().length>0">
<input type="hidden" name="t" value="$token">
<input name="kw" placeholder="${tr("输入片名，点发送")}" autocomplete="off">
<button class="primary" type="submit">${tr("发送到电视搜索")}</button>
</form>
<h2>${tr("遥控器")}</h2>
<div class="pad">
<button onclick="cmd('back')">${tr("返回")}</button><button onclick="cmd('up')">↑</button><button onclick="cmd('menu')">${tr("菜单")}</button>
<button onclick="cmd('left')">←</button><button onclick="cmd('ok')">OK</button><button onclick="cmd('right')">→</button>
<button onclick="cmd('prev')">${tr("上一个")}</button><button onclick="cmd('down')">↓</button><button onclick="cmd('next')">${tr("下一个")}</button>
</div>
<h2>${tr("数字选台 / 集数")}</h2>
<div class="num">$digits</div>
<hr>
<h2>${tr("推送接口地址")}</h2>
<form method="get" action="/save">
<input type="hidden" name="t" value="$token">
<input name="url" placeholder="https://example.com/tvbox.json" value="${escape(value)}">
<button class="primary" type="submit">${tr("推送到电视")}</button>
</form>
<p class="tip">${tr("遥控器在播放器/搜索页生效；接口地址在任何页面都可推送。")}</p>
<script>
function cmd(k){fetch('/cmd?key='+encodeURIComponent(k)+'$t').catch(function(){})}
</script>
</body></html>
""".trimIndent()
        return newFixedLengthResponse(Response.Status.OK, "text/html; charset=utf-8", html)
    }

    private fun escape(s: String): String = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&#39;")

    companion object {
        private const val SESSION_MS = 5 * 60 * 1000L

        /** 8899 空闲就用 8899（和文档一致），被占用则让系统分配，避免启动直接失败 */
        fun freePort(preferred: Int = 8899): Int = runCatching {
            java.net.ServerSocket().use { socket ->
                socket.reuseAddress = true
                socket.bind(java.net.InetSocketAddress(preferred))
            }
            preferred
        }.getOrDefault(0)
    }
}
