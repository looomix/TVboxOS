# TVbox OS

一个用 Kotlin + Jetpack Compose 写的 **TVBox 空壳**：导入标准 TVBox 配置接口（JSON）后，就能在 **Android TV / 电视盒子 / 安卓手机** 上浏览点播、看直播。

同一套代码，两个产物：`tv` 风味带 `LEANBACK_LAUNCHER`、适配遥控器焦点导航；`mobile` 风味是普通桌面图标 + 触摸交互。两个包名独立（`.tv` / `.mobile`），可以装在同一台设备上。

> 本项目**不含任何影视内容、直播源或解析服务**，只提供播放能力。请使用你自己有权访问的源。

## 已实现

**配置**
- TVBox 单仓 / 多仓 JSON 接口（`sites` / `lives` / `parses`）
- 接口地址保存在本地，启动自动加载；支持粘贴剪贴板 JSON 直接导入
- 手机扫码给电视配置：电视上开一个局域网网页（`http://电视IP:8899`），手机填地址即生效，免去遥控器打字
- 请求 UA 可改（很多采集站校验 UA）

**点播**
- 站点列表 / 分类切换 / 分页加载
- 详情页：海报、简介折叠、演职人员、多线路、选集
- 跨站点并发搜索（最多 24 个站同时搜，结果去重）
- 播放进度记忆、继续观看、收藏、搜索历史

**直播**
- m3u / m3u8 / txt（`#genre#` 分组）解析
- 分组筛选、★ 收藏
- 并发测速（延迟着色：绿/黄/红/不可用）
- XMLTV 节目单，频道卡片直接显示"正在播"
- 播放器内上下键切台

**播放器（Media3 / ExoPlayer）**
- 硬解优先、HLS / DASH / 常见封装
- 倍速 0.75–2x、画面比例四档（适应/裁剪/拉伸/铺满）
- 选集切换、换线路、自动下一集、直播切台
- 断点续播；退出自动写播放记录
- 遥控器：左右 ±10s、中键暂停、上下换集/换台、菜单键呼出控制条
- 手机：点按呼出/隐藏控制条、拖动进度条

## 尚未实现（诚实的边界）

| 能力 | 状态 | 说明 |
| --- | --- | --- |
| JS / JAR 爬虫站点（`type=3`） | ❌ | 需要 JVM 脚本运行时（QuickJS/Chaquopy + jar 加载器），体量与风险都很大，本版不做 |
| WebView 嗅探解析（`parse type=0`） | ❌ | 只支持返回 JSON 的解析 API（`type=1`） |
| libmpv 内核 | ❌ | 需要自行接入预编译 `.so`；当前只有 ExoPlayer。部分源用 mpv 更稳，可后续加 |
| DLNA 投屏 / 录制 / 多屏同播 | ❌ | 未做 |

接口里 `type=3` 的站点会在首页底部提示"有 N 个站点暂不支持"，不会静默失败。

## 构建

```bash
# 需要 JDK 17 + Android SDK 34
./gradlew :app:assembleTvDebug        # 电视端
./gradlew :app:assembleMobileDebug    # 手机端
# 产物：app/build/outputs/apk/{tv,mobile}/debug/
```

Release 包用 debug 签名（`signingConfig signingConfigs.debug`），方便直接装；上架请自己换正式签名。

GitHub Actions 已配置（`.github/workflows/build.yml`），push 后自动产出两个 APK 作为 artifact。

## 代码结构

```
app/src/main/java/com/tvbox/os/
├── App.kt                     Application 入口
├── data/
│   ├── Models.kt              Site / LiveSource / Vod / VodDetail / PlayLine …
│   ├── ConfigRepo.kt          接口 JSON 解析（含多仓合并）
│   ├── CmsApi.kt              苹果CMS 系 XML / JSON 采集：分类/列表/详情/搜索
│   ├── LiveApi.kt             m3u / txt 直播源解析
│   ├── Epg.kt                 XMLTV 节目单（只取当前在播）
│   ├── Net.kt                 OkHttp 封装 + 编码兜底（UTF-8→GBK）+ 测速
│   ├── Repo.kt                全局配置状态 + 播放地址解析
│   └── Store.kt               SharedPreferences + JSON 文件持久化
├── ui/
│   ├── MainActivity.kt        导航壳：TV 侧栏 / 手机底栏
│   ├── Components.kt          焦点卡片、海报卡、胶囊、标题栏
│   ├── theme/Theme.kt         深色主题
│   └── screens/               Home / Browse / Detail / Search / Live / Mine / Settings / Player
└── util/
    ├── Utils.kt               设备判断、时长格式化、局域网 IP、二维码
    └── LanConfigServer.kt     8899 端口的配置页（NanoHTTPD）
```

设计取舍：
- **不用 Room / KSP**，列表数据落到 `filesDir/data/*.json`，省掉注解处理器，构建稳、包体小；
- **不用 tv-material**，焦点态自己做（`onFocusChanged` + 缩放/描边），TV 与手机共用一套组件，避免两套 Material 主题打架；
- 网络层统一走 OkHttp，播放器用 Media3 的 `DefaultHttpDataSource`，UA 一处配置。

## 30 个参考项目（近一年仍在更新）

做之前把 GitHub 上同类的壳和播放器扒了一遍，按"能抄什么"记录如下（star / 最近推送为检索时数据）：

| # | 项目 | Star | 最近更新 | 借鉴点 |
| --- | --- | --- | --- | --- |
| 1 | j4Uq/TVBoxOSC | 18.6k | 2026-11 | 空壳 + 接口分离的产品形态；多 ABI / 多爬虫内核分包 |
| 2 | qist/tvbox | 13.7k | 2026-12 | 单仓/多仓配置的组织方式，"配置即内容"的说明 |
| 3 | 4gray/iptvnator | 8.0k | 2026-12 | 跨端 IPTV 的信息架构：源管理、分组、EPG、收藏 |
| 4 | noimank/tvbox | 4.0k | 2026-11 | 多仓源合并、直播源与点播源分开维护 |
| 5 | GhostenEditor/Ghosten-Player | 3.5k | 2026-12 | 详情页信息层次、播放记录与继续观看 |
| 6 | mytv-android/mytv-android | 3.3k | 2026-12 | 一套 Compose 适配手机/平板/电视/折叠屏 |
| 7 | power721/alist-tvbox | 3.2k | 2026-12 | 服务端把 AList 转成 TVBox 接口，验证"配置只是 URL" |
| 8 | xianyuyimu/TVBOX- | 3.1k | 2026-09 | 源失效时的提示文案与降级策略 |
| 9 | stackia/rtp2httpd | 2.4k | 2026-11 | 运营商组播转单播，说明"稳定源"要靠自家网络 |
| 10 | Zhou-Li-Bin/Tvbox-QingNing | 2.3k | 2026-12 | 接口 + 直播源一体的分发方式 |
| 11 | hgtuj5688/tvbox-desktop | 1.7k | 2026-09 | 桌面端同一套接口协议也能跑 |
| 12 | oxyroid/M3UAndroid | 1.3k | 2026-09 | 频道列表 + 分组 + 搜索的极简交互（已归档） |
| 13 | jinenge/tvbox | 1.3k | 2026-06 | 内置源与外部源并存 |
| 14 | Supprise0901/TVBox_live | 1.1k | 2026-12 | **直播源测速/优选**，直接做成"测速"按钮 |
| 15 | ahXN00/OwnTV | 946 | 2026-12 | Kotlin + Compose for TV + 双引擎的最小骨架 |
| 16 | m3ue/m3u-editor | 912 | 2026-12 | 自托管编辑 M3U/EPG，节目单可独立于播放器 |
| 17 | HTWMedia/HTV | 877 | 2026-11 | 央视/卫视/地方的频道分组习惯 |
| 18 | varunsalian/debrify | 679 | 2026-11 | 媒体库与直播并列的首页布局 |
| 19 | AnantPlay/android | 465 | 2026-12 | TV-first 焦点路径：少层级、大卡片 |
| 20 | skydeadpeng/hongguo-android-cast | 313 | 2026-12 | 手机/TV/DLNA 三态共存时的入口设计 |
| 21 | niubihu1/tvbox | 327 | 2026-12 | 直播带台标的展示位 |
| 22 | ZxxXinI/tvbox | 321 | 2026-12 | Android 9+ 盒子的兼容处理 |
| 23 | yuluoos/TVBox-tvs | 288 | 2026-12 | Flutter 跨端的取舍（因此本项目选原生） |
| 24 | JioTV-Go/jiotv_go_app | 254 | 2026-09 | 把"源"做成可替换后端 |
| 25 | infinitel8p/Extreme-InfiniTV | 230 | 2026-12 | Xtream + M3U 双源并存 |
| 26 | TNT-Likely/xplayer | 226 | 2026-11 | 手机遥控电视输入 → 扫码配置页 |
| 27 | Amitk2108/tiviate | 136 | 2026-12 | Fire TV 遥控键位映射 |
| 28 | vantaflow/ultra-tv | 112 | 2026-12 | 轻量列表 + 快速切台 |
| 29 | dereferencex/prysm | 57 | 2026-12 | 轻量 M3U 播放器的克制设计 |
| 30 | Axon07/Channelbox | 42 | 2026-12 | cable-box 体验：上下键切台、播放器内呼出信息 |

结论：这类应用真正的难点不在 UI，而在**接口兼容**（CMS 的 XML/JSON 方言差异）和**源的质量**。所以本项目把力气花在解析容错、测速、扫码配置上，UI 只做够用。

## 合规

- 代码 MIT。
- 不带任何内容；导入的接口/直播源由使用者自行负责合法性。
- 请勿用于传播无授权内容。
