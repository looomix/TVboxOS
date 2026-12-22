# Third-Party Component Notices

This project is released under the MIT License, but it includes the following third-party components whose license obligations apply separately.

## libmpv (optional playback engine)

- Component: `dev.jdtech.mpv:libmpv:0.5.1` (Android wrapper for the mpv native library)
- Purpose: enabled when the "mpv" engine is selected in Settings or on the player page; the default engine is ExoPlayer and mpv is not loaded then.
- License: mpv upstream is GPL-2.0-or-later; under some build configurations its libraries may be distributed under LGPL-2.1-or-later. The exact terms for the Android package `dev.jdtech.mpv:libmpv` are governed by its distribution repository.
- Source: mpv upstream source is at https://github.com/mpv-player/mpv ; the Android wrapper is at https://github.com/jdtech/linux-native .
- Distribution note: if you redistribute an APK containing the mpv engine, you must verify the dependency's actual license and comply with its obligations (include the license text and instructions for obtaining the corresponding source). For a pure MIT distribution, remove the dependency and `MpvPlayerActivity` from `app/build.gradle`; engine switching in Settings will then be unavailable.

## TMDB

- Metadata comes from The Movie Database (TMDB). It is disabled by default and only requests `api.themoviedb.org` when the user enables it manually.
- TMDB's terms of service require API key users to comply with its attribution requirements; this project bundles no production API key.

## Other

- ExoPlayer / Media3, OkHttp, Coil, Compose and other AndroidX and Kotlin ecosystem components are distributed under their respective licenses.
- This project provides no media content; all playback addresses are supplied by the user.
