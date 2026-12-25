<p align="center">
  <a href="README.zh-Hans.md">简体中文</a> | <b>English</b> | <a href="README.zh-Hant.md">繁體中文</a> | <a href="README.fr.md">Français</a> | <a href="README.de.md">Deutsch</a> | <a href="README.es.md">Español</a> | <a href="README.pt.md">Português</a> | <a href="README.ja.md">日本語</a> | <a href="README.ko.md">한국어</a> | <a href="README.ru.md">Русский</a> | <a href="README.hi.md">हिन्दी</a>
</p>

<p align="center">
  <img src="docs/logo.png" width="520" alt="TVbox OS">
</p>

<h1 align="center">TVbox OS</h1>

<p align="center"><b>Android media player shell · bring your own sources · TV & phone</b></p>

<p align="center">TVBox API · Live TV / EPG · Offline downloads · Subtitles / bitmap subs · mpv engine · LAN remote</p>

<p align="center">
  <img src="https://img.shields.io/badge/license-MIT-blue.svg" alt="license">
  <img src="https://img.shields.io/badge/platform-Android%208.0%2B-green.svg" alt="platform">
  <img src="https://img.shields.io/badge/version-1.7.6-orange.svg" alt="version">
  <img src="https://img.shields.io/badge/build-GitHub%20Actions-4c4c4c.svg" alt="build">
</p>

---

An Android media-player shell written in Kotlin + Jetpack Compose: one codebase builds both the **TV** and the **mobile** versions.

It only provides playback. It does not bundle, host or recommend any video content, live sources or API addresses — content appears only after you import your own TVBox API / m3u.

Website & downloads: https://looomix.github.io/TVboxOS/ ｜ Current version 1.7.6 ｜ MIT License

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
- `TVboxOS-Mobile-*.apk`: phone / tablet, normal launcher, portrait + gestures. Split by CPU architecture into 5 phone builds: `arm64-v8a` (recommended for modern phones), `armeabi-v7a` (older 32-bit phones), `x86_64` / `x86` (emulators and x86 tablets), `universal` (all ABIs in one, larger size).

The TV build and all mobile ABI builds share the same data layer and player and have identical features; only the manifest, layout and bundled CPU architecture differ. All mobile builds use the same application ID and signature, so install only one of them per phone. With a release keystore configured they are signed with it; otherwise they fall back to the debug signature, suitable for personal use and testing (all packages then share the same signature and can upgrade each other).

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
./gradlew :app:assembleTvRelease
./gradlew :app:assembleMobileRelease -PmobileAbiSplits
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

### v1.7.6 (full code-review bug fixes)

- Kernel switching no longer loses the episode: Exo ⇄ mpv now pass the current line / episode index, so the mpv page, history and resume after switching back no longer point at the episode the player was launched with.
- Offline downloads: a cancelled old task can no longer overwrite the state of a retried / removed task (HLS pause and failure handlers now check the task is still downloading, same as HTTP); HLS resume counts from the real resume base and persists the segment index after every segment, so a stale index can no longer skip or duplicate segments.
- Subtitles: fixed the cue lookup that skipped a long cue when it overlapped shorter ones.
- Config reload: a superseded reload no longer reports success, so "load & save" can no longer save a new URL while an old config takes effect.
- Live favourites tolerate one malformed record instead of wiping the whole list.
- Relative cover URLs keep the API's non-default port when resolved.
- TMDB: a user-supplied v3 API key is sent as `api_key` (only v4 tokens go to Authorization); changing the EPG timezone offset re-parses the guide immediately.
- Detail page: after returning from the player the selected line and "Continue ep N" follow the history; Browse retries the last selected category; a cancelled cross-source search no longer wedges its busy flag.
- `versionCode` 25 / `versionName` 1.7.6; 106 unit tests pass with 0 failures (97 executed + 9 network tests skipped).

### v1.7.5 (operation-detail pass — 27 UX fixes + mpv engine root-cause fixes)

- Unified back-key rules on both players (Exo / mpv, phone / TV): panel open → close panel; controls open → hide them and show "press back again to exit"; otherwise exit. The mpv player page had no BackHandler at all — BACK used to quit the whole app, and the EPG guide and detail-page panels had the same leak.
- Control bar auto-hides after 4.5 s (stays while paused, a panel or an error is shown); seek boundary / channel-switch echo / numeric channel input are light OSD hints instead of a full-screen error overlay.
- TV remote: when the controls appear the first focus lands on the back button (or on the first chip when opened with OK, so double-OK never exits by accident); episode up/down needs a second press within 1.6 s; shared focus outline added to plain rows, switches and dropdown options.
- Page state memory (ScreenMemory): coming back from a detail page restores category / page / loaded list / search results / scroll position on Browse, Search, Live and Mine — no re-fetch and no re-search of every site; returning from the player refreshes "Continue ep N" and the favourite state on the detail page.
- Destructive actions ask for confirmation (delete download, clear finished, clear search history); re-searching the same keyword keeps the old results on screen instead of flashing a skeleton; toasts dismiss themselves after 4.5 s; a successful config load no longer pops the Settings page.
- Multi-view: system-bar insets and remote-focusable audio buttons; live speed test probes up to 200 channels concurrently and says when the list was truncated.
- Fixed a Compose race: after a failed switch / fallback the effect could read a null URL snapshot and stay stuck on "connecting to source…" forever.
- mpv engine: initialise libmpv only after the SurfaceView surface exists (fixes "Missing surface pointer" → VO never configures → no picture → startup timeout); disable FFmpeg's HLS keepalive probe via `stream-lavf-o=…,http_persistent=0` (this CDN answers 400 to the probe on every segment); replace the fixed 8 s startup timeout with a 20 s progress-aware watchdog — keep waiting while mpv still emits native log messages, reload once when stalled, then fall back to Exo. Verified on device: mpv starts the slow HLS source in ~8 s and plays in real time; verbose diagnostics removed (warnings/errors only).
- `versionCode` 24 / `versionName` 1.7.5.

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

Earlier versions: see the Chinese [README.zh-Hans.md](README.zh-Hans.md) or the git history.

### v1.6.9 (live list de-duplication + group name cleanup)

- When one channel carried dozens of fallback URLs (39 for Dragon TV, 31 for CCTV-1), the list used to render dozens of duplicate cards with the same name; now only the first entry per channel name is kept — 4,089 channels dropped to 2,274, and the TV guide no longer shows duplicate rows.
- txt sources whose group line uses a full-width comma (`【卫视频道】，#genre#`) left a trailing "，" in the group name; it is now stripped.
- Also fixed `load()` where `distinctBy { it.url }` only ran on the txt branch and not on the m3u branch.

### v1.6.8 (clickable guide channels + English channel-name mapping)

- Tapping a channel name (logo/name on the left) in the TV guide now switches straight to that channel instead of going back to the list to find it.
- EPG now maps 25 common English channel names to Chinese ones (Hunan TV → 湖南卫视, Beijing Satellite TV → 北京卫视, Jiangsu Satellite TV → 江苏卫视, etc.), so sources with only English names can match a Chinese programme guide.
- Also fixed the website's TV APK download link pointing at an old tag.

### v1.6.7 (direct delete on the Me tab + EPG matching fixes)

- On the "Me" tab, long-pressing a favorite poster removes it immediately (with a toast showing the title), without opening the detail page.
- Each watch-history row now has a "✕" delete button while "Clear watch history" stays at the bottom; favorites and history are local and refresh instantly.
- EPG channel matching improved: `tvg-id` values like `CCTV10.cn@SD` are shortened piece by piece to match XMLTV's `CCTV10`; suffixes such as "(720p)" and "HD" are stripped before normalized matching.

### v1.6.6 (detail page back button)

- The detail page poster now extends behind the status bar, and the back button is shifted down by the status-bar height so the system bar no longer covers it (previously only the system back gesture worked).

### v1.6.5 (list poster fix)

- JSON CMS sites now request `ac=detail` first for list pages: Apple CMS `ac=list` often omits `vod_pic`, leaving a whole list page with blank posters; `detail` returns both covers and pagination.
- Unavailable sites still show a readable reason and retry button per v1.6.4.

### v1.6.4 (list failures no longer disguised as empty categories)

- When a CMS site is unreachable or times out, `CmsApi.list` now throws a readable exception ("Site did not respond — it may be offline" / "Request timed out — the site may be offline") instead of returning an empty list.
- The site browser now distinguishes "this category is really empty" from "the site request failed", showing the reason and a "Retry" button instead of a generic "No content in this category".

### v1.6.3 (real-device UI polish)

- Added status-bar padding across Live TV / Me / Settings / Site browser / Search / Detail / TV guide so titles are no longer clipped by the status bar (reproduced and verified on an Android 17 device).
- On Settings, focusing an input shrinks the page with the keyboard (`adjustResize` + IME padding); after dismissing the keyboard the title and content stay in place.

### v1.6.2 (real-device UX fixes)

- Fixed the whole page being pushed up when the soft keyboard opens and the title getting stuck under the status bar after going back (input pages use `adjustResize` and scroll containers get IME padding).
- On player errors, subtitle/settings sheets now collapse automatically so the error message no longer covers the panel.
- Playback failure messages drop raw `ERROR_CODE_*` codes and keep only actionable localized text; raw codes go to the log.
- Buffering / starting now shows a centered "Buffering…" label instead of a tiny spinner in the top-right corner.
- First-run guide: after entering a live source URL it now tells you to tap "Live only" to load it.

### v1.6.1 (stability & cleanup)

- Fixed LAN remote commands calling the player on an HTTP thread; everything dispatches to the main thread so cross-thread ExoPlayer access no longer throws.
- Fixed the QR-code port reading `-1` before the LAN config server started; the scan URL is now always valid.
- Fixed "switch line / channel" staying black when two lines share the same playback URL and no reload happened (added a load sequence counter).
- Player data source now uses `DefaultDataSource`, dispatching by scheme across http / rtmp / udp / local files, so RTMP links and local files no longer always fail.
- Parse failures now distinguish "web share page" from "direct link": share pages show "needs site parsing — switch line" instead of an ExoPlayer error code.
- Overall timeouts added to parsing and CMS calls (list / detail / search 12 s, per-site search 10 s, parse API 5 s), so bad sites cannot freeze the UI.
- Network layer rejects non-2xx responses and caps a single response at 16 MB, so huge responses cannot exhaust memory.
- Live speed tests use bounded concurrency (32), cutting 200 channels from 30+ s to single digits; the player reuses the channel list just fetched by the Live tab instead of downloading 400 KB again.
- Home now explains clearly when the config contains only JS crawler sites instead of showing an empty site section.
- Storage layer has an initialized guard: reads/writes of favorites/history before init return safely; cache clearing prefers Coil's DiskCache instead of deleting a directory in use.
- The crash guard terminates the process when no outer handler exists instead of leaving a half-dead state after swallowing an exception.
- Android system backup disabled (`allowBackup=false`); data stays only in the app's private directory.
- Removed unused components and fields (`Chip` / `Dot` / `Tag` / `quickSearch` / `spider` / `ext` / `UiMemory.clear` / `Repo.loading`).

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