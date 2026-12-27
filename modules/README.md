# Making modules for Mochy

all the module docs live in the wiki now : **[realidkroo.github.io/Mochy-Music/wiki/#modules-types](https://realidkroo.github.io/Mochy-Music/wiki/#modules-types)**.

## Whats inside

- **Start here**
  - [Start here &amp; app map](https://realidkroo.github.io/Mochy-Music/wiki/#modules-types) : click around the app to see what controls what, plus all four module formats
  - [Make your first module](https://realidkroo.github.io/Mochy-Music/wiki/#modules-builder) : pick what you wanna build and grab a ready to copy manifest + 2 min zip guide
- **How it works**
  - [How modules run &amp; stack](https://realidkroo.github.io/Mochy-Music/wiki/#modules-how) : live song routing, stacked looks and audio fx simulator
  - [manifest.json &amp; files](https://realidkroo.github.io/Mochy-Music/wiki/#modules-manifest) : every top level field, zip rules, shelves and art
  - [Settings &amp; options](https://realidkroo.github.io/Mochy-Music/wiki/#modules-settings) : `select`, `toggle`, `text` and `slider` controls
- **Visuals &amp; UI**
  - [Look, fonts &amp; theme](https://realidkroo.github.io/Mochy-Music/wiki/#modules-look) : `look`, `font` and whole app `theme`
  - **Now Playing (Player) :** [Layout, blocks &amp; lock screen](https://realidkroo.github.io/Mochy-Music/wiki/#modules-player), [Backgrounds, panels &amp; blur](https://realidkroo.github.io/Mochy-Music/wiki/#modules-player-panels), [Motion, keyframes &amp; states](https://realidkroo.github.io/Mochy-Music/wiki/#modules-player-motion), [Lyrics, queue &amp; live info](https://realidkroo.github.io/Mochy-Music/wiki/#modules-player-lyrics), [Menus, sheets &amp; editor](https://realidkroo.github.io/Mochy-Music/wiki/#modules-player-sheets), [Shaders &amp; live surfaces](https://realidkroo.github.io/Mochy-Music/wiki/#modules-player-shaders)
  - **App Chrome &amp; Overlays :** [Glass, nav bar &amp; mini player](https://realidkroo.github.io/Mochy-Music/wiki/#modules-glass), [Floating lyrics, sheets &amp; app bg](https://realidkroo.github.io/Mochy-Music/wiki/#modules-floating), [Overlays &amp; openings](https://realidkroo.github.io/Mochy-Music/wiki/#modules-weather)
  - **Pages, Takeovers &amp; Callers :** [Custom pages &amp; live blocks](https://realidkroo.github.io/Mochy-Music/wiki/#modules-pages), [Page takeovers &amp; settings](https://realidkroo.github.io/Mochy-Music/wiki/#modules-takeover), [Every caller](https://realidkroo.github.io/Mochy-Music/wiki/#modules-callers)
  - [Android support](https://realidkroo.github.io/Mochy-Music/wiki/#modules-compat) : AGSL to GLES 3.0 &amp; dual kawase table (android 7 to 15)
- **Audio, sources &amp; scripts**
  - [Song sources (HTTP)](https://realidkroo.github.io/Mochy-Music/wiki/#modules-web), [Lyrics &amp; song info (HTTP)](https://realidkroo.github.io/Mochy-Music/wiki/#modules-lyrics), [Audio FX (LiveProg &amp; native)](https://realidkroo.github.io/Mochy-Music/wiki/#modules-audio), [JS scripts &amp; code zips](https://realidkroo.github.io/Mochy-Music/wiki/#modules-js)
- **Module packs (`.mochypck`)**
  - [How packs work](https://realidkroo.github.io/Mochy-Music/wiki/#packs) &amp; [Build a pack (Kotlin &amp; pack.json)](https://realidkroo.github.io/Mochy-Music/wiki/#packs-make)
- **Test, share &amp; fixes**
  - [Testing &amp; logs](https://realidkroo.github.io/Mochy-Music/wiki/#modules-test), [GitHub, store &amp; catalog](https://realidkroo.github.io/Mochy-Music/wiki/#modules-share), [Rules, sandbox &amp; fixes](https://realidkroo.github.io/Mochy-Music/wiki/#modules-trouble)

the wiki source is [`docs/wiki/index.html`](../docs/wiki/index.html), and the low level `.mochypck` spec lives in [`docs/notes/mochypck.md`](../docs/notes/mochypck.md).

the catalog people see under **add modules** is [`catalog.json`](catalog.json) in this folder.
