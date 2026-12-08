package com.tvbox.os.util

import android.net.Uri
import fi.iki.elonen.NanoHTTPD

/**
 * 局域网配置页：电视上开启后显示二维码，手机扫码打开网页填接口地址，电视端立刻生效。
 * 只监听本机、仅用于局域网，不对外提供服务。
 */
class LanConfigServer(port: Int = 8899) : NanoHTTPD(port) {

    var onSubmit: ((String) -> Unit)? = null
    var current: () -> String = { "" }

    override fun serve(session: IHTTPSession): Response {
        val uri = session.uri ?: "/"
        val params: Map<String, List<String>> = session.parameters
        if (uri == "/save") {
            val url = params["url"]?.firstOrNull()?.trim().orEmpty()
            if (url.startsWith("http")) {
                onSubmit?.invoke(url)
                return page("<p class='ok'>已发送给电视，请回到电视查看。</p>", "")
            }
            return page("<p class='err'>地址要以 http 开头。</p>", url)
        }
        if (uri == "/ping") {
            return newFixedLengthResponse(Response.Status.OK, "text/plain", "ok")
        }
        return page("", current())
    }

    private fun page(extra: String, value: String): Response {
        val html = """
<!doctype html><html lang="zh"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>TVbox OS 配置</title>
<style>
body{margin:0;background:#0b0d12;color:#edeff5;font-family:-apple-system,system-ui,sans-serif;padding:24px}
h1{font-size:20px;margin:0 0 6px}p.sub{color:#9aa4b8;font-size:13px;margin:0 0 22px}
input{width:100%;box-sizing:border-box;background:#141822;border:1px solid #262e3e;color:#edeff5;
border-radius:10px;padding:14px;font-size:15px}
button{margin-top:14px;width:100%;background:#2e7bff;color:#fff;border:0;border-radius:10px;padding:14px;font-size:16px}
.ok{color:#57c3a7;font-size:14px;margin-top:14px}.err{color:#ff6b6b;font-size:14px;margin-top:14px}
.tip{color:#6c778c;font-size:12px;line-height:1.6;margin-top:26px}
</style></head><body>
<h1>TVbox OS 接口配置</h1><p class="sub">把 TVBox 单仓 / 多仓接口地址填进来，点一下就能推到电视。</p>
<form method="get" action="/save">
<input name="url" placeholder="https://example.com/tvbox.json" value="${escape(value)}">
<button type="submit">推送到电视</button>
</form>$extra
<p class="tip">提示：只能填 JSON 接口地址，不是 m3u 直播源。<br>直播源请在电视的“设置 - 直播源”里单独添加。</p>
</body></html>
""".trimIndent()
        return newFixedLengthResponse(Response.Status.OK, "text/html; charset=utf-8", html)
    }

    private fun escape(s: String): String = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
}
