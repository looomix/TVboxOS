package com.tvbox.os.util

import android.app.Activity
import android.content.Context
import android.content.Intent
import com.tvbox.os.data.Store
import com.tvbox.os.ui.screens.MpvPlayerActivity
import com.tvbox.os.ui.screens.PlayerActivity

/**
 * 统一播放入口：按用户选择的内核启动对应 Activity。
 * mpv 仅在 API 26+ 且原生库可用时启用，其余情况透明回落 ExoPlayer。
 */
object PlayerLaunch {

    private fun playerClass(): Class<out Activity> =
        if (Store.effectiveKernel == 1 && Store.mpvAvailable) MpvPlayerActivity::class.java
        else PlayerActivity::class.java

    fun vod(ctx: Context, siteKey: String, vodId: String, lineIndex: Int, epIndex: Int) {
        ctx.startActivity(Intent(ctx, playerClass()).apply {
            putExtra("mode", "vod")
            putExtra("siteKey", siteKey)
            putExtra("vodId", vodId)
            putExtra("lineIndex", lineIndex)
            putExtra("epIndex", epIndex)
        })
    }

    fun live(
        ctx: Context,
        sourceUrl: String,
        channelUrl: String,
        title: String,
        channelUa: String = "",
        channelReferer: String = ""
    ) {
        ctx.startActivity(Intent(ctx, playerClass()).apply {
            putExtra("mode", "live")
            putExtra("sourceUrl", sourceUrl)
            putExtra("channelUrl", channelUrl)
            putExtra("title", title)
            // 部分直播源要求频道级 UA / Referer，两套内核都从 intent 里取
            putExtra("channelUa", channelUa)
            putExtra("channelReferer", channelReferer)
        })
    }

    /** 播放已下载到本地的视频文件（#13），本地文件统一走 ExoPlayer 更稳 */
    fun local(ctx: Context, path: String, title: String) {
        ctx.startActivity(Intent(ctx, PlayerActivity::class.java).apply {
            putExtra("mode", "local")
            putExtra("localPath", path)
            putExtra("title", title)
        })
    }

    /** 多画面：最多 4 路直播同屏（#20） */
    fun multiview(ctx: Context, channelsJson: String, sourceName: String) {
        ctx.startActivity(Intent(ctx, com.tvbox.os.ui.screens.MultiViewActivity::class.java).apply {
            putExtra("channels", channelsJson)
            putExtra("sourceName", sourceName)
        })
    }
}
