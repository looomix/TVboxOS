# 第三方组件声明

本项目以 MIT 许可证发布，但包含以下第三方组件，其许可证义务单独适用。

## libmpv（可选播放器内核）

- 组件：`dev.jdtech.mpv:libmpv:0.5.1`（Android 上的 mpv 原生库封装）
- 用途：设置页选择「mpv 软解」内核时启用；默认内核为 ExoPlayer，不加载 mpv。
- 许可证：mpv 上游为 GPL-2.0-or-later；部分构建配置下其库可按 LGPL-2.1-or-later 分发。
  Android 依赖包 `dev.jdtech.mpv:libmpv` 的准确许可条款以其发布仓库为准。
- 源码获取：mpv 上游源码见 https://github.com/mpv-player/mpv ；Android 封装见 https://github.com/jdtech/linux-native 。
- 分发提示：若你重新分发包含 mpv 内核的 APK，需要自行核实该依赖的实际许可证并履行对应义务
  （提供许可证文本与对应源码获取方式）。如需纯 MIT 分发，可从 `app/build.gradle` 移除该依赖及
  `MpvPlayerActivity`，此时设置页的内核切换将不可用。

## TMDB

- 元数据来自 The Movie Database（TMDB），默认关闭，用户手动开启后才会请求 `api.themoviedb.org`。
- TMDB 服务条款要求在其服务上注册的 API Key 使用者遵守其署名要求；本项目不内置任何生产密钥。

## 其他

- ExoPlayer / Media3、OkHttp、Coil、Compose 等 AndroidX 与 Kotlin 生态组件按其各自许可证分发。
- 本项目不提供任何影视内容；所有播放地址由用户自行提供。
