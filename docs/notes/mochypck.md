# `.mochypck` format and compiler notes

`.mochypck` is the compiled pack container Mochy reads without unpacking first. The format is MPCK v1; the runtime verifies every byte before loading a community provider in the sandbox.

## Layout

1. **80-byte header**: `MPCK` magic, `u16` format version (`1`), `u16` flags (signed, native libs, assets, zlib-compressed index), `i32` module API version, `i32` compiled-index length, 32-byte SHA-256 of the payload, 32-byte SHA-256 of the compiled index.
2. **Compiled index**: serialized pack/provider metadata, capabilities mask, icon/banner paths, provider entries and file table. Index v1 is used when there are no bundled modules; index v2 adds the bundled-modules table.
3. **ZIP payload**: `code/providers.apk` plus bundled `assets/` (and optional `modules/`). The payload and each file carry their own SHA-256.

`assets/mochy-domains.txt` in the provider APK lists the exact network hosts a community pack may reach (one per line, at most 64).

## API version

- `MochyPackConstants.MIN_SUPPORTED_MODULE_API_VERSION` is **4**; current `MODULE_API_VERSION` is **5**.
- An API 5 runtime accepts packs declaring module API **4..5**. An older API 4 app rejects an API 5 pack before loading its code, while API 4 packs keep working.
- `PackBuildSpec.moduleApiVersion` defaults to **5**. Legacy API 4 standalone module apps still load on API 5 runtimes because the old six-argument `SignInSpec` constructor is kept as a real JVM constructor.
- New API 5 hooks (declared origins/signer-bound sign-in consent, `CatalogSourceModule`, `worksSignedOut`, `linkHosts`, `matchTrackId`, `contributesExtraHomeShelves`) default off when an older pack doesn't advertise them.

## Compiler (`modules/pack` `PackCli`)

```sh
./gradlew :modules:pack:jar
java -cp modules/pack/build/libs/pack.jar com.mochyy.mochymusic.pack.PackCli \
  --spec pack.json --apk app-release.apk --out my-pack.mochypck [--signed]
```

`pack.json` maps to `PackBuildSpec`: `packId`, `name`, `version`, `versionCode`, `description`, `author`, optional `sourceUrl`, `minAppVersion`, `moduleApiVersion`, `iconPath`, `bannerPath`, `assetsDir`, and `providers` (id, name, displayName, description, entryClass, capabilities, defaultPriority, requiresAccount, isLastResort, enabledByDefault). `assetsDir` is copied under `assets/` in the payload; `iconPath` and `bannerPath` must resolve to real payload files or compilation fails.

Before writing, `PackCli` checks the APK for `ModuleSide` and every declared `entryClass` in its DEX files, packs the payload deterministically, writes the header/index with SHA-256 checks, self-verifies the result, and prints the final pack SHA-256. `--signed` sets the signed flag; the APK's own signing certificate is what Mochy uses to distinguish official from community packs.
