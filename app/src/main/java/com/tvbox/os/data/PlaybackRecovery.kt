package com.tvbox.os.data

import androidx.media3.common.PlaybackException
import com.tvbox.os.util.tr

/**
 * 播放失败的分层策略（纯逻辑，方便 JVM 单测）。
 *
 * 目标：网络类错误先同源重试（从当前位置续拉），解码类先换内核/软解，
 * 源本身坏了才换线路，DRM/输出类不重试直接给明确提示。
 */
object PlaybackRecovery {

    enum class Kind { LOCAL, NETWORK, PARSING, DECODER, OUTPUT, DRM, UNKNOWN }

    enum class Action { RETRY_SAME, SWITCH_KERNEL, SWITCH_SOURCE, FATAL }

    fun kindOf(errorCode: Int): Kind = when (errorCode) {
        PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
        PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
        PlaybackException.ERROR_CODE_IO_NO_PERMISSION,
        PlaybackException.ERROR_CODE_IO_CLEARTEXT_NOT_PERMITTED,
        PlaybackException.ERROR_CODE_IO_INVALID_HTTP_CONTENT_TYPE -> Kind.LOCAL

        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
        PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
        PlaybackException.ERROR_CODE_TIMEOUT -> Kind.NETWORK

        PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
        PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED,
        PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED -> Kind.PARSING

        PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
        PlaybackException.ERROR_CODE_DECODING_FAILED,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES -> Kind.DECODER

        in 5000..5999 -> Kind.OUTPUT
        // 7001/7002：视频帧处理失败/初始化失败，属输出链路问题，重试同一源没有意义
        in 7000..7999 -> Kind.OUTPUT
        in 6000..6999 -> Kind.DRM
        else -> Kind.UNKNOWN
    }

    /**
     * @param sameSourceRetries 当前这条源已经重试过几次
     * @param maxSameSourceRetries 设置里的「同源重试次数」
     * @param kernelCanSwitch 解码失败时能否自动切到 mpv 软解
     * @param hasOtherSource 是否还有没试过的线路
     */
    fun decide(
        kind: Kind,
        sameSourceRetries: Int,
        maxSameSourceRetries: Int,
        kernelCanSwitch: Boolean,
        hasOtherSource: Boolean
    ): Action = when (kind) {
        Kind.NETWORK, Kind.UNKNOWN ->
            if (sameSourceRetries < maxSameSourceRetries) Action.RETRY_SAME
            else if (hasOtherSource) Action.SWITCH_SOURCE else Action.FATAL

        Kind.DECODER ->
            if (kernelCanSwitch) Action.SWITCH_KERNEL
            else if (hasOtherSource) Action.SWITCH_SOURCE else Action.FATAL

        Kind.PARSING, Kind.LOCAL ->
            if (hasOtherSource) Action.SWITCH_SOURCE else Action.FATAL

        Kind.OUTPUT, Kind.DRM -> Action.FATAL
    }

    /** 只有网络/未知类值得原地重连；解析失败重连同一地址没有意义 */
    fun canRetrySameSource(kind: Kind): Boolean = kind == Kind.NETWORK || kind == Kind.UNKNOWN

    fun textFor(kind: Kind): String = when (kind) {
        Kind.LOCAL -> tr("源返回了错误状态码或文件不存在（多半是线路失效）")
        Kind.NETWORK -> tr("网络连不上这个源，可以重试或换条线路")
        Kind.PARSING -> tr("源返回的不是可播放媒体，可能需要站点内解析")
        Kind.DECODER -> tr("本机解码失败，已尝试换内核；可换低码率源")
        Kind.OUTPUT -> tr("音频/画面输出被系统占用，请回桌面再进来")
        Kind.DRM -> tr("这个源有版权保护（DRM），本机无法解密")
        Kind.UNKNOWN -> tr("播放中断，可以重试或换条线路")
    }

    fun textFor(error: PlaybackException): String = tr("播放失败：") + textFor(kindOf(error.errorCode))
}
