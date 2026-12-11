package com.tvbox.os.util

import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import androidx.compose.runtime.mutableStateOf
import com.tvbox.os.data.Store
import java.util.Locale

/**
 * 多语言 + RTL（#36）。
 *
 * 说明：工程早期把文案直接写在 Compose 里，全量抽资源成本极高。这里用「运行时语言包 + 上下文本地化」的轻量方案：
 * - 设置页选语言后写入 Store.language（0 跟随系统 / 1 中文 / 2 英文 / 3 阿拉伯语）。
 * - [wrap] 在各 Activity.attachBaseContext 里套一层带目标 Locale 的 Context，系统资源、日期/数字格式随之本地化。
 * - [t] 提供核心界面文案的中/英/阿三语映射，导航与页面标题等高频文案用它渲染。
 * - 阿拉伯语为 RTL 语言，[isRtl] 供主题层设置 CompositionLocalProvider 镜像布局；Manifest 已声明 supportsRtl。
 * 其余未翻译的文案保持中文，属「渐进式国际化」，不影响功能。
 */
object L10n {
    /** App.onCreate 时缓存真实系统 Locale；后续 wrap() 会改 Locale.getDefault，不能再用它判断"跟随系统" */
    private var systemLocale: Locale = Locale.getDefault()

    /** 语言版本号：设置页切换语言后自增，触发所有读取 t()/isRtl 的 Composable 立即重组 */
    private var revision = mutableStateOf(0)
        private set

    fun init(context: Context) {
        systemLocale = Locale.getDefault()
    }

    /** 设置页调用：持久化 + 触发界面重组 */
    fun setLanguage(value: Int) {
        Store.language = value
        revision.value += 1
    }

    /** 当前实际生效的语言代码 */
    fun locale(): Locale = when (effective()) {
        2 -> Locale.ENGLISH
        3 -> Locale("ar")
        else -> Locale.SIMPLIFIED_CHINESE
    }

    fun effective(): Int {
        val raw = if (Store.isReady) Store.language else 0
        if (raw != 0) return raw
        // 跟随系统：只识别中/英/阿三种，其余按英文
        return when (systemLocale.language.lowercase(Locale.US)) {
            "zh" -> 1
            "ar" -> 3
            "en" -> 2
            else -> 2
        }
    }

    val isRtl: Boolean get() {
        revision.value // 订阅语言变化，切换后 RtlProvider 重组
        return effective() == 3
    }

    /** 在 attachBaseContext 中调用，让系统资源按所选语言加载 */
    fun wrap(base: Context): Context {
        val locale = locale()
        Locale.setDefault(locale)
        val cfg = Configuration(base.resources.configuration)
        cfg.setLocale(locale)
        // RTL 由 locale 自动推断（阿拉伯语为从右到左）；Compose 侧另由 RtlProvider 镜像布局
        cfg.setLayoutDirection(locale)
        return base.createConfigurationContext(cfg)
    }

    /**
     * 核心文案三语表。key 用英文标识，值按 [zh, en, ar] 排列。
     * 判断语言在调用时实时读取，切换后立即生效（Activity 会在设置页触发重建）。
     */
    private val table: Map<String, List<String>> = mapOf(
        "home" to listOf("首页", "Home", "الرئيسية"),
        "live" to listOf("直播", "Live", "مباشر"),
        "mine" to listOf("我的", "Mine", "حسابي"),
        "search" to listOf("搜索", "Search", "بحث"),
        "settings" to listOf("设置", "Settings", "الإعدادات"),
        "tv_live" to listOf("电视直播", "Live TV", "التلفزيون المباشر"),
        "favorite" to listOf("收藏", "Favorites", "المفضلة"),
        "history" to listOf("历史", "History", "السجل"),
        "follow" to listOf("追更日历", "Follow Calendar", "تقويم المتابعة"),
        "downloads" to listOf("离线下载", "Downloads", "التنزيلات"),
        "back" to listOf("返回", "Back", "رجوع"),
        "language" to listOf("语言 / Language", "Language", "اللغة"),
        "follow_system" to listOf("跟随系统", "System", "النظام"),
        "chinese" to listOf("简体中文", "Chinese", "الصينية"),
        "english" to listOf("English", "English", "الإنجليزية"),
        "arabic" to listOf("العربية", "Arabic", "العربية"),
        "restart_hint" to listOf("切换语言后界面立即刷新", "Language applies immediately", "تُطبَّق اللغة فورًا"),
        "no_downloads" to listOf("还没有下载任务", "No downloads yet", "لا توجد تنزيلات"),
        "download_hint" to listOf("在影片详情页点「缓存本片」添加下载", "Tap Cache on a detail page to add", "اضغط تنزيل في صفحة الفيلم")
    )

    fun t(key: String): String {
        revision.value // 订阅语言变化
        val row = table[key] ?: return key
        return row.getOrNull(effective() - 1) ?: row[0]
    }
}
