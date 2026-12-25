package com.tvbox.os.data

/**
 * 外挂字幕：只做「文本 + 时间轴」，不做特效。
 * 支持 SRT / WebVTT / ASS 的对白行，解析是纯函数，方便单测。
 */
object Subtitle {

    data class Cue(val start: Long, val end: Long, val text: String)

    fun parse(raw: String): List<Cue> {
        val text = raw.replace("\r\n", "\n").replace('\r', '\n')
        val srt = parseBlocks(text)
        if (srt.isNotEmpty()) return srt.sortedBy { it.start }
        return parseAss(text).sortedBy { it.start }
    }

    /** SRT / VTT：按空行切块，找带 --> 的时间轴行 */
    private fun parseBlocks(text: String): List<Cue> {
        val out = mutableListOf<Cue>()
        text.split(Regex("\n\\s*\n")).forEach { block ->
            val lines = block.lines().map { it.trim() }.filter { it.isNotEmpty() }
            val arrow = lines.indexOfFirst { it.contains("-->") }
            if (arrow < 0) return@forEach
            val (start, end) = parseRange(lines[arrow]) ?: return@forEach
            val body = lines.drop(arrow + 1).joinToString("\n").trim()
            val clean = clean(body)
            if (clean.isNotBlank() && end > start) out += Cue(start, end, clean)
        }
        return out
    }

    /** ASS / SSA：Dialogue 行的第 10 个字段是正文 */
    private fun parseAss(text: String): List<Cue> {
        val out = mutableListOf<Cue>()
        text.lineSequence().forEach { line ->
            if (!line.startsWith("Dialogue:", ignoreCase = true)) return@forEach
            val fields = line.substringAfter(':').split(",", limit = 10)
            if (fields.size < 10) return@forEach
            val start = assTime(fields[1].trim()) ?: return@forEach
            val end = assTime(fields[2].trim()) ?: return@forEach
            val clean = clean(fields[9])
            if (clean.isNotBlank() && end > start) out += Cue(start, end, clean)
        }
        return out
    }

    private fun parseRange(line: String): Pair<Long, Long>? {
        val parts = line.split("-->")
        if (parts.size < 2) return null
        val start = timestamp(parts[0].trim()) ?: return null
        val end = timestamp(parts[1].trim().substringBefore(' ')) ?: return null
        return start to end
    }

    /** 兼容 00:00:01,000 / 00:00:01.000 / 00:01.000 */
    private fun timestamp(raw: String): Long? {
        val t = raw.trim().substringBefore(' ').replace(',', '.')
        val parts = t.split(':')
        if (parts.size !in 2..3) return null
        val secPart = parts.last()
        val sec = secPart.substringBefore('.').toDoubleOrNull() ?: return null
        val msStr = secPart.substringAfter('.', "").padEnd(3, '0').take(3)
        val ms = msStr.toLongOrNull() ?: 0L
        val min = parts[parts.size - 2].toDoubleOrNull() ?: return null
        val hour = if (parts.size == 3) parts[0].toDoubleOrNull() ?: return null else 0.0
        return ((hour * 3600 + min * 60 + sec) * 1000).toLong() + ms
    }

    /** ASS 的 0:00:01.00，百分秒 */
    private fun assTime(raw: String): Long? {
        val parts = raw.split(':')
        if (parts.size != 3) return null
        val h = parts[0].trim().toDoubleOrNull() ?: return null
        val m = parts[1].trim().toDoubleOrNull() ?: return null
        val s = parts[2].trim().toDoubleOrNull() ?: return null
        return ((h * 3600 + m * 60 + s) * 1000).toLong()
    }

    private fun clean(body: String): String = body
        .replace("\\N", "\n")
        .replace("\\n", "\n")
        .replace(Regex("\\{[^}]*}"), "")
        .replace(Regex("<[^>]+>"), "")
        .replace(Regex("[ \\t]+"), " ")
        .lines()
        .joinToString("\n") { it.trim() }
        .trim()

    /** 当前时间点的字幕文本，没有就返回空串 */
    fun cueAt(cues: List<Cue>, timeMs: Long): String {
        if (cues.isEmpty()) return ""
        // 先二分找到开始时间 <= timeMs 的最后一条（cues 按 start 升序）。
        // 不能按 end 直接二分排除：相邻字幕可能重叠，一条长字幕的结束时间可能比后一条还晚，
        // 按 end 排除会把它连同前面的候选一起跳过，导致明明有字幕却显示空
        var lo = 0
        var hi = cues.size - 1
        var idx = -1
        while (lo <= hi) {
            val mid = (lo + hi) / 2
            if (cues[mid].start <= timeMs) {
                idx = mid
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        if (idx < 0) return ""
        // 从 idx 往前找「开始最晚且覆盖当前时刻」的一条；限次回看避免异常字幕表拖慢每帧查询
        var i = idx
        var steps = 0
        while (i >= 0 && steps < 64) {
            val c = cues[i]
            if (timeMs <= c.end) return c.text
            i--
            steps++
        }
        return ""
    }

    /** 同目录同名的 srt / ass / vtt，很多自建库就是这样放的 */
    fun sidecars(mediaUrl: String): List<String> {
        val clean = mediaUrl.substringBefore('|').substringBefore('?').substringBefore('#')
        val slash = clean.lastIndexOf('/')
        val dot = clean.lastIndexOf('.')
        if (dot <= slash) return emptyList()
        val base = clean.substring(0, dot)
        return listOf("$base.srt", "$base.ass", "$base.vtt")
    }

    /** UTF-8 解出大量替换符时按 GBK 再解一次；中文 srt 里 GBK 很常见 */
    fun decode(bytes: ByteArray): String {
        val utf8 = runCatching { String(bytes, Charsets.UTF_8) }.getOrDefault("")
        if (utf8.count { it == '\uFFFD' } <= 2) return utf8
        return runCatching { String(bytes, charset("GBK")) }.getOrElse { utf8 }
    }
}
