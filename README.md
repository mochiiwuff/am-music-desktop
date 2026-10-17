# AM Music for Windows

Unofficial YouTube Music client for Windows. It plays audio only, has no ads, and shows synced lyrics.

This is the desktop version of [AM Music for Android](https://github.com/mochiiwuff/am-music). I wanted the same app on my PC, so I rebuilt it for a big screen: a sidebar, a now playing bar at the top and a lyrics panel on the side, with a look borrowed from Apple Music.

Requires Windows 10 or 11, 64-bit. Java is bundled, nothing else to install.

![Home](docs/screenshots/home.jpg)

<p>
  <img src="docs/screenshots/player.jpg" width="49%" alt="Full screen player with synced lyrics">
  <img src="docs/screenshots/album.jpg" width="49%" alt="Album">
</p>
<p>
  <img src="docs/screenshots/artist.jpg" width="49%" alt="Artist">
  <img src="docs/screenshots/search.jpg" width="49%" alt="Search with the queue open">
</p>

## What it does

- Home feed, explore, search with filters and history, artist, album and playlist pages
- Synced lyrics in a side panel or full screen, word by word when a source has them, with an optional translation
- Gapless playback, crossfade up to 12 seconds, even volume between songs, equalizer with presets
- Endless radio after a song, queue with drag to reorder, play next, history
- Media keys work, and the Windows media flyout shows the current song with its artwork
- Library: liked songs, playlists, albums, followed artists, recently played, downloads
- Works without an account. Signing in to YouTube Music is optional and brings your library and recommendations
- Downloads for offline listening, and a cache that keeps recent songs on disk
- The queue and position are kept when the app is closed
- Monthly and yearly listening recap, built from your local history
- Tray icon, optional start with Windows, choice of audio output device
- Export and restore your local playlists, history, recap and settings (the backup file is the same as on Android)
- Light and dark theme that follows Windows, six accent colors, French and English

## Keyboard shortcuts

| Keys | Action |
| --- | --- |
| Space | Play / pause |
| Ctrl + Right / Left | Next / previous song |
| Shift + Right / Left | Forward / back 10 seconds |
| Ctrl + Up / Down | Volume |
| Ctrl + F | Search |
| Ctrl + L | Lyrics |
| Ctrl + U | Queue |
| F11 or Ctrl + Shift + F | Full screen player |
| Alt + Left, mouse back button | Go back |
| Ctrl + , | Settings |

## Install

Download the `.msi` installer from the [releases](../../releases) page and run it. It installs for the current user only, so no administrator rights are needed. Windows SmartScreen may warn about an unknown publisher because the installer is not signed.

To build it yourself you need JDK 17:

```bash
git clone https://github.com/mochiiwuff/am-music-desktop.git
cd am-music-desktop
./gradlew :app:run
```

`./gradlew :app:packageMsi` builds the installer in `app/build/compose/binaries/main/msi`.

## Privacy

There are no ads, no analytics and no server of mine. The app only talks to:

- YouTube and YouTube Music, for the catalogue and the audio
- [LRCLIB](https://lrclib.net), LyricsPlus and BetterLyrics, for lyrics (they receive the title, artist, album and duration)
- [SponsorBlock](https://sponsor.ajay.app), only if you turn on "Skip non-music parts" (it receives the first 4 characters of a hash of the video id)
- Google Translate, only when you turn on lyrics translation (it receives the lyrics of the current song)
- Google, only if you sign in

When you are signed in, songs you play for more than 30 seconds are added to your YouTube Music history, like in the official app. You can turn this off in Settings.

Sign-in happens on Google's own page, in a separate Microsoft Edge (or Google Chrome) window with its own empty profile, so the app never sees your password. Once you are signed in, the app reads the YouTube cookies from that window and closes it. The session is stored encrypted with Windows DPAPI, so it can only be read by your Windows account, and is only sent to YouTube. Signing out deletes it along with the browser profile.

Settings and the library live in `%APPDATA%\AM Music`. The audio cache, downloads and logs live in `%LOCALAPPDATA%\AM Music`.

## Disclaimer

This project is not affiliated with YouTube or Google. It relies on the internal API of YouTube Music, which changes often, so playback can break at any time. Third-party clients may be against YouTube's terms of service. Use it at your own risk, especially with your account signed in.

## Code layout

- `app`: UI (Compose Multiplatform for desktop, no Material components), playback queue, library (Room), Windows integration (title bar colors, media controls, sign-in, tray)
- `audio`: the player. It reads WebM files while they download, decodes Opus in pure Kotlin and writes to the sound card through Java Sound, so there is no native library to ship
- `youtube`: everything that talks to YouTube, behind a single entry point. It is the same module as on Android, running on the JVM

## Credits

- [Metrolist](https://github.com/MetrolistGroup/Metrolist) and its innertubex library. The `youtube` module includes their YouTube Music code (`com/metrolist`, GPL-3.0)
- [SimpMusic](https://github.com/maxrave-dev/SimpMusic) for its fallback approach
- [NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor), used as a fallback
- Concentus (Java port), the Opus decoder
- LRCLIB, LyricsPlus, BetterLyrics and SponsorBlock
- [Inter](https://rsms.me/inter/), Haze, Coil, JNA, Reorderable

## License

[GPL-3.0](LICENSE)
