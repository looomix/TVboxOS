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

    /**
     * 来源 IP 只取 TCP 连接的对端地址（remoteIpAddress），不信任 X-Forwarded-For：
     * 该请求头完全由客户端伪造，公网/VPN 连接只要带上 `X-Forwarded-For: 127.0.0.1`
     * 就能绕过下面的内网校验与失败限速。去掉 IPv6 zone id 与 IPv4 映射前缀，统一小写。
     */
    private fun clientIp(session: IHTTPSession): String {
        val raw = session.remoteIpAddress ?: return "unknown"
        return raw.substringBefore('%').removePrefix("::ffff:").trim().lowercase()
    }

    /** 是否内网/回环地址（192.168/10./172.16-31/127./169.254 + IPv6 ::1 / fe80 / fc / fd） */
    internal fun isPrivateAddress(ip: String): Boolean {
        if (ip == "unknown" || ip.isBlank()) return false
        if (ip == "::1" || ip == "0:0:0:0:0:0:0:1" || ip.startsWith("127.")) return true
        // IPv6 链路本地 / 唯一本地地址（局域网设备访问时可能是这类地址）
        if (ip.startsWith("fe80:") || ip.startsWith("fec0:") || ip.startsWith("fc") || ip.startsWith("fd")) return true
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
        // 参数长度设上限：伪造超长 URL/搜索词只会浪费内存，没有正常用途
        if ((session.parameters["t"]?.firstOrNull()?.length ?: 0) > 128) return badRequest()
        if (uri == "/ping") return newFixedLengthResponse(Response.Status.OK, "text/plain", "ok")
        if (expired()) return page("<p class='err'>${tr("会话已过期，请在电视上重新打开二维码。")}</p>", "", "")

        when (uri) {
            "/save" -> {
                if (!valid(session)) return forbidden()
                val url = session.parameters["url"]?.firstOrNull()?.trim().orEmpty()
                if (url.length > MAX_URL_CHARS) return badRequest()
                if (url.startsWith("https://") || url.startsWith("http://")) {
                    onSubmit?.invoke(url)
                    return page("<p class='ok'>${tr("已发送给电视，请回到电视查看。")}</p>", url, token)
                }
                return page("<p class='err'>${tr("地址要以 http(s) 开头。")}</p>", url, token)
            }
            "/cmd" -> {
                if (!valid(session)) return forbidden()
                val key = session.parameters["key"]?.firstOrNull().orEmpty()
                // 只放行遥控器页面会用到的按键，拒绝任意字符串进入命令总线
                if (key in REMOTE_KEYS) RemoteBus.send("key:$key")
                return newFixedLengthResponse(Response.Status.OK, "text/plain", "ok")
            }
            "/search" -> {
                if (!valid(session)) return forbidden()
                val kw = session.parameters["kw"]?.firstOrNull()?.trim()
                    ?.replace('\n', ' ')?.replace('\r', ' ')?.take(MAX_SEARCH_CHARS).orEmpty()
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

    private fun badRequest(): Response =
        newFixedLengthResponse(Response.Status.BAD_REQUEST, "text/plain", "bad request")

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
*{box-sizing:border-box;-webkit-tap-highlight-color:transparent}
html,body{margin:0}
body{background:#0b0d12;background-image:radial-gradient(900px 420px at 50% -8%,#1a2740 0,#0b0d12 60%);background-attachment:fixed;color:#edeff5;font-family:-apple-system,system-ui,"PingFang SC","Noto Sans CJK SC",sans-serif;padding:16px 16px 28px;max-width:480px;margin:0 auto;line-height:1.45}
header{display:flex;align-items:center;gap:12px;padding:14px;border-radius:16px;background:linear-gradient(135deg,#18233a,#11151f);border:1px solid #263149;margin-bottom:16px}
.logo{flex:none;width:40px;height:40px;border-radius:12px;background:linear-gradient(135deg,#2e7bff,#57c3a7);display:flex;align-items:center;justify-content:center;font-weight:800;font-size:15px;color:#fff;letter-spacing:.5px}
h1{font-size:18px;margin:0}h2{font-size:13px;margin:22px 0 8px;color:#9aa4b8;font-weight:600;letter-spacing:.3px}
p.sub{color:#9aa4b8;font-size:12px;margin:3px 0 0}
.card{background:#121722;border:1px solid #232c3d;border-radius:16px;padding:14px}
input{width:100%;background:#0e131c;border:1px solid #2a3548;color:#edeff5;border-radius:12px;padding:13px 14px;font-size:16px;outline:none}
input:focus{border-color:#2e7bff;box-shadow:0 0 0 3px rgba(46,123,255,.18)}
button{background:#1b2330;color:#edeff5;border:1px solid #2b3648;border-radius:12px;padding:12px;font-size:16px;font-weight:600;cursor:pointer;touch-action:manipulation;transition:transform .06s ease,background .12s ease}
button:active{background:#2e7bff;border-color:#2e7bff;transform:scale(.97)}
.primary{background:linear-gradient(135deg,#2e7bff,#4a8dff);border-color:transparent;width:100%;margin-top:12px;box-shadow:0 6px 16px rgba(46,123,255,.28)}
.pad{display:grid;grid-template-columns:repeat(3,1fr);gap:10px;background:#121722;border:1px solid #232c3d;border-radius:16px;padding:12px}
.pad button{min-height:54px;font-size:17px}
.pad .okKey{background:#2e7bff;border-color:#2e7bff;color:#fff}
.num{display:grid;grid-template-columns:repeat(5,1fr);gap:8px}
.num button{min-height:46px;padding:8px;font-size:16px}
.ok{color:#57c3a7;font-size:14px;margin-top:12px}.err{color:#ff6b6b;font-size:14px;margin-top:12px}
.tip{color:#6c778c;font-size:12px;line-height:1.65;margin-top:20px;text-align:center}
hr{border:0;border-top:1px solid #202736;margin:22px 0}
</style></head><body>
<header><div class="logo">TV</div><div><h1>${tr("TVbox OS 遥控")}</h1><p class="sub">${tr("手机与电视同一 WiFi。会话 5 分钟后自动失效。")}</p></div></header>
$extra
<h2>${tr("搜索片名（发到电视搜索框）")}</h2>
<form class="card" method="get" action="/search" onsubmit="return kw.value.trim().length>0">
<input type="hidden" name="t" value="$token">
<input name="kw" placeholder="${tr("输入片名，点发送")}" autocomplete="off">
<button class="primary" type="submit">${tr("发送到电视搜索")}</button>
</form>
<h2>${tr("遥控器")}</h2>
<div class="pad">
<button onclick="cmd('back')">${tr("返回")}</button><button onclick="cmd('up')">↑</button><button onclick="cmd('menu')">${tr("菜单")}</button>
<button onclick="cmd('left')">←</button><button class="okKey" onclick="cmd('ok')">OK</button><button onclick="cmd('right')">→</button>
<button onclick="cmd('prev')">${tr("上一个")}</button><button onclick="cmd('down')">↓</button><button onclick="cmd('next')">${tr("下一个")}</button>
</div>
<h2>${tr("数字选台 / 集数")}</h2>
<div class="num">$digits</div>
<hr>
<h2>${tr("推送接口地址")}</h2>
<form class="card" method="get" action="/save">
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
        private const val MAX_URL_CHARS = 2_048
        private const val MAX_SEARCH_CHARS = 64
        private val REMOTE_KEYS = setOf("back", "up", "down", "left", "right", "ok", "menu", "prev", "next") +
            (0..9).map { it.toString() }
    }
}
