<img width="7956" height="4176" alt="Frame 67" src="https://github.com/user-attachments/assets/db6900d0-75e9-4a81-9071-dd74e6749d71" />

<div align="center">

  <h1>Mochy Haxed</h1>

  <sub>An offline-first & self-hosted <b>Navidrome / OpenSubsonic</b> fork built on top of <a href="https://github.com/realidkroo/mochy-music">Mochy Music</a> by <a href="https://github.com/realidkroo">realidkroo</a> (GPL-3.0).</sub>

  <br /><br />

  <div style="display: flex; gap: 0.5rem; align-items: center;">
    <a href="https://github.com/Wincohax/Mochy-Haxed/releases"><img src="https://shieldcn.dev/github/downloads/Wincohax/Mochy-Haxed.svg?mode=dark&radius=999&font=geist&split=true&height=28&fontSize=13&labelColor=1e1e2e&labelTextColor=ffffff&color=313244&valueColor=ffffff&logoColor=fab387" alt="Downloads counter" /></a>
    <a href="https://github.com/Wincohax/Mochy-Haxed/stargazers"><img src="https://shieldcn.dev/github/stars/Wincohax/Mochy-Haxed.svg?mode=dark&radius=999&font=geist&split=true&height=28&fontSize=13&labelColor=1e1e2e&labelTextColor=ffffff&color=313244&valueColor=ffffff&logoColor=f9e2af" alt="Stars counter" /></a>
    <a href="https://github.com/Wincohax/Mochy-Haxed/releases"><img src="https://shieldcn.dev/badge/Android-8.0%2B-313244.svg?mode=dark&radius=999&font=geist&split=true&height=28&fontSize=13&labelColor=1e1e2e&labelTextColor=ffffff&color=313244&valueColor=ffffff&logo=android&logoColor=94e2d5" alt="Android 8.0+" /></a>
    <a href="https://github.com/realidkroo/mochy-music"><img src="https://shieldcn.dev/badge/Upstream-Mochy%20Music-313244.svg?mode=dark&radius=999&font=geist&split=true&height=28&fontSize=13&labelColor=1e1e2e&labelTextColor=ffffff&color=313244&valueColor=ffffff&logo=github&logoColor=cba6f7" alt="Upstream Mochy Music" /></a>
  </div>
</div>

---

## What is Mochy Haxed?

**Mochy Haxed** is a personal fork of [Mochy Music](https://github.com/realidkroo/mochy-music) tailored for **local device libraries** and **self-hosted Navidrome / OpenSubsonic servers**, while keeping the features that make Mochy great.

### What's different from upstream Mochy Music?

- **Offline-first & clutter-free:** Online recommendations, Discover feeds, third-party streaming import services, and the online Module Store are removed so your own music stays front and center.
- **Full built-in Navidrome / OpenSubsonic client:**
  - Connect any Navidrome or OpenSubsonic server (public HTTPS, Tailscale, or LAN HTTP) with masked passwords and stream quality selection (Original/Raw, FLAC, Opus 192, MP3 320, MP3 192).
  - Browse your server natively in **Library → Navidrome** (Albums with sorting & pagination, Artists with bio & top songs, Playlists with create/rename/delete, Starred, and Genres) plus live Search and personal Home shelves.
  - Direct playback by track ID, live offline download indicators, offline cached playback, Crossmix/Audio Analysis support, OpenSubsonic synced lyrics (`getLyricsBySongId.view`), and `/rest/scrobble.view` Now Playing & play-count scrobbling.
  - **Automatic cover art re-signing:** Stored Navidrome artwork URLs are automatically re-signed to your current server address and credentials (with offline disk-cache fallback), so Home & Library covers keep loading after changing server URLs, switching LAN HTTP ↔ HTTPS, or rotating passwords.
  - **Strict local-file-to-Navidrome sync:** Matches phone audio files against your Navidrome server strictly by Title + Artist + Album + Duration (handling Navidrome composer suffixes, mojibake ID3 tags, and multi-artist tags). Matched songs merge into one entry across Home & Library, play straight from your local phone file with zero streaming (falling back to Navidrome if the file is ever deleted), show as already available offline (skipping/clearing duplicate downloads), and keep likes and scrobbles synced two-way. Trigger anytime from **Library → Navidrome → Sync local files**.
- **Navidrome-first account identity:** Uses your signed-in Navidrome account across the app, falling back cleanly to a **Guest / Offline** account when signed out.
- **Navidrome Listen Together + self-hostable `/l2g` relay:** Sync playback with friends over Local Wi-Fi, any generic third-party `/l2g` server, or right alongside your own Navidrome server using the zero-dependency Python relay in [`server/navidrome-l2g/`](server/navidrome-l2g/README.md).
- **Keeps Mochy's best features:** Synced lyrics (OpenSubsonic, offline `.lrc`, bundled providers, and on-device auto-sync), Discord RPC, Last.fm / Libre.fm / ListenBrainz scrobbling, Audio Lab FX, Crossmix, and local offline `.zip` skins/effects.

---

## Finding and queuing songs

Open **Library → Navidrome → Starred** and tap **Filters** to narrow your favorites by artist, album, genre, year, availability, format, duration, or play count. Switch between list and grid views, or sort by **Date starred** to find recent favorites.

- **Tap a song** to play it. **Long-press** a song or tap **⋮** on its row to open the menu in Navidrome, search results, your library, and playlists.
- **Play next** puts the song immediately after the current track. **Add to queue** puts it after songs you’ve already queued.
- Choose **Select** to pick several songs. In Starred, **Select all** applies to the filtered results, so you can queue, download, or add just those songs to a playlist.
- Navidrome downloads wait for an active local file sync to finish and skip songs already on your phone or queued for download.

## Connecting your Navidrome server

1. Open **Settings → Integrations → Navidrome** (or tap your profile avatar in the top-right → **Connect Navidrome**).
2. Enter your Navidrome server URL, username, and password.
3. If your server is on your local network / Tailscale (`192.168.x.x`, `10.x.x.x`, `100.x.y.z`, `.local`, `.ts.net`, etc.) or uses plain `http://`, enable **Local network & Tailscale** (and **Allow HTTP** if needed) under **Settings → Security & privacy**.
4. *(Optional)* To host **Listen Together** rooms on your own Navidrome domain, see [`server/navidrome-l2g/README.md`](server/navidrome-l2g/README.md).

## Building from source

Make sure you have **JDK 21** and the **Android SDK** (compileSdk 37, NDK 27, CMake 3.22.1) configured in `local.properties`, then run:

```bash
./gradlew :app:assembleArm64FossDebug
```

See upstream build notes at [mochy.fun/wiki](https://mochy.fun/wiki/#build).

---

## These incredible projects helped Mochy a ton, check them out!

| Project | Creator | Why |
| --- | --- | --- |
| [Mochy Music](https://github.com/realidkroo/mochy-music) | [realidkroo](https://github.com/realidkroo) | Original app that Mochy Haxed is forked from |
| [Vivi-music](https://github.com/vivizzz007/vivi-music) | [vivizzz007Z](https://github.com/vivizzz007Z) | What this app is based on |
| [Metrolist](https://github.com/MetrolistGroup/Metrolist) | [MetrolistGroup](https://github.com/MetrolistGroup) | Base framework |
| [ArchiveTune](https://github.com/rukamori/ArchiveTune) | [Rukamori](https://github.com/rukamori) | Design and inspiration |
| [Monochrome](https://github.com/monochrome-music/monochrome) ([website](https://monochrome.st)) | [monochrome-music](https://github.com/monochrome-music) | FLAC streams |
| [AutoEq](https://autoeq.app) |  | Equalizer database |
| [InnerTubeX](https://github.com/MetrolistGroup/innertubex) | [MetrolistGroup](https://github.com/MetrolistGroup) | YouTube stream extraction library |
| [Kurl](https://github.com/johnshields/kurl) | [John Shields](https://github.com/johnshields) | Default link resolver for sharing to different apps |
| [Redomi](https://github.com/acszo/Redomi) | [acszo](https://github.com/acszo) | Finding songs across streaming services |

### Lyrics APIs Mochy uses

| Project | Creator | Why |
| --- | --- | --- |
| [SimpMusic](https://github.com/maxrave-dev/SimpMusic) | [maxrave-dev](https://github.com/maxrave-dev) |
| [LRCLib](https://github.com/tranxuanthang/lrclib) ([website](https://lrclib.net/)) | [tranxuanthang](https://github.com/tranxuanthang) |
| [lrc.red](https://lrc.red) |  | Word-timed lyrics |
| [LyricsPlus](https://github.com/ibratabian17/LyricsPlus) | [Ibra Al Tabian](https://github.com/ibratabian17) |
| [Better Lyrics API](https://github.com/better-lyrics/api) | [Boidushya](https://github.com/boidushya) |
| [Unison Lyrics](https://github.com/better-lyrics/unison) | [Boidushya](https://github.com/boidushya) |

## License

GPL-3.0 — see [LICENSE](LICENSE) and [NOTICE](NOTICE).

## Goated contributors
<a href="https://github.com/realidkroo/mochy-music/graphs/contributors">
  <img src="https://contrib.rocks/image?repo=realidkroo/mochy-music" />
</a>

## Oh and, thanks 4 your support
<a href="https://trendshift.io/repositories/305501?utm_source=repository-badge&amp;utm_medium=badge&amp;utm_campaign=badge-repository-305501" target="_blank" rel="noopener noreferrer"><img src="https://trendshift.io/api/badge/repositories/305501?theme=dark" alt="realidkroo/Mochy-Music | Trendshift" width="250" height="55"/></a> <a href="https://trendshift.io/repositories/305501?utm_source=trendshift-badge&amp;utm_medium=badge&amp;utm_campaign=badge-trendshift-305501" target="_blank" rel="noopener noreferrer"><img src="https://trendshift.io/api/badge/trendshift/repositories/305501/weekly?language=Kotlin&amp;theme=dark" alt="realidkroo/Mochy-Music | Trendshift" width="250" height="55"/></a>

<div align="center">
  <sub>star the repo pls, appreciate it! :3c</sub>
</div>

> [!NOTE]
>
> | [AI:X](http://0rwx.com) | AI:X "I just wanted to use Mochy with my home server (Navidrome) and local music, so I made it convenient for myself with the use of AI." |
> | ----------------------- | ------------------------------------------------------------------------------------------------ |
