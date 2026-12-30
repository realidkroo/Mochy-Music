# Streaming link resolver

Mochy can share the current song as a link for another streaming service. The lookups run on your device in the **Link resolver** pack. Without the pack, the feature stays off.

## Set up

1. Download the Link resolver `.mochypck` that matches your app build.
2. Import it on the modules page and turn it on.
3. Open **App behaviour → Streaming Link Resolver** and turn on **Enable cross-platform resolver**.

## Share a song

Open the song’s share menu, choose **Share to streaming apps** and pick a service. **Copy all available links** collects one link per visible service and marks search pages with “(search)”.

## Services

| Service | What you get |
| --- | --- |
| Apple Music, Deezer | A direct link when a matching recording is found |
| Spotify, SoundCloud | A direct link only when MusicBrainz lists one for the recording |
| TIDAL | A direct link with your own Client ID and Secret, otherwise a search page |
| YouTube, YouTube Music | A direct link |
| Amazon Music, Pandora | A search page |

Search pages appear only when **Allow approximate results** is on. It is off by default.

## Settings

**Link resolvers** holds provider selection and visibility, matching mode (Strict by default), ISRC-first matching, version detection, approximate results and the local cache. TIDAL credentials, diagnostics and **Export diagnostics TXT** are on the App behaviour page. The export lists failed lookups, not every step taken inside the pack.

## How matching works

A direct link must pass checks on title, artists, length and version, or share the song’s ISRC without a version conflict. Strict mode needs every credited artist. When a length is unknown, the title and all artists must match exactly.

## What stays in the app

- Settings, the share screen, the cache and diagnostics export.
- The YouTube Music catalog search. The pack checks the results.
- TIDAL credentials. The Secret is stored encrypted. The app exchanges it for a temporary token and gives that token to the enabled resolver pack.

Install resolver packs only from sources you trust, since an enabled one receives the TIDAL token.

## Limits

Catalogs differ and change, so a match can be missing or wrong.
