# Mochy TV development

Mochy TV is the standalone Android TV app in `:tv`. Use `feat/tv-lite-module` for TV work. Read [AGENTS.md](../AGENTS.md) and [AI_HANDOFF.md](../AI_HANDOFF.md) before editing, then update both the handoff and this guide for each TV change.

## Upstream sync

Merge `4e2bb356` integrates `upstream/main` at `e5f57d49`. The TV build still needs `:providers:innertube` for browsing and playback and `:providers:lrclib` and `:providers:youlyplus` for lyrics. The merge retains these projects and includes them in Gradle alongside the upstream mobile modules. This affects the future PR diff because upstream `main` deleted these provider directories. [`settings.gradle.kts`](../settings.gradle.kts) · [`tv/build.gradle.kts`](../tv/build.gradle.kts)

## Navigation and playback

- The top bar has **Home**, **Explore**, and **Library**. The circular profile icon on the right opens **Profile & Settings**. **Back** returns to the previous browse page. [`MainActivity.kt`](../tv/src/main/kotlin/com/mochyy/mochymusic/tv/MainActivity.kt)
- **Explore** includes text and voice search, recent searches, and a carousel of new releases when no search is active. **Clear** returns to discovery, and **Retry** reloads unavailable releases. [`TvSearchScreen.kt`](../tv/src/main/kotlin/com/mochyy/mochymusic/tv/ui/TvSearchScreen.kt)
- **Now Playing** opens as a standalone screen when a track is selected, from **Continue Listening** on Home, or from the system media notification. **Back** returns to browsing. The Home card appears when the player has a current track, including a restored session. [`TvHomeScreen.kt`](../tv/src/main/kotlin/com/mochyy/mochymusic/tv/ui/TvHomeScreen.kt) · [`TvPlaybackService.kt`](../tv/src/main/kotlin/com/mochyy/mochymusic/tv/playback/TvPlaybackService.kt)
- On restart, the last track and up to 200 queue entries return paused. The app saves progress at 10-second intervals during playback and saves the current position on pause. **Play** or **Retry** obtains a fresh stream. Playback history records a track when audio starts. [`TvPlaybackSnapshot.kt`](../tv/src/main/kotlin/com/mochyy/mochymusic/tv/data/TvPlaybackSnapshot.kt) · [`TvPlaybackController.kt`](../tv/src/main/kotlin/com/mochyy/mochymusic/tv/playback/TvPlaybackController.kt)

## Verification

```bash
JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" \
  ./gradlew :app:compileArm64FossDebugKotlin :tv:assembleX86_64Debug \
    :tv:testArmeabiDebugUnitTest :tv:lintVitalArmeabiRelease
```

Before the upstream sync, the local navigation build passed the phone Kotlin compilation and produced the TV x86_64 debug APK. All three playback snapshot tests passed. The `armeabi-v7a` release lint report found no issues. The test report is under `tv/build/test-results/testArmeabiDebugUnitTest/` and the APK is under `tv/build/outputs/apk/x86_64/debug/`.

After the sync to `e5f57d49`, Gradle confirmed that the TV debug APK and the three snapshot tests were up to date, and the TV `armeabi-v7a` release lint report again found no issues. The post-sync phone Kotlin compilation was still running when this verification record was written.

The earlier Android 15 emulator session encountered system UI stalls and failed to resolve `music.youtube.com`. Full runtime coverage of the latest navigation and playback recovery remains open. Physical TV testing is outside the current scope.

On a stable emulator, verify Home → Explore → Library with the D-pad, open Profile & Settings and return with Back, then open Now Playing from a track and from Continue Listening. For recovery, pause a song, stop and reopen the app, confirm the queue and position return paused, and verify Play resumes with a fresh stream. Check the current ARM release package separately from the debug build.
