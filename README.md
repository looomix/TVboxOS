# TVbox OS

Android 影视播放壳。一套 Kotlin + Jetpack Compose 代码，同时产出 **电视端** 与 **手机端**。
不内置任何影视内容与直播源，导入标准 TVBox 接口 / m3u 直播源即可使用。

官网与下载：https://looomix.github.io/TVboxOS/

## 功能

**配置**
- TVBox 单仓 / 多仓 JSON 接口，剪贴板 JSON 导入
- 离线缓存，冷启动自动恢复；接口失败时回落到上次配置
- 设置 / 收藏 / 历史一键备份为 JSON，可跨设备恢复
- 手机扫码给电视推接口（局域网 8899 端口）

**点播**
- XML 与 JSON 两类 CMS 站点：分类、列表、详情、多线路选集
- 列表请求带参数回退，兼容只认 `ac=detail` 的站点
- 最多 24 个站点并发搜索并去重，结果上限 300 条

**直播**
- m3u / m3u8 / txt（`#genre#` 分组）解析，自动合并接口内置源与自定义源
- 频道分组、收藏、并发测速、只看可用
- XMLTV 节目单只取「正在播」，用于列表提示

**播放**
- Media3 ExoPlayer：HLS / DASH / RTMP / 常见直链
- 倍速、四档画幅、换线路、自动下一集、断点续播
- 遥控左右 ±10s；手机端双击左右快进、横向拖动预览进度
- 播放历史、收藏、搜索历史

**双端**
- 电视：Leanback 侧栏导航、遥控焦点态、横屏
- 手机：底栏导航、竖屏、手势

## 不支持的

- `type=3` 的 JS / JAR 爬虫站点
- `parse type=0` 的 WebView 嗅探解析

## 构建

需要 JDK 17 与 Android SDK 34：

```bash
./gradlew :app:assembleTvRelease :app:assembleMobileRelease
```

产物在 `app/build/outputs/apk/{tv,mobile}/release/`。两个包都用 debug 签名，可直接侧载。

```bash
./gradlew :app:testTvDebugUnitTest          # 单元测试
TVBOX_REAL=1 ./gradlew :app:testTvDebugUnitTest --tests '*RealSourceTest'   # 真实公网源冒烟
```

## 结构

```
app/src/main/java/com/tvbox/os/
├── data/       Models · Store · Net · ConfigRepo · CmsApi · CmsParser · LiveApi · Epg · Repo
├── ui/         MainActivity · Components · screens/*
├── util/       Utils · LanConfigServer
app/src/tv/     电视端清单（LEANBACK_LAUNCHER）
app/src/mobile/ 手机端清单（LAUNCHER）
```

## 说明

只提供播放能力，不含任何内容源；请使用你有权访问的源。MIT License。
