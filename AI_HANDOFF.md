# Mochy Music — Engineering Notes & AI Handoff Guide

> **Last updated:** 2026-12-07\
> **Fork (`origin`):** `https://github.com/fk0u/Mochy-Music.git`  
> **Upstream (`upstream`):** `https://github.com/realidkroo/Mochy-Music.git`  
> **Local workspace:** `/Users/kou/Documents/Mochy-Music`  
> **License:** GPL-3.0 (free & open source forever — preserve all credits to Mochy Music, ViviMusic, Metrolist, InnerTube, YouLy Plus, and LRCLIB).

---

## 1. Branch Topology & Current Status

| Branch | Target Platform | Latest Commit | Status |
|---|---|---|---|
| `feat/tv-lite-module` *(checked out)* | **Android TV Standalone (`:tv`)** — `com.mochyy.mochymusic.tv` | Upstream `main` integrated at `e5f57d49` through merge `4e2bb356` | Includes navigation and playback recovery. See the TV verification record below. |
| `feat/macos-desktop` | **Desktop (`:desktop`)** — macOS (arm64 & x64) + Windows (x64) | `bb0b9819` | Built, tested & pushed. GitHub Actions CI **3/3 GREEN**. |
| `feat/lightweight-android-tv` | Upstream Android app lightweight TV optimizations | PR #475 | PR opened upstream. |

> **Important:** `feat/tv-lite-module` and `feat/macos-desktop` are independent feature branches forked from upstream base. Always check `git branch` before making edits so TV changes stay on `feat/tv-lite-module` and Desktop changes stay on `feat/macos-desktop`.

---

## 2. Non-Negotiable Project Rules (`AGENTS.md`)

1. **Preserve `AGENTS.md` and all upstream credits/GPL-3.0 headers** (Mochy Music by `realidkroo`, ViviMusic, Metrolist, InnerTube, YouLy Plus, LRCLIB).
2. **No ads, no paywalls, no telemetry.**
3. **Never commit secrets or `local.properties`.**
4. **Always disclose AI assistance and exact verification commands/tests run** when opening any PR.
5. **Confirm with the user before opening upstream PRs.**
6. **Update this handoff and the relevant project docs for every change.** Record implementation, verified checks, and open work.

---

## 3. Track A — Android TV Lite (`:tv` on `feat/tv-lite-module`)

### Architecture & Design Constraints
- Designed specifically for **1–2 GB RAM Android TV boxes** (including 32-bit `armeabi-v7a`) and modern Google TV / OLED TVs.
- **No heavy dependencies** (no Hilt, no Room, no ShazamKit, no FFmpeg). Uses Compose Material 3, Coil 3 (downsampled artwork + `onTrimMemory` cleanup), DataStore Preferences, ExoPlayer Media3 (`15s/30s` compact buffer), and `:providers:innertube`, `:providers:youlyplus`, `:providers:lrclib`.
- **100% 10-foot D-pad navigable** (`Modifier.tvFocusable`), overscan safe margins (`TvSpace.OverscanX = 40.dp`, `TvSpace.OverscanY = 24.dp`), **OLED burn-in pixel shift** every 60s, and **`LowPowerMode`** toggle (auto-enabled on `ActivityManager.isLowRamDevice`, disables blur/scaling/60fps lyric interpolation).

### Completed Upgrades (as of `c08549df`)
- **Stream Engine v2** (`tv/src/main/kotlin/com/mochyy/mochymusic/tv/playback/StreamResolver.kt`):
  - Client priority: `VISIONOS` (with `visitorData` refresh) → `IPADOS` → `ANDROID_VR_1_65_10` → `ANDROID_VR_1_61_48` → `ANDROID_VR_1_43_32` → `ANDROID_VR_NO_AUTH` → `IOS` → `ANDROID_NO_SDK`.
  - Validates stream URLs via `Range: bytes=0-0` probe and omits browser `Origin`/`Referer` headers on native app clients (`client.isNativeApp`).
  - Exposes `formatBadge` (`OPUS 160K`, `AAC 256K`) and `sourceLabel`.
- **Zero-Bloat Hardware Audio FX DSP** (`tv/src/main/kotlin/com/mochyy/mochymusic/tv/playback/TvAudioEffectsEngine.kt`):
  - Binds Android native `Equalizer`, `BassBoost`, `Virtualizer`, and `LoudnessEnhancer` directly to `ExoPlayer.audioSessionId`.
  - 6 presets (`FLAT`, `BASS_BOOST`, `TV_VOCAL`, `CINEMA`, `ACOUSTIC`, `LATE_NIGHT`), Spatial Virtualizer toggle, and +4.5 dB Loudness Normalization Boost persisted in `TvStore`.
- **MediaSession Integration** (`tv/src/main/kotlin/com/mochyy/mochymusic/tv/playback/TvPlaybackController.kt`):
  - Exposes `androidx.media3.session.MediaSession` (`mochy_tv_session`) with full `MediaMetadata` (title, artist, album, artwork URI) so Android TV system Now Playing card & hardware remote keys work seamlessly.
- **YouLy Plus Default Lyrics + 60fps Living-Room Karaoke** (`TvModels.kt`, `TvNowPlayingScreen.kt`):
  - Waterfall: **YouLy Plus** (default) → **LRCLIB** → **YouTube Music**.
  - Word-level `<mm:ss.SSS>` parsing (`LyricWord`) + `{bg}` / `{agent:...}` support.
  - 60fps `withFrameNanos` clock interpolation (paused when `lowPowerMode` is on), spring alpha/scale transitions, **alpha-mask edge fade** (`CompositingStrategy.Offscreen` + `BlendMode.DstIn` — no black scrim bars), clickable lyric seek, provider switcher, and `-0.25s`/`+0.25s` sync offset.
- **Full Artist Page & Detail / Search Upgrades**:
  - `TvArtistScreen.kt`: Ambient blurred banner, circular avatar, Follow/Unfollow (persisted), Play Top Songs, Shuffle, Top Songs list, Albums & Singles/EPs carousels.
  - `TvDetailScreen.kt`: `SINGLE`/`EP`/`ALBUM`/`PLAYLIST` badge classification, Save to Library toggle, clickable Artist jump.
  - `TvSearchScreen.kt`: Parallel `async` search across Artists, Songs, and Albums + Android TV Voice Search.
- **Home Personalized Mixes, Library & Brand Polish**:
  - `TvHomeScreen.kt`: On-device Personalized Mixes (*Daily Mix*, *Discover Mix*, *On Repeat*, *Favorites Shuffle*) with MMR artist diversity cap + Hero spotlight with *View Artist*.
  - `TvLibraryScreen.kt`: Liked Songs, Followed Artists, Saved Albums & Playlists, Recently Played.
  - `TvTheme.kt`: Official Canvas vector `MochyBrandMark` + `TvAmbientBackdrop` (160px decode + blur, disabled in `LowPowerMode`).
  - `TvSettingsScreen.kt`: Hardware Audio FX Lab + device diagnostics (Model, Android API, Low-RAM flag, DSP Session ID).
- **CI Workflow**: `.github/workflows/tv-release.yml` builds and uploads `armeabi-v7a`, `arm64-v8a`, and `universal` release APKs.

### TV Build & Verification Commands
```bash
cd /Users/kou/Documents/Mochy-Music
JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" \
  ./gradlew :tv:compileArm64DebugKotlin :tv:assembleArmeabiRelease :tv:assembleArm64Release --no-daemon

ls -lh tv/build/outputs/apk/*/release/*.apk
# Report the size of the APKs produced by the current build.
```

### Android TV Production Roadmap

Scope is the standalone TV app and its phone playback reference. Assume one active listener per device on Android TV or Google TV, including 1–2 GB boxes.

| Phase | Work | Acceptance |
|---|---|---|
| 1. System media | Connect the existing player to a Media3 foreground playback service. Publish media controls and metadata and open Now Playing from the notification. Keep remote skips on the same queue as the TV player. | From Home, ongoing audio has a foreground service and a media notification. Play, pause, previous, and next affect the same session. Opening the notification reaches Now Playing. Confirm idle playback produces no notification. |
| 2. Remote-first UX | Use Home, Explore, and Library in the top menu and open Profile & Settings from the profile icon. Give Now Playing a dedicated screen with Back and open the active session from Continue Listening on Home. Keep full-screen Ambient Mode, preserve the previous page, restore focus, and cancel obsolete searches. | Complete Home → Explore → Artist → Album → Now Playing and open Profile & Settings using D-pad and Back. Long titles fit the player controls, focus stays visible, and Ambient Mode remains usable in Low-Power Mode. |
| 3. Playback and mobile parity | Restore the queue and position after a process restart. Record history once playback actually starts. Keep provider failures recoverable and add opt-in lightweight visualizer work after profiling. | Pause, reconnect, and resume a saved queue without silently autoplaying after restart. Validate unavailable tracks, no network, and repeat and shuffle at queue boundaries. |
| 4. Release gate | Add parser and queue regression coverage, profile low-RAM play and browse, and verify optimized APKs on emulator images and with authorized device coverage. | Test launcher visibility, system controls, media notification, long background playback, and memory on supported Android versions. Record which launchers expose a Now Playing card and which expose only system media controls. |

Phase 1 and the first two remote UX changes are implemented locally. An Android 15 emulator verified that idle playback produced no media notification, active playback published one, audio kept playing after Home, and the system Next command advanced the TV queue. TV launcher presentation and the remaining acceptance cases still need runtime coverage. The phone reference is `app/src/main/kotlin/com/mochyy/mochymusic/playback/MusicService.kt`. Its platform-specific widgets, account sync and library browsing require separate feature work.

Phase 3 restores the last TV queue and position in a paused state. The saved snapshot keeps up to 200 tracks around the current song, checkpoints every 10 seconds during playback, and saves the exact position on pause. Play and Retry request a fresh stream. History records a track after audio actually starts. The snapshot tests cover queue bounds, checkpoint precision, and restoring playback options. Queue editing, visualizer work, and device coverage remain open.

### Local Changes and Verification

The latest top menu has **Home**, **Explore**, and **Library**, with a circular shortcut to **Profile & Settings**. Explore combines search and new releases. Now Playing opens when selecting a track, from **Continue Listening** on Home, or from the system media notification. See [Android TV development and verification](docs/android-tv.md) for owning files, test commands, verified results, and remaining checks. Keep physical TV testing off unless the user changes the current restriction.

The upstream sync kept `:providers:innertube`, `:providers:lrclib`, and `:providers:youlyplus` from the TV branch. Upstream removed these Gradle projects, and `:tv` still imports and builds against them directly. The sync kept upstream's mobile module configuration.

---

## 4. Track B — Flagship Desktop App (`:desktop` on `feat/macos-desktop`)

### Key Implemented Systems (as of `bb0b9819`)
- **Official Mochy Brand UI**: 1:1 Android parity (`HomeTopGlow` with seamless bottom fade, `MochyHeroCarousel`, `MochySeekBar`, `MochyAudioFormatBadge`, full-bleed Artist / Album / Single & EP / Mix pages, clickable artists everywhere, dark macOS title bar, branded `660×420` macOS DMG).
- **Studio Audio Engine v7** (`desktop/native/macos/MochyAudioHelper.swift`, universal `x86_64` + `arm64`, ~363 KB):
  - 64-bit internal DSP inside `MTAudioProcessingTap`: 10-band ISO parametric EQ (`31Hz..16kHz`), 85Hz sub-bass low-shelf, M/S spatial stereo widener, Schroeder 4-comb+2-allpass studio reverb, 8D orbital binaural panner, RMS loudness normalization, anti-pop ramp, true-peak soft-knee limiter, 16-band `vDSP` FFT spectrum, and HE-AAC end-of-track guard.
  - Cross-Xcode compatibility (`#if compiler(>=6.2)` for `MTAudioProcessingTapCreate`).
- **4-Stage On-Device ML Recommendations + Persistence**:
  - `LatentVectorIndex` (MF + Annoy), `AudioSpectralCnn`, `MusicKnowledgeGnn` + `SessionTransformer`, `BartContextualBandit`, `PersonalizedMixGenerator` (live YouTube Radio expansion + MMR artist diversity + 5 auto-generated Mix Playlists with 2×2 collage covers, persisted to `ml_state.json`).
- **YouLy Plus Default Lyrics**: Pure-JVM `:providers:youlyplus` + 60fps word-by-word karaoke + `BlendMode.DstIn` alpha-mask edge fade + LRCLIB & YouTube Music fallbacks.
- **100% Reliable 2 MB Byte-Range Chunked Downloader**: `DesktopDownloadManager.kt` + `DesktopDownloadsScreen.kt`, exports to `~/Music/Mochy Music` with FFmpeg metadata tags, `Semaphore(2)`, Cancel/Retry, Reveal in Finder.
- **System Integration & Diagnostics**: Native macOS Top Menu Bar / Windows System Tray (`Tray`), in-app Top Bar (`←`/`→`, `⌘[`/`⌘]`), session resume, Library search filter, persistent `DesktopLogger.kt` + live viewer & Export to Desktop.
- **CI**: `.github/workflows/desktop-release.yml` — **3/3 GREEN** (`Windows x64`, `macOS Apple Silicon arm64`, `macOS Intel/AMD x64`).
- **Tests**: `PlaybackSmokeTest`, `DownloadSmokeTest`, `RecommendationEngineTest` (all passing).

---

## 5. Local Dev Environment & Hard-Won Gotchas

- **OS / Arch**: macOS 15.8.2 (`x86_64`).
- **JDK 21**: Always prefix Gradle commands with:
  ```bash
  JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
  ```
- **Android SDK**: `/Users/kou/Library/Android/sdk` (configured in untracked `local.properties`).
- **Known Pitfalls Already Solved (Do Not Regress)**:
  1. **Lyrics edge fade**: Never draw opaque black gradient rectangles over lyrics — always use `Modifier.graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)` + `drawRect(..., blendMode = BlendMode.DstIn)`.
  2. **`googlevideo.com` 403 / throttling**: Never download with a single unbounded GET; use 2 MB byte-range chunks (`Range: bytes=start-end`) and omit `Origin`/`Referer` for native app clients (`VISIONOS`, `ANDROID_VR`, `IOS`).
  3. **macOS Xcode 16 vs Xcode 26 Swift SDK**: Keep `#if compiler(>=6.2)` guard around `MTAudioProcessingTapCreate` in `MochyAudioHelper.swift`.
  4. **Subprocess stdout/stderr deadlock**: Always set `ProcessBuilder.Redirect.DISCARD` when invoking `ffmpeg`/`afconvert` without draining pipes.
  5. **Android TV `Virtualizer` deprecation warning**: `android.media.audiofx.Virtualizer` emits a deprecation warning on compileSdk 37 but remains the broadest compatible API down to `minSdk = 24` TV boxes; keep `runCatching` around all `audiofx` calls since cheap TV boxes occasionally throw on unsupported effects.

---

## 6. Quick Kickoff Prompt for Next AI

> We are working on `/Users/kou/Documents/Mochy-Music` (fork `fk0u/Mochy-Music`, upstream `realidkroo/Mochy-Music`). Read `AGENTS.md`, `AI_HANDOFF.md`, and `docs/android-tv.md` first. Verify the checked-out branch and preserve the local working-tree changes. For TV work, continue from the Android TV Production Roadmap and the open checks in the TV guide. Use `JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"` for Gradle. Update the handoff and the relevant docs after every change.
