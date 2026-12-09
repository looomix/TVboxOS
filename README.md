# TVbox OS

Android 影视播放壳。Kotlin + Jetpack Compose 一套代码，同时产出**电视端**与**手机端**。
只做播放，不含任何影视内容或直播源；导入 TVBox 接口 / m3u 后才有内容。

官网与下载：https://looomix.github.io/TVboxOS/ ｜ 版本 1.3.0 ｜ MIT License

## 功能

- **接口**：TVBox 单仓 / 多仓 JSON；多仓并行拉取（单仓 8 秒超时）；失败自动回落到上次缓存；剪贴板 JSON 导入；扫码局域网推接口（8899）。
- **点播**：XML / JSON 两类 CMS 的分类、列表、详情、多线路、选集分页；站点请求失败会记录并在首页标黄。
- **直播**：m3u / m3u8 / txt（`#genre#`）解析；分组、收藏、并发测速、只显示可用频道。
- **节目单**：XMLTV 时间轴，今明两天按 3 小时分页；频道 × 时间网格，当前时间线，正在播高亮。
- **播放**：ExoPlayer（HLS / DASH / RTMP）；倍速与画幅记忆；断点续播；同集失败自动换线；遥控左右 ±10 秒、长按连续快进。
- **字幕**：外挂 srt / ass / vtt（UTF-8 / GBK 自动回退）；自动找播放地址同名字幕，也可手动填地址；字号与 ±1 秒延迟可调。
- **画中画**：手机端播放中按返回收进小窗（Android 8+），控件自动隐藏，回到应用继续原进度；电视端不启用。
- **维护**：设置 / 收藏 / 历史备份与恢复；崩溃记录存本机不上传；低内存设备自动关闭焦点动画。

## 不支持的

- `type=3` 的 JS / JAR 爬虫站点。
- `parse type=0` 的 WebView 嗅探解析。

## 安装

Release 里两个包：`TV` 装电视 / 盒子（leanback 启动），`Mobile` 装手机（普通启动）。
均为 debug 签名，可直接侧载，覆盖安装即可升级，无需卸载。

## 构建

需要 JDK 17 与 Android SDK 34：

```bash
./gradlew :app:assembleTvRelease :app:assembleMobileRelease
./gradlew :app:testTvDebugUnitTest        # 33 项单测
```

## 结构

```
app/src/main/java/com/tvbox/os/
├── data/   Models · Store · Net · ConfigRepo · CmsApi · CmsParser · LiveApi · Epg · Subtitle · Repo
├── ui/     MainActivity · Components · screens/*
├── util/   Utils · Crash · Perf · LanConfigServer
app/src/tv/      电视端清单（LEANBACK_LAUNCHER）
app/src/mobile/  手机端清单（LAUNCHER）
```

## 免责声明

1. 本项目仅提供播放壳，不提供、不托管、不推荐任何影视内容、直播源或接口地址。
2. 所有内容均来自使用者自行导入的第三方源，与本项目无关；源的可用性、合法性与安全性由使用者自行判断。
3. 请只访问你有权观看的内容，并遵守所在地法律与网站条款；不得用于侵权、盗播或商业传播。
4. 本项目与 TVBox、FongMi、webtv 等上游项目无隶属关系，也未获得其授权或背书。
5. 软件按「现状」提供，不附带任何明示或默示担保；因使用或无法使用产生的后果由使用者自行承担。
6. 本项目不收集、不上传个人信息；设置、收藏与观看记录只存在本机。
7. 权利人如认为某些内容侵权，请针对具体的第三方源处理；本仓库不包含任何内容资源。
