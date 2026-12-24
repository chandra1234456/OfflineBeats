# OfflineBeats: technical documentation

This guide explains **what** each part of the app does, **how** it is built and **why**, module by module and screen by screen. Use it to understand the code, or to explain the project in an interview.

---

## 1. Architecture at a glance

```
┌──────────────────────────── UI (Jetpack Compose) ────────────────────────────┐
│  Screens (Home, Explore, Library, Player, Share, Nearby, Settings, …)        │
│  collect StateFlows  ──►  render  ──►  call ViewModel functions on events    │
└───────────────▲───────────────────────────────────────────┬──────────────────┘
                │ StateFlow<UiState>                         │ intents (play, like, export…)
┌───────────────┴───────────────── MusicViewModel ──────────▼──────────────────┐
│  single source of truth: songs, playlists, likes, player state, import/export│
│  coroutines on Dispatchers.IO for disk work                                  │
└──────┬──────────────┬──────────────────┬───────────────────┬─────────────────┘
       │              │                  │                   │
  data/ layer    MediaController     NearbyTransfer      LocalStore / JSON stores
  (MediaStore,   ──► PlaybackService  (Bluetooth/Wi-Fi    (SharedPreferences,
   SongPack…)        (ExoPlayer)       Direct, no server)  files/*.json)
```

- **Pattern: MVVM with unidirectional data flow.** Screens never change data directly. They call a ViewModel function; the ViewModel updates a `MutableStateFlow`; Compose recomposes.
- **Single Activity.** `MainActivity` hosts `OfflineBeatsApp()`. Navigation is a small custom stack (`Navigator` + sealed `Route`), not the Navigation library, so routes are type-safe data classes and full-screen overlays are easy to animate.
- **No database.** Songs live in Android's **MediaStore** (the OS index). The app's own data is small, so it's stored as JSON in app-private files and in SharedPreferences, written atomically (write `.tmp`, then rename).
- **Offline guarantee.** The app never contacts the internet. `INTERNET` is declared only for the beta Fast transfer (HotspotTransfer): the sender starts a local-only hotspot, serves one songpack on a raw socket guarded by a one-time key, and the receiver joins with `WifiNetworkSpecifier` (Android 10+) and downloads it; size and SHA-256 are checked before import.

---

## 2. Module guide

### 2.1 Entry: `MainActivity.kt`
- **Locale.** `attachBaseContext()` wraps the context with `createConfigurationContext(locale)`, using the language saved in SharedPreferences. Changing the language calls `recreate()`. This avoids pulling in AppCompat for per-app languages.
- **Theme.** `setContent { OfflineBeatsTheme(appearance, roomyText) { OfflineBeatsApp(vm) } }`. Appearance is a `StateFlow`, so theme changes apply instantly.
- **Incoming files.** `ACTION_VIEW` / `ACTION_SEND` intents (a `.songpack` from WhatsApp, Bluetooth or a file manager) call `vm.openPack(uri)`. The intent filters are declared in the manifest.

### 2.2 `data/`: models, storage, formats (no Compose)

| File | Responsibility | How |
|---|---|---|
| `Song.kt` | `Song`, `SongGroup`, `GroupKind`, formatting helpers | Plain data classes; groups are album, artist, genre, folder, mix and so on |
| `MusicRepository.kt` | Scans the device library | `ContentResolver.query(MediaStore.Audio.Media…)` with projection and selection; filters short clips; detects podcasts |
| `LocalStore.kt` | Small settings: theme, accent, font, text size, language, likes, hidden songs, profile | `SharedPreferences` behind typed Kotlin properties |
| `PlaylistStore.kt` | Playlists and folders | `files/playlists.json`, atomic write via temp file + rename |
| `PlayHistory.kt` | Plays log and stats (`StatsCalculator`) | Append-only `plays.log`; ranking by count and time in a chosen range |
| `LyricsReader.kt` | Embedded lyrics | Parses ID3v2 **USLT** frames from the audio file (the plain, unsynchronised lyrics frame), decoding its text encodings |
| `Lyrics.kt` | `AppLanguage`, `LyricsStore` | Per-song, per-language lyrics in `files/lyrics.json`. Display order: chosen language → English → embedded → any saved version |
| `LyricImage.kt` | Shareable lyric cards | `android.graphics.Canvas`. `StaticLayout` shapes Indic scripts correctly; the text size shrinks until it fits; the background is a blurred cover (downscale + upscale) or a gradient |
| `SongPack.kt` | `.songpack` format, writer and reader | A zip: `songs/sN.ext` (stored, not deflated, because audio is already compressed) + `manifest.json` written last. Fingerprint `v1:size:sha-prefix` from the first 256 KB, for duplicate detection. The reader validates format, version, sizes and entry names |
| `SongPackImporter.kt` | Duplicate analysis and import | Each song is **New / Exact / Similar**. Choices are Skip, Replace or Import as new. Files are written into MediaStore `Music/OfflineBeats` with `IS_PENDING` (Android 10+), or into the app's music folder + `MediaScannerConnection` on older versions. Partial files are cleaned up on failure |
| `ImportJournal.kt` | **Undo last import** | Records inserted song IDs, created playlists and folders, the previous playlist contents, likes, hidden songs and lyrics added; undo reverses exactly those |
| `QrShare.kt` | QR song/playlist *details* | `OBQR1:` + base64url(deflate(JSON)), kept under about 1800 chars. Rendered with ZXing `QRCodeWriter`; decoded with Hybrid then GlobalHistogram binarizers. Matching uses fingerprint, then title + artist |
| `NearbyTransfer.kt` | **Phone-to-phone transfer engine** | See §4 |
| `TransferInbox.kt` | App-managed folder for received packs | `files/transfers/`; verifies size + SHA-256 before a pack becomes visible; refuses to delete anything outside this folder |

### 2.3 `playback/`
- **`PlaybackService`** is a `MediaSessionService` that owns one `ExoPlayer`. Because it is a media session service, Android gives the app the notification, lock-screen controls, Bluetooth buttons and Android Auto controls for free. Audio focus and "becoming noisy" (headphones unplugged) are handled by ExoPlayer's `AudioAttributes` and `handleAudioBecomingNoisy`.
- **`AudioEffects`** attaches `Equalizer`, `BassBoost` and `Virtualizer` to the player's audio session. The screen shows which output is in use (speaker, wired headphones or Bluetooth), read from `AudioManager`.
- **The ViewModel** talks to the service through a `MediaController` (`MediaController.Builder(...).buildAsync()`). A `Player.Listener` calls `syncFromPlayer()`, which maps player state into `PlayerUiState`. Position is polled every 500 ms while playing.

### 2.4 `ui/`: ViewModel, navigation, theme

**`MusicViewModel`** (an `AndroidViewModel`) is the single source of truth:
- `allSongs`, `visible` (minus hidden), and groups built with `combine(...)` over songs, likes, plays and language.
- Player: `play(queue, index, from)`, next/previous, seek, shuffle, repeat, sleep timer (a coroutine `delay`, or "end of track").
- Export, import and undo; lyrics; the transfer inbox; snackbar notices.
- Localized strings inside the ViewModel use `MainActivity.localized(app, tag).getString(...)`, because the application context isn't localized.

**`Navigation.kt`**: `sealed interface Route` (with `fullScreen` overlays) and `Navigator` (`push`, `back`, `openInShell`, `switchTab`). `OfflineBeatsApp` shows the shell (bottom bar + mini player) and animates overlays with `AnimatedContent` (slide up).

**`theme/`**:
- `AccentPalette` has 17 accents, each with 5 tones (bright, base, deep, ink, mist). `darkColors(a)` and `lightColors(a)` build the Material 3 colour scheme.
- `BrandColors`, provided through a `CompositionLocal`, holds gradients and app-specific colours.
- `AppFont` lists the system fonts plus the bundled OFL fonts. Variable fonts use `FontVariation.weight` (Android 8+).
- `TextSize` scales `LocalDensity.fontScale`.
- `roomyText` gives Telugu, Hindi, Tamil and Kannada 1.3× line height and no letter spacing.

---

## 3. Screen-by-screen

| Screen | File | Key implementation points |
|---|---|---|
| Splash → Intro → Get in → Profile | `OnboardingScreens.kt`, `IntroScreen.kt` | `HorizontalPager` with 4 pages; the illustrations are drawn with `Canvas` + `rememberInfiniteTransition` (pulse rings, orbiting script letters, phones and beam, palette). Page dots animate width with `animateDpAsState`. Language chips on page 1 call `vm.setLanguage`; the stage survives `recreate()` via `rememberSaveable` |
| Permission gate | `OfflineBeatsApp.kt` | `READ_MEDIA_AUDIO` on 33+, else `READ_EXTERNAL_STORAGE`, through `rememberLauncherForActivityResult` |
| Home | `HomeScreen.kt` | Greeting + offline badge; a received-songpack banner; Continue Listening (2-column grid); Top Mixes (horizontal cards with accent strips) |
| Explore | `ExploreScreen.kt` | Search over title, artist and album; browse tiles for genres, artists and folders |
| Library | `LibraryScreen.kt` | Tabs (Songs, Albums, Artists, Playlists, Folders, Podcasts), sort options, header actions (QR scan, Export, New playlist) |
| Group / Playlist detail | `LibraryScreen.kt`, `PlaylistScreens.kt` | Play / Shuffle buttons; reorder and remove inside playlists; folders |
| Now Playing | `PlayerScreens.kt` | Album art (cached **per song**); seek bar with drag; like and share; lyrics card with language chips, edit and share-as-image. **Swipe down to close**: a `NestedScrollConnection` takes the downward overscroll at the top of the page, moves the sheet with `Animatable`, and on release closes it (past 220 px or on a fast fling) or springs back |
| Mini player | `PlayerScreens.kt` | Progress line, play/pause, like; tapping opens Now Playing |
| Song menu / Sleep timer | `MenuScreens.kt` | Bottom-sheet-style menu. "Hide" on the **playing** song is postponed until the next song, with an Undo snackbar. The sleep timer ring is drawn with `Canvas.drawArc` from the time left |
| Equalizer | `EqualizerScreen.kt` | Vertical band sliders, presets, bass and 3D knobs; shows the current output |
| Stats | `StatsSettingsScreens.kt` | Range chips; top lists from `StatsCalculator` |
| Settings | `StatsSettingsScreens.kt` | Language; theme, accent grid (`FlowRow`), font picker (each name previewed in its own font), text size; Share & Backup; Privacy; **About** (policy, terms, version from `PackageManager`, developer, `mailto:` contact) |
| Privacy / Terms | `AboutScreens.kt` | The text is bundled in `assets/legal/*.txt` (the app has no internet, so a WebView can't load it). The optional "View online" link opens the browser via `ACTION_VIEW` |
| Lyrics editor | `LyricsScreens.kt` | Language pills, a text field per language, "use lyrics from the file", Save only when something changed |
| Lyric image | `LyricsScreens.kt` | Pick lines (up to 8); look, size and font chips; the preview renders off the main thread (`Dispatchers.Default`); share as PNG through `FileProvider`, straight to WhatsApp if installed (`<queries>` in the manifest), or save to `Pictures/OfflineBeats` |
| Export | `ShareScreens.kt` | Selection with quick picks, search and playlists; review with size estimate, file name and an **include audio** switch; progress; done screen with **Send to a nearby phone**, Share, and Save (SAF `CreateDocument`) |
| Import | `ShareScreens.kt` | Overview stat tiles; Songs/Playlists tabs; filters (New / Exists / Different); lyrics preview; per-conflict choices; progress; summary with failures, undo and received-file cleanup status |
| QR share / scan | `QrScreens.kt` | The QR code is rendered as a bitmap. The scanner uses CameraX `ImageAnalysis` → ZXing `PlanarYUVLuminanceSource`, with an `AtomicBoolean` to handle one result at a time, or scans a QR code from a photo. A transfer invitation (`OBNX1:`) is routed to the receive screen |
| Nearby send / receive | `NearbyScreens.kt` | See §4. Runtime permissions per API level; QR code with an expiry countdown; Allow dialog with matching digits; progress; outcome screens |

---

## 4. Deep dive: phone-to-phone transfer

**Goal:** send songs and playlists, with the actual audio, between two phones without internet, a server or the cloud.

```
SENDER                                              RECEIVER
Export → .songpack (cache/exports)
startAdvertising("OB|<session>|<name>")
QR = OBNX1:{session, token, sender, counts,
            size, expiresAt}             ── scan ──►  decode invite, show details
                                                      user taps "Connect & receive"
                                                      startDiscovery → endpoint "OB|<session>|…"
                                         ◄─ request ─ requestConnection("<token>|<name>")
token matches & not expired?
→ show "Allow?" + auth digits                         shows the same digits
user taps Allow → acceptConnection        ◄──────────► acceptConnection
send BYTES header {name,size,sha256,…}   ──────────►  keep header
send FILE payload                        ──────────►  progress (PayloadTransferUpdate)
                                                      SUCCESS → copy to files/transfers/*.part
                                                      verify size + SHA-256 → rename + meta JSON
                                         ◄── "ok" ──  delete Nearby's temp copy
"Sent!"                                               "Review & import" → normal import preview
```

**Security and reliability:**
- **Temporary sessions.** A random session ID and a 96-bit token from `SecureRandom`. The session expires after 10 minutes, and advertising stops.
- **Only the scanner can connect.** The sender rejects any connection whose name doesn't start with the token. There is one peer per session (`P2P_POINT_TO_POINT`).
- **Two confirmations.** The receiver taps Connect, the sender taps Allow, and both screens show Nearby's authentication digits so people can compare them.
- **Integrity.** The file is written as `.part`, checked against the announced size and SHA-256, and only then renamed. A mismatch deletes the file and sends "bad" back to the sender.
- **Failures.** Disconnects, cancels, rejections and timeouts map to clear messages and a Try again button. `stop()` always releases the radios (`stopAdvertising`, `stopDiscovery`, `stopAllEndpoints`) and deletes temporary payloads.
- **Nothing imported automatically.** The pack waits in the inbox. A Home banner finds it again after the app restarts, and opening it shows the normal selective import preview.
- **Cleanup.** If *everything* was imported with no failures, the received file is deleted and the summary says so. After a partial selection or a failure it is **kept**, with an optional "Delete received package" (confirmed). `TransferInbox.delete` refuses any path outside `files/transfers`, so user backups are never touched.

**Why Nearby Connections?** It chooses Bluetooth, BLE or Wi-Fi Direct automatically, handles large file payloads with progress updates, and needs no internet. The trade-off is that both phones need Google Play services.

### 4a. Fast transfer over a private hotspot (beta)

A second transfer method, separate from Nearby, for phones where Nearby fails (old Play services,
Bluetooth problems, an old phone with a new one). The user guide is [FAST_TRANSFER.md](FAST_TRANSFER.md).
The code is in `data/HotspotTransfer.kt` and `ui/HotspotScreens.kt`.

**Flow**
1. **Export** builds the `.songpack` as usual (`Route.Export(sendHotspot = true)`), then opens `HotspotSendScreen`.
2. **Sender:** `WifiManager.startLocalOnlyHotspot()` (API 26+) creates a private network. The SSID and passphrase
   come from `SoftApConfiguration` (API 30+) or `WifiConfiguration` (26–29). A `ServerSocket(0)` listens, and the
   hotspot's IPv4 addresses are read from `NetworkInterface` (ap / swlan / wlan names come first).
3. **QR** = `OBHS1:` + Base64URL(JSON: ssid, password, hosts[], port, one-time key (128-bit), file name, size,
   SHA-256, counts, sender, expiry). It's rendered with error-correction level H, so the logo can sit in the centre.
4. **Receiver:** `QrScanScreen` sees the `OBHS1:` prefix and opens `HotspotReceiveScreen`.
   - Android 10+: `WifiNetworkSpecifier` + `ConnectivityManager.requestNetwork()` (the user confirms; the app-scoped
     network has no internet capability). Sockets are made with `network.socketFactory`, so the rest of the phone's
     traffic is not rerouted.
   - Android 8–9: `addNetwork` / `enableNetwork`, wait until connected, then the same socket path; the network is
     removed afterwards.
   - Hosts tried: the addresses from the QR, then the DHCP gateway from `LinkProperties`.
5. **Protocol** (a raw socket, so no HTTP or cleartext configuration is needed):
   `OBHS1 <key>\n` → `OK <size>\n` + bytes → the receiver replies `DONE\n`. A wrong key gets `NO`.
   The key is compared in constant time, and the server stops after 20 wrong tries.
6. **Store:** `TransferInbox.store()` writes a `.part` file, checks size + SHA-256, then renames it. The pack is offered
   through the usual review/import flow.
7. **Cleanup:** the server and hotspot reservation close after `DONE`, on failure, on leaving the screen, or after 10 minutes.
   The receiver unregisters its network callback.

**States:** `Starting → Waiting(invite) → Sending → Sent` (sender) and `Joining → Connecting → Receiving → Received` (receiver),
with `Failed(error)` from any of them (TooOld, Permission, TetheringOn, HotspotFailed, JoinFailed, ConnectFailed, BadCode,
Corrupt, Storage, Expired, Interrupted).

**Permissions:** `INTERNET`, `ACCESS_NETWORK_STATE` and `CHANGE_NETWORK_STATE` are required by Android for sockets and network
requests, even on a local-only link. Also `CHANGE_WIFI_STATE`, plus `NEARBY_WIFI_DEVICES` (33+) or fine location (≤32).
Location services must be on for Android 12 and older. The app never contacts the internet.

**Known limits:** the sender needs API 26+. There is one receiver at a time. Some Android 13+ phones run the local hotspot as
WPA3-transition, and the WPA2 specifier is expected to work there, but this needs testing per brand.

---

## 4b. Deep dive: Audio Enhancer (MP3 320 kbps + noise reduction)

Package `enhancer/`, screens in `ui/EnhancerScreens.kt`, native code in `app/src/main/cpp/`.

```
Song (MediaStore) ─► AudioProbe (MediaExtractor: codec, kbps, Hz, channels)
                      │ already MP3 ≥ 310 kbps and "skip 320" on? → Skipped
                      ▼
PcmDecoder (MediaExtractor + MediaCodec) ──► small stereo float blocks
                      ▼
NoiseReducer (optional, Kotlin STFT spectral gating)
                      ▼
Mp3Encoder (JNI → LAME 3.100, 320 kbps CBR, joint stereo, quality 2)
                      ▼
cache/enhancer/sN.mp3.part  (ID3v2.3 tag first: title, artist, album, genre, year, track, cover, lyrics)
                      ▼
verify: is MP3, size ≥ 90 % of 320 kbps × length, duration within 2 %
                      ▼
MediaStore insert into Music/Processed (IS_PENDING), library rescans → playable in the normal player
```

| Piece | How |
|---|---|
| **Why LAME + NDK** | Android has no MP3 encoder; FFmpeg-Kit was retired. LAME is the reference MP3 encoder, small and LGPL. Its unmodified source is compiled by CMake into `libobmp3.so` (arm64, armv7, x86_64, 16 KB page aligned). A 60-line C file (`obmp3.c`) is the JNI bridge |
| **Streaming** | Decoder output → noise reducer → encoder → buffered file, block by block. Memory stays flat even for a 100 MB FLAC |
| **Noise reduction** | STFT 2048 / hop 512 / Hann. Left and right share **one** complex FFT (real/imag packing). Per bin, a noise floor is tracked by **minimum statistics** (follows the minimum, rises ≈3 dB/s), with a bias correction. Gain = Wiener-style `1 − α·noise/power`, smoothed over neighbouring bins and time, limited to −6…−18 dB so music isn't hollowed out. Unit test on synthetic audio: hiss −9 to −17 dB, a 440 Hz tone unchanged (0.00 dB), exact output length |
| **Honesty** | The UI says plainly that 320 kbps can't restore detail lost at a lower bitrate, and skips MP3s already at 320 kbps |
| **Background** | `EnhanceWorker` (CoroutineWorker) as a **foreground** job: `mediaProcessing` type on Android 15+, `dataSync` before. One song at a time. Notification with per-song progress |
| **State** | `EnhancerQueue`: a `StateFlow` for live UI plus `files/enhancer/state.json` (atomic write, progress saved at most every 2 s). After a crash or restart a half-done song goes back to Pending; WorkManager restarts the worker |
| **Controls** | Pause = flag + cancel work (the partial file is deleted, the song restarts on Resume). Cancel drops what's waiting. Retry failed resets Failed → Pending. `APPEND_OR_REPLACE` so songs added while a worker is finishing are not stranded |
| **Errors** | Typed `EnhanceError` (Unsupported, Corrupted, NoSpace, EncoderMissing, SaveFailed, CheckFailed) → localized messages. Free space checked first (2 × output size + 20 MB). No space or no encoder stops the queue |
| **Preview** | 15 s from a third of the way in: original via `MediaPlayer` on the file, enhanced encoded to a cache file with the current settings. The main player is paused first |
| **Duplicates** | Copies in `Music/Processed` are hidden from the picker; songs already enhanced get a badge |

**Not done on purpose:** a "pause halfway through a song" (would need resumable encoder state; restarting the song is simpler and safe), and a downmix for 5.1 files (front left/right are used).

## 5. Key design decisions (and why)

| Decision | Reason |
|---|---|
| No internet use (socket only between two phones) | The product promise. Play data-safety stays "no data collected or shared" |
| MediaStore instead of a copy of the song database | The OS already indexes audio; duplicating it risks getting out of sync. Imported songs are inserted into MediaStore so every app sees them |
| JSON files instead of Room | The app's own data is small (playlists, likes, journal). Atomic file writes are simpler, with no migrations |
| A custom navigation stack | Type-safe routes, easy full-screen overlays with shared animations, and no fragment back-stack complexity |
| `.songpack` = zip + manifest | Portable, opens anywhere, streams large audio without loading it into memory; `STORED` entries avoid wasting CPU on compressed audio |
| Fingerprint from the first 256 KB + size | Fast duplicate detection without hashing whole files |
| "Replace" hides the old file instead of deleting it | Never destroys user data; the undo journal can restore it |
| Album art cached per song | Downloaded songs often share one MediaStore album, while each file has its own embedded cover |
| Locale via `createConfigurationContext` | Per-app language without AppCompat; the ViewModel resolves strings through the same helper |
| Lyric images via Canvas, not a screenshot of Compose | Exact 1080 px output, works off-screen, and `StaticLayout` shapes Indic scripts properly |
| Policy text bundled, browser link optional | A WebView can't load pages without internet, and keeping the app offline matters more |

---

## 6. Interview Q&A cheat sheet

**Q: Why a second transfer method (hotspot) when Nearby exists?**
Nearby depends on Google Play services and Bluetooth discovery, which often fails between old and new phones. A local-only
hotspot with a QR code needs no discovery (the QR code already carries the Wi-Fi details, address and key), works without Play
services, and runs at full Wi-Fi speed. The cost is the `INTERNET` permission (Android requires it for any socket), which the app
uses only between the two phones.

**Q: How is the hotspot transfer secured?**
The hotspot password is random each time. A 128-bit one-time key travels only inside the QR code and is checked in
constant time. Only one file is served, the session ends after one transfer or 10 minutes, and the receiver checks
size + SHA-256 before anything can be imported.

**Q: How does background playback survive the app being closed?**
`PlaybackService` extends `MediaSessionService`. The UI connects through a `MediaController`. Android keeps the service in the foreground with a media notification while it plays.

**Q: How is state managed?**
One `AndroidViewModel` exposes `StateFlow`s. Compose collects them with `collectAsStateWithLifecycle()`. Derived state uses `combine` and `stateIn`. Disk work runs on `Dispatchers.IO` inside `viewModelScope`.

**Q: How do you avoid corrupting data if the app is killed mid-write?**
Write to `x.tmp`, then `renameTo(x)`; renaming is atomic on the same file system. Imports use `IS_PENDING` so a half-written song never shows up, and on failure the row is deleted.

**Q: How do you detect duplicates on import?**
Size + SHA-256 of the first 256 KB means *Exact*. Same title + artist with a different fingerprint means *Similar*. The user chooses Skip, Replace or Import as new for each group.

**Q: How do you support 5 languages?**
String resources split per feature (`strings_core.xml`, `strings_player.xml`, …) in `values-te/hi/ta/kn`. Enums carry `@StringRes labelRes`. Text the ViewModel creates goes through a localized context. Indic scripts get roomier typography.

**Q: How is the swipe-to-close player built?**
A `NestedScrollConnection`: in `onPostScroll`, the unconsumed downward drag (the page is already at the top) moves an `Animatable` offset. `onPreScroll` takes upward drags back while the sheet is offset. `onPreFling` decides whether to close or spring back based on distance and velocity.

**Q: How is the transfer secured without a server?**
A short-lived session with a random token in the QR code; the sender accepts only that token; both users confirm, with matching digits; the file is verified with SHA-256 before use; nothing is imported without review.

**Q: How does the Audio Enhancer make MP3s without FFmpeg?**
Decoding uses Android's own `MediaCodec`. Encoding uses LAME compiled with the NDK and called through JNI. Noise reduction is my own Kotlin STFT spectral gate. Everything streams in small blocks inside a foreground `WorkManager` job.

**Q: What would you improve next?**
Unit tests for `SongPackReader` and `SongPackImporter` and for the transfer state machine; resuming interrupted transfers; synced (timed) lyrics; Baseline Profiles for faster start-up; Room if data grows (play history).

---

## 7. Build notes

- The version catalog is `gradle/libs.versions.toml`; the Gradle build cache is enabled in `gradle.properties`.
- The fonts are variable TTFs in `res/font` (about 8 MB); static instances would shrink the APK.
- Test the transfer on two physical phones with Bluetooth and Location on; emulators can't run Nearby Connections.
