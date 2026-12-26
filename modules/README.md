# Making modules for Mochy

The module documentation lives in the wiki: **[realidkroo.github.io/Mochy-Music/wiki/#modules-types](https://realidkroo.github.io/Mochy-Music/wiki/#modules-types)**.

## Structure

- **Start**
  - [Overview &amp; App Map](https://realidkroo.github.io/Mochy-Music/wiki/#modules-types) — interactive app structure explorer &amp; all four module formats
  - [Build Your First Module](https://realidkroo.github.io/Mochy-Music/wiki/#modules-builder) — interactive blueprint generator &amp; 2-minute local ZIP walkthrough
- **Core Mechanics**
  - [Lifecycle, Order &amp; Stacking](https://realidkroo.github.io/Mochy-Music/wiki/#modules-how) — live song routing, stacked looks, and Audio FX chain simulator
  - [manifest.json &amp; Files](https://realidkroo.github.io/Mochy-Music/wiki/#modules-manifest) — every top-level field, zip packaging rules, shelves, and artwork
  - [Settings &amp; Options](https://realidkroo.github.io/Mochy-Music/wiki/#modules-settings) — `select`, `toggle`, `text`, and `slider` controls
- **Visual &amp; UI**
  - [Look Settings, Fonts &amp; Theme](https://realidkroo.github.io/Mochy-Music/wiki/#modules-look) — `look`, `font`, and whole-app `theme`
  - **Now Playing (Player):** [Layout, Blocks &amp; Lock Screen](https://realidkroo.github.io/Mochy-Music/wiki/#modules-player), [Backgrounds, Panels &amp; Blur](https://realidkroo.github.io/Mochy-Music/wiki/#modules-player-panels), [Motion, Keyframes &amp; States](https://realidkroo.github.io/Mochy-Music/wiki/#modules-player-motion), [Lyrics, Queue &amp; Live Info](https://realidkroo.github.io/Mochy-Music/wiki/#modules-player-lyrics), [Menus, Sheets &amp; Editor](https://realidkroo.github.io/Mochy-Music/wiki/#modules-player-sheets), [Shaders &amp; Live Surfaces](https://realidkroo.github.io/Mochy-Music/wiki/#modules-player-shaders)
  - **App Chrome &amp; Overlays:** [Glass, Nav Bar &amp; Mini Player](https://realidkroo.github.io/Mochy-Music/wiki/#modules-glass), [Floating Lyrics, Sheets &amp; App BG](https://realidkroo.github.io/Mochy-Music/wiki/#modules-floating), [Falling Particles &amp; Openings](https://realidkroo.github.io/Mochy-Music/wiki/#modules-weather)
  - **Pages, Takeovers &amp; Callers:** [Custom Pages &amp; Live Blocks](https://realidkroo.github.io/Mochy-Music/wiki/#modules-pages), [Page Takeovers &amp; Settings](https://realidkroo.github.io/Mochy-Music/wiki/#modules-takeover), [Every Caller](https://realidkroo.github.io/Mochy-Music/wiki/#modules-callers)
  - [Android Compatibility](https://realidkroo.github.io/Mochy-Music/wiki/#modules-compat) — AGSL &rarr; GLES 3.0 &amp; Dual-Kawase support matrix (Android 7–15)
- **Audio, Sources &amp; Scripts**
  - [Song Sources (HTTP)](https://realidkroo.github.io/Mochy-Music/wiki/#modules-web), [Lyrics &amp; Song Info (HTTP)](https://realidkroo.github.io/Mochy-Music/wiki/#modules-lyrics), [Audio FX (LiveProg &amp; Native)](https://realidkroo.github.io/Mochy-Music/wiki/#modules-audio), [JS Scripts &amp; Code ZIPs](https://realidkroo.github.io/Mochy-Music/wiki/#modules-js)
- **Module Packs (`.mochypck`)**
  - [How Packs Work](https://realidkroo.github.io/Mochy-Music/wiki/#packs) &amp; [Build a Pack (Kotlin &amp; pack.json)](https://realidkroo.github.io/Mochy-Music/wiki/#packs-make)
- **Test, Publish &amp; Rules**
  - [Testing &amp; Debugging](https://realidkroo.github.io/Mochy-Music/wiki/#modules-test), [GitHub, Store &amp; Catalog](https://realidkroo.github.io/Mochy-Music/wiki/#modules-share), [Rules, Sandbox &amp; Troubleshooting](https://realidkroo.github.io/Mochy-Music/wiki/#modules-trouble)

The wiki source is [`docs/wiki/index.html`](../docs/wiki/index.html), and the low-level binary `.mochypck` specification lives in [`docs/notes/mochypck.md`](../docs/notes/mochypck.md).

The catalog shown under **Add modules** is [`catalog.json`](catalog.json) in this folder.
