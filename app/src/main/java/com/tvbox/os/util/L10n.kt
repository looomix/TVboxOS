package com.tvbox.os.util

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import androidx.compose.runtime.mutableStateOf
import com.tvbox.os.data.Store
import java.util.Locale

/**
 * 可选的界面语言：跟随系统 + 11 种语言。
 * key 会持久化到 [Store.language]（SharedPreferences 里的 "language" 键）。
 */
enum class AppLanguage(val key: String, val endonym: String, val englishName: String) {
    SYSTEM("system", "Follow system", "Follow system"),
    EN("en", "English", "English"),
    ZH_HANS("zh-Hans", "简体中文", "Simplified Chinese"),
    ZH_HANT("zh-Hant", "繁體中文", "Traditional Chinese"),
    FR("fr", "Français", "French"),
    DE("de", "Deutsch", "German"),
    ES("es", "Español", "Spanish"),
    PT("pt", "Português", "Portuguese"),
    JA("ja", "日本語", "Japanese"),
    KO("ko", "한국어", "Korean"),
    RU("ru", "Русский", "Russian"),
    HI("hi", "हिन्दी", "Hindi");

    companion object {
        fun fromKey(key: String?): AppLanguage = entries.firstOrNull { it.key == key } ?: SYSTEM
    }
}

/**
 * 运行时多语言（11 种语言 + 跟随系统）。
 *
 * 工程早期把文案直接写在 Compose 里，全量抽 Android string 资源成本极高。这里沿用「运行时语言包」方案：
 * - 源码里用中文原文作为 key，调用 [tr]（Compose / 普通代码通用）；生成好的译文表在 `L10nTables.kt`。
 * - 设置页选语言后写入 [Store.language]，[revision] 自增，所有读取 [tr] 的 Composable 立即重组，无需重启。
 * - [wrap] 在各 Activity.attachBaseContext 里套一层带目标 Locale 的 Context，系统资源、日期/数字格式随之本地化。
 * - 简体中文直接返回 key；其它语言查表，缺失时回退英文，再回退中文原文。
 */
object L10n {
    /**
     * App.onCreate 时缓存真实系统 Locale；后续 wrap() 会改 Locale.getDefault，不能再用它判断"跟随系统"。
     * 未调用 init() 的纯 JVM 单元测试（CI 机器通常是 en_US）默认按简体中文处理，
     * 这样源码里的中文 key 与断言保持稳定，不受测试机系统语言影响。
     */
    private var systemLocale: Locale = Locale.SIMPLIFIED_CHINESE

    /** 语言版本号：切换语言后自增，触发所有读取 tr() / isRtl 的 Composable 立即重组 */
    private val revision = mutableStateOf(0)

    fun init() {
        systemLocale = runCatching {
            val cfg = Resources.getSystem().configuration
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N) {
                val loc = cfg.locales
                if (loc.isEmpty) Locale.getDefault() else loc[0]
            } else {
                @Suppress("DEPRECATION")
                cfg.locale ?: Locale.getDefault()
            }
        }.getOrDefault(Locale.getDefault())
    }

    /** 设置页调用：持久化 + 触发界面重组 */
    fun setLanguage(key: String) {
        val lang = AppLanguage.fromKey(key)
        Store.language = lang.key
        Locale.setDefault(localeOf(lang))
        revision.value += 1
    }

    /** 外部改动（如导入备份）后重新同步界面语言 */
    fun reevaluate() {
        Locale.setDefault(localeOf(resolve()))
        revision.value += 1
    }

    /** 设置里保存的原始选择（可能为 system） */
    fun selected(): AppLanguage {
        val raw = if (Store.isReady) Store.language else "system"
        return AppLanguage.fromKey(raw)
    }

    private fun resolve(): AppLanguage {
        val sel = selected()
        if (sel != AppLanguage.SYSTEM) return sel
        return when (systemLocale.language.lowercase(Locale.ROOT)) {
            "zh" -> {
                val script = systemLocale.script.lowercase(Locale.ROOT)
                val country = systemLocale.country.uppercase(Locale.ROOT)
                if (script.contains("hant") || country == "TW" || country == "HK" || country == "MO") {
                    AppLanguage.ZH_HANT
                } else {
                    AppLanguage.ZH_HANS
                }
            }
            "en" -> AppLanguage.EN
            "fr" -> AppLanguage.FR
            "de" -> AppLanguage.DE
            "es" -> AppLanguage.ES
            "pt" -> AppLanguage.PT
            "ja" -> AppLanguage.JA
            "ko" -> AppLanguage.KO
            "ru" -> AppLanguage.RU
            "hi" -> AppLanguage.HI
            else -> AppLanguage.EN
        }
    }

    /** 当前实际生效的语言（跟随系统已解析为具体语言） */
    fun effective(): AppLanguage {
        revision.value // 订阅语言变化
        return resolve()
    }

    private fun localeOf(lang: AppLanguage): Locale = when (lang) {
        AppLanguage.SYSTEM, AppLanguage.ZH_HANS -> if (lang == AppLanguage.SYSTEM) systemLocale else Locale.SIMPLIFIED_CHINESE
        AppLanguage.ZH_HANT -> Locale.TRADITIONAL_CHINESE
        AppLanguage.EN -> Locale.ENGLISH
        else -> Locale.forLanguageTag(lang.key)
    }

    /** 当前实际生效的 Locale */
    fun locale(): Locale {
        val lang = effective()
        return if (lang == AppLanguage.SYSTEM) systemLocale else localeOf(lang)
    }

    /** TMDB API 使用的语言代码，随应用语言切换 */
    fun tmdbLanguage(): String = when (effective()) {
        AppLanguage.ZH_HANS -> "zh-CN"
        AppLanguage.ZH_HANT -> "zh-TW"
        AppLanguage.EN -> "en-US"
        AppLanguage.FR -> "fr-FR"
        AppLanguage.DE -> "de-DE"
        AppLanguage.ES -> "es-ES"
        AppLanguage.PT -> "pt-PT"
        AppLanguage.JA -> "ja-JP"
        AppLanguage.KO -> "ko-KR"
        AppLanguage.RU -> "ru-RU"
        AppLanguage.HI -> "hi-IN"
        AppLanguage.SYSTEM -> "en-US"
    }

    /** 现有语言列表均为从左到右书写；保留该属性供主题层引用 */
    val isRtl: Boolean get() {
        revision.value
        return false
    }

    /** 在 attachBaseContext 中调用，让系统资源按所选语言加载 */
    fun wrap(base: Context): Context {
        val locale = locale()
        Locale.setDefault(locale)
        val cfg = Configuration(base.resources.configuration)
        cfg.setLocale(locale)
        cfg.setLayoutDirection(locale)
        return base.createConfigurationContext(cfg)
    }

    /** 翻译中文 key（无占位符） */
    fun tr(zh: String): String {
        val lang = effective()
        if (lang == AppLanguage.ZH_HANS) return zh
        val hit = L10nTables.forLang(lang)?.get(zh)
        if (hit != null) return hit
        return L10nTables.forLang(AppLanguage.EN)?.get(zh) ?: zh
    }

    /** 翻译带 %s 占位符的模板并填入参数 */
    fun tr(zh: String, vararg args: Any?): String {
        val fmt = tr(zh)
        return try {
            String.format(Locale.ROOT, fmt, *args)
        } catch (_: Throwable) {
            runCatching { String.format(Locale.ROOT, zh, *args) }.getOrDefault(fmt)
        }
    }
}

/** 顶层便捷函数：`tr("设置")` / `tr("第 %s 集", epIndex + 1)` */
fun tr(key: String): String = L10n.tr(key)

fun tr(key: String, vararg args: Any?): String = L10n.tr(key, *args)