<p align="center">
  <img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" width="112" alt="TVbox OS">
</p>

<h1 align="center">TVbox OS</h1>

<p align="center"><b>Android media player shell · bring your own sources · TV & phone</b></p>

<p align="center">TVBox API · Live TV / EPG · Offline downloads · Subtitles / bitmap subs · mpv engine · LAN remote</p>

<p align="center">
  <img src="https://img.shields.io/badge/license-MIT-blue.svg" alt="license">
  <img src="https://img.shields.io/badge/platform-Android%208.0%2B-green.svg" alt="platform">
  <img src="https://img.shields.io/badge/version-1.7.4-orange.svg" alt="version">
  <img src="https://img.shields.io/badge/build-GitHub%20Actions-4c4c4c.svg" alt="build">
</p>

<p align="center">
  <a href="README.md">简体中文</a> | <b>English</b> | <a href="README.zh-Hant.md">繁體中文</a> | <a href="README.fr.md">Français</a> | <a href="README.de.md">Deutsch</a> | <a href="README.es.md">Español</a> | <a href="README.pt.md">Português</a> | <a href="README.ja.md">日本語</a> | <a href="README.ko.md">한국어</a> | <a href="README.ru.md">Русский</a> | <a href="README.hi.md">हिन्दी</a>
</p>

---

<p align="center">
  <img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" width="112" alt="TVbox OS">
</p>

<h1 align="center">TVbox OS</h1>

<p align="center"><b>Android media player shell · bring your own sources · TV & phone</b></p>

<p align="center">TVBox API · Live TV / EPG · Offline downloads · Subtitles / bitmap subs · mpv engine · LAN remote</p>

<p align="center">
  <img src="https://img.shields.io/badge/license-MIT-blue.svg" alt="license">
  <img src="https://img.shields.io/badge/platform-Android%208.0%2B-green.svg" alt="platform">
  <img src="https://img.shields.io/badge/version-1.7.4-orange.svg" alt="version">
  <img src="https://img.shields.io/badge/build-GitHub%20Actions-4c4c4c.svg" alt="build">
</p>

<p align="center">
  <a href="README.md">简体中文</a> | <b>English</b> | <a href="README.zh-Hant.md">繁體中文</a> | <a href="README.fr.md">Français</a> | <a href="README.de.md">Deutsch</a> | <a href="README.es.md">Español</a> | <a href="README.pt.md">Português</a> | <a href="README.ja.md">日本語</a> | <a href="README.ko.md">한국어</a> | <a href="README.ru.md">Русский</a> | <a href="README.hi.md">हिन्दी</a>
</p>

---

# TVbox OS

[简体中文](README.md) | English | [繁體中文](README.zh-Hant.md) | [Français](README.fr.md) | [Deutsch](README.de.md) | [Español](README.es.md) | [Português](README.pt.md) | [日本語](README.ja.md) | [한국어](README.ko.md) | [Русский](README.ru.md) | [हिन्दी](README.hi.md)

An Android media-player shell written in Kotlin + Jetpack Compose: one codebase builds both the **TV** and the **mobile** versions.

It only provides playback. It does not bundle, host or recommend any video content, live sources or API addresses — content appears only after you import your own TVBox API / m3u.

Website & downloads: https://looomix.github.io/TVboxOS/ ｜ Current version 1.7.4 ｜ MIT License

## Features

### API & configuration

- Reads TVBox single-repo JSON and multi-repo JSON (`urls` array); multi-repo is fetched in parallel (up to 24 sub-repos, 6 s timeout each), then merged and de-duplicated.
- Whitelist validation before parsing: sites must be http(s) and entries missing fields are dropped, so a dirty config never leaves you on a blank screen.
- On fetch failure it falls back to the last cache and shows "using last cache" in the UI.
- You can paste a whole JSON config from the clipboard, or push it by scanning a LAN QR code (see below).
- The API updates silently once a day on first launch (can be disabled in Settings); failures keep the old config, so one network hiccup never empties the app.

### Home & browsing

- Home contains Hero, Continue watching and a site grid; the "Continue watching" and "Site list" sections can each be turned off in Settings.
- Sites can be **pinned** and **hidden**: pinned sites come first; hidden sites are only removed from the home page, not from the API config.
- Failed site requests are counted and highlighted in yellow on the home page; Settings shows the failure list with a one-tap clear.
- Category browsing keeps category and page state; "Load more" appends page by page and tells you when you reach the end.
- Detail page shows poster, rating/remark, year and region, expandable synopsis, multiple sources, paged episode list, and ascending/descending order.

### Search

- Concurrent multi-site search (up to 32 sites, 12 concurrent per batch); one failing site does not affect the others; sites declaring `searchable=0` are skipped.
- Results are merged and de-duplicated by normalized title: one card per title, labelled with the source site and "N sources".
- Exact and substring title matches rank first.
- Keeps the latest 20 search history entries, clearable in one tap.

### Player

- Media3 ExoPlayer with HLS / DASH / RTMP; RTSP and RTMP on 16 KB page devices automatically fall back to the mpv engine (ffmpeg built-in protocols). Request headers (UA / Referer / custom) are sent per URL and survive http→https redirects.
- Resume: matched by "site + title + source + episode", so switching sources never jumps to the wrong position.
- Failures are handled by error class: network errors reconnect to the same source first (default 1 try), decode errors try mpv software decoding first, resolve/HTTP errors switch source (default up to 2 sources, adjustable 1–3 in Settings), DRM/output errors show a clear message; switching sources keeps your position.
- Speed 0.75x / 1x / 1.25x / 1.5x / 2x, **remembered per site** and kept across episodes.
- Four aspect modes: Fit / Crop / Stretch / Fill, remembered globally.
- Remote/keyboard: tap left/right ±10 s, **hold left/right for 2x playback, release to return to normal speed**; up/down switches episode or channel; OK pauses/resumes.
- Phone: tap to toggle controls, double-tap left/right ±10 s, drag horizontally to seek, swipe vertically on the left for brightness and on the right for volume, pinch to zoom, long-press to lock touch; controls hide after 4.5 s.
- Audio tracks: auto or manual (first three tracks listed with language/name labels).
- Intro/outro: mark "intro end" and "outro start" at the current position, remembered per title, with optional auto-skip; outro is stored as time from the end, so you don't re-mark it for other episodes.
- After an episode ends a 5-second countdown plays the next one; "Now" or "Cancel"; the last episode does not spin.
- The screen stays on during playback; watch progress is saved on exit.
- Startup watchdog: on-demand 20 s, live 9 s without a first frame reconnects in place once, then switches source (live directly switches to the next channel) — never stuck on "Connecting".
- Buffer watchdog: if playback has produced frames and then stays buffering for 12 s without an error, it reconnects in place, fixing frozen pictures after switching Wi-Fi.
- Live catch-up: `LiveConfiguration` stays 4 s behind the live edge as a buffer; on `BEHIND_LIVE_WINDOW` it calls `seekToDefaultPosition()` back to the live edge (not a full reconnect) and only reconnects if not recovered within 6 s.

### Subtitles

- External srt / ass / vtt; if UTF-8 decoding gives garbled text it retries with GBK.
- On entering on-demand playback it probes the same directory for same-name `.srt / .ass / .vtt` and loads it when found.
- In the player's Subtitles panel you can also enter an http(s) URL, auto-search again, or turn subtitles off.
- Font size 12–44 sp, delay in ±1 s steps (±60 s range), remembered globally.
- The ExoPlayer engine renders plain text only — no styled or bitmap subtitles; the mpv engine natively shows PGS / VobSub bitmap subtitles.

### Live TV & TV guide

- Parses m3u / m3u8 / txt (`#genre#` groups); channels are de-duplicated by URL.
- Group switching, channel favorites (long-press), concurrent speed test, "Available only", **sort by latency**.
- Numeric channel entry: press digits within 1.2 s to jump to that channel number.
- Two live buffer modes: Stable / Low latency (takes effect next time the player opens).
- XMLTV TV guide: today and tomorrow, 8 pages a day (3 hours each) in a "channel × time" grid; the current-time line advances every 30 s and the current programme is highlighted.
- Channel cards show "Now playing"; the guide entry is always present and shows a hint when unconfigured or empty — never a blank screen.
- Source tabs are labelled "· no channels" and the subtitle counts "N sources have no channels", so broken sources no longer look healthy; source load errors are localized (cannot connect / DNS / timeout / 403 / 404 …) instead of raw `Failed to connect to …`.

### Picture-in-picture

- On phones (Android 8+) pressing back during playback enters the system PiP window at 16:9; controls, subtitles and settings panels collapse.
- Returning to the app restores full screen and the original position; not enabled on TV.

### Favorites, history & data

- Favorite on-demand titles and filter by "Watching / Finished / Dropped".
- Up to 60 watch-history entries showing episode and progress; clearable.
- Settings, favorites, live favorites and history can be exported as one JSON snippet and restored by pasting.
- History can be exported as CSV (opens in Excel) or a Markdown table to the clipboard.
- Clearing the image cache only removes posters and network cache; favorites, history, config and settings are kept.

### LAN config & phone remote

- Open "Configure TV from phone" on the TV: a web page starts on port 8899 and a QR code is shown.
- After scanning, the phone can push an API URL, type a search query remotely (sent to the TV and searched), and act as a remote (direction/OK/back/menu, numeric channel entry, previous/next episode).
- The session uses a random token, expires after 5 minutes and stops listening when the page closes, reducing accidental access on the same subnet.
- The player integrates MediaSession and audio focus: system media notifications, Bluetooth keys and voice assistants work; calls or unplugged headphones pause playback; decoding stops when the screen turns off.

### Settings

- API: enter a TVBox JSON URL and "Save & load", or paste a whole JSON from the clipboard.
- Live sources: extra m3u / txt URLs, one per line. The app bundles no sources.
- TV Guide (EPG): enter an XMLTV URL and fetch; a failure does not affect live TV.
- Network: custom request User-Agent with a restore-default button.
- Appearance: Dark / Light / Follow system, applied immediately.
- Language: Follow system + 11 interface languages (English, 简体中文, 繁體中文, Français, Deutsch, Español, Português, 日本語, 한국어, Русский, हिन्दी), chosen from a dropdown in Settings; switching refreshes the UI immediately and is remembered.
- Playback & home: two live buffer modes, toggles for the "Continue watching / Site list" home sections, daily API auto-update toggle.
- Manage sites: pin or hide each site; hiding only affects the home page.
- Configure TV from phone: starts the port-8899 LAN page and shows the QR code.
- Backup & migration: export/import the whole JSON bundle; export history as CSV or Markdown.
- Status: failed sites and counts for this session, last crash log.
- Storage: local usage and clearing the image cache.
- About: version, supported scope, device info and open-source license.

### Stability & privacy

- Global crash guard: uncaught exceptions are written to local `files/last_crash.txt`, viewable and clearable in Settings, never uploaded.
- Focus scaling animation is disabled on low-RAM devices; poster memory cache limited to 18 %, disk cache 64 MB.
- Crash logs, watch history, favorites and settings stay on the device; the app does not request contacts, location or storage permissions.

## Scope & limitations

- `type=3` JS / JAR crawler sites and `parse type=0` WebView sniffing are not supported. This is a shell player and does not include a crawler runtime that executes arbitrary third-party code.
- Player engines: ExoPlayer (default) and mpv (switchable in Settings / on the player page, Android 8.0+). mpv uses `auto-safe` hardware decoding by default (you can switch to software decoding in the mpv control bar and it is remembered); it suits bitmap subtitles and unusual codecs. When software decoding cannot keep up with high-bitrate live streams it switches to hardware decoding first, and after repeated stutter or startup timeout it falls back to Exo keeping your position. mpv depends on libmpv (LGPL/GPL); license and source links are in `NOTICE.md`. Watch history, per-site speed and LAN remote behave identically on both engines.
- 16 KB page devices (some Android 15+ phones): ELF program headers of `libmpv.so` and the ffmpeg libraries are 16 KB aligned; the only remaining 4 KB library is `librtmp-jni.so` inside the media3-rtmp dependency `io.antmedia:rtmp-client` (upstream 3.2.0 frozen since 2021, no aligned release). On 16 KB devices RTMP therefore switches to mpv (ffmpeg's own RTMP) before playback starts, and native link failures during playback are recorded and switched instead of crashing or switching channels in a loop; ordinary 4 KB devices keep Exo's RTMP path. If dlopen of mpv itself fails, the entry is marked and hidden and playback falls back to Exo.
- DLNA casting: not implemented.
- TMDB metadata: off by default (opt-in). When enabled the detail page requests `api.themoviedb.org`; you can supply your own Bearer Token — credentials are never bundled in the APK.
- Multi-user profiles: not supported (list scroll and focus position are restored when going back).

## Installation

Releases provide two packages:

- `TVboxOS-TV-*.apk`: TV / TV box, Leanback launcher, landscape + remote.
- `TVboxOS-Mobile-*.apk`: phone / tablet, normal launcher, portrait + gestures.

Both share the same data layer and player and have identical features; only the manifest and layout differ. With a release keystore configured they are signed with it; otherwise they fall back to the debug signature, suitable for personal use and testing (both packages then share the same signature and can upgrade each other).

> Upgrading from v1.5.0 or earlier (debug-signed) to v1.6.0+ (release-signed) requires **uninstalling the old version first** because the signature changed. From v1.6.0 on, same-signature versions upgrade in place. On first install allow "Install unknown apps".

## Build & test

Requires JDK 17 and Android SDK 34.

To sign a local release build, set four environment variables (CI uses identically named Secrets):

```bash
export TVBOX_STORE_FILE="/absolute/path/tvboxos-release.jks"
export TVBOX_STORE_PASSWORD="keystore password"
export TVBOX_KEY_ALIAS="tvboxos"
export TVBOX_KEY_PASSWORD="key password"
```

Without them, release falls back to the debug signature for local debugging. Build commands:

```bash
./gradlew :app:assembleTvRelease :app:assembleMobileRelease
./gradlew :app:testTvDebugUnitTest     # unit/integration tests (local JVM, no device)
# Network tests run only when TVBOX_TEST_* env vars are provided; skipped by default (no source URLs in the repo)
./gradlew :app:lintTvDebug             # 0 errors
```

The project does not use Room / KSP; persistence is SharedPreferences + `files/data/*.json` for stable builds and a small APK.

## Project layout

```
app/src/main/java/com/tvbox/os/
├── data/   Models · Store · Net · ConfigRepo · CmsApi · CmsParser · LiveApi · Epg · Subtitle · SearchMerge · Repo
│           PlaybackRecovery · PlaybackWatchdog · PlaybackHeaders · PlaybackCache · PlaybackPrefetch · PlaybackLog
├── ui/     MainActivity · Components · theme · screens/*
├── util/   Utils · Crash · Perf · LanConfigServer · NetMonitor · PlaybackLocks
app/src/tv/      TV manifest (LEANBACK_LAUNCHER)
app/src/mobile/  Mobile manifest (LAUNCHER)
docs/index.html  Website (GitHub Pages)
```

## Changelog

### v1.7.4 (refreshed brand icon, playback unchanged)

- Redesigned app icon: dark blue-cyan glass TV with a play button; removed the old "LM / looomix" text that turned into a blur at small launcher sizes.
- Fixed non-standard adaptive icon sizes: old `ic_bg` / `ic_fg` were only 48–192 px and got upscaled to 108–432 px; now generated per mdpi–xxxhdpi at 108 / 162 / 216 / 324 / 432 px with the subject inside the safe zone, uncropped by circle and rounded masks.
- Remade the Android TV launcher banner (320×180); phone and TV visuals now match.
- Only image resources and version number changed; no playback / parsing logic touched. `testMobileDebugUnitTest` 100 tests passed, all four variants built.

### v1.7.3 (real-device regression patch — ten P1/P2 fixes, version unchanged)

- Fixed mpv stuck on "Starting": `mpvReady` (set only after `FILE_LOADED`) was used as a gate, which required loading to get `FILE_LOADED`. The native instance flag `mpvInited` is now the gate.
- mpv startup watchdog: no picture for 8 s → reload in place once; 8 s more → fall back to ExoPlayer from the same position with "mpv start timed out, switched back to ExoPlayer".
- Live startup watchdog tightened to 9 s (on-demand stays 20 s); a second failure no longer loops between reconnect and watchdog — live switches directly to the next channel with a toast, on-demand switches source.
- Watchdog false positives fixed: some live streams stay in `BUFFERING` while producing frames; "first frame rendered or ever READY" now counts as started.
- Fixed the fake "Buffering" overlay and stale loading state.
- New buffer watchdog: frames rendered then 12 s of buffering without error → reconnect in place (Wi-Fi off for 10 s then on recovers within 5 s on a real device).
- Live catch-up: `LiveConfiguration(targetOffsetMs = 4000)`; `BEHIND_LIVE_WINDOW` seeks to the live edge first and reconnects only after 6 s without recovery.
- Network callbacks completed: Wi-Fi ↔ mobile data switches deliver only `onAvailable`; buffering now rebuilds the connection on `onAvailable` too.
- Copy and consistency: source load failures go through localized `friendlyError()`; source tabs labelled "· no channels" and counted in the subtitle; consistent live-ended copy with a new "Next channel" button; unified engine names ("mpv engine" on the Exo player, "Exo engine" on the mpv player).
- Layout: `statusBarsPadding` / `navigationBarsPadding` on both player pages; the mpv control bar is split into two rows.
- mpv defaults to hardware decoding (`auto-safe`, persisted); stutter self-rescue order: software → auto hardware → reload → fall back to Exo.
- Special protocol routing: RTSP goes straight to mpv (no Exo RTSP module); RTMP switches to mpv on 16 KB page devices or when `librtmp-jni` fails; `KernelPolicy` unit tests added (5).
- Tests: new unit tests for the 9 s live startup rule and protocol routing; `testMobileDebugUnitTest` 100 passed, all four variants assembled.

### v1.7.3 (playback stability + full logic review)

- New "Playback stability" features: byte-level resume of truncated streams, on-demand disk cache, layered error self-healing, watchdogs, keep-position source switching, resume after network recovery, Wi-Fi high-performance lock, diagnostic log (see "Playback stability" below).
- Fixed header leaking: `OkHttpDataSource.Factory` merges default headers; each media item now creates its own data source (`PlayerHttpDataSourceFactory`).
- Fixed infinite watchdog reconnect: the "retried" flag was reset on every reload; now reset only on real READY or a user episode change.
- Fixed mpv stuck on "Starting": stream end / stall / hardware-switch paths bypassed the 25 s startup timeout; all go through the same reload path, auto-recovery limited to 2 per URL.
- Fixed the Wi-Fi high-performance lock: missing `CHANGE_WIFI_STATE` permission made `createWifiLock` fail silently; reference counting added.
- Prefetch requests send an explicit length; source failure records keep only the last 7 days, max 200 entries.
- Settings "Clear cache" runs on an IO thread and refreshes actual usage.
- Dead code removed; README aligned with the implementation.

### v1.7.2 (all built-in demo sources removed, pure shell)

- Removed every "load demo source" button and every built-in config, live and EPG address. The product is a shell; users enter addresses they are authorized to access.
- Network parser tests take addresses from `TVBOX_TEST_*` env vars and are skipped otherwise; no third-party source addresses remain in source or repo.
- API load timeout relaxed from 12 s to 30 s (overall 45 s) so large configs load on slow networks; dead links still fall back to cache.
- Full code review fixes: relative HLS key URIs resolved against the playlist directory, decrypt failures reported instead of writing ciphertext; pause/resume race fixed; old player activity finished on engine switch; LAN remote listener kept per page; EPG `+08:00` offsets and gzip size limit; "Follow system" language no longer polluted by switching; DoH falls back to system DNS on failure.

### v1.7.1 (downloads no longer fake success + EPG parsing)

- Downloads validate Content-Type and file headers; web pages, error pages or JSON returned with HTTP 200 are marked failed with a human-readable reason and invalid fragments are removed.
- Sources that are website pages fail immediately instead of silently downloading HTML as media.
- Download queue no longer stalls on early-return branches; all exits settle the task and schedule the next one.
- "Cache this title" adds at most 30 episodes at once and explains "Added the first 30 episodes (N in this source)".
- EPG supports `.gz` sources (auto-decompressed by gzip magic) and numeric channel ids mapped through `display-name`.
- Website copy no longer compares with other projects.

### v1.7.0 (offline downloads / bitmap subtitles / languages / multi-view)

- Offline downloads: HLS segment parsing, AES-128 decryption, merging into a playable file; pause/resume/retry/delete.
- PGS/VobSub bitmap subtitles, multi-language and RTL layout, same-screen multi-view.

Earlier versions: see the Chinese [README.md](README.md) or the git history.

## Playback stability

The playback chain is designed in three layers — "same-source self-healing → keep-position source switch → cross-site fallback". All switches are in Settings → Playback stability:

- **Header pass-through**: supports `url|Referer=...|User-Agent=...`, `#EXTVLCOPT:http-referer=...` and site/channel headers; live channel changes reset headers.
- **Truncated stream recovery**: when a fixed-length response is cut early by the CDN, re-opens from the bytes already read, up to 3 consecutive times, reset as soon as data arrives.
- **On-demand disk cache**: default 512 MB (off / 256 MB / 512 MB / 1 GB / 2 GB); seeking back, replaying or returning to the same episode reads locally; live streams are not cached.
- **Layered errors**: network errors reconnect to the same source from the current position (default 1 try), decode errors try mpv software decoding first, resolve/HTTP errors switch source, DRM/output errors show a clear message.
- **Watchdogs**: 20 s startup timeout reconnects in place once; once ready, 10 s without position/buffer progress is treated as stalled — reconnect first, then switch source.
- **Keep position on source switch**: manual, automatic, cross-site source switches and engine switches all carry the current position and speed; engine switch also carries the resolved URL and headers.
- **Network & power**: optional Wi-Fi high-performance lock while playing; resumes from the current position after network recovery; pauses and saves progress when sent to background.
- **Three buffer profiles**: Data saver 2s/10s, Standard 15s/30s, Stable 30s/120s (min/max); live can still enable low latency separately.
- **Next-episode prefetch** (off by default): direct links only, unmetered networks only, up to 32 MB into the on-demand cache.
- **Diagnostic log**: keeps the latest 200 entries in memory (stage / host+path / error code / reconnect and stall events), exportable from Settings; URL parameters are never logged.

Known limits:

- Cache only applies to on-demand video; disabling takes effect immediately, changing the limit needs an app restart (a cache directory in use cannot be torn down). Sources with one-time signatures that also change host/path will still miss the cache — expected.
- mpv requires Android 8.0+ and complete device ABIs; otherwise playback falls back to ExoPlayer automatically.
- Automatic engine switching is tried only once to avoid ping-ponging between engines; if it still fails you are asked to switch source.
- Release builds are signed with the debug certificate unless a release keystore is configured; suitable for personal use and testing only.

## Privacy

This project collects and uploads no personal information and contains no analytics or ad SDKs.

- Settings, favorites, watch history, intro/outro marks, pinned/hidden sites and crash logs are written only to the app's private directory.
- All network requests (API, live sources, TV guide, subtitles, images) are initiated directly by your actions and point to third-party addresses you entered yourself; how those third parties log requests depends on their own privacy policies.
- The LAN config page listens on port 8899 only while you keep it open and stops when you close it; submitted content is written only to this device.
- Uninstalling the app deletes all of the above local data.

## Disclaimer

This project is a **general-purpose playback shell that contains no content**: it does not bundle, host, recommend or index any films, live streams or API addresses; it only parses and uses third-party sources you enter yourself; it does not execute third-party JS/JAR crawler scripts; there are no accounts, payments or revenue sharing; no personal information is collected or uploaded.

Please use it within the law and note the following:

- Only connect to sources you are **lawfully authorized to access** (self-hosted media servers, licensed services, publicly licensed content). Do not use it to provide works to the public without authorization, rebroadcast broadcast signals without a license, circumvent technical measures, or commercially pirate or resell.
- The legality, safety and licensing of third-party sources are the responsibility of the source operators and yourself; the maintainer does not review, monitor, recommend or endorse them.
- Install only from this repository's Releases and the official website; same-name packages from third-party channels may be repackaged or contain malware and are unrelated to this project.
- The app allows plain HTTP requests; "Configure TV from phone" listens on local port 8899 with only a weak token — use it only on trusted LANs and never expose it to the internet.
- The project is provided "as is" without warranty of any kind; it is free and open source with no support or update obligation. Liability that cannot be excluded by law is not affected by this limitation.
- Code is licensed under the MIT License; this statement does not restrict the MIT License; where they conflict, `LICENSE` governs code licensing matters.

**Full terms (definitions, technical scope, notice-and-takedown, limitation of liability, governing law and dispute resolution) are in [`DISCLAIMER.md`](DISCLAIMER.md).** Downloading, installing or running the app means you have read and agreed to this statement; if not, stop using it and delete all copies. This statement is not legal advice and cannot replace consulting a licensed lawyer about your specific situation.

## License

MIT License, see [LICENSE](LICENSE).