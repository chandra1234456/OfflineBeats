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
- **Offline guarantee.** The manifest removes `INTERNET` and `ACCESS_NETWORK_STATE` with `tools:node="remove"`, so even a library cannot add them.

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

---

## 5. Key design decisions (and why)

| Decision | Reason |
|---|---|
| No `INTERNET` permission | The product promise. It also makes privacy easy to show (Play data-safety: no data collected) |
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

**Q: What would you improve next?**
Unit tests for `SongPackReader` and `SongPackImporter` and for the transfer state machine; resuming interrupted transfers; synced (timed) lyrics; Baseline Profiles for faster start-up; Room if data grows (play history).

---

## 7. Build notes

- The version catalog is `gradle/libs.versions.toml`; the Gradle build cache is enabled in `gradle.properties`.
- The fonts are variable TTFs in `res/font` (about 8 MB); static instances would shrink the APK.
- Test the transfer on two physical phones with Bluetooth and Location on; emulators can't run Nearby Connections.
