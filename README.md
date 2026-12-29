<p align="right"><b>English</b> · <a href="README.id.md">Bahasa Indonesia</a></p>

<h1 align="center">Myōon</h1>

<p align="center">
  <b>A YouTube Music client for Android whose player moves with your music.</b><br>
  Word-by-word lyrics, no ads, no trackers.
</p>

<p align="center">
  <a href="https://github.com/lumierexx/myoon/releases"><img src="https://img.shields.io/badge/Download-APK-c0c0c0?style=for-the-badge&amp;logo=android&amp;logoColor=white" alt="Download APK"></a><br>
  <sub>The app itself is in Indonesian for now.</sub>
</p>

<p align="center">
  <img src="docs/gambar/pemutar.webp" width="640" alt="The players Busur and Sorot side by side: their light rises with the beat, the lyrics light up word by word, and the position is dragged once">
</p>

| Home | Player "Busur" | Player "Sorot" | Queue |
| :---: | :---: | :---: | :---: |
| ![Home with recommendations and recently played songs](docs/gambar/beranda.webp) | ![Player Busur: a curved cover with a line of light as its seek bar](docs/gambar/busur.webp) | ![Player Sorot: a slanted cover, rays of light and one large line of lyrics](docs/gambar/sorot.webp) | ![Queue with the playing song and the ones after it](docs/gambar/antrean.webp) |

<sub>The animation and the pictures come from the app's real screens, drawn on a computer, with example songs, lyrics and covers made for this project.</sub>

Myōon is open source, needs no Premium subscription and no account, keeps playing with the screen off, and does not depend on a server of its own.

## Install

1. Download the APK from [Releases](https://github.com/lumierexx/myoon/releases). The current release is a beta (pre-release).
2. Allow "Install unknown apps" for the browser or file manager you use.
3. Open the APK and install it. If Play Protect shows a warning, that is because the app does not come from the Play Store.

**With [Obtainium](https://github.com/ImranR98/Obtainium):** add `https://github.com/lumierexx/myoon` and turn on "Include prereleases".

**Updating:** install over the old version. Do not uninstall Myōon first, because that deletes your data. To be safe, make a backup before: in 1.2 under Profil → Lanjutan → Cadangkan data, in older versions directly in Profil.

**Checking the file:** compare the SHA256 of your download with `SHA256SUMS` on the release page.

```sh
sha256sum myoon-1.2.1-beta.apk
```

On Windows: `certutil -hashfile myoon-1.2.1-beta.apk SHA256`.

## Features

**Listening**

- Search for songs, albums, artists and playlists, and open their pages.
- Two player designs, "Busur" (arc) and "Sorot" (spotlight). Their light moves with the music, and the colours of the whole app follow the song's cover.
- Synced lyrics from LRCLIB or your own `.lrc` files, lighting up word by word where the data exists. Shift their timing, or replace lyrics that are wrong.
- Auto-DJ that follows the artist and style of a song, and "don't suggest again" for songs or artists you do not like.
- Crossfade, volume normalization, and an equalizer with presets.

**Library**

- Playlists, liked songs, history, and a queue you can reorder and save as a playlist. Removed songs can be brought back.
- Music on your device: play the audio files you already have.
- Optional YouTube Music sign-in for your account's playlists, liked songs and Recap.
- Back up and restore your data, and import playlists from a link.

**On your phone**

- Home screen widgets, icon shortcuts, and opening YouTube Music links.
- A data saver for mobile data, and a light mode for slower phones.
- News of a new version, without downloading anything by itself.

Needs Android 8.0 or newer; tested on Android 16. See the [roadmap](docs/roadmap.md) and [progress](docs/progress.md) (in Indonesian).

## Principles

- No DRM bypass, no PoToken generation, no downloads.
- If YouTube asks for a sign-in or a bot check, Myōon shows the error and does not look for a way around it.
- Signing in is optional and only used to sync your library. Searching and playing never use your account.

## Inspired by

Many ideas in Myōon are not our own. We learned from other projects and built them again in our own way:

| From | What it inspired |
| --- | --- |
| [Mochy Music](https://github.com/realidkroo/Mochy-Music) | The "Sorot" player (slanted cover, rays of light, large word-by-word lyrics), reordering the queue and "Undo", "don't suggest again", the data saver, fixing lyrics, and news of a new version |
| [Axtra](https://axtramp.app/en) | Explaining privacy in a table, including how to turn things off |
| Apple's Liquid Glass | The glass of the dock and mini player |
| Other music apps | The basic features and flow since the start of the project |

No code, icons or pictures of the apps above are used in Myōon. If an idea is missing its credit, tell us in Issues.

Myōon also stands on the work of [NewPipe Extractor](https://github.com/TeamNewPipe/NewPipeExtractor), [LRCLIB](https://lrclib.net), [Backdrop](https://github.com/Kyant0/AndroidLiquidGlass), [Haze](https://github.com/chrisbanes/haze), and the other libraries listed in [NOTICE](NOTICE). Thank you.

## Privacy

No server, ads, trackers or crash reporters. What is sent, where to, and how to turn it off is written in [PRIVACY.md](PRIVACY.md) (in Indonesian). To report a security problem, see [SECURITY.md](SECURITY.md).

## Build

You need JDK 21 and an Android SDK with platform 37.2.

```sh
./gradlew :core:test :provider-youtube:test :app:testDebugUnitTest
./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Release APKs are signed with a key kept outside this repository. Copy `keystore.properties.example` to `keystore.properties` (ignored by Git), fill in the key's path, alias and passwords, then run:

```sh
./gradlew :app:assembleRelease
```

## Corresponding Source

Every Myōon APK that is shared comes with the complete source of the same version: this repository at the tag of that release (for example `v1.0.0`), including the Gradle build scripts. Dependencies come from Maven Central, Google Maven and JitPack, with versions pinned in `gradle/libs.versions.toml`.

## License

Copyright © 2026 Myōon contributors.

This program is free software. You may redistribute it and/or modify it under the terms of the GNU General Public License as published by the Free Software Foundation, either version 3 or (at your option) any later version. See [LICENSE](LICENSE). Third-party attributions are in [NOTICE](NOTICE).

`SPDX-License-Identifier: GPL-3.0-or-later`

## Notes

Myōon is an independent project and is not affiliated with YouTube or Google. Signing in is optional; Google may restrict an account that is used to sign in. YouTube Music is a trademark of Google LLC.
