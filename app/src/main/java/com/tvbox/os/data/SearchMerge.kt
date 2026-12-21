package com.tvbox.os.data

import com.tvbox.os.util.tr

/**
 * 聚合搜索的合并规则：同一部片子在不同站点会重复出现，
 * 这里按归一化标题合并，保留第一个结果，并把来源站点记下来。
 * 归一化同时做「繁体→简体」折叠，让繁体片名也能被简体关键词命中。
 */
object SearchMerge {

    data class Hit(val siteName: String, val vod: Vod)

    data class Merged(val vod: Vod, val sources: List<String>) {
        val sourceLabel: String get() = if (sources.size <= 1) sources.firstOrNull().orEmpty()
        else tr("%s 个源 · %s", sources.size, sources.first())
    }

    /**
     * 常用繁→简单字映射。资源站繁体片名很多，这里覆盖高频字；
     * 未收录的字保持原样，不影响简体内容。
     */
    private val T2S: Map<Char, Char> = hashMapOf(
        '體' to '体', '臺' to '台', '灣' to '湾', '國' to '国', '學' to '学',
        '華' to '华', '電' to '电', '網' to '网', '絡' to '络', '劇' to '剧',
        '場' to '场', '動' to '动', '畫' to '画', '電' to '电', '影' to '影',
        '綜' to '综', '節' to '节', '目' to '目', '導' to '导', '演' to '演',
        '員' to '员', '情' to '情', '線' to '线', '看' to '看', '高' to '高',
        '清' to '清', '藍' to '蓝', '光' to '光', '語' to '语', '粵' to '粤',
        '中' to '中', '字' to '字', '熟' to '熟', '悉' to '悉', '尋' to '寻',
        '發' to '发', '現' to '现', '熱' to '热', '播' to '播', '經' to '经',
        '典' to '典', '無' to '无', '廣' to '广', '告' to '告', '在' to '在',
        '線' to '线', '全' to '全', '集' to '集', '更' to '更', '新' to '新',
        '完' to '完', '結' to '结', '續' to '续', '正' to '正', '預' to '预',
        '告' to '告', '片' to '片', '花' to '花', '絮' to '絮', '愛' to '爱',
        '龍' to '龙', '鳳' to '凤', '戰' to '战', '葉' to '叶', '環' to '环',
        '醫' to '医', '寶' to '宝', '貝' to '贝', '財' to '财', '風' to '风',
        '雲' to '云', '視' to '视', '頻' to '频', '聲' to '声', '標' to '标',
        '題' to '题', '內' to '内', '容' to '容', '開' to '开', '關' to '关',
        '後' to '后', '間' to '间', '邊' to '边', '際' to '际', '實' to '实',
        '會' to '会', '萬' to '万', '歲' to '岁', '數' to '数', '據' to '据',
        '檔' to '档', '錄' to '录', '編' to '编', '景' to '景', '傷' to '伤',
        '殘' to '残', '殺' to '杀', '賊' to '贼', '幫' to '帮', '夥' to '伙',
        '極' to '极', '權' to '权', '勢' to '势', '靜' to '静', '處' to '处',
        '理' to '理', '遠' to '远', '近' to '近', '萬' to '万', '與' to '与',
        '從' to '从', '過' to '过', '還' to '还', '進' to '进', '退' to '退'
    )

    private fun toSimplified(s: String): String {
        val sb = StringBuilder(s.length)
        s.forEach { ch -> sb.append(T2S[ch] ?: ch) }
        return sb.toString()
    }

    fun normalize(name: String): String = toSimplified(name.lowercase())
        .replace(Regex("第[一二三四五六七八九十0-9]+季"), "")
        .replace(Regex("[^a-z0-9\\u4e00-\\u9fa5]"), "")

    /**
     * [strict] 为 true 时只保留归一化标题包含关键词的结果（去掉完全不相干的模糊命中）。
     */
    fun merge(hits: List<Hit>, keyword: String, limit: Int = 300, strict: Boolean = false): List<Merged> {
        val kw = normalize(keyword)
        val grouped = linkedMapOf<String, MutableList<Hit>>()
        hits.forEach { hit ->
            val key = normalize(hit.vod.name).ifBlank { hit.vod.siteKey + hit.vod.id }
            grouped.getOrPut(key) { mutableListOf() }.add(hit)
        }
        return grouped.values
            .asSequence()
            .filter { group ->
                if (!strict || kw.isBlank()) true
                else normalize(group.first().vod.name).contains(kw)
            }
            .map { group ->
                val first = group.first()
                Merged(
                    vod = first.vod,
                    sources = group.map { it.siteName }.filter { it.isNotBlank() }.distinct()
                )
            }
            .sortedWith(
                compareBy(
                    { m ->
                        val n = normalize(m.vod.name)
                        when {
                            kw.isBlank() -> 0
                            n.startsWith(kw) -> 0
                            n.contains(kw) -> 1
                            else -> 2
                        }
                    },
                    { m -> m.vod.name.length },
                    { m -> m.sources.size > 1 && m.sources.first().isNotBlank() }
                )
            )
            .take(limit)
            .toList()
    }
}
