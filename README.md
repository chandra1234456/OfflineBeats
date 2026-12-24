# OfflineBeats

**A 100% offline music player for Android.** It plays the songs already on your phone, never connects to the internet, with no accounts, no ads and no tracking. It also has lyrics in 5 languages, phone-to-phone sharing over QR + Nearby, `.songpack` backups, themes, an equalizer and listening stats.

Built natively in **Kotlin + Jetpack Compose (Material 3)**, with **Media3 / ExoPlayer** for playback.

<p align="center">
  <img src="docs/screenshots/home.webp" width="250" alt="Home screen" />
  <img src="docs/screenshots/now-playing.webp" width="250" alt="Now Playing screen" />
  <img src="docs/screenshots/settings.webp" width="250" alt="Settings screen" />
</p>

> Album covers in the screenshots belong to their owners and come from the tester's own music files.

---

## Features

| Area | What you get |
|---|---|
| **Offline by design** | Never contacts the internet: no accounts, ads, analytics or servers. `INTERNET` is declared only for the beta Fast transfer (a socket between two phones on a private local-only hotspot). "0 MB data used" badge. |
| **Library** | Songs, albums, artists, genres, folders and podcasts read from MediaStore. Search, sort, hide songs, liked songs, recently played and recently added. |
| **Playback** | Background playback with a notification and lock-screen controls (Media3 session), a queue, shuffle, repeat, a sleep timer with a countdown ring, and swipe-down to close the player. |
| **Sound** | A 5-band equalizer with presets, bass boost and a 3D effect, with the current audio output shown. |
| **Playlists** | Create, rename, reorder and use folders. Mixes are built automatically (Shuffle Mix, artist and genre mixes, Most Played). |
| **Lyrics** | Reads embedded ID3 lyrics. You can add or edit lyrics **per language** (English, తెలుగు, हिन्दी, தமிழ், ಕನ್ನಡ); the player shows the app language first. |
| **Lyric images** | Pick lines and a style, size and font, then share to WhatsApp, other apps or the gallery. Images are drawn with Android Canvas, offline. |
| **5 app languages** | English, Telugu, Hindi, Tamil and Kannada, switchable inside the app, with taller line spacing for Indic scripts. |
| **Appearance** | Dark, light or system theme. **17 accent colours**, **9 fonts** (including bundled Merriweather, Nunito Sans, Inter and Lato) and 4 text sizes, all remembered. |
| **Songpack export/import** | Selective export to a `.songpack` (zip + JSON manifest), with or without audio. The import preview handles duplicates (Skip / Replace / Import as new), and the last import can be undone. |
| **QR sharing** | Share song or playlist *details* as a QR code; the scanning phone rebuilds the playlist from songs it already has. |
| **Fast transfer (beta)** | The sender's phone creates a **private Wi-Fi hotspot** (local-only, no internet), and the receiver scans the QR code, joins it and downloads the pack directly. Needs no Bluetooth or Play services, and is fast (10–30 MB/s). Protected by a one-time key and SHA-256, and ends after one transfer or 10 min. See **[docs/FAST_TRANSFER.md](docs/FAST_TRANSFER.md)**. |
| **Phone-to-phone transfer** | QR pairing plus **Google Nearby Connections** (Bluetooth / Wi-Fi Direct). There's no server. The sender must approve the connection, the file is checked with SHA-256, the pack is offered for review on the receiving phone, and it is cleaned up after a successful import. |
| **Audio Enhancer** | Makes **MP3 320 kbps CBR** copies (LAME) with optional **noise reduction** for steady hiss. Shows each song's real codec, bitrate, sample rate and channels, skips songs already at 320 kbps, offers a 15-second before/after preview, and runs in the background with a progress notification (pause, resume, cancel, retry). Copies go to `Music/Processed` with tags, cover and lyrics; originals are never changed. |
| **Stats** | Top songs, artists and genres, with listening time by range. All of it stays on the phone. |
| **Onboarding** | Animated intro pages, a language pick on the first page, and an optional local profile name. |

## Tech stack

| | |
|---|---|
| Language | Kotlin 2.2 |
| UI | Jetpack Compose, Material 3, Material Icons Extended |
| Architecture | Single Activity, MVVM (`AndroidViewModel` + `StateFlow`), a custom type-safe navigation stack |
| Playback | AndroidX Media3 (ExoPlayer, `MediaSessionService`, `MediaController`) |
| Camera / QR | CameraX + ZXing core |
| Device-to-device | Google Play services Nearby Connections |
| Audio processing | MediaCodec decoding, own Kotlin FFT noise reducer, LAME 3.100 via NDK/JNI, WorkManager |
| Storage | MediaStore (audio), SharedPreferences, app-private JSON files (atomic writes) |
| Build | AGP 9, Gradle version catalog, Gradle build cache |
| Min / target SDK | 24 / 37 |

## Project structure

```
app/src/main/java/com/chandra/offlinebeats/
├── MainActivity.kt          # entry point, locale wrapper, opens shared .songpack files
├── AppInfo.kt               # developer name, email, policy URLs
├── data/                    # models, storage, file formats, transfer engine (no UI)
├── playback/                # PlaybackService (Media3) and AudioEffects (EQ)
└── ui/                      # Compose screens, ViewModel, navigation, theme
    └── theme/               # colours, accents, fonts, type scale
app/src/main/res/
├── values*/strings_*.xml    # en + te/hi/ta/kn, one file per feature area
├── font/                    # bundled OFL fonts (licences in assets/licenses)
└── xml/file_paths.xml       # FileProvider paths for sharing
docs/
├── TECHNICAL.md             # how each module and screen works (interview guide)
└── screenshots/
```

## Build and run

1. Open the folder in **Android Studio** (a recent version with AGP 9 support).
2. Let Gradle sync. It downloads Media3, CameraX, ZXing and `play-services-nearby`.
3. Run the `app` configuration on a device or emulator (Android 7.0+).

```powershell
.\gradlew.bat assembleDebug
```

Phone-to-phone transfer needs **two real phones** with Google Play services; it doesn't work on emulators.

## Permissions

| Permission | Why |
|---|---|
| `READ_MEDIA_AUDIO` / `READ_EXTERNAL_STORAGE` (≤ 32) | Find songs on the phone |
| `POST_NOTIFICATIONS`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `WAKE_LOCK` | Background playback and its notification |
| `MODIFY_AUDIO_SETTINGS` | Equalizer, bass boost, 3D effect |
| `CAMERA` | Scanning QR codes (asked for only then) |
| Bluetooth / `NEARBY_WIFI_DEVICES` / location (≤ 32) | Phone-to-phone transfer only, asked for when it starts |
| `INTERNET`, `ACCESS_NETWORK_STATE`, `CHANGE_NETWORK_STATE` | Fast transfer (beta) only: phone-to-phone socket over the sender's private hotspot; never the internet |

## Documentation

- **[docs/TECHNICAL.md](docs/TECHNICAL.md)**: architecture, each module and screen, key design decisions and interview Q&A.
- **[docs/FAST_TRANSFER.md](docs/FAST_TRANSFER.md)**: Fast transfer (Wi-Fi hotspot, beta): steps for sender and receiver, fixes, safety and a test checklist.

## Licences

The Audio Enhancer includes the **LAME 3.100** MP3 encoder (GNU LGPL), unmodified, in `app/src/main/cpp/lame/` with its licence.

The bundled fonts (Merriweather, Nunito Sans, Inter, Lato) are under the SIL Open Font License; the licence texts are in `app/src/main/assets/licenses/`.

## Developer

**Chandra**, chandradev3660@gmail.com
