<div align="center">
  <img src="app/src/main/res/mipmap-xxhdpi/tv_banner.png" width="480" alt="FyPlayer">
  <h1>FyPlayer</h1>
  <p><strong>A fast, TV-first, D-pad-friendly multi-server music player for Android TV.</strong></p>
  <p>Stream lossless audio from SMB 2/3, Navidrome/Subsonic, WebDAV, and FTP/FTPS libraries with a clean 10-foot interface.</p>
</div>

---

## Features

- **Multi-Server Music Backends**
  - **SMB 2/3** — Guest or credential/domain authentication with configurable read-ahead buffering for smooth lossless FLAC streaming.
  - **Navidrome / Subsonic API** — Salted MD5 token auth (or legacy password mode), albums, artists, tracks, playlists, direct stream URLs, and cover art URLs.
  - **WebDAV** — HTTP/HTTPS folder browsing and direct streaming.
  - **FTP / FTPS** — Optional toggleable backend (plain FTP or explicit TLS) powered by Apache Commons Net.
- **Incremental Auto-Sync** — Periodic (WorkManager) and manual background indexing into the local Room database with extension filtering and duplicate protection.
- **TV-First 10-Foot UI**
  - Automatic Spotify TV-style top navigation bar (**Home**, **Search**, **Library**, **Settings** + server sync indicator).
  - Crisp D-pad focus rings engineered for smooth 60fps scrolling on low-power TV hardware (no zoom-jank).
  - **Home ("Keep the vibe going")** — Dominant-color-tinted *Continue listening* hero card, 4 quick shortcuts, and *Quick play* carousel.
  - **Library** — Instant filter bar, category tabs with live counts (`Songs`, `Albums`, `Artists`, `Genres`, `Playlists`, `Folders`), `Albums | Singles` segmented toggle, sorting/filters, and track-count badges.
  - **Persistent Mini-Player Bar** — Compact bottom bar with transport controls and quick actions for Lyrics, Queue, Connect, and Equalizer.
  - **Two-Pane TV Settings** — Servers & Storage, Library & Sync, Playback & Equalizer, Lyrics, Scrobbling (Last.fm), Appearance & Themes (**AMOLED `#000000`**, **Dark**, **Light** + accent picker + dynamic artwork tint), and Updates & About.
- **Integrations**
  - **Last.fm Scrobbling** — Mobile auth or web OAuth login, Now Playing updates, and configurable scrobble thresholds (requires your own API key/secret at build time).
  - **Online Lyrics** — Auto-fetches synced/plain lyrics from LRCLIB and fallback providers when embedded or server lyrics are missing (toggleable in Settings).
  - **Smart GitHub Releases Updater** — Checks `folkyams/fyplayer` stable releases only (ignores `test`/prerelease builds), parses `version(build)` from the first line of the changelog (e.g. `1.1(02)`), and offers **Later**, **Skip this version**, or **Update**.
- **Rust Native Accelerator (Optional)** — `fyplayer-native/` accelerates fuzzy search scoring, dominant album-art color extraction, filename parsing, and incremental sync fingerprinting via JNI, with an automatic pure-Kotlin fallback when native `.so` binaries are not bundled.

---

## Release & Update Versioning

FyPlayer tracks both a version name and an integer build number in `version.properties`:

```properties
VERSION_MAJOR=0
VERSION_MINOR=1
VERSION_PATCH=0
VERSION_BUILD=1
```

When publishing a release via **Actions → Build & Publish FyPlayer Release**:
- Choose **`channel: release`** for normal updates (picked up by the in-app updater).
- Choose **`channel: test`** for prerelease test builds (ignored by the updater).
- The workflow automatically writes `VERSION(BUILD)` (e.g. `1.1(02)`) on the **first line** of the release changelog so the updater compares build numbers accurately without false prompts.

### Optional GitHub Secrets
| Secret | Purpose |
| --- | --- |
| `RELEASE_KEYSTORE_BASE64`, `STORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD` | Sign all releases with the same key so OTA updates install in-place without reinstalling |
| `LASTFM_API_KEY`, `LASTFM_SECRET` | Enable Last.fm login, Now Playing, and scrobbling |

---

## Building Locally

```bash
# Run network storage tests
./gradlew :network-storage-core:desktopTest :network-storage-transports:desktopTest

# Build debug APK
./gradlew :app:assembleUniversalFossDebug

# Optional: build Rust native accelerator (requires rustup + cargo-ndk + Android NDK)
./fyplayer-native/build_android.sh
```

---

## License

Licensed under the [GPL-3.0](LICENSE). Originally forked from [Convx](https://github.com/cosmictaserdev-creator/Convx).
