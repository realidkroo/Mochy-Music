# Mochy Music — Engineering Notes & AI Handoff Guide

> **Last updated:** 2026-12-06  
> **Fork (`origin`):** `https://github.com/fk0u/Mochy-Music.git`  
> **Upstream (`upstream`):** `https://github.com/realidkroo/Mochy-Music.git`  
> **Local workspace:** `/Users/kou/Documents/Mochy-Music`  
> **License:** GPL-3.0 (free & open source forever — preserve all credits to Mochy Music, ViviMusic, Metrolist, InnerTube, YouLy Plus, and LRCLIB).

---

## 1. Branch Topology & Current Status

| Branch | Target Platform | Latest Commit | Status |
|---|---|---|---|
| `feat/tv-lite-module` *(current HEAD)* | **Android TV Standalone (`:tv`)** — `com.mochyy.mochymusic.tv` | `c08549df` | Built & pushed. `arm64` & `armeabi-v7a` release APKs **2.6 MB** each. |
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
# Expected: ~2.6 MB for both tv-arm64-release.apk and tv-armeabi-release.apk
```

### Suggested Next Steps for Android TV
1. **Live Device / Emulator QA**: Install `tv-arm64-release.apk` or `tv-armeabi-release.apk` via `adb install -r` on an Android TV / Google TV emulator or real box and verify D-pad focus traversal across Home → Artist → Album → Now Playing → Settings.
2. **Living-Room Screensaver / Audio Visualizer**: Add a lightweight Canvas bar visualizer in Ambient Mode (gated by `!lowPowerMode`).
3. **Optional YouTube Music Account Sync / Cookie Sign-In**: QR-code or device-code sign-in flow so users can sync their YouTube Music library & playlists to TV.
4. **Unit Tests for `:tv`**: Add JVM unit tests for `LrcParser` (word-synced YouLy Plus + `{bg}` + fallback plain text), `buildPersonalizedMixes` (MMR diversity), and `StreamResolver` format selection.
5. **Android TV Leanback Launcher Banner**: Verify `drawable/tv_banner` & launcher metadata look crisp on Android TV home screen.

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

> "We are working on `/Users/kou/Documents/Mochy-Music` (fork `fk0u/Mochy-Music`, upstream `realidkroo/Mochy-Music`). Read `AGENTS.md` and `AI_HANDOFF.md` first. Currently checked out on `feat/tv-lite-module` (Android TV standalone `:tv`, 2.6 MB release APKs) and `feat/macos-desktop` (Desktop app, 3/3 CI green). Always use `JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"` for Gradle. Continue from the Suggested Next Steps in `AI_HANDOFF.md`."
